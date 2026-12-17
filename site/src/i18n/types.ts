/** 介绍站所有文案字典的类型；中文 / 英文数据文件都实现这些接口。 */
import type { TempoTier } from "../lib/tempo";

export interface NavCopy {
  home: string;
  privacy: string;
  tempo: string;
  review: string;
  faq: string;
  changelog: string;
  web: string;
  cta: string;
  primaryLabel: string;
  languageLabel: string;
  skipToContent: string;
  zhLabel: string;
  enLabel: string;
}

export interface FooterCopy {
  tagline: string;
  navLabel: string;
  links: {
    github: string;
    releases: string;
    web: string;
    privacy: string;
    thirdParty: string;
  };
  license: string;
  staticNote: string;
}

export interface LandingCopy {
  metaTitle: string;
  metaDescription: string;
  hero: {
    pill: string;
    titleLine1: string;
    titleLine2: string;
    lede: string;
    ctaPrimary: string;
    ctaSecondary: string;
    fine: (version: string) => string;
    phoneAria: string;
  };
  /** 分享图（OG image）用的摘要与标签，由 make-cards 脚本读取 */
  share: {
    ogSummary: string;
    ogTags: string[];
  };
  /** 首页「界面」横向图带：与 README 共用同一组重绘示意 PNG */
  screens: {
    kicker: string;
    title: string;
    lead: string;
    note: string;
    items: { id: string; label: string; alt: string }[];
  };
  phone: {
    time: string;
    net: string;
    title: string;
    date: string;
    recording: string;
    mapTag: string;
    mapAria: string;
    metrics: {
      distance: string;
      duration: string;
      stays: string;
    };
    tripsTitle: string;
    trips: { time: string; name: string; km: string }[];
    pause: string;
    stop: string;
  };
  facts: { title: string; sub: string }[];
  privacy: {
    kicker: string;
    titleLine1: string;
    titleLine2: string;
    p1: string;
    p2: string;
    rows: { title: string; desc: string; tag: string; tone?: "never" | "warm" }[];
  };
  tempo: {
    kicker: string;
    titleLine1: string;
    titleLine2: string;
    lead: string;
    groupLabel: string;
    tiers: TempoTier[];
    ticks: string[];
    instrumentHead: string;
    instrumentFootLeft: string;
    instrumentFootRight: string;
  };
  review: {
    kicker: string;
    titleLine1: string;
    titleLine2: string;
    lead: string;
    ring: {
      year: string;
      dayUnit: string;
      subLabel: (km: string) => string;
      caption: (days: number, km: string) => string;
      aria: (days: number, km: string) => string;
    };
    items: { title: string; desc: string }[];
  };
  data: {
    kicker: string;
    titleLine1: string;
    titleLine2: string;
    lead: string;
    cardTitle: string;
    rows: { k: string; v: string }[];
    browser: {
      url: string;
      dropTitle: string;
      dropSub: string;
      chips: string[];
      aria: string;
    };
    microBefore: string;
    microUrl: string;
    microAfter: string;
  };
  more: {
    kicker: string;
    title: string;
    items: { title: string; desc: string }[];
  };
  get: {
    kicker: string;
    titleLine1: string;
    titleLine2: string;
    paragraph: string;
    primary: string;
    secondary: string;
    fine: (version: string) => string;
    steps: { title: string; desc: string }[];
  };
}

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

export interface ChangelogPageCopy {
  metaTitle: string;
  metaDescription: string;
  kicker: string;
  title: string;
  lead: string;
  latest: string;
  viewRelease: string;
  /** 英文页里未翻译条目的小标签与整页说明 */
  untranslatedTag: string;
  untranslatedNote: string;
}

export interface NotFoundCopy {
  metaTitle: string;
  kicker: string;
  title: string;
  body: string;
  homeCta: string;
  viewerCta: string;
}
