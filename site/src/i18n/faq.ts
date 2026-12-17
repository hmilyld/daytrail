import type { Locale } from "../lib/site";
import { faqEn } from "./locales/faq.en.ts";
import { faqZh } from "./locales/faq.zh.ts";
import type { FaqCopy } from "./types";

export type { FaqCopy } from "./types";

export const faqCopy: Record<Locale, FaqCopy> = { zh: faqZh, en: faqEn };
