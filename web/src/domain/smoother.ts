import type { GeoPoint, TrackPointSample } from "./types";

/** 精度权重下限，避免 accuracy = 0（未提供）时权重发散。 */
const MIN_ACCURACY_METERS = 10;

const weight = (accuracyMeters: number): number => 1 / Math.max(accuracyMeters, MIN_ACCURACY_METERS);

/**
 * 毛刺修复。
 *
 * 只处理一种点：**精度明显比前后两个点都差**的点。这种点一个就够把线甩出去
 * 几十上百米，而它自己的精度恰好说明它不可信。按 1/精度 加权拉向三点加权中心。
 *
 * 为什么不对所有点做平滑：精度相同的情况下，三点加权会把每个拐角抹掉三分之一，
 * 用户看到的是"路被抄了近道"，比毛刺更难解释。精度相同的点一律不动。
 */
export function smooth(points: readonly TrackPointSample[]): GeoPoint[] {
  if (points.length < 3) return points.map((sample) => sample.point);

  const result: GeoPoint[] = points.map((sample) => sample.point);

  for (let index = 1; index < points.length - 1; index += 1) {
    const previous = points[index - 1]!;
    const current = points[index]!;
    const next = points[index + 1]!;

    const wPrevious = weight(previous.accuracyMeters);
    const wCurrent = weight(current.accuracyMeters);
    const wNext = weight(next.accuracyMeters);

    // 只修「明显比前后都差」的点。
    if (wCurrent * 2 >= Math.min(wPrevious, wNext)) continue;

    const total = wPrevious + wCurrent + wNext;
    result[index] = {
      latitude:
        (previous.point.latitude * wPrevious +
          current.point.latitude * wCurrent +
          next.point.latitude * wNext) /
        total,
      longitude:
        (previous.point.longitude * wPrevious +
          current.point.longitude * wCurrent +
          next.point.longitude * wNext) /
        total,
    };
  }

  return result;
}
