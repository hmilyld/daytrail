# 行迹 DayTrail

行迹是一款本地优先的个人轨迹记录应用。后台按省电策略采集位置，按日写入本地数据库，可回看每日路线、停留点与里程；连续多日的出行自动归并为行程。数据支持导出，亦可重新导入。

- 无账号体系，无自建服务器，轨迹数据仅存储于本机
- 除地图瓦片加载、用户主动触发的高德 Web 服务调用，以及你自己配置的消息推送外，不进行其他联网
- 包名默认 `com.hmilyld.daytrail`（可在 `gradle.properties` 改成自己的），调试构建使用 `.debug` 后缀
- 最低系统版本 Android 12（API 31）

> **建议自己编译使用。** 直接安装别人打好的安装包，会让所有人共用同一把高德 Key：
> 调用量叠加后会触发限流，甚至让高德开始收费。自己编译只要三步，见
> [编译属于你自己的行迹](docs/build-your-own.md)。
>
> 不想自己动手？[复制一段提示词让 AI 做](docs/ai-prompt.md)。不需要 GitHub 账号，也不用看懂命令。

## 界面

> 界面示意图按当前「苔石」主题与 0.18.0 版式重绘，**不是真机截图**；地图为虚构的示意底图，示例数据均为演示值，真实界面以应用为准。图片尺寸统一为 780×1688（显示宽度固定 180px），重绘源码与生成脚本见 [`docs/design/readme-screens/`](docs/design/readme-screens/)，图片同时用于[介绍站首页](https://daytrail.hmilyld.com/)的界面展示。

| 引导页 | 今日 | 历史 | 总览 |
|---|---|---|---|
| <img src="site/src/assets/screenshots/01-onboarding.png" width="180" alt="引导页"> | <img src="site/src/assets/screenshots/02-today.png" width="180" alt="今日"> | <img src="site/src/assets/screenshots/03-history.png" width="180" alt="历史"> | <img src="site/src/assets/screenshots/04-overview.png" width="180" alt="总览"> |

| 单日详情 | 地点 | 我的（设置） | 隐私与合规 |
|---|---|---|---|
| <img src="site/src/assets/screenshots/05-day-detail.png" width="180" alt="单日详情"> | <img src="site/src/assets/screenshots/06-places.png" width="180" alt="地点"> | <img src="site/src/assets/screenshots/07-settings.png" width="180" alt="我的"> | <img src="site/src/assets/screenshots/08-privacy.png" width="180" alt="隐私与合规"> |

## 功能

| 模块 | 说明 |
|---|---|
| 记录 | 前台服务按平均速度在 30 秒至 1 小时之间调整采样间隔；内置省电优先 / 平衡 / 高精度三档可改间隔，也可新建自定义模式；长时间静止进入休眠，由显著运动传感器唤醒；连上 WiFi 时暂停采样，断开后自动恢复 |
| 今日 | 地图、当日里程与时长、采样模式、最近三条行程；支持全屏查看完整轨迹 |
| 历史 | 按月日历与每日列表，可进入单日详情 |
| 总览 | 全部时间的总述数字、年轮、年份条、里程趋势、常去地点、到访城市与出行时段；范围可选全部 / 年份 / 季度，或近 7、30、90 天 |
| 年轮 | 一年一圈、一天一根柱，由外向内是从早到晚；只有一年数据时改用月度弧，不足 30 天不画环 |
| 地图 | 总览里的密度点云缩略图（位图自绘，不依赖地图 SDK），点开是全屏地图 |
| 去过的城市 | 省 → 市 → 县三层；市辖区归地级市，县与县级市自成一城；点进去是地市全域的区县明细与地点标记（不画折线） |
| 单日详情 | 地图与时间轴分区展示（宽屏为左右分栏），数据缺失区间显式标注，可按需调用轨迹纠偏，也可手动拖动顶点微调画出来的线（只影响显示） |
| 行程 | 连续多日的出行自动归并：历史页入口、多日地图、每日摘要与离线城市名 |
| 地点 | 停留超过 8 分钟自动聚类为地点，支持重命名、合并、删除与名称补全；可标成「家」或「公司」；详情页列出每次到访的日期与时间段 |
| 数据 | 导出 GeoJSON 或 GPX（全部、最近 7 天、本月、自定义范围），导入同格式文件；手动「备份全部数据」生成完整 zip，从备份恢复 |
| 自动备份 | 按每天 / 每 3 天 / 每周 / 每两周把完整 zip 写进自选文件夹（如「下载/DayTrail」），只保留最近几份；卸载、换机后文件仍在 |
| 诊断 | 记录状态变化日志（档位切换、运动与网络事件、定位探针结果），不含坐标，可导出 |
| 通知 | 一键把「我出发了 / 我到了 / 路上堵」连同位置、距离、预计到达与地图链接，推送到自己配置的 Bark、ntfy 或自建接口；配置默认关闭，密钥不进备份 |
| 更新 | 从 GitHub Releases 检查新版本，校验 SHA-256 与签名后交由系统安装 |

> 总览与年轮的口径（范围、密度网格、年轮、到访县）见
> [`docs/overview.md`](docs/overview.md)。趋势、时段、地点排序与到访记录的细节见
> [`docs/statistics.md`](docs/statistics.md)。行程的归并规则见
> [`docs/trips.md`](docs/trips.md)。

## 网页版（在电脑上翻看）

产品介绍站：**[daytrail.hmilyld.com](https://daytrail.hmilyld.com)**（源码在 [`site/`](site/)，Astro + Tailwind CSS）。

网页版地址：**[web.daytrail.hmilyld.com](https://web.daytrail.hmilyld.com)**

手机负责随手记，电脑负责回头看。网页版把手机里的记录放到一块大屏幕上：

- 挑一段时间（最近 7 天 / 30 天 / 90 天，或自己选起止日期），一眼看完这段时间走了多少、
  哪几天出门、几点最常在路上
- 把整段时间的路线叠在一张图上，天天走的那几条路会自然显得更深
- 像导航回放一样，让一个点沿轨迹从头走到尾，可以倍速，也可以随时停下来看某一刻；
  找不到方向时打开「跟随」，让它一直待在屏幕中央
- 按地点看：哪些地方待得最久，以及每次去的具体日期与时间段

用法就一步：手机上「设置 → 备份」导出一份备份，把那个文件拖进网页。

### 数据不经过服务器

网页版没有账号、没有登录，也没有「上传」这个动作。备份文件是在你自己的电脑上被浏览器
打开的，服务器只负责把网页本身发下来。

也就是说，**服务器上从来没有你的轨迹数据**：它不知道你去过哪、什么时候去的，甚至不知道
你导入了哪份文件。哪天这个网站关掉、或者被人攻破，里面也没有东西可拿。

想让这件事更彻底，可以完全离线：把网页存到本地使用，或者自己部署一份
（源码在 [`web/`](web/)，是一个纯静态站点）。这样连「打开网页」这一步都不需要联网。

> 唯一会对外请求的是**可选的底图**：默认关闭，轨迹画在一张空白画布上。只有你自己填了
> 高德地图的 Key，浏览器才会去取高德的地图瓦片，此时你看的那片区域会告诉高德。
> 是否开启由你决定，设置面板里写明了代价。

## 开发环境

- JDK 17 及以上，推荐 21
- Android SDK：`compileSdk 37` 及对应 build-tools
- Android Studio 首次打开工程时会生成 `local.properties`，其中包含 `sdk.dir`

命令行构建如需手动指定，可设置环境变量：

```powershell
$env:JAVA_HOME = '<PATH_TO_JDK>'
$env:ANDROID_HOME = '<PATH_TO_ANDROID_SDK>'
```

`scripts/verify.ps1` 在环境变量缺失时会自动探测 JDK 与 SDK。

## 编译自己的版本

不建议直接分发或安装本项目的成品 APK：高德 Key 绑定「包名 + 签名 SHA1」，所有人共用同一把 Key，调用量叠加后会触发限流甚至开始收费。

自己编译的方式有三种，任选：

| 方式 | 适合 | 入口 |
|---|---|---|
| AI 口令 | 有能操作电脑的 AI | 复制 4 行口令，见 [`docs/ai-prompt.md`](docs/ai-prompt.md) |
| 一键向导 | 普通人，Windows 或 macOS | 解压后双击 `setup-my-app.cmd` / `setup-my-app.command` |
| 手动修改 | 熟悉 Gradle | [`docs/build-your-own.md`](docs/build-your-own.md) 附录 A |

向导会依次完成：改应用名、生成你自己的包名（`app.applicationId`）、生成 release 签名、打印高德控制台的填写卡（包名 + SHA1）、写入 `local.properties`、编译出 APK（缺 Key 时先跳过编译，补上 Key 再运行一次）。

它只动 `gradle.properties`、`res/values/strings.xml`、图标颜色定义、`local.properties` 与签名文件，**不碰 Kotlin 代码**；改名换色随时可撤回（重新解压 ZIP，或 `git checkout`）。

```powershell
# Windows：交互式向导（也可以直接双击 setup-my-app.cmd）
powershell -ExecutionPolicy Bypass -File scripts\setup-my-app.ps1

# AI / 自动化：先只做准备，拿到包名与 SHA1；填好 Key 后去掉 -NoBuild 再跑一次即编译出 APK
# 结果同时写入 dist/setup-result.json（含 packageName / sha1Release / apkPath）
powershell -ExecutionPolicy Bypass -File scripts\setup-my-app.ps1 -Name 山行 -Id zhangsan -NoBuild -Json -Yes
```

```bash
# macOS / Linux
bash scripts/setup-my-app.sh
bash scripts/setup-my-app.sh --name 山行 --id zhangsan --no-build --json --yes
```

完整的零基础步骤、图标配色、费用说明、国内网络与常见报错见 [`docs/build-your-own.md`](docs/build-your-own.md)。

国内下载慢或打不开时，向导支持一键切换镜像（阿里云 Maven + 腾讯云 Gradle），见该文档第 14 节：

```powershell
powershell -ExecutionPolicy Bypass -File scripts\setup-my-app.ps1 -UseChinaMirrors
```

## 配置高德 Key

仓库不包含任何 Key。未配置时应用仍可构建运行，但地图显示占位说明，轨迹纠偏与地点名反查静默失败。

自己编译的人请先看 [`docs/build-your-own.md`](docs/build-your-own.md)：向导会直接给出需要填进控制台的包名与 SHA1。
下面的说明适用于维护本仓库的作者与贡献者。

1. 访问 <https://console.amap.com/dev/key> 注册并完成实名认证。
2. 申请三个 Key：

   | Key | 服务平台 | 绑定信息 |
   |---|---|---|
   | Release | Android 平台 SDK | 包名 `<app.applicationId>`（默认 `com.hmilyld.daytrail`）与 release 签名 SHA1 |
   | Debug | Android 平台 SDK | 包名 `<app.applicationId>.debug` 与 debug 签名 SHA1 |
   | Web 服务 | Web 服务 | 用于轨迹纠偏与逆地理编码 |

3. 获取签名 SHA1：

   ```powershell
   keytool -list -v -keystore <PATH_TO_YOUR_KEYSTORE> -alias <YOUR_KEY_ALIAS>

   # 仓库内固定的调试密钥
   keytool -list -v -keystore app/keystore/debug.jks -alias androiddebugkey -storepass android
   ```

4. 复制 `local.properties.example` 为 `local.properties`，该文件不纳入版本控制：

   ```properties
   sdk.dir=<PATH_TO_ANDROID_SDK>
   AMAP_KEY_DEBUG=<YOUR_AMAP_ANDROID_KEY_DEBUG>
   AMAP_KEY_RELEASE=<YOUR_AMAP_ANDROID_KEY_RELEASE>
   AMAP_WEB_KEY=<YOUR_AMAP_WEB_SERVICE_KEY>
   ```

Windows 环境下 `sdk.dir` 的反斜杠与盘符冒号需转义，否则 lint 会报 `PropertyEscape` 错误。完整说明见 [`docs/amap-key-application.md`](docs/amap-key-application.md)。

## 构建与验证

```powershell
.\gradlew.bat :app:spotlessCheck
.\gradlew.bat :app:assembleDebug  :app:testDebugUnitTest  :app:lintDebug
.\gradlew.bat :app:assembleRelease :app:testReleaseUnitTest :app:lintRelease
```

或使用一键脚本：

```powershell
.\scripts\verify.ps1            # Debug 与 Release 全量校验
.\scripts\verify.ps1 -Quick     # 仅 Debug
.\scripts\verify.ps1 -Install   # 校验后安装到已连接设备
```

验收标准为 lint 无 error、单测全部通过、`spotlessCheck` 通过。格式化命令为 `.\gradlew.bat :app:spotlessApply`。

### 签名配置

Release 签名依赖仓库之外的 keystore 与 `keystore.properties`，两者均不纳入版本控制：

```properties
storeFile=<PATH_TO_YOUR_KEYSTORE>
storePassword=<YOUR_STORE_PASSWORD>
keyAlias=<YOUR_KEY_ALIAS>
keyPassword=<YOUR_KEY_PASSWORD>
```

模板见 `keystore.properties.example`。keystore 与口令须在仓库之外另行备份；丢失后将无法对已安装版本进行覆盖升级。

仓库内的 `app/keystore/debug.jks` 为公开的调试密钥（别名 `androiddebugkey`，口令 `android`），随仓库提交以保证各机器上的 debug SHA1 一致。该密钥仅用于调试构建，不可用于发布。

## 数据格式

导出文件采用 WGS-84 坐标系，应用内部统一存储 GCJ-02。导入时自动完成坐标转换。字段定义与校验规则见 [`docs/import-format.md`](docs/import-format.md)。

```json
{"type":"FeatureCollection","schema":2,"generator":"DayTrail 0.4.0",
 "features":[{"type":"Feature","properties":{
   "date":"2026-11-18","kind":"track","pointCount":2,
   "accuracies":[12.0,30.0],
   "times":["2026-11-18T08:00:00+08:00","2026-11-18T08:01:00+08:00"]},
  "geometry":{"type":"LineString","coordinates":[[121.4737,31.2304],[121.4747,31.2314]]}}]}
```

## 在线更新

更新检查读取 GitHub Releases 附带的静态清单，不消耗 GitHub API 的匿名配额：

```
https://github.com/<OWNER>/<REPO>/releases/latest/download/update.json
```

更新源在 `gradle.properties` 中配置，fork 后修改此值即可：

```properties
app.updateRepo=OWNER/REPO
```

留空表示不启用在线更新，设置页入口将提示未配置。清单字段、限流规则与校验流程见 [`docs/update.md`](docs/update.md)。

## 目录结构

```
app/src/main/java/com/hmilyld/daytrail/
├── core/          距离计算、坐标转换、日期与版本处理
├── data/
│   ├── db/        Room 实体与 DAO
│   ├── repo/      数据访问接口与本地实现
│   ├── export/    GeoJSON 与 GPX 导出
│   ├── import/    导入解析、校验、坐标转换与事务写入
│   ├── update/    版本清单、版本比较、下载与安装
│   ├── route/     轨迹纠偏客户端
│   └── geocode/   逆地理编码客户端
├── domain/        停留识别、抽稀、分段、行程归并
├── location/      定位源、采样节奏、前台服务、开机提醒
└── ui/            Compose 与 Navigation 3 界面层
```

架构说明与实现约束见 [`docs/DEVELOPMENT.md`](docs/DEVELOPMENT.md)。

## 参与贡献

参见 [`CONTRIBUTING.md`](CONTRIBUTING.md)。提交前请确认 `.\scripts\verify.ps1` 通过。

## 许可

源代码以 [MIT](LICENSE) 发布。第三方组件不受 MIT 许可覆盖，其中高德地图 SDK 为专有软件，清单见 [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md)。

构建或分发 APK 时须遵守[高德开放平台服务条款](https://lbs.amap.com/home/terms)，不得移除或遮挡地图上的高德标识与版权信息。

## 免责声明

本项目按现状提供，不作任何形式的担保。轨迹数据属于行踪信息，在《个人信息保护法》中归为敏感个人信息。设备被他人使用、系统备份以及导出的文件均可能导致位置泄露。应用已关闭云备份，但无法约束导出后的传播。

本项目不面向 14 周岁以下儿童。隐私政策见 [`docs/privacy-policy.md`](docs/privacy-policy.md)。
