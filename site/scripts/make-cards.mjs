#!/usr/bin/env node
/**
 * 生成静态分享图（og-zh.png / og-en.png）与 apple-touch-icon.png。
 * 用本机 Edge / Chrome 无头模式渲染固定尺寸的 HTML，再截图成 PNG。
 * 分享图文案（标题、摘要、标签、手机卡片字段）直接读取 src/i18n/landing.ts，
 * 不再在脚本里维护第二份产品文案；只在视觉改动后手动运行：
 * `pnpm --dir site make:cards`；产物提交进仓库。
 */
import { execFileSync } from "node:child_process";
import { existsSync, mkdtempSync, rmSync, writeFileSync } from "node:fs";
import os from "node:os";
import path from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";
import { landingCopy } from "../src/i18n/landing.ts";

const siteDir = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const publicDir = path.join(siteDir, "public");

const BROWSER_CANDIDATES = [
  process.env.BROWSER_PATH,
  "C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe",
  "C:\\Program Files\\Microsoft\\Edge\\Application\\msedge.exe",
  "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe",
  "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
  "/Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge",
  "/usr/bin/google-chrome",
  "/usr/bin/chromium",
  "/usr/bin/chromium-browser",
].filter(Boolean);

const browser = BROWSER_CANDIDATES.find((candidate) => existsSync(candidate));
if (!browser) {
  console.error("找不到 Edge / Chrome，可用环境变量 BROWSER_PATH 指定浏览器可执行文件。");
  process.exit(1);
}

const stones = (size = 44) => `
  <svg viewBox="0 0 32 32" width="${size}" height="${size}" aria-hidden="true">
    <ellipse cx="16" cy="23.6" rx="11" ry="5.2" fill="#264E40"/>
    <ellipse cx="15" cy="16.1" rx="7.4" ry="4.2" fill="#B4482B"/>
    <ellipse cx="16.5" cy="9.9" rx="4.2" ry="2.7" fill="#8C5E1B"/>
  </svg>`;

const contours = `
  <svg class="contours" viewBox="0 0 600 520" fill="none" stroke="#264E40" stroke-width="1" aria-hidden="true">
    <g transform="rotate(-14 330 240)" opacity=".5">
      <ellipse cx="330" cy="240" rx="280" ry="190"/><ellipse cx="330" cy="240" rx="246" ry="166"/>
      <ellipse cx="330" cy="240" rx="210" ry="140"/><ellipse cx="330" cy="240" rx="172" ry="113"/>
      <ellipse cx="330" cy="240" rx="136" ry="88"/><ellipse cx="330" cy="240" rx="98" ry="62"/>
      <ellipse cx="330" cy="240" rx="60" ry="36"/><ellipse cx="330" cy="240" rx="24" ry="13"/>
    </g>
    <g transform="rotate(18 90 430)" opacity=".3">
      <ellipse cx="90" cy="430" rx="190" ry="120"/><ellipse cx="90" cy="430" rx="152" ry="94"/>
      <ellipse cx="90" cy="430" rx="112" ry="68"/><ellipse cx="90" cy="430" rx="72" ry="42"/>
      <ellipse cx="90" cy="430" rx="34" ry="19"/>
    </g>
  </svg>`;

const mapCard = ({ preset, distance, duration, stays }) => `
  <div class="mapcard">
    <div class="map">
      <svg viewBox="0 0 280 210" preserveAspectRatio="xMidYMid slice" aria-hidden="true">
        <rect width="280" height="210" fill="#E6EEDF"/>
        <path d="M0 0h280v60c-42 8-56 22-96 18S112 52 72 64 24 82 0 76Z" fill="#D8E5CF"/>
        <path d="M-10 180c60-24 104-12 156 20L-10 210Z" fill="#D8E5CF"/>
        <path d="M-10 34c62 10 118-14 178-2s84-8 124 4" fill="none" stroke="#BFD6D1" stroke-width="16" opacity=".9"/>
        <g fill="none" stroke="#F7F1E5" stroke-width="11" stroke-linecap="round">
          <path d="M-8 118c52-8 88 4 128 18s96 10 170-18"/>
          <path d="M92-8c4 50 18 82 60 114s60 52 62 104"/>
        </g>
        <g fill="none" stroke="#FFFDF8" stroke-width="7" stroke-linecap="round">
          <path d="M-8 118c52-8 88 4 128 18s96 10 170-18"/>
          <path d="M92-8c4 50 18 82 60 114s60 52 62 104"/>
        </g>
        <path d="M32 170 C 52 152, 68 160, 88 138 S 114 104, 142 116 S 176 152, 204 136 S 232 104, 248 88"
              fill="none" stroke="#264E40" stroke-width="5" stroke-linecap="round" stroke-linejoin="round"/>
        <circle cx="32" cy="170" r="5.4" fill="#FFFDF8" stroke="#264E40" stroke-width="2.6"/>
        <circle cx="248" cy="88" r="9" fill="none" stroke="#B4482B" stroke-width="1.8" opacity=".45"/>
        <circle cx="248" cy="88" r="6.2" fill="#B4482B" stroke="#FFFDF8" stroke-width="2.6"/>
      </svg>
      <span class="tag">${preset}</span>
    </div>
    <div class="metrics">
      <div><b>12.4</b><span>${distance}</span></div>
      <div><b>1h 26m</b><span>${duration}</span></div>
      <div><b>3</b><span>${stays}</span></div>
    </div>
  </div>`;

const ogHtml = ({ lang, headline, sub, tags, card }) => `<!doctype html>
<html lang="${lang}">
<head>
<meta charset="utf-8">
<style>
  * { box-sizing: border-box; }
  html, body { margin: 0; padding: 0; }
  body {
    width: 1200px; height: 630px; overflow: hidden; position: relative;
    background: #F3EADC; color: #1E2A24;
    font-family: "HarmonyOS Sans SC", "MiSans", "Microsoft YaHei UI", "Microsoft YaHei", "PingFang SC", sans-serif;
  }
  .contours { position: absolute; width: 980px; right: -190px; top: -130px; opacity: .55; }
  .content { position: absolute; inset: 0; padding: 64px 80px 56px; display: flex; flex-direction: column; justify-content: space-between; }
  .brand { display: flex; align-items: center; gap: 14px; font-size: 28px; font-weight: 700; letter-spacing: -0.01em; }
  .brand small { font-family: ui-monospace, Consolas, monospace; font-size: 17px; font-weight: 500; color: #5B635B; margin-left: 4px; }
  .main { display: flex; align-items: center; justify-content: space-between; gap: 48px; margin-top: -8px; }
  .copy { max-width: 700px; }
  h1 { margin: 0; font-size: 82px; line-height: 1.12; font-weight: 800; letter-spacing: -0.04em; }
  h1.en { font-size: 72px; letter-spacing: -0.035em; }
  p { margin: 24px 0 0; max-width: 580px; font-size: 25px; line-height: 1.55; color: #5B635B; }
  .cards { flex: none; width: 306px; transform: rotate(2.5deg); }
  .mapcard { background: #FFFDF8; border-radius: 30px; padding: 12px 12px 6px; border: 1px solid rgba(30,42,36,.07); box-shadow: 0 36px 60px -34px rgba(50,40,20,.5); }
  .map { position: relative; height: 244px; border-radius: 22px; overflow: hidden; }
  .map svg { display: block; width: 100%; height: 100%; }
  .tag { position: absolute; left: 12px; top: 12px; background: rgba(255,253,248,.92); border-radius: 999px; padding: 6px 13px; font-size: 15px; font-weight: 600; }
  .metrics { display: flex; padding: 14px 4px 10px; }
  .metrics div { flex: 1; text-align: center; }
  .metrics div + div { border-left: 1px solid rgba(30,42,36,.14); }
  .metrics b { display: block; font-size: 23px; font-weight: 700; letter-spacing: -0.02em; line-height: 1.3; white-space: nowrap; }
  .metrics span { display: block; font-size: 14px; color: #5B635B; margin-top: 2px; }
  .foot { display: flex; align-items: center; gap: 14px; font-size: 22px; color: #5B635B; }
  .dot { width: 7px; height: 7px; border-radius: 50%; background: #B4482B; display: inline-block; margin-right: 10px; }
  .pill { display: inline-flex; align-items: center; padding: 9px 18px; border-radius: 999px; background: #D8E6DB; color: #123528; font-size: 20px; font-weight: 600; }
</style>
</head>
<body>
  ${contours}
  <div class="content">
    <div class="brand">${stones(44)}<span>行迹<small>DayTrail</small></span></div>
    <div class="main">
      <div class="copy">
        <h1 class="${lang === "en" ? "en" : ""}">${headline}</h1>
        <p>${sub}</p>
      </div>
      <div class="cards">${mapCard(card)}</div>
    </div>
    <div class="foot">${tags.map((tag) => `<span class="pill">${tag}</span>`).join("")}</div>
  </div>
</body>
</html>`;

const iconHtml = `<!doctype html>
<html><head><meta charset="utf-8"><style>
  html, body { margin: 0; padding: 0; width: 180px; height: 180px; overflow: hidden; background: #F3EADC; }
  svg { display: block; width: 180px; height: 180px; }
</style></head>
<body>
  <svg viewBox="0 0 64 64" xmlns="http://www.w3.org/2000/svg">
    <rect width="64" height="64" fill="#F3EADC"/>
    <ellipse cx="32" cy="46" rx="21" ry="10" fill="#264E40"/>
    <ellipse cx="30.5" cy="31.5" rx="14" ry="8" fill="#B4482B"/>
    <ellipse cx="33" cy="19" rx="8" ry="5.2" fill="#8C5E1B"/>
  </svg>
</body></html>`;

const cardFromCopy = (copy) => ({
  preset: copy.phone.mapTag,
  distance: copy.phone.metrics.distance,
  duration: copy.phone.metrics.duration,
  stays: copy.phone.metrics.stays,
});

const zh = landingCopy.zh;
const en = landingCopy.en;

const cards = [
  {
    file: "og-zh.png",
    width: 1200,
    height: 630,
    html: ogHtml({
      lang: "zh-CN",
      headline: `${zh.hero.titleLine1}<br>${zh.hero.titleLine2}`,
      sub: zh.share.ogSummary,
      tags: zh.share.ogTags,
      card: cardFromCopy(zh),
    }),
  },
  {
    file: "og-en.png",
    width: 1200,
    height: 630,
    html: ogHtml({
      lang: "en",
      headline: `${en.hero.titleLine1}<br>${en.hero.titleLine2}`,
      sub: en.share.ogSummary,
      tags: en.share.ogTags,
      card: cardFromCopy(en),
    }),
  },
  { file: "apple-touch-icon.png", width: 180, height: 180, html: iconHtml },
];

const tempDir = mkdtempSync(path.join(os.tmpdir(), "daytrail-cards-"));
try {
  for (const card of cards) {
    const htmlPath = path.join(tempDir, `${card.file}.html`);
    const outPath = path.join(publicDir, card.file);
    const profileDir = path.join(tempDir, `profile-${card.file}`);
    writeFileSync(htmlPath, card.html, "utf8");
    execFileSync(
      browser,
      [
        "--headless=new",
        "--disable-gpu",
        "--hide-scrollbars",
        "--force-device-scale-factor=1",
        "--no-first-run",
        "--no-default-browser-check",
        `--user-data-dir=${profileDir}`,
        `--window-size=${card.width},${card.height}`,
        `--screenshot=${outPath}`,
        pathToFileURL(htmlPath).href,
      ],
      { stdio: "pipe", timeout: 60_000 },
    );
    console.log(`已生成 public/${card.file}`);
  }
} finally {
  rmSync(tempDir, { recursive: true, force: true });
}
