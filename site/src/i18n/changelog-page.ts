import type { Locale } from "../lib/site";
import type { ChangelogPageCopy } from "./types";

export type { ChangelogPageCopy } from "./types";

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
    metaDescription:
      "DayTrail release notes: what was added, improved, fixed and noted in every version.",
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
