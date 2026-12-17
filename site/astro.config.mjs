import { defineConfig } from "astro/config";
import sitemap from "@astrojs/sitemap";
import tailwindcss from "@tailwindcss/vite";

// 介绍站与备份查看器是两个独立站点：本站只发布 site/ 的构建产物。
export default defineConfig({
  site: "https://daytrail.hmilyld.com",
  // 与 vercel.json 的 `trailingSlash: true` 对齐：链接、canonical、hreflang 与 sitemap 统一带尾斜杠。
  trailingSlash: "always",
  i18n: {
    defaultLocale: "zh",
    locales: ["zh", "en"],
    routing: { prefixDefaultLocale: false },
  },
  integrations: [
    sitemap({
      i18n: {
        defaultLocale: "zh",
        locales: { zh: "zh-CN", en: "en" },
      },
      filter: (page) => !page.includes("/404"),
    }),
  ],
  vite: {
    plugins: [tailwindcss()],
  },
});
