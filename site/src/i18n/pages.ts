import type { Locale } from "../lib/site";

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

export const changelogPageCopy: Record<Locale, ChangelogPageCopy> = {
  zh: {
    metaTitle: "更新日志 — 行迹 DayTrail",
    metaDescription: "行迹各版本的更新日志：新增、改进、修复与说明。",
    kicker: "更新日志",
    title: "每一次发布，都写清楚改了什么。",
    lead: "版本号遵循语义化版本；本页由仓库根目录的 CHANGELOG.md 生成，与每个 Release 的说明保持一致。",
    latest: "最新",
    viewRelease: "查看该版本发布",
    untranslatedTag: "",
    untranslatedNote: "",
  },
  en: {
    metaTitle: "Changelog — DayTrail",
    metaDescription: "DayTrail release notes: what was added, improved, fixed and noted in every version.",
    kicker: "Changelog",
    title: "Every release, with the changes written out.",
    lead: "Version numbers follow Semantic Versioning. This page is generated from CHANGELOG.md in the repository, the same notes attached to each release.",
    latest: "Latest",
    viewRelease: "View release",
    untranslatedTag: "Chinese original",
    untranslatedNote:
      "Recent releases are translated first. Older entries below stay in the original Chinese and are marked until translated.",
  },
};

export interface NotFoundCopy {
  metaTitle: string;
  kicker: string;
  title: string;
  body: string;
  homeCta: string;
  viewerCta: string;
}

export const notFoundCopy: Record<Locale, NotFoundCopy> = {
  zh: {
    metaTitle: "页面不存在 — 行迹 DayTrail",
    kicker: "404 · 走岔了",
    title: "这条路走到头了。",
    body: "这个页面不存在，可能是地址拼错了，或者它已经搬走了。",
    homeCta: "返回首页",
    viewerCta: "打开网页版",
  },
  en: {
    metaTitle: "Page not found — DayTrail",
    kicker: "404 · Off the trail",
    title: "This trail ends here.",
    body: "The page does not exist. It may have been mistyped, or it moved somewhere else.",
    homeCta: "Go to the home page",
    viewerCta: "Open the web viewer",
  },
};
