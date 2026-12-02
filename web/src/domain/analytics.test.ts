import { describe, expect, it } from "vitest";
import {
  buildHeatCells,
  dailySeries,
  decimate,
  hourBuckets,
  hourWeekdayMatrix,
  placeStats,
  presetRange,
  rangeLengthDays,
  totalsOf,
  weekdayBuckets,
} from "./analytics";
import type { DaySummary, Place, StayRecord, TrackPointSample } from "./types";

const MINUTE = 60_000;

function sample(hour: number, minute: number, latitude: number, accuracy = 6): TrackPointSample {
  const timestampMs = new Date(2026, 10, 30, hour, minute).getTime();
  return { timestampMs, point: { latitude, longitude: 121.47 }, accuracyMeters: accuracy };
}

describe("presetRange", () => {
  it("7 天包含起点，共 7 个日历天", () => {
    const range = presetRange("7d", "2026-11-30");
    expect(range).toEqual({ from: "2026-11-24", to: "2026-11-30" });
    expect(rangeLengthDays(range)).toBe(7);
  });

  it("跨月正确回退", () => {
    expect(presetRange("30d", "2026-11-05").from).toBe("2026-10-07");
    expect(presetRange("90d", "2026-11-30").from).toBe("2026-09-02");
  });

  it("全部从最早开始", () => {
    expect(presetRange("all", "2026-11-30").from).toBe("0000-01-01");
  });
});

describe("totalsOf", () => {
  it("累加里程与时长，缺失单独统计", () => {
    const days: DaySummary[] = [
      { dateKey: "2026-11-29", distanceMeters: 5000, movingMillis: 1000, stoppedMillis: 2000, pointCount: 10, startedAt: 1, endedAt: 2, tripId: null },
      { dateKey: "2026-11-30", distanceMeters: 3000, movingMillis: 500, stoppedMillis: 700, pointCount: 20, startedAt: 1, endedAt: 2, tripId: null },
    ];
    const totals = totalsOf(days, [{ startMs: 0, endMs: 3_600_000, reason: "no_data" }], {
      from: "2026-11-24",
      to: "2026-11-30",
    });
    expect(totals.distanceMeters).toBe(8000);
    expect(totals.movingMillis).toBe(1500);
    expect(totals.pointCount).toBe(30);
    expect(totals.recordedDays).toBe(2);
    expect(totals.calendarDays).toBe(7);
    expect(totals.gapMillis).toBe(3_600_000);
    expect(totals.gapCount).toBe(1);
  });
});

describe("buildHeatCells", () => {
  it("相近的点落进同一个格子", () => {
    // 0.0005 度纬度约 55 米，远小于 200 米格子
    const cells = buildHeatCells(
      [
        { latitude: 31.23, longitude: 121.47 },
        { latitude: 31.2305, longitude: 121.47 },
      ],
      200,
    );
    expect(cells).toHaveLength(1);
    expect(cells[0]!.count).toBe(2);
  });

  it("一公里外的点落在另一个格子", () => {
    const cells = buildHeatCells(
      [
        { latitude: 31.23, longitude: 121.47 },
        { latitude: 31.24, longitude: 121.47 },
      ],
      200,
    );
    expect(cells).toHaveLength(2);
  });

  it("按计数降序，便于取出「去得最多的几个地方」", () => {
    const points = [
      ...Array.from({ length: 5 }, () => ({ latitude: 31.23, longitude: 121.47 })),
      ...Array.from({ length: 2 }, () => ({ latitude: 31.28, longitude: 121.51 })),
    ];
    const cells = buildHeatCells(points, 200);
    expect(cells[0]!.count).toBe(5);
    expect(cells[1]!.count).toBe(2);
  });

  it("空输入返回空", () => {
    expect(buildHeatCells([])).toEqual([]);
  });
});

describe("hourBuckets", () => {
  it("按小时累计移动时长，而不是点数", () => {
    // 08:00 → 08:20，每 10 分钟移动约 1.1 公里（速度 > 0.5 m/s）
    const points = [sample(8, 0, 31.23), sample(8, 10, 31.24), sample(8, 20, 31.25)];
    const buckets = hourBuckets(points);
    expect(buckets).toHaveLength(24);
    expect(buckets[8]!.movingMillis).toBe(20 * MINUTE);
    expect(buckets[8]!.pointCount).toBe(3);
    expect(buckets[9]!.movingMillis).toBe(0);
  });

  it("静止的点不计入移动时长", () => {
    const points = [sample(9, 0, 31.23), sample(9, 10, 31.23001), sample(9, 20, 31.23002)];
    expect(hourBuckets(points)[9]!.movingMillis).toBe(0);
  });

  it("跨天不串味", () => {
    const first = sample(23, 50, 31.23);
    const second: TrackPointSample = {
      timestampMs: new Date(2026, 11, 1, 0, 10).getTime(),
      point: { latitude: 31.25, longitude: 121.47 },
      accuracyMeters: 6,
    };
    expect(hourBuckets([first, second])[23]!.movingMillis).toBe(0);
  });
});

describe("weekdayBuckets", () => {
  it("2026-11-30 是周一", () => {
    const buckets = weekdayBuckets([sample(8, 0, 31.23), sample(8, 10, 31.24)]);
    expect(buckets[1]!.movingMillis).toBe(10 * MINUTE);
    expect(buckets).toHaveLength(7);
  });
});

describe("hourWeekdayMatrix", () => {
  it("行是星期、列是小时", () => {
    const matrix = hourWeekdayMatrix([sample(8, 0, 31.23), sample(8, 10, 31.24)]);
    expect(matrix).toHaveLength(7);
    expect(matrix[1]![8]).toBe(10 * MINUTE);
    expect(matrix[1]![9]).toBe(0);
  });
});

describe("placeStats", () => {
  const places: Place[] = [
    { id: 1, point: { latitude: 31.23, longitude: 121.47 }, radiusMeters: 120, label: "家", labelSource: "manual", firstSeenMs: 0, lastSeenMs: 0, suppressed: false },
    { id: 2, point: { latitude: 31.24, longitude: 121.49 }, radiusMeters: 260, label: "公司", labelSource: "manual", firstSeenMs: 0, lastSeenMs: 0, suppressed: false },
  ];

  function stay(placeId: number, dayOfMonth: number, hours: number): StayRecord {
    const startMs = new Date(2026, 10, dayOfMonth, 9, 0).getTime();
    return {
      placeId,
      labelSource: "manual",
      startMs,
      endMs: startMs + hours * 3_600_000,
      point: { latitude: 0, longitude: 0 },
      radiusMeters: 40,
    };
  }

  it("按天计次，同一天两段只算一次", () => {
    const stats = placeStats([stay(1, 29, 8), stay(1, 29, 1), stay(1, 30, 5)], places);
    const home = stats.find((entry) => entry.place.id === 1)!;
    expect(home.visits).toBe(2);
    expect(home.totalMillis).toBe(14 * 3_600_000);
    expect(home.averageMillis).toBe(7 * 3_600_000);
  });

  it("按总时长降序", () => {
    const stats = placeStats([stay(1, 29, 8), stay(2, 30, 10)], places);
    expect(stats[0]!.place.id).toBe(2);
  });

  it("没有停留的地点不出现在排行里", () => {
    expect(placeStats([stay(1, 29, 2)], places)).toHaveLength(1);
  });
});

describe("dailySeries", () => {
  it("按日期升序，图表从左到右是时间顺序", () => {
    const days: DaySummary[] = [
      { dateKey: "2026-11-30", distanceMeters: 1, movingMillis: 0, stoppedMillis: 0, pointCount: 1, startedAt: null, endedAt: null, tripId: null },
      { dateKey: "2026-11-28", distanceMeters: 2, movingMillis: 0, stoppedMillis: 0, pointCount: 1, startedAt: null, endedAt: null, tripId: null },
    ];
    expect(dailySeries(days).map((entry) => entry.dayKey)).toEqual(["2026-11-28", "2026-11-30"]);
  });
});

describe("decimate", () => {
  it("不超上限时原样返回", () => {
    expect(decimate([1, 2, 3], 5)).toEqual([1, 2, 3]);
  });

  it("抽稀后保住首尾", () => {
    const items = Array.from({ length: 100 }, (_, index) => index);
    const result = decimate(items, 10);
    expect(result).toHaveLength(10);
    expect(result[0]).toBe(0);
    expect(result[result.length - 1]).toBe(99);
  });

  it("上限为 0 时返回空", () => {
    expect(decimate([1, 2, 3], 0)).toEqual([]);
  });
});
