import { DatabaseSync } from "node:sqlite";
import { fileURLToPath } from "node:url";
import { describe, expect, it } from "vitest";
import { SUPPORTED_DB_VERSION } from "../lib/manifest";
import type { SqlDriver } from "./driver";
import {
  listDays,
  listPlaces,
  loadDay,
  parseLonLatPairs,
  parseSegments,
  readUserVersion,
} from "./repository";

const FIXTURE = fileURLToPath(new URL("../../fixtures/sample-daytrail.db", import.meta.url));

/**
 * 同一份 SQL 在 Node 的 sqlite 上跑一遍。
 *
 * 真实运行环境是 Worker 里的 sqlite3-wasm，但两者执行的是**同一批 SQL 字符串**。
 * 这条测试挡住的是最容易出错的一类问题：列名拼错、schema 升级后 SQL 还停在上一个版本、
 * 或者 where 条件写错 —— 这些在浏览器里只会表现为"图表是空的"，很难定位。
 *
 * 夹具事实（tools/make_fixture.py 是确定性的）：
 * - 2026-09-22 .. 2026-11-30 共 70 个日历天，其中 2 天没有任何记录（10-13、11-03）
 * - 每两周一个出差日（缺口 + 客户现场）：09-24 / 10-08 / 10-22 / 11-05 / 11-19
 * - 5 个地点
 */
function driver(): SqlDriver {
  const db = new DatabaseSync(FIXTURE, { readOnly: true });
  return {
    all: (sql, params = []) =>
      db.prepare(sql).all(...(params as never[])) as Record<string, unknown>[],
    one: (sql, params = []) =>
      (db.prepare(sql).get(...(params as never[])) ?? null) as Record<string, unknown> | null,
  };
}

describe("readUserVersion", () => {
  it("夹具报告的版本与当前 Room schema 一致", () => {
    // 与 lib/manifest.ts 的 SUPPORTED_DB_VERSION 同源：夹具由 tools/make_fixture.py
    // 按 app/schemas/<version>.json 生成。这里直接引用常量，避免升级 schema 时
    // 只改了一处，留下一条「夹具是新的、页面还按旧版本收」的假绿灯。
    expect(readUserVersion(driver())).toBe(SUPPORTED_DB_VERSION);
  });
});

describe("listDays", () => {
  it("只返回有记录的天，按日期倒序", () => {
    const days = listDays(driver());
    expect(days).toHaveLength(68);
    expect(days[0]!.dateKey).toBe("2026-11-30");
    expect(days[days.length - 1]!.dateKey).toBe("2026-09-22");
    for (let index = 1; index < days.length; index += 1) {
      expect(days[index - 1]!.dateKey > days[index]!.dateKey).toBe(true);
    }
  });

  it("没有记录的那两天不在列表里", () => {
    const keys = new Set(listDays(driver()).map((day) => day.dateKey));
    expect(keys.has("2026-10-13")).toBe(false);
    expect(keys.has("2026-11-03")).toBe(false);
  });

  it("汇总字段都有值，里程为正", () => {
    const [latest] = listDays(driver());
    expect(latest!.pointCount).toBeGreaterThan(30);
    expect(latest!.distanceMeters).toBeGreaterThan(1000);
    expect(latest!.endedAt!).toBeGreaterThan(latest!.startedAt!);
  });
});

describe("loadDay", () => {
  it("工作日通勤日：有停留、无缺失", () => {
    const bundle = loadDay(driver(), "2026-11-30");
    expect(bundle.summary).not.toBeNull();
    expect(bundle.points.length).toBeGreaterThan(40);
    expect(bundle.stays.length).toBeGreaterThanOrEqual(3);
    expect(bundle.gaps).toHaveLength(0);
    expect(bundle.override).toBeNull();
    expect(bundle.edit).toBeNull();
  });

  it("点按时间升序返回（画线依赖这个顺序）", () => {
    const { points } = loadDay(driver(), "2026-11-30");
    for (let index = 1; index < points.length; index += 1) {
      expect(points[index]!.timestampMs).toBeGreaterThanOrEqual(points[index - 1]!.timestampMs);
    }
  });

  it("出差日：缺失段被读出来", () => {
    const bundle = loadDay(driver(), "2026-11-19");
    expect(bundle.gaps).toHaveLength(1);
    expect(bundle.gaps[0]!.reason).toBe("no_data");
    expect(bundle.gaps[0]!.endMs - bundle.gaps[0]!.startMs).toBeGreaterThan(3 * 3_600_000);
  });

  it("停留带地点与命名来源", () => {
    const bundle = loadDay(driver(), "2026-11-19");
    const sources = bundle.stays.map((stay) => stay.labelSource).sort();
    expect(sources).toEqual(["auto", "manual", "manual"]);
    expect(bundle.stays.every((stay) => stay.placeId !== null)).toBe(true);
  });

  it("完全没有记录的日期返回空骨架而不是抛错", () => {
    const bundle = loadDay(driver(), "2026-10-13");
    expect(bundle.summary).toBeNull();
    expect(bundle.points).toEqual([]);
    expect(bundle.stays).toEqual([]);
    expect(bundle.gaps).toEqual([]);
  });
});

describe("listPlaces", () => {
  it("带地名，按最近出现排序", () => {
    const places = listPlaces(driver());
    expect(places).toHaveLength(5);
    const labels = places.map((place) => place.label);
    expect(labels).toEqual(expect.arrayContaining(["家", "公司", "健身房", "超市", "客户现场"]));
    expect(places.every((place) => !place.suppressed)).toBe(true);
    expect(places[0]!.lastSeenMs).toBeGreaterThanOrEqual(places[4]!.lastSeenMs);
  });
});

describe("JSON 折线解析", () => {
  it("route_override 的形状是 [lon,lat]", () => {
    expect(parseLonLatPairs("[[121.47,31.23],[121.48,31.24]]")).toEqual([
      { latitude: 31.23, longitude: 121.47 },
      { latitude: 31.24, longitude: 121.48 },
    ]);
  });

  it("track_edit 的形状是分段", () => {
    expect(parseSegments("[[[121.47,31.23],[121.48,31.24]],[[121.5,31.25]]]")).toEqual([
      [
        { latitude: 31.23, longitude: 121.47 },
        { latitude: 31.24, longitude: 121.48 },
      ],
      [{ latitude: 31.25, longitude: 121.5 }],
    ]);
  });

  it("坏数据返回空数组而不是抛错", () => {
    expect(parseLonLatPairs("not json")).toEqual([]);
    expect(parseSegments("{}")).toEqual([]);
    expect(parseLonLatPairs("[[]]")).toEqual([]);
    expect(parseLonLatPairs("[[1]]")).toEqual([]);
  });
});
