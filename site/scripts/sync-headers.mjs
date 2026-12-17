#!/usr/bin/env node
/**
 * 生成并校验 `site/vercel.json` 里的响应头（安全头 + CSP + 静态资源缓存）。
 *
 * 背景：Vercel 不读取 Netlify / Cloudflare 风格的 `_headers` 文件，响应头必须写在项目根目录的
 * `vercel.json`；而 Vercel 在构建开始前读取配置，所以不能像之前那样在构建后改写 `dist/_headers`。
 * Astro 会把小脚本内联进 HTML，CSP 的 sha256 哈希随构建产物变化，因此：
 * - 构建后运行 `pnpm --dir site headers` 重新生成 `site/vercel.json`（提交它）；
 * - `pnpm build` / `pnpm verify` 用 `--check` 校验仓库里的 `vercel.json` 与当前产物哈希一致，
 *   忘记更新时构建失败，不会悄悄发布带 `unsafe-inline` 或哈希缺失的 CSP。
 */
import { createHash } from "node:crypto";
import { existsSync, readFileSync, readdirSync, statSync, writeFileSync } from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const siteDir = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const distDir = path.join(siteDir, "dist");
const configPath = path.join(siteDir, "vercel.json");

const SECURITY_HEADERS = [
  { key: "X-Content-Type-Options", value: "nosniff" },
  { key: "Referrer-Policy", value: "strict-origin-when-cross-origin" },
  { key: "X-Frame-Options", value: "DENY" },
  {
    key: "Permissions-Policy",
    value: "camera=(), microphone=(), geolocation=(), payment=(), usb=()",
  },
];

const STATIC_CACHE_HEADERS = [
  { key: "Cache-Control", value: "public, max-age=31536000, immutable" },
];

/** 从一段 HTML 收集内联脚本（无 src、非空 body）的 sha256，返回 `sha256-…` 字符串数组。 */
export function scriptHashesFromHtml(html) {
  const hashes = new Set();
  for (const match of html.matchAll(/<script\b([^>]*)>([\s\S]*?)<\/script>/gi)) {
    const attributes = match[1];
    const body = match[2];
    if (/\bsrc\s*=/i.test(attributes) || body.length === 0) continue;
    const digest = createHash("sha256").update(body, "utf8").digest("base64");
    hashes.add(`sha256-${digest}`);
  }
  return [...hashes].sort();
}

export function buildVercelConfig(hashes) {
  const scriptSrc = ["'self'", "https://stat.hmilyld.com", ...hashes.map((hash) => `'${hash}'`)].join(" ");
  const csp = [
    "default-src 'self'",
    "base-uri 'self'",
    "form-action 'self'",
    "frame-ancestors 'none'",
    "img-src 'self' data:",
    "style-src 'self' 'unsafe-inline'",
    `script-src ${scriptSrc}`,
    "font-src 'self'",
    "connect-src 'self' https://stat.hmilyld.com",
  ].join("; ");

  return {
    $schema: "https://openapi.vercel.sh/vercel.json",
    // 与 astro.config.mjs 的 trailingSlash: "always" 对齐；带扩展名的静态文件不受影响。
    trailingSlash: true,
    headers: [
      {
        source: "/(.*)",
        headers: [...SECURITY_HEADERS, { key: "Content-Security-Policy", value: csp }],
      },
      {
        source: "/_astro/(.*)",
        headers: STATIC_CACHE_HEADERS,
      },
    ],
  };
}

function collectHtmlFiles(directory) {
  const files = [];
  for (const entry of readdirSync(directory)) {
    const fullPath = path.join(directory, entry);
    if (statSync(fullPath).isDirectory()) {
      files.push(...collectHtmlFiles(fullPath));
    } else if (entry.endsWith(".html")) {
      files.push(fullPath);
    }
  }
  return files;
}

async function main() {
  const check = process.argv.includes("--check");
  if (!existsSync(distDir)) {
    console.error("找不到 site/dist；先运行 pnpm --dir site build 生成构建产物，再运行 headers");
    process.exitCode = 1;
    return;
  }

  const htmlFiles = collectHtmlFiles(distDir);
  const hashes = new Set();
  for (const file of htmlFiles) {
    for (const hash of scriptHashesFromHtml(readFileSync(file, "utf8"))) hashes.add(hash);
  }
  if (htmlFiles.length === 0 || hashes.size === 0) {
    console.error("构建产物里没有可哈希的内联脚本；检查 Astro 是否改变了脚本输出方式");
    process.exitCode = 1;
    return;
  }

  const sortedHashes = [...hashes].sort();
  const expected = JSON.stringify(buildVercelConfig(sortedHashes), null, 2) + "\n";

  if (check) {
    const actual = existsSync(configPath) ? readFileSync(configPath, "utf8") : null;
    if (actual !== expected) {
      console.error(
        "site/vercel.json 缺失或与当前构建产物的内联脚本哈希不一致；运行：pnpm --dir site headers",
      );
      process.exitCode = 1;
      return;
    }
    console.log(`vercel.json 响应头一致（${sortedHashes.length} 个内联脚本哈希）`);
    return;
  }

  writeFileSync(configPath, expected, "utf8");
  console.log(`已生成 site/vercel.json（${sortedHashes.length} 个内联脚本哈希）`);
}

const invokedDirectly =
  process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url);

if (invokedDirectly) {
  main().catch((error) => {
    console.error(error instanceof Error ? error.message : error);
    process.exitCode = 1;
  });
}
