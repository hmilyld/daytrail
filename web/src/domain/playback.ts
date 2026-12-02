import { bearingDegrees, distanceMeters } from "./geo";
import type { GeoPoint } from "./types";

/**
 * 回放采样点：`[时间戳, 纬度, 经度]`。
 *
 * 用数组而不是对象：一年的数据能有几万个点，`{t, lat, lon}` 的键名会
 * 在 postMessage 的结构化克隆里多占一倍的字节。
 */
export type PlaybackSample = readonly [number, number, number];

export interface PlaybackDay {
  readonly dayKey: string;
  readonly samples: readonly PlaybackSample[];
}

export interface Timeline {
  readonly samples: readonly PlaybackSample[];
  /** 到每个采样点的累计里程（米）。 */
  readonly cumulative: readonly number[];
  /** `gaps[i]` = 从第 i 个点到第 i+1 个点跨过了数据缺失。 */
  readonly gaps: readonly boolean[];
  /**
   * `deadAir[i]` = 这一段在画面上没有可见位移：停在原地，或者整段是数据缺失。
   *
   * 播放时按它快进。数据缺失也算 —— 缺失段里小人会被直接放到下一段的起点然后停住，
   * 那是回放里最长的"不动"（实测有 3 小时的），不快进就是盯着一个点看几分钟。
   */
  readonly deadAir: readonly boolean[];
  readonly startMs: number;
  readonly endMs: number;
}

export interface PlaybackPosition {
  readonly point: GeoPoint;
  /** 前进方向（度）。静止时为上一段的方向，用于让箭头有朝向。 */
  readonly bearing: number;
  /** 当前段瞬时速度，米/秒。 */
  readonly speedMps: number;
  readonly distanceMeters: number;
  readonly index: number;
  readonly inGap: boolean;
}

/**
 * 超过这个间隔视为数据缺失：不插值，播放头直接跳过去。
 *
 * 取 30 分钟而不是日汇总用的 10 分钟：省电档的采样间隔本身就是 10 分钟，
 * 用 10 分钟当回放阈值会把**正常采样**判成缺失，小人一路在"跳"。
 * 真正的缺失（隧道、关机）通常是小时级。
 */
export const PLAYBACK_GAP_MS = 30 * 60_000;

/** 相邻两点位移小于它就当作"停在原地"。停留吸附之后，停留段内的点坐标完全相同。 */
const STILL_THRESHOLD_METERS = 8;
/**
 * 把多天的点拼成一条时间轴。
 *
 * 两件事不能省：
 * - **按本地小时过滤**：只看"上下班时段"的回放和全天回放完全是两个故事；
 * - **保留缺失段的标记**：跨过 8 小时的洞如果做插值，小人会以几百公里的时速
 *   横穿城市，比直接跳过去难解释得多。
 */
export function buildTimeline(
  days: readonly PlaybackDay[],
  hourFrom = 0,
  hourTo = 24,
  gapMs = PLAYBACK_GAP_MS,
): Timeline {
  const samples: PlaybackSample[] = [];

  const includeHour = (timestampMs: number): boolean => {
    if (hourFrom <= 0 && hourTo >= 24) return true;
    const hour = new Date(timestampMs).getHours();
    return hour >= hourFrom && hour < hourTo;
  };

  for (const day of days) {
    for (const sample of day.samples) {
      if (includeHour(sample[0])) samples.push(sample);
    }
  }

  samples.sort((left, right) => left[0] - right[0]);

  const cumulative = new Array<number>(samples.length).fill(0);
  const gaps = new Array<boolean>(Math.max(samples.length - 1, 0)).fill(false);
  const deadAir = new Array<boolean>(Math.max(samples.length - 1, 0)).fill(false);

  for (let index = 1; index < samples.length; index += 1) {
    const previous = samples[index - 1]!;
    const current = samples[index]!;
    const from = { latitude: previous[1], longitude: previous[2] };
    const to = { latitude: current[1], longitude: current[2] };

    const elapsed = current[0] - previous[0];
    const moved = distanceMeters(from, to);
    const isGap = elapsed > gapMs;
    gaps[index - 1] = isGap;
    // 一天里大部分时间人是停着的（上班、在家），缺失段里小人也是停住的；
    // 两种情况播放时都要快进，否则"看一天"就是盯着一个不动的点。
    deadAir[index - 1] = isGap || moved < STILL_THRESHOLD_METERS;
    // 缺失段不计入里程：那里的位移是"跳变"，不是真的走出来的
    cumulative[index] = cumulative[index - 1]! + (isGap ? 0 : moved);
  }

  return {
    samples,
    cumulative,
    gaps,
    deadAir,
    startMs: samples.length > 0 ? samples[0]![0] : 0,
    endMs: samples.length > 0 ? samples[samples.length - 1]![0] : 0,
  };
}

/** 二分找到 `t` 落在哪一个区间：`samples[i].t <= t < samples[i+1].t`。 */
export function indexAt(samples: readonly PlaybackSample[], timestampMs: number): number {
  if (samples.length === 0) return -1;
  if (timestampMs <= samples[0]![0]) return 0;
  if (timestampMs >= samples[samples.length - 1]![0]) return samples.length - 1;

  let low = 0;
  let high = samples.length - 1;
  while (low + 1 < high) {
    const middle = (low + high) >> 1;
    if (samples[middle]![0] <= timestampMs) low = middle;
    else high = middle;
  }
  return low;
}

/**
 * 某一时刻的位置。
 *
 * 缺失段内**不插值**：直接停在下一个点上，等时间走到那一格再跳。
 * 这比"以 900 km/h 横穿"诚实得多。
 */
export function positionAt(timeline: Timeline, timestampMs: number): PlaybackPosition | null {
  const { samples, cumulative, gaps } = timeline;
  if (samples.length === 0) return null;

  const index = indexAt(samples, timestampMs);
  const current = samples[index]!;
  const next = samples[index + 1];

  const currentPoint = { latitude: current[1], longitude: current[2] };

  if (!next) {
    const previous = samples[index - 1];
    return {
      point: currentPoint,
      bearing: previous ? bearingOf(previous, current) : 0,
      speedMps: 0,
      distanceMeters: cumulative[index]!,
      index,
      inGap: false,
    };
  }

  const nextPoint = { latitude: next[1], longitude: next[2] };
  const elapsed = next[0] - current[0];

  if (gaps[index]) {
    return {
      point: nextPoint,
      bearing: bearingOf(current, next),
      speedMps: 0,
      distanceMeters: cumulative[index + 1]!,
      index: index + 1,
      inGap: true,
    };
  }

  const ratio = elapsed <= 0 ? 0 : Math.min(Math.max((timestampMs - current[0]) / elapsed, 0), 1);
  return {
    point: {
      latitude: currentPoint.latitude + (nextPoint.latitude - currentPoint.latitude) * ratio,
      longitude: currentPoint.longitude + (nextPoint.longitude - currentPoint.longitude) * ratio,
    },
    bearing: bearingOf(current, next),
    speedMps: elapsed <= 0 ? 0 : distanceMeters(currentPoint, nextPoint) / (elapsed / 1000),
    distanceMeters: cumulative[index]! + (cumulative[index + 1]! - cumulative[index]!) * ratio,
    index,
    inGap: false,
  };
}

function bearingOf(from: PlaybackSample, to: PlaybackSample): number {
  return bearingDegrees(
    { latitude: from[1], longitude: from[2] },
    { latitude: to[1], longitude: to[2] },
  );
}

/**
 * 已经走过的折线（用于画"尾迹"）。
 *
 * 缺失段处断开：否则尾迹会把隧道两头连成一条穿越建筑的直线。
 *
 * `fromIndex` 用来只取末尾一段：一年的数据有几万个点，每帧从头描一遍
 * 会把帧时间吃光，而更早的部分本来就有浅色的全程轨迹打底。
 */
export function trailUpTo(timeline: Timeline, index: number, fromIndex = 0): GeoPoint[][] {
  const { samples, gaps } = timeline;
  if (samples.length === 0) return [];

  const end = Math.min(index, samples.length - 1);
  const start = Math.max(0, Math.min(fromIndex, end));

  const parts: GeoPoint[][] = [];
  let current: GeoPoint[] = [];

  for (let cursor = start; cursor <= end; cursor += 1) {
    const sample = samples[cursor]!;
    current.push({ latitude: sample[1], longitude: sample[2] });
    if (cursor < samples.length - 1 && gaps[cursor]) {
      if (current.length > 1) parts.push(current);
      current = [];
    }
  }
  if (current.length > 1) parts.push(current);
  return parts;
}

/** `秒/秒` → 方便显示的速度：km/h。 */
export function toKmh(metersPerSecond: number): number {
  return metersPerSecond * 3.6;
}
