# DayTrail 介绍站（`site/`）

行迹的产品介绍站：中文在根路径，英文在 `/en/`，另有常见问题与更新日志。纯静态输出，没有客户端框架、外部字体或 Cookie；仅加载自托管访问统计脚本（`stat.hmilyld.com`）。

- 线上地址：<https://daytrail.hmilyld.com>
- 备份查看器是另一个独立站点（`web/`），地址 <https://web.daytrail.hmilyld.com>，两者各自部署、互不构建耦合。

## 技术栈

| 层 | 选型 | 说明 |
|---|---|---|
| 静态框架 | Astro 7.5.2 | 静态输出，组件即模板；只有采样档位切换与首屏计数两小段原生 TS |
| 样式 | Tailwind CSS 4.3.5 + `@tailwindcss/vite` | CSS-first 的 `@theme` 定义苔石 tokens，无 `tailwind.config.js` |
| 语言 | TypeScript 6.0.3 + `@astrojs/check` | `astro check` 零错误；`@astrojs/check` 尚不支持 TS 7 |
| SEO | `@astrojs/sitemap` 3.7.8 | 输出 `sitemap-index.xml`，带 zh / en 与 hreflang |
| 客户端脚本 | 原生 TypeScript | 由 Astro 打包并内联；无 React / Vue 岛屿、无动画库 |
| 字体 / 图标 | 系统字体栈 + 内联 SVG | 不请求任何外部资源 |
| 运行环境 | Node ≥ 22.23.4、pnpm 12.5.1 | Astro 7 的最低 Node 要求 |

## 本地命令

```powershell
pnpm --dir site install
pnpm --dir site dev        # 本地预览（默认 http://localhost:4321）
pnpm --dir site verify     # 快照校验 + 单测 + astro check + 构建 + 响应头校验 + 产物自检
pnpm --dir site build      # 生产构建 → site/dist（同时校验 vercel.json 的 CSP 哈希是否最新）
pnpm --dir site preview    # 预览 site/dist
```

其他脚本：

- `pnpm --dir site sync`：把仓库根目录的 `CHANGELOG.md` 与 `gradle.properties` 同步成 `src/data/generated/changelog.zh.json`、`src/data/generated/app-version.json`。根目录这两份文件仍是唯一数据源；`build` 与 `verify` 会以 `--check` 校验快照，忘记同步时直接失败。
- `pnpm --dir site make:cards`：用本机 Edge / Chrome 无头模式重新生成 `public/og-zh.png`、`public/og-en.png`、`public/apple-touch-icon.png`（可用 `BROWSER_PATH` 指定浏览器）。分享图文案直接读取 `src/i18n/landing.ts`，不在脚本里重复维护；只在文案或视觉改动后手动运行，产物提交进仓库。
- `pnpm --dir site test`：运行 `tests/` 下的 `node:test` 单测（内容同步解析、行内 Markdown、年轮、采样节拍、响应头生成）；Node 22 原生执行 `.ts` 测试目标。
- `pnpm --dir site headers`：构建后根据 `site/dist` 里的内联脚本哈希重新生成 `site/vercel.json`（安全头、CSP、静态资源缓存与 `trailingSlash`）。改了 `HeroPhone` / `TempoSection` 的内联脚本后必须跑一次并提交；`build` / `verify` 用 `--check` 挡住过期配置。

## 目录结构

```
site/
├── astro.config.mjs         i18n、trailingSlash、sitemap、Tailwind Vite 插件
├── vercel.json              生成并提交的 Vercel 配置：安全头、CSP 哈希、缓存、trailingSlash
├── public/                  favicon、og 图、robots
├── scripts/                 构建期可执行脚本
│   ├── sync-content.mjs     根目录数据源 → src/data/generated 快照（含 --check）
│   ├── sync-headers.mjs     按构建产物的内联脚本哈希生成/校验 site/vercel.json
│   ├── check-dist.mjs       构建产物自检：必需文件、站内链接、元信息、vercel.json
│   └── make-cards.mjs       生成分享图与 touch icon（文案来自 src/i18n/landing.ts）
├── tests/                   node:test 单测，按被测模块命名
│   ├── sync-content.test.mjs
│   ├── markdown.test.mjs
│   ├── year-ring.test.mjs
│   ├── tempo.test.mjs
│   └── headers.test.mjs
└── src/
    ├── pages/               路由：/、/en/、/faq/、/en/faq/、/changelog/、/en/changelog/、404
    ├── views/               每个页面的组合视图（HomePage / FaqPage / ChangelogPage / NotFoundPage）
    ├── layouts/BaseLayout.astro
    ├── components/          顶栏、页脚、品牌字标、路石标志、首屏手机模型、界面图带与各区块
    ├── assets/screenshots/  README 与首页共用的 8 张 780×1688 重绘界面示意（勿手改，跑 render.mjs）
    ├── i18n/                聚合入口（landing / faq / common / changelog-page / not-found）
    │   ├── types.ts         全部文案字典的接口
    │   └── locales/         中英文数据（landing.zh/en.ts、faq.zh/en.ts）
    ├── data/
    │   ├── generated/       同步得到的版本与日志快照（不要手改）
    │   └── changelog.en.json 英文翻译覆盖文件
    ├── lib/                 站点常量与路径、日志合并、行内 Markdown、年轮示意、采样节拍
    └── styles/global.css    Tailwind 入口、苔石 tokens 与跨组件共享的组件样式
```

FAQ 与更新日志使用类型化数据（`src/i18n/`、`src/data/*.json`），没有引入 Markdown 渲染管线。跨组件共享的类样式（如采样节拍图）统一放在 `global.css` 的 `@layer components`，组件内只保留真正作用域内的样式。

## 设计约定

- **颜色只取自 App 的苔石主题**（`TrailColors.kt`）：燕麦纸 `#F3EADC`、暖纸卡 `#FFFDF8`、苔墨 `#264E40`、赤陶 `#B4482B`（只用于记录 / 当前位置 / 今天）、赭石 `#8C5E1B`、松墨夜 `#141A17`。tokens 定义在 `src/styles/global.css` 的 `@theme` 里，组件里不写裸色值（地图示意图与插画里的固定色除外，它们复刻自 App 插画）。
- **外部请求清单**：系统字体栈、内联 SVG；唯一的外部脚本是自托管访问统计 `https://stat.hmilyld.com/script.js`（`BaseLayout.astro`，只记录页面访问，不读取任何本地数据）；页脚与正文的站外链接只有用户点击后才会离开。新增依赖前先问它会不会让页面多一次网络请求。
- **手机模型只用 HTML / CSS / SVG 重绘**，不使用截图。
- **文案与翻译**：所有页面文案在 `src/i18n/`，中英文数据分文件放在 `src/i18n/locales/`；英文更新日志翻译放 `src/data/changelog.en.json`，按版本号作 key，未翻译的旧版本在英文页显示中文原文并自动加「Chinese original」标记。最近几版已补齐（0.18.0 / 0.17.0 / 0.16.1 / 0.16.0 / 0.15.0）。
- **分享图单一来源**：OG 图里的标题、摘要、标签与手机卡片文案由 `make-cards.mjs` 从 `landing.ts` 读取；改对外口径时同步更新 `share` 字段，再重新运行 `make:cards`。
- **更新日志单一来源**：先在根目录 `CHANGELOG.md` 写，再跑 `pnpm --dir site sync`。推荐同步更新 `changelog.en.json`；`sync`/单测会挡住快照漂移与版本号不一致。
- **响应头与 CSP**：Vercel 不读取 `_headers`，配置写在项目根目录的 `vercel.json`（由 `sync-headers.mjs` 生成并提交）。Astro 会把小脚本内联进 HTML，所以 `vercel.json` 的 `script-src` 写入这些内联脚本的 sha256，并放行自托管统计脚本 `https://stat.hmilyld.com`（`connect-src` 同步放行其上报请求）；`build` / `verify` 的 `--check` 与 `check-dist.mjs` 负责拦截过期配置、缺少统计脚本或放开 `'unsafe-inline'` 的情况。`trailingSlash: true` 与 Astro 的 `trailingSlash: "always"` 对齐，保证 `/faq` 统一 308 到 `/faq/`，与站内链接、canonical、hreflang、sitemap 一致。
- **无障碍**：`prefers-reduced-motion` 下不跑路线绘制与计数，全部链接与 FAQ 可用键盘操作（FAQ 用原生 `<details>`），触达目标不小于 44px，焦点环可见。

## 部署到 Vercel

创建两个独立的 Vercel 项目（Git 集成），分别绑定各自的自定义域名：

| 项目 | Root Directory | Framework Preset | Build Command | Output Directory | 自定义域名 |
|---|---|---|---|---|---|
| 介绍站 | `site` | Astro | `pnpm build` | `dist` | `daytrail.hmilyld.com` |
| 查看器 | `web` | Other（Vite 静态） | `pnpm build` | `dist` | `web.daytrail.hmilyld.com` |

注意：

- 介绍站项目在 Settings → General → Node.js Version 选 **22.x**（必须 ≥ 22.23.4；Astro 7 的最低要求），与 `engines.node` 一致。
- pnpm 版本：`package.json` 的 `packageManager` 固定 `pnpm@12.5.1`。Vercel 镜像若未默认启用 Corepack，建议在项目 Environment Variables 加 `ENABLE_EXPERIMENTAL_COREPACK=1`，让构建使用与本地 / CI 相同的 pnpm 12；否则 Vercel 会按 `lockfileVersion: 9.0` 使用镜像自带的 pnpm 9/10（通常也能构建，但版本与本地不一致）。
- Vercel 静态部署默认不强制尾斜杠；本项目的 `vercel.json` 已生成 `trailingSlash: true`，并与 Astro `trailingSlash: "always"` 对齐。部署后用 `curl -I https://daytrail.hmilyld.com/faq` 确认 308 到 `/faq/`。
- 响应头只在构建开始前读取 `vercel.json`，不能在构建后改写，所以改内联脚本（`HeroPhone.astro`、`TempoSection.astro`）后先跑 `pnpm --dir site build`，再跑 `pnpm --dir site headers` 并提交新的 `site/vercel.json`；`pnpm --dir site verify` 会校验一致性。
- 根目录 `CHANGELOG.md` / `gradle.properties` 的改动不会触发 `site` 项目的自动重建（Root Directory 为 `site`）：发版时记得同时提交同步后的快照（`pnpm --dir site sync`）；CI 的「介绍站检查」会校验。
- 旧的 Vercel 项目（目前部署在 `daytrail.hmilyld.com` 的查看器）需要把域名让给新建的介绍站项目，并给查看器绑定 `web.daytrail.hmilyld.com`。查看器换到子域后，浏览器里已记住的备份文件夹授权或本地偏好会重置一次。
