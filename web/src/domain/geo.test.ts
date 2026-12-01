import { describe, expect, it } from "vitest";
import {
  bearingDegrees,
  distanceMeters,
  isValidPoint,
  polylineLengthMeters,
} from "./geo";

const ONE_DEGREE_LAT_METERS = 111_194.9;

describe("distanceMeters", () => {
  it("同一个点为 0", () => {
    expect(distanceMeters({ latitude: 31.2, longitude: 121.5 }, { latitude: 31.2, longitude: 121.5 })).toBe(0);
  });

  it("一度纬度约 111.19 公里", () => {
    const meters = distanceMeters({ latitude: 0, longitude: 0 }, { latitude: 1, longitude: 0 });
    expect(meters).toBeCloseTo(ONE_DEGREE_LAT_METERS, -1);
  });

  it("对称", () => {
    const a = { latitude: 31.2304, longitude: 121.4737 };
    const b = { latitude: 39.9042, longitude: 116.4074 };
    expect(distanceMeters(a, b)).toBeCloseTo(distanceMeters(b, a), 6);
  });

  it("跨 180 度经线走短弧", () => {
    const meters = distanceMeters({ latitude: 0, longitude: 179.5 }, { latitude: 0, longitude: -179.5 });
    expect(meters).toBeCloseTo(ONE_DEGREE_LAT_METERS, -2);
  });

  it("上海到北京约 1067 公里", () => {
    const meters = distanceMeters(
      { latitude: 31.2304, longitude: 121.4737 },
      { latitude: 39.9042, longitude: 116.4074 },
    );
    expect(meters / 1000).toBeGreaterThan(1050);
    expect(meters / 1000).toBeLessThan(1085);
  });
});

describe("bearingDegrees", () => {
  it("正北为 0，正东为 90", () => {
    expect(bearingDegrees({ latitude: 0, longitude: 0 }, { latitude: 1, longitude: 0 })).toBeCloseTo(0, 5);
    expect(bearingDegrees({ latitude: 0, longitude: 0 }, { latitude: 0, longitude: 1 })).toBeCloseTo(90, 5);
  });

  it("范围固定在 [0, 360)", () => {
    const degrees = bearingDegrees({ latitude: 0, longitude: 0 }, { latitude: -1, longitude: -1 });
    expect(degrees).toBeGreaterThanOrEqual(0);
    expect(degrees).toBeLessThan(360);
  });
});

describe("isValidPoint", () => {
  it("拒绝 (0,0) 与越界值", () => {
    expect(isValidPoint({ latitude: 0, longitude: 0 })).toBe(false);
    expect(isValidPoint({ latitude: 91, longitude: 0 })).toBe(false);
    expect(isValidPoint({ latitude: 31.2, longitude: 121.5 })).toBe(true);
  });
});

describe("polylineLengthMeters", () => {
  it("少于两点为 0", () => {
    expect(polylineLengthMeters([])).toBe(0);
    expect(polylineLengthMeters([{ latitude: 1, longitude: 1 }])).toBe(0);
  });

  it("逐段累加", () => {
    const points = [
      { latitude: 0, longitude: 0 },
      { latitude: 0, longitude: 0.001 },
      { latitude: 0, longitude: 0.002 },
    ];
    expect(polylineLengthMeters(points)).toBeCloseTo(222.39, 0);
  });
});
