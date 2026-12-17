# DayTrail 介绍站（`site/`）

行迹的产品介绍站：中文在根路径，英文在 `/en/`，另有常见问题与更新日志。纯静态输出，没有客户端框架、外部字体、统计脚本或 Cookie。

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
pnpm --dir site verify     # 快照校验 + 单测 + astro check + 构建 + CSP 哈希 + 产物自检
pnpm --dir site build      # 生产构建 → site/dist
pnpm --dir site preview    # 预览 site/dist
```

其他脚本：

- `pnpm --dir site sync`：把仓库根目录的 `CHANGELOG.md` 与 `gradle.properties` 同步成 `src/data/generated/changelog.zh.json`、`src/data/generated/app-version.json`。根目录这两份文件仍是唯一数据源；`build` 与 `verify` 会以 `--check` 校验快照，忘记同步时直接失败。
- `pnpm --dir site make:cards`：用本机 Edge / Chrome 无头模式重新生成 `public/og-zh.png`、`public/og-en.png`、`public/apple-touch-icon.png`（可用 `BROWSER_PATH` 指定浏览器）。分享图文案直接读取 `src/i18n/landing.ts`，不在脚本里重复维护；只在文案或视觉改动后手动运行，产物提交进仓库。
- `pnpm --dir site test`：运行 `tests/` 下的 `node:test` 单测（内容同步解析、行内 Markdown、年轮、采样节拍）；Node 22 原生执行 `.ts` 测试目标。

## 目录结构

```
site/
├── astro.config.mjs         i18n、sitemap、Tailwind Vite 插件
├── public/                  favicon、og 图、robots、_headers（CSP）
├── scripts/                 构建期可执行脚本
│   ├── sync-content.mjs     根目录数据源 → src/data/generated 快照（含 --check）
│   ├── finalize-headers.mjs 构建后把内联脚本 sha256 写进 dist/_headers 的 CSP
│   ├── check-dist.mjs       构建产物自检：必需文件、站内链接、元信息、占位符
│   └── make-cards.mjs       生成分享图与 touch icon（文案来自 src/i18n/landing.ts）
├── tests/                   node:test 单测，按被测模块命名
│   ├── sync-content.test.mjs
│   ├── markdown.test.mjs
│   ├── year-ring.test.mjs
│   └── tempo.test.mjs
└── src/
    ├── pages/               路由：/、/en/、/faq/、/en/faq/、/changelog/、/en/changelog/、404
    ├── views/               每个页面的组合视图（HomePage / FaqPage / ChangelogPage / NotFoundPage）
    ├── layouts/BaseLayout.astro
    ├── components/          顶栏、页脚、品牌字标、路石标志、首屏手机模型与各区块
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
- **不改变「无外部请求」的承诺**：系统字体栈、内联 SVG、无统计脚本。新增依赖前先问它会不会让页面多一次网络请求。
- **手机模型只用 HTML / CSS / SVG 重绘**，不使用截图。
- **文案与翻译**：所有页面文案在 `src/i18n/`，中英文数据分文件放在 `src/i18n/locales/`；英文更新日志翻译放 `src/data/changelog.en.json`，按版本号作 key，未翻译的旧版本在英文页显示中文原文并自动加「Chinese original」标记。最近几版已补齐（0.18.0 / 0.17.0 / 0.16.1 / 0.16.0 / 0.15.0）。
- **分享图单一来源**：OG 图里的标题、摘要、标签与手机卡片文案由 `make-cards.mjs` 从 `landing.ts` 读取；改对外口径时同步更新 `share` 字段，再重新运行 `make:cards`。
- **更新日志单一来源**：先在根目录 `CHANGELOG.md` 写，再跑 `pnpm --dir site sync`。推荐同步更新 `changelog.en.json`；`sync`/单测会挡住快照漂移与版本号不一致。
- **CSP**：`public/_headers` 的 `script-src` 带 `__SCRIPT_HASHES__` 占位符，Astro 会把小脚本内联进 HTML，所以 `finalize-headers.mjs` 构建后计算每个内联脚本的 sha256 并替换占位符；`check-dist.mjs` 断言没有残留占位符。改 CSP 或改脚本部署方式时保留这条链路。
- **无障碍**：`prefers-reduced-motion` 下不跑路线绘制与计数，全部链接与 FAQ 可用键盘操作（FAQ 用原生 `<details>`），触达目标不小于 44px，焦点环可见。

## 部署到 Cloudflare Pages

创建两个独立的 Pages 项目（Git 集成），分别绑定各自的自定义域名：

| 项目 | 根目录 | 构建命令 | 构建输出目录 | 自定义域名 |
|---|---|---|---|---|
| `daytrail-site` | `site` | `pnpm build` | `dist` | `daytrail.hmilyld.com` |
| `daytrail-web` | `web` | `pnpm build` | `dist` | `web.daytrail.hmilyld.com` |

注意：

- 两个项目都只需要在 Pages 面板里配置，不需要把 `dist/` 提交进 Git（`dist/` 在 `.gitignore` 里）。
- `site/` 项目环境变量 `NODE_VERSION=22.23.5`（或更新到与本地一致的 22.x）；pnpm 版本由 `packageManager` 字段固定为 12.5.1，如 Pages 镜像未自动识别，可在构建环境设置 `PNPM_VERSION=12.5.1`。
- 如果 `site/` 的构建找不到 `pnpm`，把构建命令改为 `corepack enable && pnpm install --frozen-lockfile && pnpm build`。
- 站点没有 SPA 路由，Cloudflare Pages 直接按目录索引提供 `/faq/`、`/en/faq/` 等路径；`404.html` 会自动作为 404 页面。
- 根目录 `CHANGELOG.md` 或 `gradle.properties` 改动不会触发 `site/` 项目（根目录设为 `site`）的自动重建：发版时记得同时提交同步后的快照（`pnpm --dir site sync`），`pnpm --dir site verify` 与 CI 会校验一致性。
- 当前托管在 `daytrail.hmilyld.com` 的旧查看器需要迁移到 `web.daytrail.hmilyld.com`；因为站点换到子域，浏览器里已记住的备份文件夹授权或本地偏好会重置一次。
