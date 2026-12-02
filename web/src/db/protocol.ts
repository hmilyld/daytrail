import type { DaySummary, Place } from "../domain/types";
import type { DayBundle } from "./repository";
import type {
  DayTrack,
  HeatCell,
  PlaceStat,
  PlaceVisit,
  Range,
  TimeBucket,
  Totals,
} from "../domain/analytics";
import type { PlaybackDay } from "../domain/playback";

/** 打开一份备份后的第一印象，用来判断"这份数据到底有没有东西"。 */
export interface OpenResult {
  readonly userVersion: number;
  readonly dayCount: number;
  readonly placeCount: number;
  readonly firstDay: string | null;
  readonly lastDay: string | null;
}

/** 一个时间范围内的全部分析结果，一次取回。 */
export interface AnalyticsPayload {
  readonly range: Range;
  readonly bounds: { readonly first: string | null; readonly last: string | null };
  readonly days: DaySummary[];
  readonly totals: Totals;
  /** 热区格子，按计数降序。 */
  readonly heat: HeatCell[];
  readonly hours: TimeBucket[];
  readonly weekdays: TimeBucket[];
  /** 7×24，行 = 周日..周六，列 = 0..23 时，值为移动毫秒。 */
  readonly matrix: number[][];
  readonly places: PlaceStat[];
  /** 每一次到访（停留段），地点页用来列出"哪天几点在这儿"。 */
  readonly visits: PlaceVisit[];
  /** 每天的折线与停留，按日期升序。热区用不到，回放/地图用。 */
  readonly tracks: DayTrack[];
  /** 回放用的带时间戳采样点，按天分组。 */
  readonly playback: PlaybackDay[];
}

/**
 * 主线程 ↔ Worker 的消息协议。
 *
 * 所有请求都带自增 id：页面可能同时发多个查询（切换日期时尤其常见），
 * 没有 id 就无法把乱序的响应配回去。
 */
/**
 * 主线程 → Worker 的请求体（不含 id）。
 *
 * 拆成不带 id 的联合，是为了让 `send()` 的参数保留判别联合的收窄能力：
 * 直接对 `WorkerRequest` 做 `Omit<..., "id">` 会把联合压成一个对象，
 * `bytes` / `dayKey` 这类成员字段就丢了。
 */
export type RequestPayload =
  | { readonly type: "open"; readonly bytes: ArrayBuffer }
  | { readonly type: "days" }
  | { readonly type: "day"; readonly dayKey: string }
  | { readonly type: "places" }
  | { readonly type: "analytics"; readonly from: string; readonly to: string };

export type WorkerRequest = RequestPayload & { readonly id: number };

export interface WorkerResponseMap {
  open: OpenResult;
  days: DaySummary[];
  day: DayBundle;
  places: Place[];
  analytics: AnalyticsPayload;
}

export type WorkerResponse =
  | { readonly id: number; readonly ok: true; readonly data: unknown }
  | { readonly id: number; readonly ok: false; readonly error: string };
