import enOverrides from "../data/changelog.en.json";
import zhSnapshot from "../data/generated/changelog.zh.json";
import type { Locale } from "./site";

export interface ChangelogSection {
  title: string;
  items: string[];
}

export interface ChangelogRelease {
  version: string;
  date: string;
  summary: string[];
  sections: ChangelogSection[];
}

export interface DisplayRelease extends ChangelogRelease {
  /** 英文页里尚未翻译、回退为中文原文的旧版本 */
  translated: boolean;
}

interface EnOverride {
  summary?: string[];
  sections?: ChangelogSection[];
}

const zhReleases = zhSnapshot as ChangelogRelease[];
const enMap = enOverrides as Record<string, EnOverride>;

export function getChangelog(locale: Locale): DisplayRelease[] {
  if (locale === "zh") {
    return zhReleases.map((release) => ({ ...release, translated: true }));
  }
  return zhReleases.map((release) => {
    const override = enMap[release.version];
    if (!override) return { ...release, translated: false };
    return {
      version: release.version,
      date: release.date,
      summary: override.summary ?? [],
      sections: override.sections ?? [],
      translated: true,
    };
  });
}
