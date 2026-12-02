/**
 * 日期键与时间格式。
 *
 * 与 Android 端一致：`yyyy-MM-dd`，按**浏览器本地时区**划分。
 * 不做「跨天归并」——23:58 还在路上会自然分成两天，否则日统计和月历都会失真。
 */

const pad2 = (value: number): string => String(value).padStart(2, "0");

export function dayKeyOf(timestampMs: number): string {
  const date = new Date(timestampMs);
  return `${date.getFullYear()}-${pad2(date.getMonth() + 1)}-${pad2(date.getDate())}`;
}

/** 日期键 → 当天本地 0 点的时间戳。 */
export function startOfDay(dayKey: string): number {
  const [year, month, day] = dayKey.split("-").map(Number);
  return new Date(year!, month! - 1, day!).getTime();
}

/** 日期键 → `2026年11月30日 周一`。 */
export function formatDayTitle(dayKey: string): string {
  const date = new Date(startOfDay(dayKey));
  const weekday = ["周日", "周一", "周二", "周三", "周四", "周五", "周六"][date.getDay()];
  return `${date.getFullYear()}年${date.getMonth() + 1}月${date.getDate()}日 ${weekday}`;
}

/** 日期键 → `11月29日 周日`。 */
export function formatDayShort(dayKey: string): string {
  const date = new Date(startOfDay(dayKey));
  const weekday = ["周日", "周一", "周二", "周三", "周四", "周五", "周六"][date.getDay()];
  return `${date.getMonth() + 1}月${date.getDate()}日 ${weekday}`;
}

/** 日期键 → `2026年11月`，日期列表按月分组用。 */
export function monthLabelOf(dayKey: string): string {
  const [year, month] = dayKey.split("-");
  return `${year}年${Number(month)}月`;
}

/** 时间戳 → `14:05`。 */
export function formatClock(timestampMs: number): string {
  const date = new Date(timestampMs);
  return `${pad2(date.getHours())}:${pad2(date.getMinutes())}`;
}

/** 毫秒 → `2 小时 15 分` / `45 分钟` / `0 分钟`。 */
export function formatDuration(millis: number): string {
  const totalMinutes = Math.round(millis / 60_000);
  if (totalMinutes < 60) return `${totalMinutes} 分钟`;
  const hours = Math.floor(totalMinutes / 60);
  const minutes = totalMinutes % 60;
  return minutes === 0 ? `${hours} 小时` : `${hours} 小时 ${minutes} 分`;
}

/** 米 → `1.2 公里` / `860 米`。 */
export function formatDistance(meters: number): string {
  if (meters < 1000) return `${Math.round(meters)} 米`;
  return `${(meters / 1000).toFixed(meters < 10_000 ? 1 : 0)} 公里`;
}
