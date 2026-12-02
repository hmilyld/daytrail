import type { GeoPoint } from "./types";

/** 地球平均半径（米）。haversine 使用。 */
const EARTH_RADIUS_M = 6_371_008.8;

const toRad = (deg: number): number => (deg * Math.PI) / 180;
const toDeg = (rad: number): number => (rad * 180) / Math.PI;

/**
 * 两点间大圆距离，单位米。
 *
 * 必须用 haversine 而不是平面近似：跨城市距离上平面近似的误差可达百分之几，
 * 而里程是这款应用的核心指标。与 Android 端 `core/Geo.kt` 同式同参，
 * 两端算同一批点必须得到同一个数（误差只来自浮点运算顺序）。
 */
export function distanceMeters(from: GeoPoint, to: GeoPoint): number {
  const lat1 = toRad(from.latitude);
  const lat2 = toRad(to.latitude);
  const dLat = lat2 - lat1;
  const dLon = toRad(to.longitude - from.longitude);

  const a =
    Math.sin(dLat / 2) * Math.sin(dLat / 2) +
    Math.cos(lat1) * Math.cos(lat2) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
  const c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
  return EARTH_RADIUS_M * c;
}

/** 从 a 到 b 的方位角，单位度，范围 [0, 360)。 */
export function bearingDegrees(from: GeoPoint, to: GeoPoint): number {
  const lat1 = toRad(from.latitude);
  const lat2 = toRad(to.latitude);
  const dLon = toRad(to.longitude - from.longitude);

  const y = Math.sin(dLon) * Math.cos(lat2);
  const x = Math.cos(lat1) * Math.sin(lat2) - Math.sin(lat1) * Math.cos(lat2) * Math.cos(dLon);
  return (toDeg(Math.atan2(y, x)) + 360) % 360;
}

/** 路径总长度，单位米。 */
export function polylineLengthMeters(points: readonly GeoPoint[]): number {
  if (points.length < 2) return 0;
  let total = 0;
  for (let i = 1; i < points.length; i += 1) {
    total += distanceMeters(points[i - 1]!, points[i]!);
  }
  return total;
}

/** 坐标是否落在合法范围内，(0,0) 视为异常值。 */
export function isValidPoint(point: GeoPoint): boolean {
  return (
    point.latitude >= -90 &&
    point.latitude <= 90 &&
    point.longitude >= -180 &&
    point.longitude <= 180 &&
    !(Math.abs(point.latitude) < 0.0001 && Math.abs(point.longitude) < 0.0001)
  );
}

/** 是否在 GCJ-02 偏移生效的国内大致范围内。 */
export function isLikelyInChina(point: GeoPoint): boolean {
  return (
    point.latitude >= 3 && point.latitude <= 54 && point.longitude >= 73 && point.longitude <= 136
  );
}

/** 两个坐标是否完全相同（吸附后会产生大量重复顶点，判重用精确比较）。 */
export function samePoint(a: GeoPoint, b: GeoPoint): boolean {
  return a.latitude === b.latitude && a.longitude === b.longitude;
}
