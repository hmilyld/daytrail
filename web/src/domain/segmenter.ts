import { distanceMeters } from "./geo";
import type { GeoPoint, TrackPointSample } from "./types";

/** 相邻点时间差超过它才可能是缺失。与导出、手动微调的接续判断共用。 */
export const GAP_MIN_MS = 10 * 60_000;

/** 同时位移也要超过它。省电档正常驾驶时相邻点相距 2–5 公里，只看距离会把一条行程切碎。 */
export const GAP_MIN_DISPLACEMENT_METERS = 2_000;

/**
 * 按「数据缺失」切段。
 *
 * 判据是**时间 且 位移**同时超阈值，不能只看距离：省电档采样是分钟级，
 * 正常驾驶相邻点相距 2–5 公里很常见，按距离切会把一条完整行程切成十几截。
 * 反过来，隧道里 40 分钟没有点、出来只挪了 300 米（地铁），也不该连直线。
 */
export function segment(
  samples: readonly TrackPointSample[],
  minGapMs: number = GAP_MIN_MS,
  minDisplacementMeters: number = GAP_MIN_DISPLACEMENT_METERS,
): GeoPoint[][] {
  if (samples.length === 0) return [];

  const segments: GeoPoint[][] = [];
  let current: GeoPoint[] = [samples[0]!.point];

  for (let index = 1; index < samples.length; index += 1) {
    const previous = samples[index - 1]!;
    const point = samples[index]!;

    const elapsed = point.timestampMs - previous.timestampMs;
    const moved = distanceMeters(previous.point, point.point);
    const isGap = elapsed > minGapMs && moved > minDisplacementMeters;

    if (isGap) {
      if (current.length > 0) segments.push(current);
      current = [point.point];
    } else {
      current.push(point.point);
    }
  }
  if (current.length > 0) segments.push(current);

  return segments;
}

/** 所有段的点，按原顺序拼接。 */
export function flatten(segments: readonly GeoPoint[][]): GeoPoint[] {
  return segments.flatMap((segmentPoints) => segmentPoints);
}
