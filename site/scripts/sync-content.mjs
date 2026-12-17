#!/usr/bin/env node
/**
 * 把仓库根目录的两份唯一数据源同步进介绍站：
 * - CHANGELOG.md        → src/data/generated/changelog.zh.json
 * - gradle.properties   → src/data/generated/app-version.json
 *
 * Cloudflare Pages 的 site 项目只以 site/ 为根目录，构建时读不到上一级仓库，
 * 所以这里提交一份快照，并用 `--check` 在本地 / CI 防止快照与源文件漂移。
 */
import { mkdir, readFile, writeFile } from "node:fs/promises";
import path from "node:path";
import { fileURLToPath } from "node:url";

const siteDir = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const repoRoot = path.resolve(siteDir, "..");
const changelogSource = path.join(repoRoot, "CHANGELOG.md");
const gradlePropertiesSource = path.join(repoRoot, "gradle.properties");
const dataDir = path.join(siteDir, "src", "data", "generated");
const changelogOut = path.join(dataDir, "changelog.zh.json");
const versionOut = path.join(dataDir, "app-version.json");

const CJK = /[\u2E80-\u9FFF\uF900-\uFAFF\uFF00-\uFFEF]/;

/** 折行续写：中文直接拼接，英文 / 代码片段之间补一个空格。 */
function joinWrapped(previous, next) {
  if (!previous) return next;
  if (!next) return previous;
  const last = previous.at(-1) ?? "";
  const first = next[0] ?? "";
  const needsSpace = !CJK.test(last) && !CJK.test(first) && !/\s/.test(last);
  return previous + (needsSpace ? " " : "") + next;
}

/**
 * 解析根目录的 Keep a Changelog 格式：
 * 取 `## [版本] - 日期` 小节里的导语段落（普通段落或引用块）、
 * `### 分类` 与列表项；其他正文与分隔线忽略。
 */
export function parseChangelog(markdown) {
  const lines = markdown.replace(/\r\n?/g, "\n").split("\n");
  const releases = [];
  let release = null;
  let section = null;
  let lastItem = null;

  for (const raw of lines) {
    const heading = raw.match(/^##\s+\[([^\]]+)\]\s+-\s+(\d{4}-\d{2}-\d{2})\s*$/);
    if (heading) {
      release = { version: heading[1], date: heading[2], summary: [], sections: [] };
      releases.push(release);
      section = null;
      lastItem = null;
      continue;
    }
    if (!release) continue;
    if (/^##\s/.test(raw)) {
      release = null;
      section = null;
      lastItem = null;
      continue;
    }
    const subheading = raw.match(/^###\s+(.+?)\s*$/);
    if (subheading) {
      section = { title: subheading[1], items: [] };
      release.sections.push(section);
      lastItem = null;
      continue;
    }
    const quote = raw.match(/^>\s*(.+?)\s*$/);
    if (quote && !section) {
      release.summary.push(quote[1]);
      lastItem = null;
      continue;
    }
    const bullet = raw.match(/^-\s+(.+?)\s*$/);
    if (bullet) {
      if (!section) {
        section = { title: "", items: [] };
        release.sections.push(section);
      }
      section.items.push(bullet[1]);
      lastItem = bullet[1];
      continue;
    }
    if (lastItem && /^[ \t]+\S/.test(raw)) {
      const joined = joinWrapped(lastItem, raw.trim());
      section.items[section.items.length - 1] = joined;
      lastItem = joined;
      continue;
    }
    if (raw.trim() === "") {
      lastItem = null;
      continue;
    }
    // 版本导语：出现在第一个分类之前、没有列表/引用标记的普通段落
    if (!section && !/^[ \t>]/.test(raw)) {
      release.summary.push(raw.trim());
      lastItem = null;
    }
  }

  return releases.filter(
    (entry) => entry.summary.length > 0 || entry.sections.some((item) => item.items.length > 0),
  );
}

export function extractVersion(gradleProperties) {
  const match = gradleProperties.match(/^\s*app\.versionName\s*=\s*(\S+)/m);
  if (!match) throw new Error("gradle.properties 缺少 app.versionName");
  return match[1];
}

export function buildSnapshots(markdown, gradleProperties) {
  const gradleVersion = extractVersion(gradleProperties);
  const releases = parseChangelog(markdown);
  if (releases.length === 0) throw new Error("CHANGELOG.md 没有解析到任何版本");
  if (releases[0].version !== gradleVersion) {
    throw new Error(
      `最新更新日志版本 ${releases[0].version} 与 gradle.properties 的 app.versionName=${gradleVersion} 不一致`,
    );
  }
  return {
    releases,
    changelogText: JSON.stringify(releases, null, 2) + "\n",
    versionText: JSON.stringify({ version: gradleVersion }, null, 2) + "\n",
  };
}

async function readSources() {
  try {
    const [markdown, gradleProperties] = await Promise.all([
      readFile(changelogSource, "utf8"),
      readFile(gradlePropertiesSource, "utf8"),
    ]);
    return { markdown, gradleProperties };
  } catch (error) {
    if (error && error.code === "ENOENT") return null;
    throw error;
  }
}

async function main() {
  const check = process.argv.includes("--check");
  const sources = await readSources();
  if (!sources) {
    if (check) {
      // 只检出 site/ 的构建环境（例如根目录设为 site 的 Pages 项目）读不到仓库根，
      // 此时跳过校验；漂移检查由仓库根运行的 CI 与本地 verify 负责。
      console.log("未找到仓库根的 CHANGELOG.md / gradle.properties，跳过快照一致性检查");
      return;
    }
    throw new Error("找不到仓库根的 CHANGELOG.md 或 gradle.properties");
  }
  const { markdown, gradleProperties } = sources;
  const { releases, changelogText, versionText } = buildSnapshots(markdown, gradleProperties);

  if (check) {
    const stale = [];
    for (const [file, expected] of [
      [changelogOut, changelogText],
      [versionOut, versionText],
    ]) {
      let actual = null;
      try {
        actual = await readFile(file, "utf8");
      } catch {
        // 文件不存在同样视为过期
      }
      if (actual !== expected) stale.push(path.relative(repoRoot, file));
    }
    if (stale.length > 0) {
      console.error(`内容快照与仓库源不一致：${stale.join("、")}\n请运行：pnpm --dir site sync`);
      process.exitCode = 1;
      return;
    }
    console.log(`内容快照一致（${releases.length} 个版本，当前 ${extractVersion(gradleProperties)}）`);
    return;
  }

  await mkdir(dataDir, { recursive: true });
  await writeFile(changelogOut, changelogText, "utf8");
  await writeFile(versionOut, versionText, "utf8");
  console.log(`已同步 ${releases.length} 个版本，当前 ${extractVersion(gradleProperties)}`);
}

const invokedDirectly =
  process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url);

if (invokedDirectly) {
  main().catch((error) => {
    console.error(error instanceof Error ? error.message : error);
    process.exitCode = 1;
  });
}
