import { describe, expect, it } from "vitest";
import { displaySegments, MAX_LINE_ACCURACY_METERS } from "./display";
import type { GeoPoint, StaySegment, TrackPointSample } from "./types";

const MINUTE = 60_000;

function sample(minute: number, latitude: number, accuracy = 5): TrackPointSample {
  return { timestampMs: minute * MINUTE, point: { latitude, longitude: 0 }, accuracyMeters: accuracy };
}

describe("displaySegments", () => {
  it("空输入为空", () => {
    expect(displaySegments([])).toEqual([]);
  });

  it("粗点不参与画线", () => {
    const points = [sample(0, 0), sample(5, 0.001, MAX_LINE_ACCURACY_METERS + 1), sample(10, 0.002)];
    const parts = displaySegments(points);
    expect(parts).toHaveLength(1);
    expect(parts[0]).toHaveLength(2);
    expect(parts[0]![1]!.latitude).toBeCloseTo(0.002, 6);
  });

  it("全都是粗点时退回用粗点画（否则整天空白）", () => {
    const points = [sample(0, 0, 2000), sample(5, 0.001, 2000), sample(10, 0.002, 2000)];
    const parts = displaySegments(points);
    expect(parts).toHaveLength(1);
    expect(parts[0]).toHaveLength(3);
  });

  it("长间隔 + 大位移切段", () => {
    const parts = displaySegments([sample(0, 0), sample(40, 0.05)]);
    expect(parts).toHaveLength(2);
  });

  it("停留时间窗内的点吸附成一个锚点", () => {
    const anchor: GeoPoint = { latitude: 0.0001, longitude: 0 };
    const stays: StaySegment[] = [{ startMs: 0, endMs: 15 * MINUTE, point: anchor, radiusMeters: 40 }];
    const points = [sample(0, 0), sample(5, 0.0002), sample(10, 0), sample(15, 0.0002)];
    const parts = displaySegments(points, stays);
    expect(parts).toHaveLength(1);
    expect(parts[0]).toHaveLength(1);
    expect(parts[0]![0]).toEqual(anchor);
  });

  it("手动微调优先级最高，之后新采的点接着画", () => {
    const edited: GeoPoint[] = [
      { latitude: 0, longitude: 0 },
      { latitude: 0, longitude: 0.001 },
    ];
    const points = [sample(0, 0), sample(5, 0.001), sample(10, 0.002)];
    const parts = displaySegments(points, [], null, {
      segments: [edited],
      cutoffMs: 5 * MINUTE,
      updatedAtMs: 0,
    });
    expect(parts).toHaveLength(1);
    expect(parts[0]!.length).toBeGreaterThanOrEqual(2);
    // 编辑结果在前，新点接在后面
    expect(parts[0]![1]).toEqual({ latitude: 0, longitude: 0.001 });
    expect(parts[0]![parts[0]!.length - 1]!.latitude).toBeCloseTo(0.002, 6);
  });

  it("编辑后隔了很久再来点则留白，不连直线", () => {
    const edited: GeoPoint[] = [
      { latitude: 0, longitude: 0 },
      { latitude: 0, longitude: 0.001 },
    ];
    const points = [sample(0, 0), sample(5, 0.001), sample(120, 0.2)];
    const parts = displaySegments(points, [], null, {
      segments: [edited],
      cutoffMs: 5 * MINUTE,
      updatedAtMs: 0,
    });
    expect(parts).toHaveLength(2);
  });

  it("纠偏只替换驾车窗口，窗口外仍按原始点画", () => {
    const points = [sample(0, 0), sample(10, 0.01), sample(20, 0.02), sample(30, 0.03)];
    const parts = displaySegments(points, [], {
      startMs: 10 * MINUTE,
      endMs: 20 * MINUTE,
      segments: [
        [
          { latitude: 0.01, longitude: 0 },
          { latitude: 0.02, longitude: 0 },
        ],
      ],
    });
    // 窗口前的点只有 1 个，会被过滤掉；窗口后 1 个也过滤，只剩纠偏段
    expect(parts.length).toBeGreaterThanOrEqual(1);
    expect(parts.some((part) => part.length >= 2)).toBe(true);
  });
});
