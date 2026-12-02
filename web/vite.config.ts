import { createReadStream } from "node:fs";
import { fileURLToPath } from "node:url";
import { defineConfig } from "vitest/config";
import react from "@vitejs/plugin-react";
import type { Plugin } from "vite";

/**
 * 仅在开发服务器上暴露示例备份。
 *
 * 用途：没有真机数据时验证整条链路（解包 → wasm 读库 → 领域管线 → 渲染）。
 * 用 `apply: "serve"` 钉死在 dev，构建产物里不存在这条路由，
 * 示例文件也就不会随站点发布出去。
 */
function demoFixture(): Plugin {
  const files: Record<string, string> = {
    "/__demo/sample-backup.zip": fileURLToPath(
      new URL("./fixtures/sample-backup.zip", import.meta.url),
    ),
    // 零记录备份：验证"导入了但一天数据都没有"的空状态
    "/__demo/empty-backup.zip": fileURLToPath(
      new URL("./fixtures/empty-backup.zip", import.meta.url),
    ),
  };

  return {
    name: "daytrail-demo-fixture",
    apply: "serve",
    configureServer(server) {
      server.middlewares.use((request, response, next) => {
        const file = files[request.url ?? ""];
        if (!file) {
          next();
          return;
        }
        response.setHeader("Content-Type", "application/zip");
        createReadStream(file).pipe(response);
      });
    },
  };
}

// base 用相对路径：站点可以被放到任意子目录（GitHub Pages / 对象存储 / 本地 nginx），
// 不用为部署位置改构建。
export default defineConfig({
  base: "./",
  plugins: [react(), demoFixture()],
  worker: {
    format: "es",
  },
  build: {
    target: "es2022",
    // sqlite3.wasm 是运行时按 URL 取的，不要被当成普通静态资源改名。
    assetsInlineLimit: 0,
  },
  test: {
    include: ["src/**/*.test.ts"],
    environment: "node",
  },
});
