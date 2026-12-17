#!/usr/bin/env node
/**
 * 生成 README 的 8 张界面重绘 PNG：
 * 用本机 Edge / Chrome 无头模式打开 index.html?shot=<id>，按 390×844 @2x 截成 780×1688。
 * 只用 Node 与系统浏览器，不新增 npm 依赖；产物写入 site/src/assets/screenshots/
 * （README 与 site 首页共用同一份文件）。
 *
 * 用法：node docs/design/readme-screens/render.mjs
 * 可用 BROWSER_PATH 指定浏览器可执行文件。
 */
import { execFileSync } from "node:child_process";
import { existsSync, mkdirSync, mkdtempSync, readFileSync, rmSync, statSync } from "node:fs";
import os from "node:os";
import path from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";

const designDir = path.dirname(fileURLToPath(import.meta.url));
const repoRoot = path.resolve(designDir, "..", "..", "..");
const htmlPath = path.join(designDir, "index.html");
const outDir = path.join(repoRoot, "site", "src", "assets", "screenshots");
mkdirSync(outDir, { recursive: true });

const WIDTH = 390;
const HEIGHT = 844;
const SCALE = 2;

const SCREENS = [
  ["onboarding", "01-onboarding.png"],
  ["today", "02-today.png"],
  ["history", "03-history.png"],
  ["overview", "04-overview.png"],
  ["day-detail", "05-day-detail.png"],
  ["places", "06-places.png"],
  ["settings", "07-settings.png"],
  ["privacy", "08-privacy.png"],
];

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

/** 读取 PNG IHDR 里的宽高，确保所有图都是统一的 780×1688。 */
function pngSize(file) {
  const buffer = readFileSync(file);
  if (buffer.toString("ascii", 1, 4) !== "PNG") throw new Error(`${file} 不是 PNG`);
  return { width: buffer.readUInt32BE(16), height: buffer.readUInt32BE(20) };
}

const tempDir = mkdtempSync(path.join(os.tmpdir(), "daytrail-readme-screens-"));
let failed = false;

try {
  for (const [id, fileName] of SCREENS) {
    const outPath = path.join(outDir, fileName);
    const profileDir = path.join(tempDir, `profile-${id}`);
    const url = `${pathToFileURL(htmlPath).href}?shot=${encodeURIComponent(id)}`;
    execFileSync(
      browser,
      [
        "--headless=new",
        "--disable-gpu",
        "--hide-scrollbars",
        "--no-first-run",
        "--no-default-browser-check",
        `--force-device-scale-factor=${SCALE}`,
        `--window-size=${WIDTH},${HEIGHT}`,
        "--virtual-time-budget=2500",
        `--user-data-dir=${profileDir}`,
        `--screenshot=${outPath}`,
        url,
      ],
      { stdio: "pipe", timeout: 60_000 },
    );

    if (!existsSync(outPath)) throw new Error(`没有生成 ${fileName}`);
    const { width, height } = pngSize(outPath);
    const expectedWidth = WIDTH * SCALE;
    const expectedHeight = HEIGHT * SCALE;
    if (width !== expectedWidth || height !== expectedHeight) {
      throw new Error(
        `${fileName} 尺寸是 ${width}×${height}，应为 ${expectedWidth}×${expectedHeight}`,
      );
    }
    console.log(`已生成 site/src/assets/screenshots/${fileName}（${width}×${height}，${Math.round(statSync(outPath).size / 1024)} KB）`);
  }
} catch (error) {
  failed = true;
  console.error(error instanceof Error ? error.message : error);
} finally {
  rmSync(tempDir, { recursive: true, force: true });
}

if (failed) process.exit(1);
