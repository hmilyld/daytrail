import type { SqlDriver } from "./driver";
import type { Range } from "../domain/analytics";
import type {
  DayGap,
  DaySummary,
  GeoPoint,
  Place,
  RouteOverride,
  StayRecord,
  TrackEdit,
  TrackPointSample,
} from "../domain/types";

/** 只读查询集合。列名全部来自 app/schemas 的 v5 建表语句，不要凭记忆写。 */
export const SQL = {
  userVersion: "PRAGMA user_version",
  days: `
    SELECT date_key, distance_m, moving_ms, stopped_ms, point_count, started_at, ended_at, trip_id
    FROM track_day
    ORDER BY date_key DESC
  `,
  pointsOfDay: `
    SELECT ts, latitude, longitude, accuracy_m
    FROM track_point
    WHERE day_key = ?
    ORDER BY ts
  `,
  staysOfDay: `
    SELECT start_ts, end_ts, latitude, longitude, radius_m, place_id, label_source
    FROM stay_segment
    WHERE day_key = ?
    ORDER BY start_ts
  `,
  gapsOfDay: `
    SELECT start_ts, end_ts, reason
    FROM day_gap
    WHERE day_key = ?
    ORDER BY start_ts
  `,
  places: `
    SELECT id, latitude, longitude, radius_m, label, label_source, first_seen_ms, last_seen_ms, suppressed
    FROM place
    ORDER BY last_seen_ms DESC
  `,
  overrideOfDay: `
    SELECT start_ts, end_ts, points
    FROM route_override
    WHERE day_key = ?
  `,
  editOfDay: `
    SELECT segments, cutoff_ts, updated_at
    FROM track_edit
    WHERE day_key = ?
  `,
  daysInRange: `
    SELECT date_key, distance_m, moving_ms, stopped_ms, point_count, started_at, ended_at, trip_id
    FROM track_day
    WHERE date_key BETWEEN ? AND ?
    ORDER BY date_key DESC
  `,
  pointsInRange: `
    SELECT day_key, ts, latitude, longitude, accuracy_m
    FROM track_point
    WHERE day_key BETWEEN ? AND ?
    ORDER BY day_key, ts
  `,
  staysInRange: `
    SELECT day_key, start_ts, end_ts, latitude, longitude, radius_m, place_id, label_source
    FROM stay_segment
    WHERE day_key BETWEEN ? AND ?
    ORDER BY start_ts
  `,
  gapsInRange: `
    SELECT start_ts, end_ts, reason
    FROM day_gap
    WHERE day_key BETWEEN ? AND ?
    ORDER BY start_ts
  `,
  bounds: `SELECT MIN(date_key) AS first, MAX(date_key) AS last FROM track_day`,
} as const;

export interface DayBundle {
  readonly summary: DaySummary | null;
  readonly points: TrackPointSample[];
  readonly stays: StayRecord[];
  readonly gaps: DayGap[];
  readonly override: RouteOverride | null;
  readonly edit: TrackEdit | null;
}

export function readUserVersion(db: SqlDriver): number {
  const row = db.one(SQL.userVersion);
  return row ? asNumber(row["user_version"]) : 0;
}

export function listDays(db: SqlDriver): DaySummary[] {
  return db.all(SQL.days).map((row) => ({
    dateKey: asString(row["date_key"]),
    distanceMeters: asNumber(row["distance_m"]),
    movingMillis: asNumber(row["moving_ms"]),
    stoppedMillis: asNumber(row["stopped_ms"]),
    pointCount: asNumber(row["point_count"]),
    startedAt: asNullableNumber(row["started_at"]),
    endedAt: asNullableNumber(row["ended_at"]),
    tripId: asNullableNumber(row["trip_id"]),
  }));
}

export function listPlaces(db: SqlDriver): Place[] {
  return db.all(SQL.places).map((row) => ({
    id: asNumber(row["id"]),
    point: { latitude: asNumber(row["latitude"]), longitude: asNumber(row["longitude"]) },
    radiusMeters: asNumber(row["radius_m"]),
    label: row["label"] === null ? null : asString(row["label"]),
    labelSource: asString(row["label_source"]),
    firstSeenMs: asNumber(row["first_seen_ms"]),
    lastSeenMs: asNumber(row["last_seen_ms"]),
    suppressed: asNumber(row["suppressed"]) !== 0,
  }));
}

/** 一天的全部展示数据。任一部分缺失都不影响其余部分。 */
export function loadDay(db: SqlDriver, dayKey: string): DayBundle {
  const summaryRow = db.one(
    `
    SELECT date_key, distance_m, moving_ms, stopped_ms, point_count, started_at, ended_at, trip_id
    FROM track_day WHERE date_key = ?
  `,
    [dayKey],
  );

  const points = db.all(SQL.pointsOfDay, [dayKey]).map((row) => ({
    timestampMs: asNumber(row["ts"]),
    point: { latitude: asNumber(row["latitude"]), longitude: asNumber(row["longitude"]) },
    accuracyMeters: asNumber(row["accuracy_m"]),
  }));

  const stays = db.all(SQL.staysOfDay, [dayKey]).map((row) => ({
    startMs: asNumber(row["start_ts"]),
    endMs: asNumber(row["end_ts"]),
    point: { latitude: asNumber(row["latitude"]), longitude: asNumber(row["longitude"]) },
    radiusMeters: asNumber(row["radius_m"]),
    placeId: asNullableNumber(row["place_id"]),
    labelSource: asString(row["label_source"]),
  }));

  const gaps = db.all(SQL.gapsOfDay, [dayKey]).map((row) => ({
    startMs: asNumber(row["start_ts"]),
    endMs: asNumber(row["end_ts"]),
    reason: asString(row["reason"]),
  }));

  const overrideRow = db.one(SQL.overrideOfDay, [dayKey]);
  // `route_override.points` 存的是一条折线，模型里是"若干段"（纠偏结果可能被切成多段）。
  // 这里包成一段；少于两点没有画的意义，直接当没有。
  const overridePoints = overrideRow ? parseLonLatPairs(asString(overrideRow["points"])) : [];
  const override: RouteOverride | null =
    overrideRow && overridePoints.length >= 2
      ? {
          startMs: asNumber(overrideRow["start_ts"]),
          endMs: asNumber(overrideRow["end_ts"]),
          segments: [overridePoints],
        }
      : null;

  const editRow = db.one(SQL.editOfDay, [dayKey]);
  const edit: TrackEdit | null = editRow
    ? {
        segments: parseSegments(asString(editRow["segments"])),
        cutoffMs: asNumber(editRow["cutoff_ts"]),
        updatedAtMs: asNumber(editRow["updated_at"]),
      }
    : null;

  return {
    summary: summaryRow ? summarize(summaryRow) : null,
    points,
    stays,
    gaps,
    override: override && override.segments.length > 0 ? override : null,
    edit: edit && edit.segments.length > 0 ? edit : null,
  };
}

function summarize(row: Record<string, unknown>): DaySummary {
  return {
    dateKey: asString(row["date_key"]),
    distanceMeters: asNumber(row["distance_m"]),
    movingMillis: asNumber(row["moving_ms"]),
    stoppedMillis: asNumber(row["stopped_ms"]),
    pointCount: asNumber(row["point_count"]),
    startedAt: asNullableNumber(row["started_at"]),
    endedAt: asNullableNumber(row["ended_at"]),
    tripId: asNullableNumber(row["trip_id"]),
  };
}

/** 一个时间范围内、已经按天分组的展示数据。 */
export interface RangeBundle {
  readonly days: DaySummary[];
  readonly pointsByDay: Map<string, TrackPointSample[]>;
  readonly staysByDay: Map<string, StayRecord[]>;
  readonly gaps: DayGap[];
}

/**
 * 一次取回整个范围。
 *
 * 按天分组是刻意的：画线、停留吸附、断点判定都是"日内"的概念，
 * 把这些点拼成一条长链再切段，跨午夜的连接会被当成真实轨迹。
 */
export function loadRange(db: SqlDriver, range: Range): RangeBundle {
  const days = db.all(SQL.daysInRange, [range.from, range.to]).map(summarize);

  const pointsByDay = new Map<string, TrackPointSample[]>();
  for (const row of db.all(SQL.pointsInRange, [range.from, range.to])) {
    const dayKey = asString(row["day_key"]);
    const sample: TrackPointSample = {
      timestampMs: asNumber(row["ts"]),
      point: { latitude: asNumber(row["latitude"]), longitude: asNumber(row["longitude"]) },
      accuracyMeters: asNumber(row["accuracy_m"]),
    };
    const list = pointsByDay.get(dayKey);
    if (list) list.push(sample);
    else pointsByDay.set(dayKey, [sample]);
  }

  const staysByDay = new Map<string, StayRecord[]>();
  for (const row of db.all(SQL.staysInRange, [range.from, range.to])) {
    const dayKey = asString(row["day_key"]);
    const stay: StayRecord = {
      startMs: asNumber(row["start_ts"]),
      endMs: asNumber(row["end_ts"]),
      point: { latitude: asNumber(row["latitude"]), longitude: asNumber(row["longitude"]) },
      radiusMeters: asNumber(row["radius_m"]),
      placeId: asNullableNumber(row["place_id"]),
      labelSource: asString(row["label_source"]),
    };
    const list = staysByDay.get(dayKey);
    if (list) list.push(stay);
    else staysByDay.set(dayKey, [stay]);
  }

  const gaps: DayGap[] = db.all(SQL.gapsInRange, [range.from, range.to]).map((row) => ({
    startMs: asNumber(row["start_ts"]),
    endMs: asNumber(row["end_ts"]),
    reason: asString(row["reason"]),
  }));

  return { days, pointsByDay, staysByDay, gaps };
}

/** 库里最早/最晚的一天，用来给"全部"和日历定边界。 */
export function dataBounds(db: SqlDriver): { first: string | null; last: string | null } {
  const row = db.one(SQL.bounds);
  if (!row) return { first: null, last: null };
  return {
    first: row["first"] === null ? null : asString(row["first"]),
    last: row["last"] === null ? null : asString(row["last"]),
  };
}

/**
 * `route_override.points` 的形状：`[[lon,lat],...]`。
 *
 * 注意是**经度在前**。写反了轨迹会跑到南极洲附近 —— 这类错误在没有底图的
 * 画布上看起来只是"一条线"，所以解析失败时宁可返回空数组。
 */
export function parseLonLatPairs(json: string): GeoPoint[] {
  const parsed = safeParse(json);
  if (!Array.isArray(parsed)) return [];
  return parsed.flatMap((pair) => {
    const point = toPoint(pair);
    return point ? [point] : [];
  });
}

/** `track_edit.segments` 的形状：`[[[lon,lat],...],...]`。 */
export function parseSegments(json: string): GeoPoint[][] {
  const parsed = safeParse(json);
  if (!Array.isArray(parsed)) return [];
  return parsed.flatMap((segment) => {
    if (!Array.isArray(segment)) return [];
    const points = segment.flatMap((pair) => {
      const point = toPoint(pair);
      return point ? [point] : [];
    });
    return points.length > 0 ? [points] : [];
  });
}

function toPoint(value: unknown): GeoPoint | null {
  if (!Array.isArray(value) || value.length < 2) return null;
  const longitude = asNumberOrNull(value[0]);
  const latitude = asNumberOrNull(value[1]);
  if (latitude === null || longitude === null) return null;
  return { latitude, longitude };
}

function safeParse(json: string): unknown {
  try {
    return JSON.parse(json) as unknown;
  } catch {
    return null;
  }
}

function asNumber(value: unknown, fallback = 0): number {
  return asNumberOrNull(value) ?? fallback;
}

function asNumberOrNull(value: unknown): number | null {
  if (typeof value === "number" && Number.isFinite(value)) return value;
  if (typeof value === "bigint") return Number(value);
  if (typeof value === "string" && value.trim() !== "") {
    const parsed = Number(value);
    return Number.isFinite(parsed) ? parsed : null;
  }
  return null;
}

function asNullableNumber(value: unknown): number | null {
  return value === null || value === undefined ? null : asNumberOrNull(value);
}

function asString(value: unknown, fallback = ""): string {
  if (typeof value === "string") return value;
  if (typeof value === "number" || typeof value === "bigint") return String(value);
  return fallback;
}
