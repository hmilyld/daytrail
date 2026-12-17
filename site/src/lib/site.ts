import versionData from "../data/app-version.json";

export type Locale = "zh" | "en";
export type PageKey = "home" | "faq" | "changelog";

export const LOCALES: readonly Locale[] = ["zh", "en"] as const;

export const SITE_URL = "https://daytrail.hmilyld.com";
export const WEB_URL = "https://web.daytrail.hmilyld.com/";
export const GITHUB_URL = "https://github.com/hmilyld/daytrail";
export const RELEASES_URL = `${GITHUB_URL}/releases`;
export const BUILD_GUIDE_URL = `${GITHUB_URL}/blob/main/docs/build-your-own.md`;
export const PRIVACY_URL = `${GITHUB_URL}/blob/main/docs/privacy-policy.md`;
export const THIRD_PARTY_URL = `${GITHUB_URL}/blob/main/THIRD_PARTY_NOTICES.md`;
export const SECURITY_URL = `${GITHUB_URL}/security/advisories/new`;
export const ISSUES_URL = `${GITHUB_URL}/issues`;

export const APP_VERSION: string = versionData.version;

export const HTML_LANG: Record<Locale, string> = { zh: "zh-CN", en: "en" };
export const OG_LOCALE: Record<Locale, string> = { zh: "zh_CN", en: "en_US" };

const PAGE_PATHS: Record<PageKey, string> = {
  home: "/",
  faq: "/faq/",
  changelog: "/changelog/",
};

/** 中文是默认语言不带前缀；英文页面统一挂在 /en/ 下。 */
export function localizePath(locale: Locale, path: string): string {
  if (locale === "zh") return path;
  return path === "/" ? "/en/" : `/en${path}`;
}

export function pagePath(locale: Locale, page: PageKey): string {
  return localizePath(locale, PAGE_PATHS[page]);
}

export function otherLocale(locale: Locale): Locale {
  return locale === "zh" ? "en" : "zh";
}

export function absoluteUrl(path: string): string {
  return new URL(path, SITE_URL).toString();
}

export function releaseTagUrl(version: string): string {
  return `${RELEASES_URL}/tag/v${version}`;
}
