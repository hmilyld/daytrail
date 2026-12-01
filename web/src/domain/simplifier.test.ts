import { describe, expect, it } from "vitest";
import { simplify } from "./simplifier";
import type { GeoPoint } from "./types";

describe("simplify", () => {
  it("两点以内原样返回", () => {
    const points: GeoPoint[] = [
      { latitude: 0, longitude: 0 },
      { latitude: 0, longitude: 0.1 },
    ];
    expect(simplify(points)).toEqual(points);
  });

  it("共线点坍缩成两端", () => {
    const points: GeoPoint[] = [
      { latitude: 0, longitude: 0 },
      { latitude: 0, longitude: 0.0001 },
      { latitude: 0, longitude: 0.0002 },
      { latitude: 0, longitude: 0.0003 },
    ];
    expect(simplify(points)).toHaveLength(2);
  });

  it("拐角保留", () => {
    const points: GeoPoint[] = [
      { latitude: 0, longitude: 0 },
      { latitude: 0.001, longitude: 0.0005 },
      { latitude: 0, longitude: 0.001 },
    ];
    expect(simplify(points)).toHaveLength(3);
  });

  it("阈值越大点越少", () => {
    const points: GeoPoint[] = [
      { latitude: 0, longitude: 0 },
      { latitude: 0.0003, longitude: 0.0005 },
      { latitude: 0, longitude: 0.001 },
    ];
    expect(simplify(points, 5)).toHaveLength(3);
    expect(simplify(points, 100)).toHaveLength(2);
  });
});
