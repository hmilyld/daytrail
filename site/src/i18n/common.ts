import type { Locale } from "../lib/site";
import type { FooterCopy, NavCopy } from "./types";

export type { FooterCopy, NavCopy } from "./types";

const YEAR = new Date().getFullYear();

export const navCopy: Record<Locale, NavCopy> = {
  zh: {
    home: "行迹 DayTrail 首页",
    privacy: "隐私",
    tempo: "采样",
    review: "回看",
    faq: "常见问题",
    changelog: "更新日志",
    web: "网页版",
    cta: "获取行迹",
    primaryLabel: "主导航",
    languageLabel: "切换语言",
    skipToContent: "跳到正文",
    zhLabel: "中文",
    enLabel: "EN",
  },
  en: {
    home: "DayTrail home",
    privacy: "Privacy",
    tempo: "Sampling",
    review: "Review",
    faq: "FAQ",
    changelog: "Changelog",
    web: "Web app",
    cta: "Get DayTrail",
    primaryLabel: "Primary navigation",
    languageLabel: "Switch language",
    skipToContent: "Skip to content",
    zhLabel: "中文",
    enLabel: "EN",
  },
};

export const footerCopy: Record<Locale, FooterCopy> = {
  zh: {
    tagline: "把路记下来，只记给自己。",
    navLabel: "页脚导航",
    links: {
      github: "GitHub 源码",
      releases: "版本发布",
      web: "网页版",
      privacy: "隐私政策",
      thirdParty: "第三方组件",
    },
    license: `© ${YEAR} 行迹 DayTrail · MIT License`,
    staticNote: "这个页面是静态的：仅加载自托管访问统计脚本，没有外部字体请求。",
  },
  en: {
    tagline: "Keep the road. Keep it to yourself.",
    navLabel: "Footer navigation",
    links: {
      github: "Source on GitHub",
      releases: "Releases",
      web: "Web viewer",
      privacy: "Privacy policy",
      thirdParty: "Third-party notices",
    },
    license: `© ${YEAR} DayTrail · MIT License`,
    staticNote: "This page is static: it loads only a self-hosted visit analytics script, with no external font requests.",
  },
};
