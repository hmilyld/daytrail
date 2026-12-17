#!/usr/bin/env node
/**
 * 构建产物自检：必需文件、站内链接、页面元信息，以及 vercel.json 响应头配置。
 * 在 sync-headers 之后运行，作为 `pnpm build` / `pnpm verify` 的最后一步。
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
  if (
    !html.includes('src="https://stat.hmilyld.com/script.js"') ||
    !html.includes('data-website-id="e7bb59da-aaa0-4bd6-b0e6-7b464fbdc5c3"')
  ) {
    problems.push(`${expectation.file} 缺少自托管访问统计脚本`);
  }
}

const vercelConfigPath = path.join(siteDir, "vercel.json");
if (!existsSync(vercelConfigPath)) {
  problems.push("缺少 site/vercel.json（运行 pnpm --dir site headers 生成）");
} else {
  let config = null;
  try {
    config = JSON.parse(readFileSync(vercelConfigPath, "utf8"));
  } catch {
    problems.push("site/vercel.json 不是合法 JSON");
  }
  if (config) {
    if (config.trailingSlash !== true) {
      problems.push("site/vercel.json 必须设置 trailingSlash: true");
    }
    const headers = Array.isArray(config.headers) ? config.headers : [];
    const globalRule = headers.find((rule) => rule.source === "/(.*)");
    const globalHeaders = Array.isArray(globalRule?.headers) ? globalRule.headers : [];
    const csp = globalHeaders.find((header) => header.key === "Content-Security-Policy")?.value;
    if (typeof csp !== "string") {
      problems.push("site/vercel.json 的全局规则缺少 Content-Security-Policy");
    } else {
      const scriptSrc = csp.match(/script-src ([^;]+)/)?.[1] ?? "";
      if (!scriptSrc.includes("'self'") || !scriptSrc.includes("'sha256-")) {
        problems.push("site/vercel.json 的 CSP script-src 缺少 'self' 或内联脚本哈希");
      }
      if (!scriptSrc.includes("https://stat.hmilyld.com")) {
        problems.push("site/vercel.json 的 CSP script-src 未放行 https://stat.hmilyld.com");
      }
      if (!/connect-src [^;]*https:\/\/stat\.hmilyld\.com/.test(csp)) {
        problems.push("site/vercel.json 的 CSP connect-src 未放行 https://stat.hmilyld.com");
      }
      if (scriptSrc.includes("'unsafe-inline'")) {
        problems.push("site/vercel.json 的 CSP script-src 不应包含 'unsafe-inline'");
      }
    }
    for (const requiredKey of [
      "X-Content-Type-Options",
      "Referrer-Policy",
      "X-Frame-Options",
      "Permissions-Policy",
    ]) {
      if (!globalHeaders.some((header) => header.key === requiredKey)) {
        problems.push(`site/vercel.json 缺少安全头 ${requiredKey}`);
      }
    }
    const cacheRule = headers.find((rule) => rule.source === "/_astro/(.*)");
    const cacheHeader = cacheRule?.headers?.find((header) => header.key === "Cache-Control")?.value;
    if (typeof cacheHeader !== "string" || !cacheHeader.includes("immutable")) {
      problems.push("site/vercel.json 缺少 /_astro/(.*) 的 immutable 缓存头");
    }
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
