import { describe, expect, it } from "vitest";
import { buildTimeline, indexAt, positionAt, toKmh, trailUpTo, type PlaybackDay } from "./playback";

function at(hour: number, minute: number): number {
  return new Date(2026, 10, 30, hour, minute).getTime();
}

/** 0.001 度纬度约 111 米。 */
const STEP = 0.001;

function day(dayKey: string, points: { t: number; lat: number }[]): PlaybackDay {
  return {
    dayKey,
    samples: points.map((point) => [point.t, point.lat, 121.47] as const),
  };
}

const TODAY = day("2026-11-30", [
  { t: at(8, 0), lat: 31.23 },
  { t: at(8, 10), lat: 31.23 + STEP },
  { t: at(8, 20), lat: 31.23 + STEP * 2 },
]);

describe("buildTimeline", () => {
  it("按时间排序并计算累计里程", () => {
    const timeline = buildTimeline([TODAY]);
    expect(timeline.samples).toHaveLength(3);
    expect(timeline.cumulative[0]).toBe(0);
    // 两段各约 111 米
    expect(timeline.cumulative[2]).toBeGreaterThan(210);
    expect(timeline.cumulative[2]).toBeLessThan(230);
  });

  it("起始与结束时间", () => {
    const timeline = buildTimeline([TODAY]);
    expect(timeline.startMs).toBe(at(8, 0));
    expect(timeline.endMs).toBe(at(8, 20));
  });

  it("跨天合并后仍然按时间升序", () => {
    const yesterday = day("2026-11-29", [{ t: at(23, 50), lat: 31.2 }]);
    const timeline = buildTimeline([TODAY, yesterday]);
    for (let index = 1; index < timeline.samples.length; index += 1) {
      expect(timeline.samples[index]![0]).toBeGreaterThanOrEqual(timeline.samples[index - 1]![0]);
    }
  });

  it("按本地小时过滤：只看早高峰", () => {
    const evening = day("2026-11-30", [{ t: at(18, 30), lat: 31.25 }]);
    const timeline = buildTimeline([TODAY, evening], 7, 10);
    expect(timeline.samples).toHaveLength(3);
    expect(timeline.endMs).toBe(at(8, 20));
  });

  it("缺失段不计入里程", () => {
    const timeline = buildTimeline([
      day("2026-11-30", [
        { t: at(8, 0), lat: 31.23 },
        { t: at(15, 0), lat: 31.30 }, // 7 小时后出现在 8 公里外
      ]),
    ]);
    expect(timeline.gaps[0]).toBe(true);
    expect(timeline.cumulative[1]).toBe(0);
  });

  it("空输入返回空时间轴", () => {
    const timeline = buildTimeline([]);
    expect(timeline.samples).toHaveLength(0);
    expect(timeline.startMs).toBe(0);
    expect(positionAt(timeline, 0)).toBeNull();
  });

  it("原地不动的段被标记为空转（用来快进）", () => {
    // 0.00005 度约 5.5 米，小于 8 米阈值
    const timeline = buildTimeline([day("2026-11-30", [{ t: at(8, 0), lat: 31.23 }, { t: at(8, 10), lat: 31.23005 }])]);
    expect(timeline.deadAir[0]).toBe(true);
  });

  it("正常移动的段不算空转", () => {
    const timeline = buildTimeline([day("2026-11-30", [{ t: at(8, 0), lat: 31.23 }, { t: at(8, 10), lat: 31.231 }])]);
    expect(timeline.deadAir[0]).toBe(false);
  });

  it("数据缺失段也算空转：回放时小人会停在那儿，不快进就是几分钟的静止画面", () => {
    const timeline = buildTimeline([
      day("2026-11-30", [{ t: at(8, 0), lat: 31.23 }, { t: at(15, 0), lat: 31.23005 }]),
    ]);
    expect(timeline.gaps[0]).toBe(true);
    expect(timeline.deadAir[0]).toBe(true);
  });
});

describe("indexAt", () => {
  const { samples } = buildTimeline([TODAY]);

  it("边界与中间", () => {
    expect(indexAt(samples, at(8, 0))).toBe(0);
    expect(indexAt(samples, at(8, 5))).toBe(0);
    expect(indexAt(samples, at(8, 10))).toBe(1);
    expect(indexAt(samples, at(9, 0))).toBe(2);
  });
});

describe("positionAt", () => {
  const timeline = buildTimeline([TODAY]);

  it("段内按时间线性插值", () => {
    const position = positionAt(timeline, at(8, 5))!;
    expect(position.point.latitude).toBeCloseTo(31.23 + STEP / 2, 6);
    expect(position.index).toBe(0);
    expect(position.inGap).toBe(false);
  });

  it("速度按段计算（约 111 米 / 10 分钟 = 0.67 km/h）", () => {
    const position = positionAt(timeline, at(8, 5))!;
    expect(toKmh(position.speedMps)).toBeGreaterThan(0.5);
    expect(toKmh(position.speedMps)).toBeLessThan(1);
  });

  it("累进里程随播放头增长", () => {
    const early = positionAt(timeline, at(8, 5))!;
    const late = positionAt(timeline, at(8, 15))!;
    expect(late.distanceMeters).toBeGreaterThan(early.distanceMeters);
  });

  it("缺失段内直接落在下一个点上，不横穿", () => {
    const gapTimeline = buildTimeline([
      day("2026-11-30", [
        { t: at(8, 0), lat: 31.23 },
        { t: at(15, 0), lat: 31.30 },
      ]),
    ]);
    const position = positionAt(gapTimeline, at(10, 0))!;
    expect(position.inGap).toBe(true);
    expect(position.point.latitude).toBeCloseTo(31.3, 6);
    expect(position.speedMps).toBe(0);
  });

  it("末尾之后停在最后一个点", () => {
    const position = positionAt(timeline, at(23, 0))!;
    expect(position.point.latitude).toBeCloseTo(31.23 + STEP * 2, 6);
    expect(position.speedMps).toBe(0);
  });
});

describe("trailUpTo", () => {
  it("只画到当前点，且首尾相接", () => {
    const timeline = buildTimeline([TODAY]);
    expect(trailUpTo(timeline, 1)).toHaveLength(1);
    expect(trailUpTo(timeline, 1)[0]).toHaveLength(2);
  });

  it("缺失处断开", () => {
    const timeline = buildTimeline([
      day("2026-11-30", [
        { t: at(8, 0), lat: 31.23 },
        { t: at(8, 5), lat: 31.231 },
        { t: at(15, 0), lat: 31.30 },
        { t: at(15, 5), lat: 31.301 },
      ]),
    ]);
    const parts = trailUpTo(timeline, 3);
    expect(parts).toHaveLength(2);
  });

  it("fromIndex 只取末尾一段（长区间不必每帧从头描）", () => {
    const timeline = buildTimeline([TODAY]);
    expect(trailUpTo(timeline, 2, 1)).toEqual([
      [
        { latitude: 31.23 + STEP, longitude: 121.47 },
        { latitude: 31.23 + STEP * 2, longitude: 121.47 },
      ],
    ]);
  });
});
