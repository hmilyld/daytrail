import type { Locale } from "../lib/site";
import { landingEn } from "./locales/landing.en.ts";
import { landingZh } from "./locales/landing.zh.ts";
import type { LandingCopy } from "./types";

export type { LandingCopy } from "./types";

export const landingCopy: Record<Locale, LandingCopy> = { zh: landingZh, en: landingEn };
