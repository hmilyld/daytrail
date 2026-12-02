import { distanceMeters } from "./geo";
import { dayKeyOf } from "./dayKeys";
import type { DayGap, DaySummary, GeoPoint, Place, StayRecord, TrackPointSample } from "./types";

/**
 * 时间范围。两端都是包含的日期键（`yyyy-MM-dd`）。
 *
 * 用日期键而不是时间戳：库里的所有索引都是 `(day_key, ts)`，
 * 用时间戳做边界反而要走全表。
 */
export interface Range {
  readonly from: string;
  readonly to: string;
}

export type RangePreset = "7d" | "30d" | "90d" | "all";

export const RANGE_PRESETS: readonly { id: RangePreset; label: string }[] = [
  { id: "7d", label: "7 天" },
  { id: "30d", label: "30 天" },
  { id: "90d", label: "90 天" },
  { id: "all", label: "全部" },
];

/** 从一个锚点（通常是最后一天）往前推 N 天。没有数据时返回 null。 */
export function presetRange(preset: RangePreset, anchorDayKey: string): Range {
  if (preset === "all") return { from: "0000-01-01", to: anchorDayKey };

  const days = preset === "7d" ? 7 : preset === "30d" ? 30 : 90;
  const [year, month, day] = anchorDayKey.split("-").map(Number);
  const end = new Date(year!, month! - 1, day!);
  const start = new Date(end);
  start.setDate(start.getDate() - (days - 1));

  return { from: toDayKey(start), to: anchorDayKey };
}

function toDayKey(date: Date): string {
  const pad = (value: number): string => String(value).padStart(2, "0");
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

export function rangeContains(range: Range, dayKey: string): boolean {
  return dayKey >= range.from && dayKey <= range.to;
}

/** 范围的天数（按日历算，不是按有记录的天数）。 */
export function rangeLengthDays(range: Range): number {
  const [fy, fm, fd] = range.from.split("-").map(Number);
  const [ty, tm, td] = range.to.split("-").map(Number);
  const from = Date.UTC(fy!, fm! - 1, fd!);
  const to = Date.UTC(ty!, tm! - 1, td!);
  return Math.round((to - from) / 86_400_000) + 1;
}

// ── 汇总 ────────────────────────────────────────────────────────────────

export interface Totals {
  readonly distanceMeters: number;
  readonly movingMillis: number;
  readonly stoppedMillis: number;
  readonly pointCount: number;
  readonly recordedDays: number;
  readonly calendarDays: number;
  readonly gapMillis: number;
  readonly gapCount: number;
}

export function totalsOf(days: readonly DaySummary[], gaps: readonly DayGap[], range: Range): Totals {
  let distanceMeters = 0;
  let movingMillis = 0;
  let stoppedMillis = 0;
  let pointCount = 0;
  for (const day of days) {
    distanceMeters += day.distanceMeters;
    movingMillis += day.movingMillis;
    stoppedMillis += day.stoppedMillis;
    pointCount += day.pointCount;
  }
  let gapMillis = 0;
  for (const gap of gaps) gapMillis += gap.endMs - gap.startMs;

  return {
    distanceMeters,
    movingMillis,
    stoppedMillis,
    pointCount,
    recordedDays: days.length,
    calendarDays: rangeLengthDays(range),
    gapMillis,
    gapCount: gaps.length,
  };
}

// ── 热区（同一张图上表达"哪些地方去得多"）──────────────────────────────

export interface HeatCell {
  /** 格子中心（GCJ-02）。 */
  readonly latitude: number;
  readonly longitude: number;
  readonly count: number;
}

/**
 * 热区格子的边长（米）。
 *
 * Worker 聚合和画布绘制必须用同一个值，否则方格之间会出现缝隙或者互相覆盖 ——
 * 那种错位看起来像"渲染 bug"，实际是两处常量不同步。
 */
export const HEAT_CELL_METERS = 140;

/**
 * 把点聚成网格。
 *
 * 为什么不是"每个点画一个半透明圆"：一天几百点、三个月上万点，
 * 同一点会被采样几十次，直接叠透明度只能表达"停留时长"，
 * 表达不出"来过几次"。按网格聚合并用格子计数着色，
 * 才能回答"哪些地方我去得最多"。
 *
 * 格子按**米**定义（默认 200 m），经度方向的度数按纬度收缩，
 * 否则高纬度地区格子会被压扁。
 */
export function buildHeatCells(
  points: readonly GeoPoint[],
  cellMeters = HEAT_CELL_METERS,
): HeatCell[] {
  if (points.length === 0) return [];

  let latSum = 0;
  for (const point of points) latSum += point.latitude;
  const meanLat = latSum / points.length;

  const latStep = cellMeters / 111_320;
  const lonStep = cellMeters / (111_320 * Math.max(Math.cos((meanLat * Math.PI) / 180), 0.05));

  const buckets = new Map<string, { row: number; column: number; count: number }>();

  for (const point of points) {
    const row = Math.round(point.latitude / latStep);
    const column = Math.round(point.longitude / lonStep);
    const key = `${row}:${column}`;
    const bucket = buckets.get(key);
    if (bucket) {
      bucket.count += 1;
    } else {
      buckets.set(key, { row, column, count: 1 });
    }
  }

  return [...buckets.values()]
    .map((bucket) => ({
      latitude: bucket.row * latStep,
      longitude: bucket.column * lonStep,
      count: bucket.count,
    }))
    .sort((left, right) => right.count - left.count);
}

// ── 时间分布 ────────────────────────────────────────────────────────────

export interface TimeBucket {
  /** 时段索引：小时 0–23，或星期 0–6（0 = 周日）。 */
  readonly index: number;
  /** 该时段处于移动中的毫秒数。比"点数"更能反映真实节奏。 */
  readonly movingMillis: number;
  readonly pointCount: number;
}

interface Segment {
  readonly startMs: number;
  readonly elapsedMs: number;
  readonly moving: boolean;
}

/**
 * 把相邻点拆成时间段。
 *
 * 三条规则都来自 App 的日汇总（4.34）：超过 10 分钟的间隔不算（那是数据缺失不是移动）；
 * 速度低于 0.5 m/s 算静止；距离近于「15 米或 2 倍精度」的抖动不计。
 */
function segmentsOf(points: readonly TrackPointSample[]): Segment[] {
  const segments: Segment[] = [];
  for (let index = 1; index < points.length; index += 1) {
    const previous = points[index - 1]!;
    const current = points[index]!;
    const elapsed = current.timestampMs - previous.timestampMs;
    if (elapsed <= 0 || elapsed > 10 * 60_000) continue;
    if (dayKeyOf(previous.timestampMs) !== dayKeyOf(current.timestampMs)) continue;

    const moved = distanceMeters(previous.point, current.point);
    const movedEnough = moved > Math.max(15, 2 * Math.max(previous.accuracyMeters, current.accuracyMeters));
    const speed = moved / (elapsed / 1000);
    segments.push({
      startMs: previous.timestampMs,
      elapsedMs: elapsed,
      moving: movedEnough && speed >= 0.5,
    });
  }
  return segments;
}

function bucketsOf(points: readonly TrackPointSample[], size: number, indexOf: (ms: number) => number): TimeBucket[] {
  const moving = new Array<number>(size).fill(0);
  const counts = new Array<number>(size).fill(0);

  for (const point of points) {
    const index = indexOf(point.timestampMs);
    if (index >= 0 && index < size) counts[index] = counts[index]! + 1;
  }
  for (const segment of segmentsOf(points)) {
    if (!segment.moving) continue;
    const index = indexOf(segment.startMs);
    if (index >= 0 && index < size) moving[index] = moving[index]! + segment.elapsedMs;
  }

  return Array.from({ length: size }, (_, index) => ({
    index,
    movingMillis: moving[index]!,
    pointCount: counts[index]!,
  }));
}

/** 24 小时分布：什么时候在外面跑。 */
export function hourBuckets(points: readonly TrackPointSample[]): TimeBucket[] {
  return bucketsOf(points, 24, (ms) => new Date(ms).getHours());
}

/** 周内分布：0 = 周日。 */
export function weekdayBuckets(points: readonly TrackPointSample[]): TimeBucket[] {
  return bucketsOf(points, 7, (ms) => new Date(ms).getDay());
}

/** 7×24 矩阵（行 = 周日..周六，列 = 0..23 时），值是移动毫秒数。 */
export function hourWeekdayMatrix(points: readonly TrackPointSample[]): number[][] {
  const matrix = Array.from({ length: 7 }, () => new Array<number>(24).fill(0));

  for (const segment of segmentsOf(points)) {
    if (!segment.moving) continue;
    const date = new Date(segment.startMs);
    const row = matrix[date.getDay()]!;
    row[date.getHours()] = row[date.getHours()]! + segment.elapsedMs;
  }

  return matrix;
}

// ── 地点 ────────────────────────────────────────────────────────────────

export interface PlaceStat {
  readonly place: Place;
  /** 去过几天（同一天内多次停留只算一次）。 */
  readonly visits: number;
  readonly totalMillis: number;
  readonly averageMillis: number;
  readonly lastSeenMs: number;
}

/** 一次到访（一段停留）。地点页要能回答"我哪天几点在这儿"。 */
export interface PlaceVisit {
  readonly placeId: number;
  readonly dayKey: string;
  readonly startMs: number;
  readonly endMs: number;
}

/**
 * 地点排行。
 *
 * 计数单位是**天**而不是停留段：一天里中午出去吃饭、晚上回来，
 * 会把"家"算成两段；用户心里的"去过几次"是"有几天在那儿"。
 */
export function placeStats(stays: readonly StayRecord[], places: readonly Place[]): PlaceStat[] {
  const byPlace = new Map<number, { days: Set<string>; totalMillis: number; lastSeenMs: number }>();

  for (const stay of stays) {
    if (stay.placeId === null) continue;
    const entry = byPlace.get(stay.placeId) ?? {
      days: new Set<string>(),
      totalMillis: 0,
      lastSeenMs: 0,
    };
    entry.days.add(dayKeyOf(stay.startMs));
    entry.totalMillis += stay.endMs - stay.startMs;
    entry.lastSeenMs = Math.max(entry.lastSeenMs, stay.startMs);
    byPlace.set(stay.placeId, entry);
  }

  const stats: PlaceStat[] = [];
  for (const place of places) {
    const entry = byPlace.get(place.id);
    if (!entry || entry.days.size === 0) continue;
    stats.push({
      place,
      visits: entry.days.size,
      totalMillis: entry.totalMillis,
      averageMillis: entry.totalMillis / entry.days.size,
      lastSeenMs: entry.lastSeenMs,
    });
  }

  return stats.sort((left, right) => {
    if (right.totalMillis !== left.totalMillis) return right.totalMillis - left.totalMillis;
    return right.visits - left.visits;
  });
}

// ── 每日序列 ────────────────────────────────────────────────────────────

export interface DailyPoint {
  readonly dayKey: string;
  readonly distanceMeters: number;
  readonly movingMillis: number;
  readonly pointCount: number;
}

/** 一天画在地图上的东西。回放页按这个顺序一天天过。 */
export interface DayTrack {
  readonly dayKey: string;
  readonly segments: GeoPoint[][];
  readonly stays: readonly { readonly point: GeoPoint; readonly radiusMeters: number }[];
  readonly distanceMeters: number;
}

export function dailySeries(days: readonly DaySummary[]): DailyPoint[] {
  return [...days]
    .sort((left, right) => (left.dateKey < right.dateKey ? -1 : left.dateKey > right.dateKey ? 1 : 0))
    .map((day) => ({
      dayKey: day.dateKey,
      distanceMeters: day.distanceMeters,
      movingMillis: day.movingMillis,
      pointCount: day.pointCount,
    }));
}

export interface CalendarPoint extends DailyPoint {
  /** 这一天有没有记录。补零的日子要能一眼看出来，否则趋势图会撒谎。 */
  readonly recorded: boolean;
}

/**
 * 把每日序列铺满整个日历。
 *
 * 只画"有记录的天"会让两次记录之间凭空连成一条线 —— 中间那几天可能是
 * 没记录，而不是在家里没动。缺的天补 0 并标记 `recorded=false`，
 * 图表才能诚实地表达"这段空白是没有数据"。
 */
export function calendarSeries(days: readonly DaySummary[], range: Range): CalendarPoint[] {
  const byDay = new Map(days.map((day) => [day.dateKey, day]));

  const [fy, fm, fd] = range.from.split("-").map(Number);
  const [ty, tm, td] = range.to.split("-").map(Number);
  const cursor = new Date(fy!, fm! - 1, fd!);
  const end = new Date(ty!, tm! - 1, td!);

  const result: CalendarPoint[] = [];
  while (cursor <= end) {
    const dayKey = toDayKey(cursor);
    const day = byDay.get(dayKey);
    result.push({
      dayKey,
      distanceMeters: day?.distanceMeters ?? 0,
      movingMillis: day?.movingMillis ?? 0,
      pointCount: day?.pointCount ?? 0,
      recorded: day !== undefined,
    });
    cursor.setDate(cursor.getDate() + 1);
  }
  return result;
}

// ── 抽稀 ────────────────────────────────────────────────────────────────

/**
 * 等步长抽稀，保住首尾。
 *
 * 跨月的地图只需要"形状"，不需要每个点；但首尾必须留下，
 * 否则某一天的最后一段路会凭空消失。抽稀只影响显示，统计仍走全量数据。
 */
export function decimate<T>(items: readonly T[], maxItems: number): T[] {
  if (maxItems <= 0) return [];
  if (items.length <= maxItems) return [...items];

  const step = items.length / maxItems;
  const result: T[] = [];
  for (let index = 0; index < maxItems; index += 1) {
    result.push(items[Math.floor(index * step)]!);
  }
  result[result.length - 1] = items[items.length - 1]!;
  return result;
}
