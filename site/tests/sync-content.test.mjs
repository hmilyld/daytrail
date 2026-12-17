import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import path from "node:path";
import test from "node:test";
import { fileURLToPath } from "node:url";
import { buildSnapshots, extractVersion, parseChangelog } from "../scripts/sync-content.mjs";

const siteDir = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const repoRoot = path.resolve(siteDir, "..");

const SAMPLE = `# 更新日志

简介里的列表不应该被当成发布条目。

- 主版本：不兼容变化

---

## [1.2.0] - 2026-12-17

### 新增

- 第一行中文折行
  接在后面的中文，不留空格
- Uses \`code\` and [link](https://example.com) across
  two wrapped lines

> 一段引用说明

### 修复

- 修复了一个问题

## [1.1.0] - 2026-12-01

> 这一版只有一段导语。

## [1.0.0] - 2026-11-01

首个可运行版本，只有一句导语。
`;

test("parseChangelog 提取版本、日期与分类，并正确拼接折行", () => {
  const releases = parseChangelog(SAMPLE);
  assert.equal(releases.length, 3);
  assert.deepEqual(releases[0], {
    version: "1.2.0",
    date: "2026-12-17",
    summary: [],
    sections: [
      {
        title: "新增",
        items: [
          "第一行中文折行接在后面的中文，不留空格",
          "Uses `code` and [link](https://example.com) across two wrapped lines",
        ],
      },
      { title: "修复", items: ["修复了一个问题"] },
    ],
  });
  assert.deepEqual(releases[1], {
    version: "1.1.0",
    date: "2026-12-01",
    summary: ["这一版只有一段导语。"],
    sections: [],
  });
  assert.deepEqual(releases[2], {
    version: "1.0.0",
    date: "2026-11-01",
    summary: ["首个可运行版本，只有一句导语。"],
    sections: [],
  });
});

test("extractVersion 读取 app.versionName", () => {
  assert.equal(extractVersion("# 注释\napp.versionName=0.18.0\napp.versionCode=31\n"), "0.18.0");
  assert.throws(() => extractVersion("app.versionCode=31"), /app\.versionName/);
});

test("buildSnapshots 拒绝更新日志与 gradle.properties 版本不一致", () => {
  assert.throws(
    () => buildSnapshots(SAMPLE, "app.versionName=1.3.0\n"),
    /最新更新日志版本 1\.2\.0.*1\.3\.0/,
  );
});

test("仓库中的 CHANGELOG.md 与 gradle.properties 一致", async () => {
  const [markdown, gradleProperties] = await Promise.all([
    readFile(path.join(repoRoot, "CHANGELOG.md"), "utf8"),
    readFile(path.join(repoRoot, "gradle.properties"), "utf8"),
  ]);
  const { releases } = buildSnapshots(markdown, gradleProperties);
  assert.ok(releases.length >= 26);
  assert.ok(releases.every((entry) => entry.summary.length > 0 || entry.sections.length > 0));
  assert.ok(
    releases.every((entry) => entry.sections.every((section) => section.items.length > 0)),
  );
});
