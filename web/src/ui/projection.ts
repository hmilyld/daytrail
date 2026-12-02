import type { GeoPoint } from "../domain/types";

/**
 * 最短显示跨度（米）。
 *
 * 没有它的话，整天待在家里的一天会被"填满画布"：GPS 抖动十几米，
 * 自动缩放后看起来像绕城跑了一圈。真实地图同理。
 */
const MIN_SPAN_METERS = 260;

export interface Projection {
  readonly width: number;
  readonly height: number;
  project: (point: GeoPoint) => { x: number; y: number };
  /**
   * 一个像素代表多少米。
   *
   * 注意是**米**，不是度：`scale` 是"像素/度"，直接取倒数会得到"度/像素"，
   * 拿去换算 200 米格子或 40 米停留半径会差 11 万倍 —— 所有圆和方块都会被
   * 钳到最大尺寸上限，看起来就是"一坨糊住的大色块"。
   */
  readonly metersPerPixel: number;
}

export interface ProjectionOptions {
  readonly width: number;
  readonly height: number;
  readonly padding?: number;
  readonly minSpanMeters?: number;
}

/** 轨迹的经纬度包围盒。求一次可以重复用，不必每帧重扫全部点。 */
export interface GeoBounds {
  readonly minLat: number;
  readonly maxLat: number;
  readonly minLon: number;
  readonly maxLon: number;
}

export function boundsOf(points: readonly GeoPoint[]): GeoBounds | null {
  if (points.length === 0) return null;

  let minLat = Infinity;
  let maxLat = -Infinity;
  let minLon = Infinity;
  let maxLon = -Infinity;
  for (const point of points) {
    if (point.latitude < minLat) minLat = point.latitude;
    if (point.latitude > maxLat) maxLat = point.latitude;
    if (point.longitude < minLon) minLon = point.longitude;
    if (point.longitude > maxLon) maxLon = point.longitude;
  }
  return { minLat, maxLat, minLon, maxLon };
}

/**
 * 等距圆柱投影（按中心纬度收缩经度）。
 *
 * 轨迹范围通常只有几公里，用平面近似完全够；用 Web Mercator 反而会
 * 在缩放时引入不必要的复杂度。GCJ-02 坐标直接喂进来，不做任何转换。
 */
export function buildProjection(
  points: readonly GeoPoint[],
  options: ProjectionOptions,
): Projection | null {
  const bounds = boundsOf(points);
  return bounds ? projectionFromBounds(bounds, options) : null;
}

/**
 * 用预先算好的包围盒建投影。
 *
 * 回放每帧都要重算投影，但包围盒只跟整段轨迹有关 —— 把它提到外面算一次，
 * 帧内就只剩 O(1) 的缩放换算。
 */
export function projectionFromBounds(bounds: GeoBounds, options: ProjectionOptions): Projection {
  const { width, height } = options;
  const padding = options.padding ?? 24;
  const minSpanMeters = options.minSpanMeters ?? MIN_SPAN_METERS;
  const { minLat, maxLat, minLon, maxLon } = bounds;

  const centerLat = (minLat + maxLat) / 2;
  const centerLon = (minLon + maxLon) / 2;
  const lonScale = Math.max(Math.cos((centerLat * Math.PI) / 180), 1e-6);

  const minSpanLat = minSpanMeters / 111_320;
  const minSpanLon = minSpanLat / lonScale;
  const spanLat = Math.max(maxLat - minLat, minSpanLat);
  const spanLon = Math.max(maxLon - minLon, minSpanLon);

  const usableWidth = Math.max(width - padding * 2, 1);
  const usableHeight = Math.max(height - padding * 2, 1);
  const scale = Math.min(usableWidth / (spanLon * lonScale), usableHeight / spanLat);

  return {
    width,
    height,
    metersPerPixel: 111_320 / scale,
    project: (point) => ({
      x: width / 2 + (point.longitude - centerLon) * lonScale * scale,
      y: height / 2 - (point.latitude - centerLat) * scale,
    }),
  };
}

/**
 * 比例尺的"整数刻度"：50、100、200、500 米，1、2、5、10 公里…
 *
 * 取一个不小于目标像素宽度的整数刻度，避免出现"137 米"这种读不出信息的值。
 */
export function niceScaleBar(
  metersPerPixel: number,
  targetPixels = 90,
): { pixels: number; meters: number } | null {
  if (!Number.isFinite(metersPerPixel) || metersPerPixel <= 0) return null;
  const raw = metersPerPixel * targetPixels;
  const steps = [50, 100, 200, 500, 1000, 2000, 5000, 10_000, 20_000, 50_000, 100_000];
  const meters = steps.find((step) => step >= raw) ?? steps[steps.length - 1]!;
  return { pixels: meters / metersPerPixel, meters };
}

/** `#2f6bff` / `#abc` → `[r, g, b]`。取不到就退回品牌蓝。 */export function parseHexColor(value: string): [number, number, number] {
  const text = value.trim();
  if (/^#[0-9a-f]{3}$/i.test(text)) {
    return [
      parseInt(text[1]! + text[1]!, 16),
      parseInt(text[2]! + text[2]!, 16),
      parseInt(text[3]! + text[3]!, 16),
    ];
  }
  if (/^#[0-9a-f]{6}$/i.test(text)) {
    return [
      parseInt(text.slice(1, 3), 16),
      parseInt(text.slice(3, 5), 16),
      parseInt(text.slice(5, 7), 16),
    ];
  }
  return [47, 107, 255];
}
