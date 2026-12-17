import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import test from "node:test";
import { buildVercelConfig, scriptHashesFromHtml } from "../scripts/sync-headers.mjs";

const sha256 = (value) =>
  `sha256-${createHash("sha256").update(value, "utf8").digest("base64")}`;

test("scriptHashesFromHtml 只哈希非空内联脚本", () => {
  const inline = "console.log(1)";
  const json = '{"a":1}';
  const html =
    `<script src="/a.js"></script>` +
    `<script type="module">${inline}</script>` +
    `<script type="application/json">${json}</script>` +
    `<script></script>`;
  assert.deepEqual(scriptHashesFromHtml(html), [sha256(inline), sha256(json)].sort());
});

test("buildVercelConfig 写入严格 CSP、安全头、尾斜杠与静态缓存", () => {
  const config = buildVercelConfig(["sha256-abc", "sha256-def"]);
  assert.equal(config.trailingSlash, true);

  const globalRule = config.headers.find((rule) => rule.source === "/(.*)");
  const keys = globalRule.headers.map((header) => header.key);
  for (const required of [
    "X-Content-Type-Options",
    "Referrer-Policy",
    "X-Frame-Options",
    "Permissions-Policy",
    "Content-Security-Policy",
  ]) {
    assert.ok(keys.includes(required), `缺少 ${required}`);
  }

  const csp = globalRule.headers.find((header) => header.key === "Content-Security-Policy").value;
  assert.match(
    csp,
    /script-src 'self' https:\/\/stat\.hmilyld\.com 'sha256-abc' 'sha256-def'; font-src 'self'/,
  );
  assert.match(csp, /connect-src 'self' https:\/\/stat\.hmilyld\.com$/);
  assert.doesNotMatch(csp.match(/script-src ([^;]+)/)?.[1] ?? "", /unsafe-inline/);

  const cacheRule = config.headers.find((rule) => rule.source === "/_astro/(.*)");
  assert.equal(cacheRule.headers[0].value, "public, max-age=31536000, immutable");
});
