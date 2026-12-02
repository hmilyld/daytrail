import { describe, expect, it } from "vitest";
import { segment } from "./segmenter";
import type { TrackPointSample } from "./types";

const MINUTE = 60_000;

function sample(minute: number, latitude: number, longitude = 0): TrackPointSample {
  return { timestampMs: minute * MINUTE, point: { latitude, longitude }, accuracyMeters: 10 };
}

describe("segment", () => {
  it("空输入为空", () => {
    expect(segment([])).toEqual([]);
  });

  it("时间够长且位移够大时切段", () => {
    // 0.03 度纬度约 3.3 公里，间隔 20 分钟
    const parts = segment([sample(0, 0), sample(20, 0.03)]);
    expect(parts).toHaveLength(2);
    expect(parts[0]).toHaveLength(1);
    expect(parts[1]).toHaveLength(1);
  });

  it("只隔 20 分钟但没走动，不切", () => {
    // 0.0005 度约 55 米
    expect(segment([sample(0, 0), sample(20, 0.0005)])).toHaveLength(1);
  });

  it("走了 3 公里但只隔 2 分钟，不切", () => {
    expect(segment([sample(0, 0), sample(2, 0.03)])).toHaveLength(1);
  });

  it("省电档的正常驾驶不该被切碎", () => {
    // 每隔 5 分钟、每段 3 公里：距离大但时间短，属于正常采样稀疏
    const samples = [sample(0, 0), sample(5, 0.03), sample(10, 0.06), sample(15, 0.09)];
    expect(segment(samples)).toHaveLength(1);
    expect(segment(samples)[0]).toHaveLength(4);
  });

  it("阈值可覆盖", () => {
    const parts = segment([sample(0, 0), sample(20, 0.03)], 60 * MINUTE);
    expect(parts).toHaveLength(1);
  });
});
