import assert from "node:assert/strict";
import test from "node:test";
import { buildYearRing } from "../src/lib/yearRing.ts";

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
