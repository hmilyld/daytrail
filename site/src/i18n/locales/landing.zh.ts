import type { LandingCopy } from "../types";

export const landingZh: LandingCopy = {
  share: {
    ogSummary: "本地优先的个人轨迹记录应用。无账号、无服务器，应用不上传你的数据。",
    ogTags: ["Android 12+", "MIT 开源", "本地优先", "无账号"],
  },
  metaTitle: "行迹 DayTrail — 你走过的路，留在你手里",
  metaDescription:
    "行迹是一款本地优先的个人轨迹记录应用：后台按省电策略采集位置，按日整理成路线、停留与行程。无账号、无自建服务器，应用不上传你的数据。",
  hero: {
    pill: "本地记录 · 离线优先",
    titleLine1: "你走过的路，",
    titleLine2: "留在你手里。",
    lede: "行迹是一款本地优先的个人轨迹记录应用。它在后台安静地记下位置，按日整理成路线、停留和行程——没有账号，没有服务器，记录只保存在本机；导出与备份放到哪里，由你决定。",
    ctaPrimary: "获取行迹",
    ctaSecondary: "看怎么自己编译",
    fine: (version) => `Android 12 及以上 · MIT 开源 · 当前 ${version}`,
    phoneAria:
      "行迹「今日」页示意：记录中的地图与路线、12.4 公里里程、1 小时 26 分钟时长、3 次停留，以及今日行程列表",
  },
  screens: {
    kicker: "界面",
    title: "先看看它在手机里的样子。",
    lead: "从第一次授权，到每天的路线、停留和一年年长出来的年轮——八个关键页面摊开给你看。",
    note: "以上为按当前版本重绘的界面示意，不是真机截图；地图为示意底图，示例数据为演示值。",
    items: [
      { id: "onboarding", label: "引导页", alt: "行迹界面示意：开始之前的授权与隐私同意" },
      { id: "today", label: "今日", alt: "行迹界面示意：今日地图、里程指标与今日行程" },
      { id: "history", label: "历史", alt: "行迹界面示意：历史月历与每日记录" },
      { id: "overview", label: "总览", alt: "行迹界面示意：总览数字、年轮与里程趋势" },
      { id: "day-detail", label: "单日详情", alt: "行迹界面示意：单日地图、行程时间轴与数据缺失" },
      { id: "places", label: "地点", alt: "行迹界面示意：地点列表与家、公司角色" },
      { id: "settings", label: "我的", alt: "行迹界面示意：我的页面四组设置入口" },
      { id: "privacy", label: "隐私与合规", alt: "行迹界面示意：隐私政策摘要弹窗" },
    ],
  },
  phone: {
    time: "07:52",
    net: "5G · 84%",
    title: "行迹",
    date: "12月17日 星期四",
    recording: "记录中",
    mapTag: "省电档",
    mapAria: "示意地图：一条从西南向东北延伸的轨迹，当前位置在路线末端",
    metrics: { distance: "里程 km", duration: "时长", stays: "次停留" },
    tripsTitle: "今日行程",
    trips: [
      { time: "07:42", name: "家 → 公司", km: "8.6 km" },
      { time: "12:05", name: "公司 → 午饭", km: "1.2 km" },
    ],
    pause: "暂停",
    stop: "结束记录",
  },
  facts: [
    { title: "无账号", sub: "打开就能记录" },
    { title: "无自建服务器", sub: "应用不上传你的数据" },
    { title: "仅存本机", sub: "随时导出带走" },
    { title: "MIT 开源", sub: "公开源码 · 可自行编译" },
  ],
  privacy: {
    kicker: "联网清单",
    titleLine1: "它会联网，",
    titleLine2: "只是每一处都写在明处。",
    p1: "行迹没有云端。会用到网络的地方只有下面这几处，而且大多要你主动点一下才会发生。没有哪一条写着「用于改进产品」。",
    p2: "轨迹属于行踪信息，在《个人信息保护法》里是敏感个人信息。我们的做法很简单：应用不主动把它传出去。",
    rows: [
      {
        title: "轨迹、停留、地点",
        desc: "应用不会上传这些数据。卸载或清数据前，记得先导出。",
        tag: "不上传",
        tone: "never",
      },
      {
        title: "备份文件",
        desc: "写进你在系统文件选择器里选定的文件夹；如果选的是网盘同步目录，文件也会随网盘同步到云端。",
        tag: "由你选择",
        tone: "warm",
      },
      {
        title: "地图瓦片",
        desc: "高德地图 SDK 加载地图时自行请求，与所有地图应用一样。",
        tag: "地图",
      },
      {
        title: "轨迹纠偏",
        desc: "只有你点「补全路线」时，才把需要修正的那一段坐标发给高德 Web 服务。",
        tag: "按需",
        tone: "warm",
      },
      {
        title: "地点名反查",
        desc: "新建地点或点「补全名称」时，发出一个坐标，换回一个名字与归属。",
        tag: "按需",
        tone: "warm",
      },
      {
        title: "更新检查",
        desc: "读取 GitHub 上的版本清单；下载后先校验 SHA-256 与签名，再交给系统安装。",
        tag: "版本",
      },
      {
        title: "快捷通知",
        desc: "你主动点发送时，才把这一条位置发给自己的 Bark、ntfy 或自建接口。密钥不进备份。",
        tag: "你发起",
      },
    ],
  },
  tempo: {
    kicker: "采样档位",
    titleLine1: "省电不是少记，",
    titleLine2: "是知道什么时候该记。",
    lead: "采样间隔跟着平均速度走：走得快就多记几个点，停下来就慢慢等。切到不同档位，下面这张节拍表会立刻告诉你「每多久记一个点」。这里先用默认三档演示；在 App 里三档都可以改间隔，也能新建自己的模式。",
    groupLabel: "选择采样档位",
    tiers: [
      {
        key: "saver",
        button: "省电",
        label: "省电档",
        note: "默认档位。连续静止 60 分钟进入休眠，之后 1 小时一个点；在已知地点里只要 15 分钟。",
        rows: [
          { label: "驾车", stepMin: 1, duration: "1 分钟" },
          { label: "步行", stepMin: 2, duration: "2 分钟" },
          { label: "静止", stepMin: 10, duration: "10 分钟" },
        ],
      },
      {
        key: "balanced",
        button: "平衡",
        label: "平衡档",
        note: "静止 5 分钟一个点。适合白天走走停停、又不想太费电的日子。",
        rows: [
          { label: "驾车", stepMin: 1, duration: "1 分钟" },
          { label: "步行", stepMin: 1, duration: "1 分钟" },
          { label: "静止", stepMin: 5, duration: "5 分钟" },
        ],
      },
      {
        key: "high",
        button: "高精度",
        label: "高精度档",
        note: "驾车和步行都缩到 30 秒，静止 2 分钟。路线更细，耗电也更高。",
        rows: [
          { label: "驾车", stepMin: 0.5, duration: "30 秒" },
          { label: "步行", stepMin: 0.5, duration: "30 秒" },
          { label: "静止", stepMin: 2, duration: "2 分钟" },
        ],
      },
    ],
    ticks: [
      "连上 WiFi 就整体停放：注销定位、停掉运动传感器，断开后再探一次是不是真出门了。",
      "静止够久进入休眠，靠显著运动传感器唤醒并立刻补一个点，不用一直转 GPS。",
      "精度超过 200 米的点直接丢掉，不让漂移把一条假路线画到地图上。",
    ],
    instrumentHead: "每多久记一个点",
    instrumentFootLeft: "静止 60 分钟进入休眠 · 之后 1 小时一个点",
    instrumentFootRight: "在已知地点内 15 分钟即可休眠",
  },
  review: {
    kicker: "回看",
    titleLine1: "走得久了，",
    titleLine2: "日子会自己长出年轮。",
    lead: "不是冷冰冰的流水账。总览页把全部时间、某一年、某个季度或最近 90 天的路，摊开成一眼能看懂的样子。",
    ring: {
      year: "2026",
      dayUnit: " 天",
      subLabel: (km) => `有记录 · ${km} km`,
      caption: (days, km) =>
        `年轮示意：${days} 天有记录、约 ${km} 公里；一天一柱，由外向内是从早到晚，柱长按当天采样点数的平方根分级。`,
      aria: (days, km) =>
        `年轮示意：${days} 天有记录，约 ${km} 公里；一天一柱，由外向内是从早到晚，柱长按当天采样点数的平方根分级。`,
    },
    items: [
      {
        title: "年轮",
        desc: "一年一圈，一天一柱；只有一年数据时自动换成月度弧，不足 30 天就不硬画环。",
      },
      {
        title: "里程趋势",
        desc: "跨月、跨年看走了多少，没记录的日子留白，不补零也不猜。",
      },
      {
        title: "常去地点",
        desc: "停留超过 8 分钟自动聚成地点，可重命名、合并，或标成「家」「公司」。",
      },
      {
        title: "到访城市",
        desc: "省、市、县三层折叠；只算真的有停留的地方，不把途经算成到访。",
      },
      {
        title: "出行时段",
        desc: "读原始点画出 24 小时分布，一眼看出自己一天里几点最常在路上。",
      },
    ],
  },
  data: {
    kicker: "数据与网页版",
    titleLine1: "想带走，",
    titleLine2: "随时带走。",
    lead: "数据放在一个普通文件夹里，就是你的。换机、丢了手机、或者哪天不想用了，都有路可退。",
    cardTitle: "导出 · 备份 · 恢复",
    rows: [
      {
        k: "导出",
        v: "GeoJSON / GPX，全部、最近 7 天、本月或自选范围；坐标导出时转回 WGS-84。",
      },
      {
        k: "备份",
        v: "手动完整 zip；或按每天、每 3 天、每周、每两周自动写进你选的文件夹，只留最近几份。",
      },
      {
        k: "导入",
        v: "同格式文件直接合并入当天，写在一个事务里，中途失败不会留半截数据。",
      },
      {
        k: "恢复",
        v: "换机后从备份 zip 原样恢复数据库与设置；备份文件夹用系统级授权，应用卸载后文件仍在。",
      },
    ],
    browser: {
      url: "web.daytrail.hmilyld.com",
      dropTitle: "把手机导出的备份 zip 拖进来",
      dropSub: "文件只在你的浏览器里打开，不会上传",
      chips: ["路线回放", "整段叠图", "按地点统计", "离线可用"],
      aria: "行迹网页版示意：在浏览器里拖入手机导出的备份文件，即可回放路线、叠图与按地点统计",
    },
    microBefore:
      "手机负责随手记，电脑负责回头看。网页版没有账号、没有登录，也没有「上传」这个动作——服务器只负责把网页发下来。地址：",
    microUrl: "web.daytrail.hmilyld.com",
    microAfter: "。",
  },
  more: {
    kicker: "给长期记录准备的细节",
    title: "不只是一个会画线的地图。",
    items: [
      {
        title: "行程归并",
        desc: "连续多日的出行自动并成一段行程，跨天也接得上，配多日地图与每日摘要。",
      },
      {
        title: "地点与「家」「公司」",
        desc: "停留自动聚类成地点，可改名、合并、补全名称；标成家或公司后，推送里的距离与到达时间才算得出来。",
      },
      {
        title: "手动微调显示",
        desc: "拖动顶点、加点、删点，只改地图上画出来的那条线；原始点、里程统计与导出都不动。",
      },
      {
        title: "快捷报平安",
        desc: "一键把位置、到家距离、预计到达与地图链接推到自己的 Bark、ntfy 或自建接口；通道配置与密钥不进备份。",
      },
      {
        title: "诊断日志",
        desc: "只记状态变化，不含坐标；保留最近 7 天，可导出排查「为什么今天没有点」。",
      },
      {
        title: "干净的更新",
        desc: "从 GitHub 读取版本清单，下载后先校验 SHA-256 与签名，再交给系统安装器。",
      },
    ],
  },
  get: {
    kicker: "获取与编译",
    titleLine1: "最推荐的方式，",
    titleLine2: "是编译一份自己的。",
    paragraph:
      "直接安装别人打好的包，所有人会共用同一把高德 Key——调用量叠加后会限流，甚至开始收费。自己编译只多几步，换来一把只属于你的 Key，还能顺手改掉名字和颜色。",
    primary: "从 GitHub 获取",
    secondary: "编译指南",
    fine: (version) => `Android 12 及以上 · ${version} · MIT 许可 · 源码在 GitHub`,
    steps: [
      {
        title: "一键向导",
        desc: "Windows 或 macOS 双击运行：改应用名、生成自己的包名与 release 签名，打印高德控制台要填的卡片，再编译出 APK。",
      },
      {
        title: "AI 口令",
        desc: "复制一段提示词交给能操作电脑的 AI；不需要 GitHub 账号，也不用看懂命令。",
      },
      {
        title: "手动 Gradle",
        desc: "熟悉构建的话，跟着文档改包名、生成签名、配置高德 Key，再运行校验脚本。",
      },
    ],
  },
};
