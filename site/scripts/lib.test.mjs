import assert from "node:assert/strict";
import test from "node:test";
import { renderInlineMarkdown } from "../src/lib/markdown.ts";
import { buildYearRing } from "../src/lib/yearRing.ts";

test("renderInlineMarkdown 转义 HTML，只渲染代码、加粗与 https 链接", () => {
  const html = renderInlineMarkdown(
    "统一 `PaperCard` 与 [文档](https://example.com/a?b=1) **重点** <script>alert(1)</script>",
  );
  assert.equal(
    html,
    '统一 <code>PaperCard</code> 与 <a href="https://example.com/a?b=1" rel="noopener noreferrer">文档</a> <strong>重点</strong> &lt;script&gt;alert(1)&lt;/script&gt;',
  );
  assert.ok(!renderInlineMarkdown("[x](javascript:alert(1))").includes("<a "));
  assert.ok(!renderInlineMarkdown("`<b>`").includes("<b>"));
});

test("buildYearRing 生成 365 根日柱且结果确定", () => {
  const ring = buildYearRing();
  const again = buildYearRing();
  assert.equal(ring.bars.length, 365);
  assert.equal(ring.bars.filter((bar) => bar.today).length, 1);
  assert.ok(ring.activeDays > 0 && ring.activeDays < 365);
  assert.ok(ring.km > 0);
  assert.deepEqual(ring, again);
  assert.ok(ring.bars.every((bar) => Number.isFinite(bar.x2) && Number.isFinite(bar.y2)));
});
