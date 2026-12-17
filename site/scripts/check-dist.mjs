#!/usr/bin/env node
/**
 * 构建产物自检：必需文件、站内链接、页面元信息与 CSP 占位符。
 * 在 finalize-headers 之后运行，作为 `pnpm build` / `pnpm verify` 的最后一步。
 */
import { existsSync, readFileSync, readdirSync, statSync } from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const siteDir = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const distDir = path.join(siteDir, "dist");
const problems = [];

const requiredFiles = [
  "index.html",
  "en/index.html",
  "faq/index.html",
  "en/faq/index.html",
  "changelog/index.html",
  "en/changelog/index.html",
  "404.html",
  "favicon.svg",
  "apple-touch-icon.png",
  "og-zh.png",
  "og-en.png",
  "robots.txt",
  "sitemap-index.xml",
  "_headers",
];

for (const file of requiredFiles) {
  if (!existsSync(path.join(distDir, file))) problems.push(`缺少构建产物：${file}`);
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

function resolveTarget(urlPath) {
  let target = path.join(distDir, decodeURIComponent(urlPath));
  if (urlPath.endsWith("/")) target = path.join(target, "index.html");
  if (existsSync(target) && statSync(target).isDirectory()) target = path.join(target, "index.html");
  if (!existsSync(target) && existsSync(`${target}.html`)) target = `${target}.html`;
  return target;
}

const htmlFiles = collectHtmlFiles(distDir);
let checkedLinks = 0;

for (const file of htmlFiles) {
  const html = readFileSync(file, "utf8");
  const relativeFile = path.relative(distDir, file);

  for (const match of html.matchAll(/(?:href|src)="([^"]+)"/g)) {
    const rawUrl = match[1];
    if (!rawUrl.startsWith("/") || rawUrl.startsWith("//")) continue;
    const urlPath = rawUrl.split("#")[0].split("?")[0];
    if (!urlPath) continue;
    checkedLinks++;
    if (!existsSync(resolveTarget(urlPath))) {
      problems.push(`站内链接指向不存在的文件：${relativeFile} -> ${rawUrl}`);
    }
  }
}

const pageExpectations = [
  { file: "index.html", lang: "zh-CN", canonical: "https://daytrail.hmilyld.com/" },
  { file: "en/index.html", lang: "en", canonical: "https://daytrail.hmilyld.com/en/" },
  { file: "faq/index.html", lang: "zh-CN", canonical: "https://daytrail.hmilyld.com/faq/" },
  { file: "en/faq/index.html", lang: "en", canonical: "https://daytrail.hmilyld.com/en/faq/" },
  {
    file: "changelog/index.html",
    lang: "zh-CN",
    canonical: "https://daytrail.hmilyld.com/changelog/",
  },
  {
    file: "en/changelog/index.html",
    lang: "en",
    canonical: "https://daytrail.hmilyld.com/en/changelog/",
  },
];

for (const expectation of pageExpectations) {
  const target = path.join(distDir, expectation.file);
  if (!existsSync(target)) continue;
  const html = readFileSync(target, "utf8");
  if (!html.includes(`<html lang="${expectation.lang}">`)) {
    problems.push(`${expectation.file} 缺少 lang="${expectation.lang}"`);
  }
  if (!html.includes(`<link rel="canonical" href="${expectation.canonical}">`)) {
    problems.push(`${expectation.file} 的 canonical 不是 ${expectation.canonical}`);
  }
  if (!/<meta name="description" content="[^"]+">/.test(html)) {
    problems.push(`${expectation.file} 缺少 meta description`);
  }
  if (!/hreflang="zh-CN"/.test(html) || !/hreflang="en"/.test(html)) {
    problems.push(`${expectation.file} 缺少双语 hreflang 链接`);
  }
}

const headersPath = path.join(distDir, "_headers");
if (existsSync(headersPath)) {
  const headers = readFileSync(headersPath, "utf8");
  if (headers.includes("__SCRIPT_HASHES__")) {
    problems.push("dist/_headers 里的 __SCRIPT_HASHES__ 占位符没有被替换");
  }
  if (!/script-src 'self' 'sha256-[^']+'/.test(headers)) {
    problems.push("dist/_headers 的 CSP 没有包含内联脚本哈希");
  }
}

const sitemapPath = path.join(distDir, "sitemap-index.xml");
if (existsSync(sitemapPath) && !readFileSync(sitemapPath, "utf8").includes("sitemap-0.xml")) {
  problems.push("sitemap-index.xml 没有指向 sitemap-0.xml");
}

if (problems.length > 0) {
  console.error(`构建产物自检失败（${problems.length} 项）：`);
  for (const problem of problems) console.error(`- ${problem}`);
  process.exit(1);
}

console.log(
  `构建产物自检通过：${htmlFiles.length} 个页面，${checkedLinks} 条站内链接，必需文件与元信息齐全`,
);
