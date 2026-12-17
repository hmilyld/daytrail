import type { Locale } from "../lib/site";
import type { NotFoundCopy } from "./types";

export type { NotFoundCopy } from "./types";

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
