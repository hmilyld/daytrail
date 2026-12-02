import { describe, expect, it } from "vitest";
import { smooth } from "./smoother";
import type { TrackPointSample } from "./types";

function sample(latitude: number, longitude: number, accuracy: number): TrackPointSample {
  return { timestampMs: 0, point: { latitude, longitude }, accuracyMeters: accuracy };
}

describe("smooth", () => {
  it("少于三点原样返回", () => {
    const points = [sample(0, 0, 5), sample(1, 1, 500)];
    expect(smooth(points)).toEqual(points.map((point) => point.point));
  });

  it("只修精度明显更差的中间点", () => {
    const points = [sample(0, 0, 5), sample(0.01, 0, 500), sample(0, 0.001, 5)];
    const [first, middle, last] = smooth(points);
    expect(first).toEqual({ latitude: 0, longitude: 0 });
    expect(last).toEqual({ latitude: 0, longitude: 0.001 });
    // 权重 1/10、1/500、1/10：中间点被拉向两端，纬度明显小于 0.01
    expect(middle!.latitude).toBeLessThan(0.01);
    expect(middle!.latitude).toBeGreaterThan(0);
  });

  it("精度相同一律不动（否则拐角会被磨圆）", () => {
    const points = [sample(0, 0, 5), sample(0.01, 0.01, 5), sample(0, 0.02, 5)];
    expect(smooth(points)[1]).toEqual({ latitude: 0.01, longitude: 0.01 });
  });

  it("精度为 0 视为精确点，权重大但不发散", () => {
    const points = [sample(0, 0, 0), sample(0.02, 0, 0), sample(0, 0.001, 0)];
    const result = smooth(points);
    expect(Number.isFinite(result[1]!.latitude)).toBe(true);
    expect(result[1]).toEqual({ latitude: 0.02, longitude: 0 });
  });

  it("首尾点不动", () => {
    const points = [sample(0, 0, 900), sample(0.01, 0, 5), sample(0.02, 0, 900)];
    const result = smooth(points);
    expect(result[0]).toEqual({ latitude: 0, longitude: 0 });
    expect(result[2]).toEqual({ latitude: 0.02, longitude: 0 });
  });
});
