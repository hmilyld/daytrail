import { describe, expect, it } from "vitest";
import { StayDetector } from "./stay";
import type { TimedPoint } from "./stay";

const MINUTE = 60_000;

function point(minute: number, latitude: number, longitude = 0): TimedPoint {
  return { timestampMs: minute * MINUTE, point: { latitude, longitude } };
}

const detector = new StayDetector();

describe("StayDetector", () => {
  it("少于两点为空", () => {
    expect(detector.detect([])).toEqual([]);
    expect(detector.detect([point(0, 0)])).toEqual([]);
  });

  it("8 分钟阈值：刚好到就成立", () => {
    const stays = detector.detect([point(0, 0), point(4, 0.0001), point(8, 0.0002)]);
    expect(stays).toHaveLength(1);
    expect(stays[0]!.startMs).toBe(0);
    expect(stays[0]!.endMs).toBe(8 * MINUTE);
  });

  it("不到 8 分钟不算停留（等红灯）", () => {
    expect(detector.detect([point(0, 0), point(2, 0.0001), point(5, 0.0002)])).toEqual([]);
  });

  it("单个漂移点不切断停留（退出迟滞）", () => {
    // 0.002 度约 222 米，远超 80 米半径；但只有孤零零一个点出圈
    const stays = detector.detect([
      point(0, 0),
      point(5, 0.0001),
      point(10, 0.0002),
      point(15, 0.002),
      point(20, 0.0003),
    ]);
    expect(stays).toHaveLength(1);
    expect(stays[0]!.endMs).toBe(20 * MINUTE);
  });

  it("连续两个点出圈才算离开", () => {
    const stays = detector.detect([
      point(0, 0),
      point(5, 0.0001),
      point(10, 0.0002),
      point(15, 0.002),
      point(20, 0.003),
      point(25, 0.0003),
    ]);
    expect(stays).toHaveLength(1);
    expect(stays[0]!.endMs).toBe(10 * MINUTE);
  });

  it("停留点取圈内质心", () => {
    const stays = detector.detect([point(0, 0), point(5, 0.0002), point(10, 0.0004)]);
    expect(stays[0]!.point.latitude).toBeCloseTo(0.0002, 8);
  });

  it("两段真实往返会被切成两个停留", () => {
    // 0–10 分钟在家，10–15 分钟到了 1.5 km 外（真实移动，不是漂移）
    const stays = detector.detect([
      point(0, 0),
      point(5, 0),
      point(10, 0),
      point(12, 0.014),
      point(15, 0.014),
      point(18, 0.014),
      point(21, 0.014),
      point(24, 0.014),
    ]);
    expect(stays.length).toBeGreaterThanOrEqual(2);
  });

  it("半径可调：10 米半径下 55 米的漂移就算离开", () => {
    // 0.0005 度约 55 米。宽半径(80m)全都算圈内；紧半径(10m)下连续两点出圈即结束
    const points = [point(0, 0), point(5, 0), point(10, 0.0005), point(15, 0.0005), point(20, 0)];
    expect(new StayDetector(80, 8 * MINUTE, 2).detect(points)).toHaveLength(1);
    expect(new StayDetector(10, 8 * MINUTE, 2).detect(points)).toEqual([]);
  });
});
