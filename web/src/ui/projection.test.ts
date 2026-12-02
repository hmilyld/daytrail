import { describe, expect, it } from "vitest";
import { buildProjection, parseHexColor } from "./projection";

describe("buildProjection", () => {
  it("metersPerPixel 是「米/像素」，不是「度/像素」", () => {
    // 赤道上 0.01 度经度 ≈ 1113 米，画在 1000px 宽的画布上
    const projection = buildProjection(
      [
        { latitude: 0, longitude: 0 },
        { latitude: 0, longitude: 0.01 },
      ],
      { width: 1000, height: 1000, padding: 0 },
    )!;

    // 差 11 万倍会让所有半径/格子都被钳到上限，看起来就是"一坨大色块"
    expect(projection.metersPerPixel).toBeCloseTo(1.1132, 3);
  });

  it("填充留白会吃掉可用像素", () => {
    const projection = buildProjection(
      [
        { latitude: 0, longitude: 0 },
        { latitude: 0, longitude: 0.01 },
      ],
      { width: 1000, height: 1000, padding: 100 },
    )!;
    // 可用宽度只剩 800px
    expect(projection.metersPerPixel).toBeCloseTo(1113.2 / 800, 2);
  });

  it("极小的范围会被撑到最短跨度，不会把抖动放大成一趟旅行", () => {
    const projection = buildProjection(
      [
        { latitude: 31.23, longitude: 121.47 },
        { latitude: 31.23002, longitude: 121.47002 },
      ],
      { width: 800, height: 400, minSpanMeters: 500 },
    )!;
    // 500 米跨度落在 400px 高度里 → 约 1.25 米/像素
    expect(projection.metersPerPixel).toBeGreaterThan(1);
    expect(projection.metersPerPixel).toBeLessThan(2);
  });

  it("空输入返回 null", () => {
    expect(buildProjection([], { width: 100, height: 100 })).toBeNull();
  });
});

describe("parseHexColor", () => {
  it("六位与三位都能解析", () => {
    expect(parseHexColor("#2f6bff")).toEqual([47, 107, 255]);
    expect(parseHexColor("#fff")).toEqual([255, 255, 255]);
  });

  it("拿不到值时退回品牌蓝", () => {
    expect(parseHexColor("")).toEqual([47, 107, 255]);
    expect(parseHexColor("red")).toEqual([47, 107, 255]);
  });
});
