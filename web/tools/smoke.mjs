/**
 * 冒烟检查：用 CDP 驱动本机 Chromium，确认页面真的把备份读出来并画出了统计。
 *
 * 为什么需要它：单测只覆盖纯逻辑和 SQL。整条链路（解包 → Worker →
 * sqlite3-wasm → 领域管线 → canvas/SVG 渲染）一旦断在中间，页面只会静静地空着，
 * 构建仍然是绿的。
 *
 * 用法：
 *   1. 起 dev server：pnpm dev --port 5178
 *   2. 带调试端口的浏览器打开页面：
 *      msedge --headless=new --remote-debugging-port=9222 --user-data-dir=<temp> \
 *             "http://localhost:5178/?demo=1"
 *   3. node tools/smoke.mjs        （$env:DARK=1 验证深色）
 *
 * 退出码非 0 表示没通过。
 */
import { writeFileSync } from "node:fs";

const port = process.env.CDP_PORT ?? "9222";
const dark = process.env.DARK === "1";

function fail(message) {
  console.error(`失败：${message}`);
  process.exit(1);
}

const targets = await (await fetch(`http://127.0.0.1:${port}/json/list`)).json().catch(() => null);
if (!targets) fail(`连不上 127.0.0.1:${port}，浏览器是否带 --remote-debugging-port 启动？`);

const target = targets.find((entry) => entry.type === "page" && entry.url.startsWith("http"));
if (!target) fail("没有找到页面目标");

const socket = new WebSocket(target.webSocketDebuggerUrl);
const pending = new Map();
let nextId = 0;
const pageErrors = [];

socket.addEventListener("message", (event) => {
  const message = JSON.parse(event.data);
  if (message.id && pending.has(message.id)) {
    pending.get(message.id)(message);
    pending.delete(message.id);
    return;
  }
  if (message.method === "Runtime.exceptionThrown") {
    pageErrors.push(JSON.stringify(message.params.exceptionDetails).slice(0, 400));
  }
  if (message.method === "Runtime.consoleAPICalled" && message.params.type === "error") {
    pageErrors.push(
      message.params.args
        .map((arg) => arg.value ?? arg.description ?? "")
        .join(" ")
        .slice(0, 400),
    );
  }
});

await new Promise((resolve, reject) => {
  socket.addEventListener("open", resolve, { once: true });
  socket.addEventListener("error", () => reject(new Error("WebSocket 连接失败")), { once: true });
});

function send(method, params = {}) {
  const id = (nextId += 1);
  socket.send(JSON.stringify({ id, method, params }));
  return new Promise((resolve) => pending.set(id, resolve));
}

async function evalJs(expression) {
  const result = await send("Runtime.evaluate", {
    expression,
    awaitPromise: true,
    returnByValue: true,
  });
  if (result.result?.exceptionDetails) {
    fail(`页面脚本出错：${JSON.stringify(result.result.exceptionDetails).slice(0, 400)}`);
  }
  return result.result?.result?.value;
}

/** 轮询直到条件成立，返回求值结果。 */
function waitFor(body, timeoutMs = 20000) {
  return evalJs(`
    new Promise((resolve) => {
      const started = Date.now();
      const tick = () => {
        const value = (() => { ${body} })();
        if (value !== null && value !== undefined && value !== false) { resolve(value); return; }
        if (Date.now() - started > ${timeoutMs}) { resolve({ timeout: true }); return; }
        setTimeout(tick, 150);
      };
      tick();
    })
  `);
}

async function shot(name) {
  const result = await send("Page.captureScreenshot", {
    format: "png",
    captureBeyondViewport: true,
  });
  const out = new URL(`./${name}.png`, import.meta.url);
  writeFileSync(out, Buffer.from(result.result.data, "base64"));
  console.log(`截图：${out.pathname}`);
}

async function clickNav(label) {
  await evalJs(`
    (() => {
      const button = [...document.querySelectorAll(".rail-item")].find(
        (node) => node.textContent.trim() === ${JSON.stringify(label)},
      );
      if (!button) return false;
      button.click();
      return true;
    })()
  `);
}

await send("Runtime.enable");
await send("Page.enable");
if (dark) {
  await send("Emulation.setEmulatedMedia", {
    features: [{ name: "prefers-color-scheme", value: "dark" }],
  });
}

// ── 总览 ────────────────────────────────────────────────────────────────

const overview = await waitFor(`
  const kpis = [...document.querySelectorAll(".kpis dd")].map((node) => node.innerText);
  if (kpis.length < 5) return null;
  return {
    kpis,
    nav: [...document.querySelectorAll(".rail-item")].map((node) => node.textContent.trim()),
    range: document.querySelector(".rail-note")?.innerText ?? null,
    charts: document.querySelectorAll("svg.chart").length,
    maps: document.querySelectorAll(".trackmap").length,
    mapLines: document.querySelectorAll(".trackmap svg polyline").length,
    notes: [...document.querySelectorAll(".panel-head .panel-note")].map((node) => node.innerText),
    places: [...document.querySelectorAll(".placebars-name")].map((node) => node.innerText),
    error: document.querySelector(".notice.error")?.innerText ?? null,
  };
`);

if (overview.timeout) fail("等不到总览数据");
console.log("总览：", JSON.stringify(overview));

if (overview.error) fail(`页面显示了错误：${overview.error}`);
if (overview.nav.length !== 5) fail(`导航项应为 5 个，实际 ${overview.nav.length}`);
if (overview.charts < 3) fail(`总览应至少 3 张图表，实际 ${overview.charts}`);
if (overview.maps < 1) fail("总览没有地图");
if (overview.mapLines === 0) fail("总览地图上没有画出轨迹");
if (overview.places.length === 0) fail("地点排行是空的");

await shot(dark ? "smoke-dark" : "smoke-overview");

// ── 外链：左侧菜单「项目」与页脚都要有产品介绍站 / GitHub ──────────────

const projectLinks = await evalJs(`
  (() => {
    const collect = (selector) =>
      [...document.querySelectorAll(selector)].map((node) => ({
        label: node.innerText.trim(),
        href: node.getAttribute("href"),
        blank: node.getAttribute("target") === "_blank",
        safe: (node.getAttribute("rel") ?? "").includes("noopener"),
        cue: (node.getAttribute("aria-label") ?? "").includes("在新窗口打开"),
      }));
    return {
      rail: collect(".rail-link"),
      footer: collect(".site-footer a"),
      overflow: document.documentElement.scrollWidth > document.documentElement.clientWidth + 1,
    };
  })()
`);
const expectedLinks = {
  产品介绍: "https://daytrail.hmilyld.com/",
  "GitHub 源码": "https://github.com/hmilyld/daytrail",
};
for (const group of ["rail", "footer"]) {
  for (const [label, href] of Object.entries(expectedLinks)) {
    const link = projectLinks[group].find((item) => item.label === label);
    if (!link) fail(`${group} 缺少外链「${label}」`);
    if (link.href !== href) fail(`${group}「${label}」地址应为 ${href}，实际 ${link.href}`);
    if (!link.blank || !link.safe) fail(`${group}「${label}」应在带 noopener 的新窗口打开`);
    if (!link.cue) fail(`${group}「${label}」缺少读屏可感知的「在新窗口打开」提示`);
  }
}
if (projectLinks.overflow) fail("页面出现横向溢出");
console.log("项目外链：", JSON.stringify(projectLinks));

// ── 切换区间时顶栏不能位移（进度提示曾插在按钮中间，每次都"闪"一下）────

const stable = await evalJs(`
  new Promise((resolve) => {
    const preset = [...document.querySelectorAll(".topbar .segmented button")].find(
      (node) => node.textContent.trim() === "90 天",
    );
    const target = [...document.querySelectorAll(".topbar .btn")].find(
      (node) => node.textContent.includes("选择备份"),
    );
    if (!preset || !target) {
      resolve(null);
      return;
    }
    const before = Math.round(target.getBoundingClientRect().left);
    let moved = null;
    let sawBusy = false;
    preset.click();

    const started = performance.now();
    const tick = () => {
      const now = Math.round(target.getBoundingClientRect().left);
      if (now !== before && moved === null) moved = now;
      if (document.querySelector(".topbar .spinner")) sawBusy = true;
      if (performance.now() - started > 500) {
        resolve({ before, moved, sawBusy });
        return;
      }
      requestAnimationFrame(tick);
    };
    requestAnimationFrame(tick);
  })
`);
if (!stable) fail("找不到区间切换按钮");
if (!stable.sawBusy) fail("切换区间时没有出现进度提示（这条检查会失效）");
if (stable.moved !== null) {
  fail(`切换区间时顶栏按钮位移了 ${stable.before} → ${stable.moved}px`);
}
console.log("顶栏稳定：", JSON.stringify(stable));

// ── 1100px 临界宽度 + 长文件名 + 进度胶囊：顶栏仍必须是单行 ─────────────

await send("Emulation.setDeviceMetricsOverride", {
  width: 1100,
  height: 900,
  deviceScaleFactor: 1,
  mobile: false,
});
await new Promise((resolve) => setTimeout(resolve, 250));
const narrowStable = await evalJs(`
  new Promise((resolve) => {
    // 上一步已经切到「90 天」，这里切回「30 天」才会触发一次新的统计
    const preset = [...document.querySelectorAll(".topbar .segmented button")].find(
      (node) => node.textContent.trim() === "30 天",
    );
    const target = [...document.querySelectorAll(".topbar .btn")].find(
      (node) => node.textContent.includes("选择备份"),
    );
    const name = document.querySelector(".topbar .source-name");
    if (!preset || !target || !name) {
      resolve(null);
      return;
    }
    const originalName = name.textContent;
    name.textContent = "daytrail-2026-11-30-very-long-backed-up-filename.zip";
    const bar = document.querySelector(".topbar");
    const before = Math.round(target.getBoundingClientRect().left);
    const hBefore = Math.round(bar.getBoundingClientRect().height);
    let moved = null;
    let sawBusy = false;
    let maxHeaderHeight = hBefore;
    preset.click();
    const started = performance.now();
    const tick = () => {
      const now = Math.round(target.getBoundingClientRect().left);
      if (now !== before && moved === null) moved = now;
      maxHeaderHeight = Math.max(maxHeaderHeight, Math.round(bar.getBoundingClientRect().height));
      if (document.querySelector(".topbar .spinner")) sawBusy = true;
      if (performance.now() - started > 500) {
        name.textContent = originalName;
        resolve({ before, moved, sawBusy, hBefore, maxHeaderHeight });
        return;
      }
      requestAnimationFrame(tick);
    };
    requestAnimationFrame(tick);
  })
`);
await send("Emulation.clearDeviceMetricsOverride");
if (!narrowStable) fail("1100px 下找不到区间切换按钮或数据源名称");
if (!narrowStable.sawBusy) fail("1100px 下进度提示没有出现");
if (narrowStable.maxHeaderHeight > narrowStable.hBefore + 2) {
  fail(
    `1100px 下顶栏在进度提示出现时折行了（${narrowStable.hBefore}px → ${narrowStable.maxHeaderHeight}px）`,
  );
}
if (narrowStable.moved !== null) {
  fail(`1100px 切换区间时顶栏按钮位移了 ${narrowStable.before} → ${narrowStable.moved}px`);
}
console.log("1100px 顶栏稳定：", JSON.stringify(narrowStable));

// ── 「全部」范围要收敛到真实首日 ────────────────────────────────────────

const beforeAllNote = await evalJs(`document.querySelector(".rail-note")?.innerText ?? ""`);

await evalJs(`
  (() => {
    const button = [...document.querySelectorAll(".topbar .segmented button")].find(
      (node) => node.textContent.trim() === "全部",
    );
    if (button) button.click();
    return true;
  })()
`);

const allRange = await waitFor(`
  const note = document.querySelector(".rail-note")?.innerText ?? "";
  const text = document.querySelectorAll(".kpis dd")[2]?.innerText ?? "";
  if (note === ${JSON.stringify(beforeAllNote)} || !text.includes("/")) return null;
  return { recorded: text, range: note };
`);
if (allRange.timeout) fail("切到「全部」之后没有更新统计");
console.log("全部范围：", JSON.stringify(allRange));

const recordedDays = Number.parseInt(allRange.recorded, 10);
const totalDays = Number.parseInt(allRange.recorded.split("/")[1], 10);
if (!(totalDays >= 60 && totalDays <= 80)) {
  fail(`「全部」的天数分母应该是真实跨度（约 70 天），实际 ${totalDays}`);
}
if (recordedDays >= totalDays) fail(`应该有没记录的日子，实际 ${recordedDays}/${totalDays}`);

await evalJs(`
  (() => {
    const button = [...document.querySelectorAll(".topbar .segmented button")].find(
      (node) => node.textContent.trim() === "30 天",
    );
    if (button) button.click();
    return true;
  })()
`);
await waitFor(
  `return document.querySelector(".rail-note")?.innerText === ${JSON.stringify(overview.range)} ? true : null;`,
);

// ── 自定义区间 ──────────────────────────────────────────────────────────

await evalJs(`
  (() => {
    const button = [...document.querySelectorAll(".topbar .segmented button")].find(
      (node) => node.textContent.trim() === "自定义",
    );
    if (button) button.click();
    return true;
  })()
`);

const custom = await waitFor(`
  const inputs = document.querySelectorAll(".range-custom input[type=date]");
  if (inputs.length !== 2) return null;
  const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, "value").set;
  setter.call(inputs[0], "2026-11-10");
  inputs[0].dispatchEvent(new Event("input", { bubbles: true }));
  setter.call(inputs[1], "2026-11-20");
  inputs[1].dispatchEvent(new Event("input", { bubbles: true }));
  return true;
`);

if (custom.timeout) fail("自定义区间没有出现两个日期输入框");

const customRange = await waitFor(`
  const note = document.querySelector(".rail-note")?.innerText ?? "";
  if (note !== "11月10日 – 20日") return null;
  return { range: note, recorded: document.querySelectorAll(".kpis dd")[2]?.innerText ?? "" };
`);
if (customRange.timeout) fail("自定义区间没有生效（顶栏日期没有跟着变）");
console.log("自定义区间：", JSON.stringify(customRange));
await shot(dark ? "smoke-dark-custom" : "smoke-custom");

// 回到 30 天，后面的截图用更密的数据
await evalJs(`
  (() => {
    const button = [...document.querySelectorAll(".topbar .segmented button")].find(
      (node) => node.textContent.trim() === "30 天",
    );
    if (button) button.click();
    return true;
  })()
`);
await waitFor(
  `return document.querySelector(".rail-note")?.innerText === ${JSON.stringify(overview.range)} ? true : null;`,
);

// ── 地图：确认 canvas 真的画上了像素 ────────────────────────────────────

await clickNav("地图");
const atlas = await waitFor(`
  const canvas = document.querySelector("canvas");
  if (!canvas || canvas.width < 100) return null;
  const context = canvas.getContext("2d");
  const data = context.getImageData(0, 0, canvas.width, canvas.height).data;
  let painted = 0;
  for (let index = 3; index < data.length; index += 4) if (data[index] !== 0) painted += 1;
  if (painted < 1000) return null;
  return { width: canvas.width, height: canvas.height, painted };
`);
if (atlas.timeout) fail("地图画布没有画出内容（可能是空白，或数据没有传给 canvas）");
console.log("地图：", JSON.stringify(atlas));
await shot(dark ? "smoke-dark-atlas" : "smoke-atlas");

// ── 地点 ────────────────────────────────────────────────────────────────

await clickNav("地点");
const places = await waitFor(`
  const rows = document.querySelectorAll(".place-row");
  const visits = document.querySelectorAll(".visit-row").length;
  if (rows.length === 0 || visits === 0) return null;
  return {
    rows: rows.length,
    visits,
    first: rows[0].innerText.replace(/\\n/g, " / "),
    heading: document.querySelector(".place-detail-title h2")?.innerText ?? null,
    firstVisit: document.querySelector(".visit-row")?.innerText.replace(/\\n/g, " / ") ?? null,
    days: document.querySelectorAll(".visit-row").length,
  };
`);
if (places.timeout) fail("地点页没有行或没有到访记录");
const clockCount = (places.firstVisit?.match(/\d{2}:\d{2}/g) ?? []).length;
if (clockCount < 2) fail(`到访记录应该是"哪天的几点到几点"，实际：${places.firstVisit}`);
if (places.days === 0) fail("地点页没有按天分组的到访记录");
console.log("地点：", JSON.stringify(places));

// 换一个地点，右侧的详情要跟着换
await evalJs(`
  (() => {
    document.querySelectorAll(".place-row")[1]?.click();
    return true;
  })()
`);
const placeSwitched = await waitFor(`
  const heading = document.querySelector(".place-detail-title h2")?.innerText ?? "";
  const visits = document.querySelectorAll(".visit-row").length;
  if (heading === ${JSON.stringify(places.heading)} || visits === 0) return null;
  return { heading, visits };
`);
if (placeSwitched.timeout) fail("点另一个地点后，到访记录没有跟着换");
console.log("切换地点：", JSON.stringify(placeSwitched));
await shot(dark ? "smoke-dark-places" : "smoke-places");

// 搜索要能过滤列表
await evalJs(`
  (() => {
    const input = document.querySelector('.places-tools input[type="search"]');
    if (!input) return false;
    const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, "value").set;
    setter.call(input, "家");
    input.dispatchEvent(new Event("input", { bubbles: true }));
    return true;
  })()
`);
const searched = await waitFor(`
  const rows = document.querySelectorAll(".place-row");
  const count = document.querySelector(".places-count")?.innerText ?? "";
  if (rows.length === 0 || rows.length >= ${JSON.stringify(places.rows)}) return null;
  return { rows: rows.length, count };
`);
if (searched.timeout) fail("搜索地名没有过滤列表");
console.log("搜索过滤：", JSON.stringify(searched));

// ── 轨迹回放：连续时间轴 + 移动点 ──────────────────────────────────────

await clickNav("轨迹");
const playback = await waitFor(`
  const clock = document.querySelector(".playback-clock strong")?.innerText ?? "";
  const scrub = document.querySelector(".scrub");
  const play = document.querySelector(".play-btn");
  const label = document.querySelector(".view-sub")?.innerText ?? "";
  const match = label.match(/(\\d+)\\s*个定位点/);
  if (!clock || !scrub || !play || !match) return null;
  return { clock, points: Number(match[1]), max: Number(scrub.max), cursor: document.querySelector(".trackmap")?.getAttribute("data-cursor") ?? null };
`);
if (playback.timeout) fail("轨迹回放页没有时间轴");
if (!(playback.max > 0)) fail("回放时间轴是空的（max 应该大于 0）");
console.log("回放起点：", JSON.stringify(playback));

// 播放：时间轴要推进
await evalJs(`document.querySelector(".play-btn")?.click(); true`);
const playing = await waitFor(`
  const clock = document.querySelector(".playback-clock strong")?.innerText ?? "";
  if (clock === ${JSON.stringify(playback.clock)}) return null;
  const scrub = document.querySelector(".scrub");
  return {
    clock,
    value: Number(scrub.value),
    min: Number(scrub.min),
    stats: [...document.querySelectorAll(".playback-figures b")].map((node) => node.innerText),
  };
`, 8000);
if (playing.timeout) fail("点了播放之后时间没有推进");
console.log("播放中：", JSON.stringify(playing));

// 暂停后再拖动：播放中每帧都会把受控 value 写回去，拖动会被立刻覆盖
await evalJs(`
  (() => {
    const button = document.querySelector(".play-btn");
    if (button && button.textContent.includes("暂停")) button.click();
    return true;
  })()
`);
await evalJs(`new Promise((resolve) => setTimeout(() => resolve(true), 220))`);

const seekApplied = await evalJs(`
  (() => {
    const scrub = document.querySelector(".scrub");
    const min = Number(scrub.min);
    const max = Number(scrub.max);
    const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, "value").set;
    // 注意是「区间的 92%」，不是「时间戳的 92%」—— 后者会落到 min 之前被钳住
    setter.call(scrub, String(Math.round(min + (max - min) * 0.92)));
    scrub.dispatchEvent(new Event("input", { bubbles: true }));
    return { value: Number(scrub.value), min, max };
  })()
`);
if (seekApplied.value <= seekApplied.min) fail("拖动没有生效：range 的 value 停在下限");

const seeked = await waitFor(`
  const clock = document.querySelector(".playback-clock strong")?.innerText ?? "";
  const distance = document.querySelectorAll(".playback-figures b")[1]?.innerText ?? "";
  if (clock === ${JSON.stringify(playback.clock)}) return null;
  if (distance === "—" || distance === "0 米") return null;
  return { clock, distance };
`, 6000);
if (seeked.timeout) fail("拖动时间轴之后没有更新位置");
console.log("拖到 92%：", JSON.stringify(seeked));

// 停留窗口内小人必须钉在锚点上：否则跟随镜头会被原地 GPS 漂移带着一直晃
const staySnap = await evalJs(`
  (async () => {
    const scrub = document.querySelector(".scrub");
    const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, "value").set;
    const read = () => document.querySelector(".trackmap")?.getAttribute("data-cursor") ?? null;
    const set = async (time) => {
      setter.call(scrub, String(time));
      scrub.dispatchEvent(new Event("input", { bubbles: true }));
      await new Promise((resolve) => setTimeout(resolve, 140));
      return read();
    };
    // 11月30日 08:26–18:05 是"公司"的停留，取其中两个时刻
    const first = await set(new Date(2026, 10, 30, 12, 0).getTime());
    const second = await set(new Date(2026, 10, 30, 13, 0).getTime());
    return { first, second };
  })()
`);
if (!staySnap.first) fail("停留窗口内没有读到小人位置");
if (staySnap.first !== staySnap.second) {
  fail(`停留期间小人应该在原地（锚点），实际 ${staySnap.first} → ${staySnap.second}`);
}
console.log("停留吸附：", JSON.stringify(staySnap));

const cursor = await evalJs(`
  (() => {
    const node = document.querySelector(".trackmap");
    return { cursor: node?.getAttribute("data-cursor") ?? null, index: node?.getAttribute("data-progress") ?? null };
  })()
`);
console.log("92% 处的小人：", JSON.stringify(cursor));
if (!cursor.cursor) fail("小人位置没有落到地图上");
if (cursor.cursor === playback.cursor) fail("拖动之后小人还停在起点");
if (!(Number(cursor.index) > 2000)) {
  fail(`92% 应该推进到区间末尾附近，实际样本序号 ${cursor.index}`);
}

// 跟随模式：按钮要能切换，画面不能变空
await evalJs(`
  (() => {
    const button = [...document.querySelectorAll(".playback-toolbar .btn")].find(
      (node) => node.textContent.trim() === "跟随",
    );
    button?.click();
    return true;
  })()
`);
await evalJs(`new Promise((resolve) => setTimeout(() => resolve(true), 320))`);
const following = await evalJs(`
  (() => {
    const button = [...document.querySelectorAll(".playback-toolbar .btn")].find(
      (node) => node.textContent.trim() === "跟随",
    );
    const canvas = document.querySelector(".playback-canvas");
    if (!canvas) return { pressed: null };
    const data = canvas.getContext("2d").getImageData(0, 0, canvas.width, canvas.height).data;
    let painted = 0;
    for (let index = 3; index < data.length; index += 4) if (data[index] !== 0) painted += 1;
    return { pressed: button?.getAttribute("aria-pressed"), painted };
  })()
`);
if (following.pressed !== "true") fail("跟随按钮没有切到开启状态");
if (!(following.painted > 500)) fail(`跟随模式下画布是空的（painted=${following.painted}）`);
console.log("跟随模式：", JSON.stringify(following));

// 跟随时画面不能周期性地变空：每帧重设 canvas 尺寸会导致闪白，
// 表现就是"屏幕一直乱闪、看不见轨迹"。
await evalJs(`document.querySelector(".play-btn")?.click(); true`);
const frames = [];
for (let index = 0; index < 5; index += 1) {
  frames.push(
    await evalJs(`
      (() => {
        const canvas = document.querySelector(".playback-canvas");
        if (!canvas) return -1;
        const data = canvas.getContext("2d").getImageData(0, 0, canvas.width, canvas.height).data;
        let painted = 0;
        for (let index = 3; index < data.length; index += 4) if (data[index] !== 0) painted += 1;
        return painted;
      })()
    `),
  );
  await evalJs(`new Promise((resolve) => setTimeout(() => resolve(true), 120))`);
}
await evalJs(`
  (() => {
    const button = document.querySelector(".play-btn");
    if (button && button.textContent.includes("暂停")) button.click();
    return true;
  })()
`);
console.log("跟随连续帧：", JSON.stringify(frames));
if (frames.some((count) => count < 500)) {
  fail(`跟随时出现空白帧（会表现为闪烁）：${frames.join(", ")}`);
}
await shot(dark ? "smoke-dark-trajectory" : "smoke-trajectory");

// 时段过滤：只看 07:00–10:00
await evalJs(`
  (() => {
    const selects = document.querySelectorAll(".window-group select");
    if (selects.length !== 2) return false;
    const setter = Object.getOwnPropertyDescriptor(window.HTMLSelectElement.prototype, "value").set;
    setter.call(selects[0], "7");
    selects[0].dispatchEvent(new Event("change", { bubbles: true }));
    setter.call(selects[1], "10");
    selects[1].dispatchEvent(new Event("change", { bubbles: true }));
    return true;
  })()
`);
const filtered = await waitFor(`
  const points = document.querySelector(".view-sub")?.innerText ?? "";
  const match = points.match(/(\\d+)\\s*个定位点/);
  if (!match) return null;
  const count = Number(match[1]);
  if (count >= ${JSON.stringify(playback.points)}) return null;
  return { points, count };
`, 6000);
if (filtered.timeout) fail("时段过滤没有生效");
console.log("只看 07-10 点：", JSON.stringify(filtered));

// ── 密度图缩放 ──────────────────────────────────────────────────────────

await clickNav("地图");
const density = await waitFor(`
  const tools = document.querySelectorAll(".canvas-tools .icon-btn");
  const canvas = document.querySelector("canvas");
  if (tools.length < 3 || !canvas) return null;
  tools[0].click();
  tools[0].click();
  return { tools: tools.length };
`);
if (density.timeout) fail("密度图没有缩放按钮");

await evalJs(`new Promise((resolve) => setTimeout(() => resolve(true), 420))`);

const zoomed = await evalJs(`
  (() => {
    const canvas = document.querySelector("canvas");
    if (!canvas) return { ok: false };
    const data = canvas.getContext("2d").getImageData(0, 0, canvas.width, canvas.height).data;
    let painted = 0;
    for (let index = 3; index < data.length; index += 4) if (data[index] !== 0) painted += 1;
    return { ok: painted > 200, painted, error: document.querySelector(".notice.error")?.innerText ?? null };
  })()
`);
if (!zoomed.ok) fail(`放大之后画布是空的（painted=${zoomed.painted}）`);
console.log("密度图放大后：", JSON.stringify(zoomed));

// ── 地图图层与高德设置入口 ──────────────────────────────────────────────

await clickNav("地图");
const mapLayer = await waitFor(`
  const buttons = [...document.querySelectorAll(".atlas-toolbar .segmented button")];
  const target = buttons.find((node) => node.textContent.includes("地图"));
  if (!target) return null;
  target.click();
  return { buttons: buttons.length };
`);
if (mapLayer.timeout) fail("地图页没有图层切换");

const mapFallback = await waitFor(`
  const tools = document.querySelector(".trackmap .map-tools .icon-btn");
  const lines = document.querySelectorAll(".trackmap svg polyline").length;
  if (!tools || lines === 0) return null;
  tools.click();
  return { lines, title: tools.getAttribute("title") };
`);
if (mapFallback.timeout) fail("没有配置高德时，地图图层应该退回无底图画布");
console.log("地图（未配置高德）：", JSON.stringify(mapFallback));

const dialog = await waitFor(`
  const node = document.querySelector("dialog[open]");
  if (!node) return null;
  return { text: node.innerText.replace(/\\n/g, " / ").slice(0, 160) };
`);
if (dialog.timeout) fail("点地图设置没有打开对话框");
if (!dialog.text.includes("webapi.amap.com")) fail("对话框没有说明外部请求的代价");
console.log("地图设置：", JSON.stringify(dialog));
await shot(dark ? "smoke-dark-dialog" : "smoke-dialog");

await evalJs(`document.querySelector("dialog[open]")?.close(); true`);

// ── 日历：点一天，单日详情要出来 ────────────────────────────────────────

await clickNav("日历");
const calendar = await waitFor(`
  const cells = document.querySelectorAll(".calendar-cell:not(:disabled):not(.blank)");
  if (cells.length === 0) return null;
  cells[cells.length - 1].click();
  return { cells: cells.length };
`);
if (calendar.timeout) fail("日历没有可点的日子");

const detail = await waitFor(`
  const head = document.querySelector(".detail-head h1");
  const rows = document.querySelectorAll(".tl-row");
  if (!head || rows.length === 0) return null;
  return {
    title: head.innerText,
    timeline: [...document.querySelectorAll(".tl-title")].map((node) => node.innerText),
    metrics: [...document.querySelectorAll(".metric b")].map((node) => node.innerText),
  };
`);
if (detail.timeout) fail("点了日历里的某一天，但没有渲染出单日详情");
console.log("单日：", JSON.stringify(detail));
await shot(dark ? "smoke-dark-calendar" : "smoke-calendar");

// ── 零记录备份：必须给出空状态，而不是永久"正在统计…" ────────────────
const emptyUrl = new URL(target.url);
emptyUrl.searchParams.set("demo", "empty");
await send("Page.navigate", { url: emptyUrl.toString() });
await evalJs(`new Promise((resolve) => setTimeout(() => resolve(true), 1200))`);

const emptyState = await waitFor(`
  const heading = document.querySelector(".placeholder h2")?.innerText ?? "";
  const spinner = document.querySelector(".content-empty .spinner");
  if (!heading) return null;
  return { heading, spinning: Boolean(spinner) };
`, 12000);
if (emptyState.timeout) fail("零记录备份下没有任何提示（可能卡在加载态）");
if (emptyState.spinning) fail(`零记录备份仍在转圈：${emptyState.heading}`);
if (!emptyState.heading.includes("还没有轨迹")) fail(`空状态文案不对：${emptyState.heading}`);
console.log("零记录备份：", JSON.stringify(emptyState));
await shot(dark ? "smoke-dark-empty" : "smoke-empty");

if (pageErrors.length > 0) {
  console.error("页面报错：");
  for (const error of pageErrors) console.error(`  ${error}`);
  process.exit(1);
}

console.log("通过");
socket.close();
