import type { Range } from "../domain/analytics";

/** `2026-10-30 – 2026-11-30` → `10月30日 – 11月30日`；跨年才带年份。 */
export function formatRangeLabel(range: Range): string {
  if (range.from === "0000-01-01") return `截至 ${formatDayKey(range.to)}`;

  const from = splitDayKey(range.from);
  const to = splitDayKey(range.to);

  if (from.year !== to.year) {
    return `${formatDayKey(range.from)} – ${formatDayKey(range.to)}`;
  }
  if (from.month === to.month) {
    return `${from.month}月${from.day}日 – ${to.day}日`;
  }
  return `${from.month}月${from.day}日 – ${to.month}月${to.day}日`;
}

/** `2026-11-30` → `2026年11月30日`。 */
export function formatDayKey(dayKey: string): string {
  const { year, month, day } = splitDayKey(dayKey);
  return `${year}年${month}月${day}日`;
}

/** `2026-11-30` → `11月30日`。 */
export function formatDayKeyShort(dayKey: string): string {
  const { month, day } = splitDayKey(dayKey);
  return `${month}月${day}日`;
}

export function splitDayKey(dayKey: string): { year: number; month: number; day: number } {
  const [year, month, day] = dayKey.split("-").map(Number);
  return { year: year ?? 0, month: month ?? 1, day: day ?? 1 };
}

/** `2026-11` → `2026年11月`。 */
export function formatMonthKey(monthKey: string): string {
  const [year, month] = monthKey.split("-").map(Number);
  return `${year}年${month}月`;
}

/** 月份前后移动，`2026-01` 往前是 `2025-12`。 */
export function shiftMonth(monthKey: string, delta: number): string {
  const [year, month] = monthKey.split("-").map(Number);
  const date = new Date(year!, month! - 1 + delta, 1);
  const pad = (value: number): string => String(value).padStart(2, "0");
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}`;
}
