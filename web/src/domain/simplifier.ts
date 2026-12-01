import type { GeoPoint } from "./types";

const METERS_PER_DEGREE_LAT = 111_320;

/**
 * 抽稀（Douglas-Peucker），单位米。
 *
 * 库里存原始点，只在渲染时抽稀，换算法不用重算历史。
 * 阈值 5 米小于 GPS 自身精度，肉眼无法分辨与原轨迹的差别。
 */
export function simplify(points: readonly GeoPoint[], toleranceMeters = 5): GeoPoint[] {
  if (points.length <= 2) return [...points];

  const keep = new Array<boolean>(points.length).fill(false);
  keep[0] = true;
  keep[points.length - 1] = true;

  simplifySection(points, 0, points.length - 1, toleranceMeters, keep);

  return points.filter((_, index) => keep[index]);
}

function simplifySection(
  points: readonly GeoPoint[],
  startIndex: number,
  endIndex: number,
  toleranceMeters: number,
  keep: boolean[],
): void {
  if (endIndex <= startIndex + 1) return;

  let maxDistance = 0;
  let maxIndex = startIndex;

  for (let index = startIndex + 1; index < endIndex; index += 1) {
    const distance = perpendicularDistanceMeters(points[index]!, points[startIndex]!, points[endIndex]!);
    if (distance > maxDistance) {
      maxDistance = distance;
      maxIndex = index;
    }
  }

  if (maxDistance > toleranceMeters) {
    keep[maxIndex] = true;
    simplifySection(points, startIndex, maxIndex, toleranceMeters, keep);
    simplifySection(points, maxIndex, endIndex, toleranceMeters, keep);
  }
}

/**
 * 点到线段的最短距离。
 *
 * 用局部平面近似：几公里范围内误差可忽略，抽稀只需要相对大小关系。
 */
function perpendicularDistanceMeters(point: GeoPoint, lineStart: GeoPoint, lineEnd: GeoPoint): number {
  const metersPerDegreeLon = METERS_PER_DEGREE_LAT * Math.cos((lineStart.latitude * Math.PI) / 180);

  const px = (point.longitude - lineStart.longitude) * metersPerDegreeLon;
  const py = (point.latitude - lineStart.latitude) * METERS_PER_DEGREE_LAT;
  const ex = (lineEnd.longitude - lineStart.longitude) * metersPerDegreeLon;
  const ey = (lineEnd.latitude - lineStart.latitude) * METERS_PER_DEGREE_LAT;

  const segmentLengthSquared = ex * ex + ey * ey;
  if (segmentLengthSquared === 0) return Math.sqrt(px * px + py * py);

  const t = Math.min(Math.max((px * ex + py * ey) / segmentLengthSquared, 0), 1);
  const dx = px - t * ex;
  const dy = py - t * ey;
  return Math.sqrt(dx * dx + dy * dy);
}
