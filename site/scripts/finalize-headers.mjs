#!/usr/bin/env node
/**
 * Astro 会把较小的 `<script>` 与 JSON 数据块内联进 HTML；CSP 的 script-src 'self'
 * 不认识这些内联块。构建完成后扫描 dist 里的每个内联脚本，把 sha256 哈希写进
 * dist/_headers，既保持严格 CSP，又不用放开 'unsafe-inline'。
 */
import { createHash } from "node:crypto";
import { readFileSync, readdirSync, statSync, writeFileSync } from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const siteDir = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const distDir = path.join(siteDir, "dist");
const headersPath = path.join(distDir, "_headers");
const TOKEN = "__SCRIPT_HASHES__";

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

const htmlFiles = collectHtmlFiles(distDir);
if (htmlFiles.length === 0) {
  console.error("dist 里没有任何 HTML 文件，先运行 astro build");
  process.exit(1);
}

const hashes = new Set();
for (const file of htmlFiles) {
  const html = readFileSync(file, "utf8");
  for (const match of html.matchAll(/<script\b([^>]*)>([\s\S]*?)<\/script>/gi)) {
    const attributes = match[1];
    const body = match[2];
    if (/\bsrc\s*=/i.test(attributes) || body.length === 0) continue;
    const digest = createHash("sha256").update(body, "utf8").digest("base64");
    hashes.add(`'sha256-${digest}'`);
  }
}

if (hashes.size === 0) {
  console.error("没有在构建产物里找到内联脚本；如已关闭脚本内联，请同步调整 _headers 模板");
  process.exit(1);
}

const template = readFileSync(headersPath, "utf8");
if (!template.includes(TOKEN)) {
  console.error(`dist/_headers 缺少占位符 ${TOKEN}`);
  process.exit(1);
}

const sorted = [...hashes].sort();
writeFileSync(headersPath, template.replace(TOKEN, sorted.join(" ")), "utf8");
console.log(`已把 ${sorted.length} 个内联脚本哈希写入 dist/_headers`);
