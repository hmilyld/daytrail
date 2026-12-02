/**
 * 领域模型。与 Android 端 `domain` 包的 data class 一一对应。
 *
 * 坐标系一律 **GCJ-02**（与 Room 库内一致）。导出时才转 WGS-84，
 * 这一点不能在这里"顺手"统一，否则地图和导出至少有一边会偏 500 米。
 */

export interface GeoPoint {
  readonly latitude: number;
  readonly longitude: number;
}

/** 一个带时间戳的采样点。`accuracyMeters` 为 0 表示"未提供"，视为精确点。 */
export interface TrackPointSample {
  readonly timestampMs: number;
  readonly point: GeoPoint;
  readonly accuracyMeters: number;
}

/** 识别出的停留段，坐标为窗口内质心。 */
export interface StaySegment {
  readonly startMs: number;
  readonly endMs: number;
  readonly point: GeoPoint;
  readonly radiusMeters: number;
}

/** 纠偏后的路线，只覆盖驾车时间窗。 */
export interface RouteOverride {
  readonly startMs: number;
  readonly endMs: number;
  readonly segments: readonly GeoPoint[][];
}

/** 手动微调后的折线（派生数据，只影响显示）。 */
export interface TrackEdit {
  readonly segments: readonly GeoPoint[][];
  readonly cutoffMs: number;
  readonly updatedAtMs: number;
}

/** 一天的汇总行，直接来自 `track_day`。 */
export interface DaySummary {
  readonly dateKey: string;
  readonly distanceMeters: number;
  readonly movingMillis: number;
  readonly stoppedMillis: number;
  readonly pointCount: number;
  readonly startedAt: number | null;
  readonly endedAt: number | null;
  readonly tripId: number | null;
}

/** 停留行，直接来自 `stay_segment`。 */
export interface StayRecord extends StaySegment {
  readonly placeId: number | null;
  readonly labelSource: string;
}

/** 数据缺失区间。 */
export interface DayGap {
  readonly startMs: number;
  readonly endMs: number;
  readonly reason: string;
}

/** 地点。 */
export interface Place {
  readonly id: number;
  readonly point: GeoPoint;
  readonly radiusMeters: number;
  readonly label: string | null;
  readonly labelSource: string;
  readonly firstSeenMs: number;
  readonly lastSeenMs: number;
  readonly suppressed: boolean;
}
