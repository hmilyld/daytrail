import { distanceMeters } from "./geo";
import type { GeoPoint, StaySegment } from "./types";

/** 一个带时间戳的点。 */
export interface TimedPoint {
  readonly timestampMs: number;
  readonly point: GeoPoint;
}

interface Window {
  count: number;
  lastInside: number;
  latSum: number;
  lonSum: number;
  maxRadius: number;
}

/** 重定心迭代次数。实测两遍收敛，再多收益很小。 */
const REFINE_PASSES = 2;

/**
 * 停留识别。
 *
 * 算法：滑动窗口。先以窗口起点为圆心长出一个候选段；确认后**再以候选段的质心
 * 重新长一遍**，最后取窗口内圈内点的质心作为停留点。
 *
 * 三个参数都是产品决策，不是随手取的：
 * - 80 m 覆盖 GPS 在建筑间的漂移
 * - 8 分钟排除「等红灯」「短暂停车」，又不漏掉「开会」「吃饭」
 * - 连续 2 个点出圈才算离开：人在家/公司会缓慢漂移（实测 0.02–0.6 m/s、42–78 m），
 *   遇到第一个出圈点就收尾会把 5 小时停留切成三段
 *
 * 迟滞只影响「判定」：`endMs` 仍是**最后一个圈内点**，不是确认离开的那个点，
 * 否则时间轴会凭空变长。
 */
export class StayDetector {
  constructor(
    readonly radiusMeters = 80,
    readonly minDurationMs = 8 * 60_000,
    readonly maxConsecutiveOutside = 2,
  ) {}

  detect(points: readonly TimedPoint[]): StaySegment[] {
    if (points.length < 2) return [];

    const outsideLimit = Math.max(this.maxConsecutiveOutside, 1);
    const result: StaySegment[] = [];
    let anchorIndex = 0;

    while (anchorIndex < points.length - 1) {
      const window = this.grow(points, anchorIndex, points[anchorIndex]!.point, outsideLimit);
      if (!this.confirmed(points, anchorIndex, window)) {
        anchorIndex += 1;
        continue;
      }

      const refined = this.refine(points, anchorIndex, window, outsideLimit);
      result.push({
        startMs: points[anchorIndex]!.timestampMs,
        endMs: points[refined.lastInside]!.timestampMs,
        point: centroid(refined),
        radiusMeters: refined.maxRadius,
      });
      anchorIndex = refined.lastInside + 1;
    }

    return result;
  }

  /** 用候选段质心重新生长，只接受「更长」的结果。 */
  private refine(
    points: readonly TimedPoint[],
    startIndex: number,
    initial: Window,
    outsideLimit: number,
  ): Window {
    let best = initial;
    let center = centroid(initial);

    for (let pass = 0; pass < REFINE_PASSES; pass += 1) {
      const next = this.grow(points, startIndex, center, outsideLimit);
      if (next.lastInside > best.lastInside) {
        best = next;
        center = centroid(next);
      }
    }

    return best;
  }

  /** 从 startIndex 开始，以 center 为圆心生长窗口。 */
  private grow(
    points: readonly TimedPoint[],
    startIndex: number,
    center: GeoPoint,
    outsideLimit: number,
  ): Window {
    let lastInside = startIndex;
    let latSum = 0;
    let lonSum = 0;
    let maxRadius = 0;
    let count = 0;
    let consecutiveOutside = 0;
    let cursor = startIndex;

    while (cursor < points.length) {
      const distance = distanceMeters(center, points[cursor]!.point);
      if (distance > this.radiusMeters) {
        // 先记一笔，连续出圈个数到了才真的收尾。
        // 单个漂移点被跳过，既不计入质心，也不算作离开。
        consecutiveOutside += 1;
        if (consecutiveOutside >= outsideLimit) break;
        cursor += 1;
        continue;
      }

      consecutiveOutside = 0;
      latSum += points[cursor]!.point.latitude;
      lonSum += points[cursor]!.point.longitude;
      maxRadius = Math.max(maxRadius, distance);
      count += 1;
      lastInside = cursor;
      cursor += 1;
    }

    return { count, lastInside, latSum, lonSum, maxRadius };
  }

  /** 一段停留是否成立：至少两个圈内点，且持续够久。 */
  private confirmed(points: readonly TimedPoint[], startIndex: number, window: Window): boolean {
    if (window.count < 2) return false;
    const duration = points[window.lastInside]!.timestampMs - points[startIndex]!.timestampMs;
    return duration >= this.minDurationMs;
  }
}

function centroid(window: Window): GeoPoint {
  if (window.count === 0) return { latitude: 0, longitude: 0 };
  return {
    latitude: window.latSum / window.count,
    longitude: window.lonSum / window.count,
  };
}
