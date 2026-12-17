import assert from "node:assert/strict";
import test from "node:test";
import { dotPositions, TEMPO_RAIL_MINUTES, TEMPO_TICKS } from "../src/lib/tempo.ts";

test("dotPositions 覆盖 0–10 分钟轨道并随步长递增", () => {
  assert.equal(TEMPO_RAIL_MINUTES, 10);
  assert.deepEqual([...TEMPO_TICKS], [10, 20, 50]);
  assert.deepEqual(dotPositions(10), [0, 100]);
  assert.equal(dotPositions(2).length, 6);
  assert.equal(dotPositions(1).length, 11);
  assert.equal(dotPositions(0.5).length, 21);

  for (const step of [0.5, 1, 2, 5, 10]) {
    const positions = dotPositions(step);
    assert.equal(positions[0], 0);
    assert.equal(positions.at(-1), 100);
    for (let index = 1; index < positions.length; index++) {
      assert.ok(positions[index] > positions[index - 1]);
    }
  }
});
