import type { Locale } from "../lib/site";

export interface FaqEntry {
  id: string;
  question: string;
  answer: string[];
}

export interface FaqGroup {
  title: string;
  items: FaqEntry[];
}

export interface FaqCopy {
  metaTitle: string;
  metaDescription: string;
  kicker: string;
  title: string;
  lead: string;
  tocLabel: string;
  groups: FaqGroup[];
  help: {
    title: string;
    body: string;
    cta: string;
    securityCta: string;
  };
}

const zh: FaqCopy = {
  metaTitle: "常见问题 — 行迹 DayTrail",
  metaDescription: "关于行迹的隐私、记录耗电、自行编译与网页版的常见问题。",
  kicker: "常见问题",
  title: "你可能想先问清楚的几件事。",
  lead: "隐私、耗电、编译与网页版，按主题整理。找不到答案可以去 GitHub 提 Issue。",
  tocLabel: "本页目录",
  groups: [
    {
      title: "隐私与数据",
      items: [
        {
          id: "data-leaves",
          question: "我的轨迹数据会离开手机吗？",
          answer: [
            "不会。行迹没有账号，也没有自建服务器，应用不会上传你的轨迹、停留和地点。",
            "会用到网络的地方只有几处：高德地图 SDK 加载瓦片；你主动点「补全路线」或「补全名称」时向高德发送相关坐标；检查更新时读取 GitHub 上的版本清单；以及你主动触发的快捷通知。除此之外没有遥测或统计上报。",
            "备份文件由你选择写进哪个文件夹（通过系统文件选择器授权）。如果选的是网盘同步目录，备份也会随网盘同步到云端。",
          ],
        },
        {
          id: "new-phone",
          question: "换手机或卸载重装后，怎么把数据找回来？",
          answer: [
            "在旧手机上做一份完整备份，把备份 zip 传到新手机，再在「我的 → 数据与隐私」里选择从备份恢复；恢复完成后需要重新打开应用才会生效。",
            "如果开了自动备份，备份文件会写进你选定的文件夹（例如「下载/DayTrail」），卸载或换机后文件仍在，重新安装并重新授权该文件夹即可。推送地址、主题等设备偏好不进备份，需要重新设置。",
          ],
        },
        {
          id: "delete-data",
          question: "怎么彻底删除我的数据？",
          answer: [
            "在「我的 → 数据与隐私」里选择「清除全部数据」，应用会清空本机数据库，操作不可恢复。",
            "已经导出到别处的 GeoJSON、GPX 或备份 zip 不在应用管辖范围内，需要你自己删除；已经发出去的位置消息同理。",
            "在「我的 → 数据与隐私 → 隐私与合规」里撤回同意会立刻停止记录并回到引导页，但不会自动删除已经记录的数据。",
          ],
        },
        {
          id: "export-format",
          question: "能导出成什么格式？别的工具能读吗？",
          answer: [
            "支持 GeoJSON 与 GPX，可按全部、最近 7 天、本月或自选日期范围导出。轨迹与停留都在文件里，带有时间戳与定位精度信息。",
            "导出时坐标统一转换为国际标准 WGS-84；同格式文件也可以再导入回行迹，自动合并到对应日期。",
          ],
        },
      ],
    },
    {
      title: "记录与耗电",
      items: [
        {
          id: "battery-wifi",
          question: "后台记录费电吗？为什么连上 WiFi 就停了？",
          answer: [
            "采样间隔跟着平均速度走：省电档下驾车约 1 分钟、步行约 2 分钟、静止 10 分钟；长时间静止会进入休眠，降到 1 小时一个点，手机一动就被显著运动传感器唤醒并立刻补点。",
            "连着 WiFi 时整体停放，不注册定位也不听运动传感器——在家和公司，室内定位多半只是漂移。WiFi 断开并稳定 60 秒后先探一次位置，确认真的出门才恢复采样。",
          ],
        },
        {
          id: "no-map",
          question: "为什么地图在我这里显示不出来？",
          answer: [
            "高德地图 SDK 只提供 ARM 原生库，x86_64 的模拟器上无法渲染地图，会显示一段说明而不是黑屏。",
            "轨迹记录、停留识别、统计、导出与备份都不依赖地图渲染，在模拟器上照常工作；装到 ARM 真机上地图就能正常显示。",
          ],
        },
        {
          id: "gaps",
          question: "轨迹为什么会有断档、直线或毛刺？",
          answer: [
            "省电档的采样间隔是分钟级，相邻两点之间本来就是一条直线；高铁进隧道、地下车库或室内信号弱时，中间可能长时间没有可用定位。",
            "应用会把精度超过 200 米的点丢掉，按「时间超过 10 分钟且位移超过 2 公里」切开真正的缺失；停留点会吸附成一个锚点，不画来回漂移的折线。",
            "如果画出来的线仍然不贴路，可以对驾车段点「补全路线」抓路纠偏，或在单日详情里手动拖动、加点、删点——微调只改显示，原始点、里程和导出都不受影响。",
          ],
        },
      ],
    },
    {
      title: "编译与更新",
      items: [
        {
          id: "why-build",
          question: "为什么推荐自己编译？直接装 Release 不行吗？",
          answer: [
            "可以装，但所有人会共用同一把高德 Key。用的人一多，调用量叠加后会触发限流，甚至让 Key 开始计费——最后谁的地图都不好用。",
            "自己编译可以填自己的包名、应用名、图标配色和高德 Key，只给你的手机构建。项目用 MIT 许可开源，源码都在 GitHub 上。",
          ],
        },
        {
          id: "build-skill",
          question: "不会编程也能自己编译吗？要花钱吗？",
          answer: [
            "不用会编程。Windows / macOS 有一键向导，双击运行后按提示填名字即可；它会生成包名与签名，打印高德控制台需要填写的卡片，再编译出 APK（缺 Key 时先跳过，补上再运行一次）。",
            "也可以把项目里的一段口令复制给能操作电脑的 AI，全程不需要 GitHub 账号，也不用看懂命令。应用本身免费；高德个人开发者的免费配额以高德开放平台条款为准。",
          ],
        },
      ],
    },
    {
      title: "网页版",
      items: [
        {
          id: "web-upload",
          question: "网页版会把我的备份上传吗？",
          answer: [
            "不会。网页版是纯静态站点，没有账号、没有登录，也没有「上传」这个动作；备份 zip 是在你的浏览器里被读取的，服务器只负责把网页发下来。",
            "网页里唯一对外的请求是可选的底图：默认关闭，只有你自己填了高德 Key 才会去取瓦片。想更彻底，可以把网页存到本地或自己部署一份。",
            "网页版的地址是 web.daytrail.hmilyld.com。",
          ],
        },
      ],
    },
  ],
  help: {
    title: "还有别的问题？",
    body: "带上版本号与复现步骤，在 GitHub 提交 Issue。涉及敏感信息请走私密报告通道，不要公开贴轨迹或备份文件。",
    cta: "去 GitHub 提 Issue",
    securityCta: "私密报告安全问题",
  },
};

const en: FaqCopy = {
  metaTitle: "FAQ — DayTrail",
  metaDescription:
    "Common questions about DayTrail: privacy, battery use, building it yourself, and the web viewer.",
  kicker: "Frequently asked questions",
  title: "A few things you may want to ask first.",
  lead: "Privacy, battery, building and the web viewer, grouped by topic. The Android app interface is currently Chinese-only, so menu labels below are quoted in Chinese with an English gloss.",
  tocLabel: "On this page",
  groups: [
    {
      title: "Privacy & data",
      items: [
        {
          id: "data-leaves",
          question: "Does my location data ever leave the phone?",
          answer: [
            "No. DayTrail has no account and no self-hosted server. The app never uploads your routes, stays or places.",
            "The network is used in just a few places: the AMap SDK fetching map tiles; AMap's web service receiving coordinates when you tap 补全路线 (Snap to roads) or 补全名称 (Fill in names); reading the release manifest on GitHub for update checks; and quick push messages you send yourself. There is no telemetry or analytics reporting.",
            "Backup files go into whichever folder you choose through the system file picker. If that folder syncs to cloud storage, the backup syncs there too.",
          ],
        },
        {
          id: "new-phone",
          question: "How do I move my data to a new phone or after reinstalling?",
          answer: [
            "Make a full backup on the old phone, copy the backup zip to the new phone, then choose 从备份恢复 (Restore from backup) in 我的 → 数据与隐私 (Me → Data & privacy). Reopen the app after restoring for it to take effect.",
            "With automatic backup enabled, copies are written to a folder you choose (for example Downloads/DayTrail). The files survive uninstalling or switching phones — install again, grant the folder permission again, and they are there. Push endpoints, theme and other device preferences are not part of a backup and need to be set again.",
          ],
        },
        {
          id: "delete-data",
          question: "How do I permanently delete my data?",
          answer: [
            "Choose 清除全部数据 (Clear all data) in 我的 → 数据与隐私 (Me → Data & privacy). The app wipes the on-device database; this cannot be undone.",
            "GeoJSON, GPX or backup zip files you already exported elsewhere are outside the app's reach and need to be deleted by you. The same goes for location messages you have already sent.",
            "Withdrawing consent in 我的 → 数据与隐私 → 隐私与合规 (Me → Data & privacy → Privacy & compliance) stops recording immediately and returns to onboarding, but it does not delete data that was already recorded.",
          ],
        },
        {
          id: "export-format",
          question: "What formats can I export, and can other tools read them?",
          answer: [
            "GeoJSON and GPX, for everything, the last 7 days, this month or a custom date range. Routes and stays are included with timestamps and location accuracy.",
            "Coordinates convert to the international WGS-84 standard on export. Files of the same format can be imported back into DayTrail and merge into their matching days.",
          ],
        },
      ],
    },
    {
      title: "Recording & battery",
      items: [
        {
          id: "battery-wifi",
          question: "Does background recording drain the battery? Why does it stop on Wi-Fi?",
          answer: [
            "The sampling interval follows your average speed: on the saver preset that is roughly 1 minute driving, 2 minutes walking and 10 minutes still. After long enough still, it sleeps at one point per hour and wakes on the significant-motion sensor to grab a point right away.",
            "Connected to Wi-Fi, sampling parks completely: no location registration and no motion sensor — indoors at home or work, positioning would mostly be drift. After Wi-Fi disconnects and stays stable for 60 seconds, one probe checks whether you really went out before sampling resumes.",
          ],
        },
        {
          id: "no-map",
          question: "Why is the map not showing on my device?",
          answer: [
            "The AMap SDK ships ARM native libraries only. On x86_64 emulators the map cannot render, so the app shows an explanation instead of a black screen.",
            "Recording, stay detection, statistics, export and backup do not depend on map rendering and keep working on an emulator. Install on an ARM phone and the map works normally.",
          ],
        },
        {
          id: "gaps",
          question: "Why does my route have gaps, straight lines or spikes?",
          answer: [
            "On the saver preset samples are minutes apart, so a straight line between neighbours is expected. In a train tunnel, underground car park or weak indoor signal there may be no usable fix for a long stretch.",
            "Points with accuracy worse than 200 m are dropped, and real gaps are split where the time gap exceeds 10 minutes and the displacement exceeds 2 km. Stays snap to a single anchor instead of drawing a drifting zig-zag.",
            "If the line still does not follow the road, tap 补全路线 (Snap to roads) on driving stretches, or drag, add and delete points in the day detail view. Manual edits only change what is drawn — raw points, distance and exports stay untouched.",
          ],
        },
      ],
    },
    {
      title: "Building & updates",
      items: [
        {
          id: "why-build",
          question: "Why do you recommend building your own? Can't I just install a release?",
          answer: [
            "You can, but every install would share one AMap key. As usage adds up it gets rate-limited or starts costing money — and then maps stop working well for everyone.",
            "Building your own lets you use your own package name, app name, icon colours and AMap key, made for your phone alone. The project is open source under the MIT licence on GitHub.",
          ],
        },
        {
          id: "build-skill",
          question: "Can I build it without knowing how to code? Does it cost anything?",
          answer: [
            "No coding needed. On Windows and macOS a one-click wizard asks for a name, generates the package id and signing key, prints the card to paste into the AMap console, then builds the APK (it skips the build when the key is missing and picks up again once you add it).",
            "You can also paste a short prompt from the project into an AI that can operate your computer. No GitHub account and no commands to understand. The app itself is free; the free quota for individual AMap developers follows AMap's open platform terms.",
          ],
        },
      ],
    },
    {
      title: "Web viewer",
      items: [
        {
          id: "web-upload",
          question: "Does the web viewer upload my backup?",
          answer: [
            "No. The web viewer is a static site with no account, no login and no upload button. Your backup zip is read inside your browser; the server only delivers the page.",
            "The only outbound request is an optional basemap: off by default, and tiles are fetched only if you enter your own AMap key. For an even stricter setup, save the page locally or host it yourself.",
            "The web viewer lives at web.daytrail.hmilyld.com.",
          ],
        },
      ],
    },
  ],
  help: {
    title: "Still have a question?",
    body: "Open an issue on GitHub with the version number and steps to reproduce. For anything sensitive, use the private security advisory channel — do not post tracks or backup files publicly.",
    cta: "Open an issue on GitHub",
    securityCta: "Report a security issue",
  },
};

export const faqCopy: Record<Locale, FaqCopy> = { zh, en };
