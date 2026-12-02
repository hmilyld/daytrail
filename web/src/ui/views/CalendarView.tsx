import { useEffect, useMemo, useState } from "react";
import type { AnalyticsPayload } from "../../db/protocol";
import type { DayBundle } from "../../db/repository";
import { formatDistance } from "../../domain/dayKeys";
import type { AmapConfig } from "../../map/amap";
import { DayDetail } from "../DayDetail";
import { formatMonthKey, shiftMonth, splitDayKey } from "../labels";
import { IconChevronLeft, IconChevronRight } from "../icons";

const WEEKDAY_HEADERS = ["日", "一", "二", "三", "四", "五", "六"];

interface Props {
  readonly analytics: AnalyticsPayload;
  readonly selectedDay: string | null;
  readonly bundle: DayBundle | null;
  readonly onSelectDay: (dayKey: string) => void;
  readonly amapConfig: AmapConfig | null;
  readonly onOpenSettings: () => void;
}

/**
 * 日历 + 单日详情。
 *
 * 日历回答"这个月哪天出门多"，点进去才是那一天的细节。
 * 范围之外的日子仍然画出来，但变淡且不可点 —— 否则一个只选了 30 天的范围
 * 会让其余格子变成空洞，看起来像数据丢了。
 */
export function CalendarView({
  analytics,
  selectedDay,
  bundle,
  onSelectDay,
  amapConfig,
  onOpenSettings,
}: Props) {
  const [month, setMonth] = useState(() => analytics.range.to.slice(0, 7));

  useEffect(() => {
    setMonth(analytics.range.to.slice(0, 7));
  }, [analytics.range.to]);

  const byDay = useMemo(
    () => new Map(analytics.days.map((day) => [day.dateKey, day])),
    [analytics.days],
  );

  const { year, month: monthNumber } = splitDayKey(`${month}-01`);
  const firstWeekday = new Date(year, monthNumber - 1, 1).getDay();
  const daysInMonth = new Date(year, monthNumber, 0).getDate();

  const monthMax = useMemo(() => {
    let max = 0;
    for (const day of analytics.days) {
      if (day.dateKey.startsWith(month)) max = Math.max(max, day.distanceMeters);
    }
    return max;
  }, [analytics.days, month]);

  const monthDays = useMemo(
    () => analytics.days.filter((day) => day.dateKey.startsWith(month)),
    [analytics.days, month],
  );
  const monthDistance = monthDays.reduce((sum, day) => sum + day.distanceMeters, 0);

  const minMonth = analytics.range.from.slice(0, 7);
  const maxMonth = analytics.range.to.slice(0, 7);

  const cells: (string | null)[] = [
    ...Array.from({ length: firstWeekday }, () => null),
    ...Array.from({ length: daysInMonth }, (_, index) => {
      const day = index + 1;
      return `${month}-${String(day).padStart(2, "0")}`;
    }),
  ];
  while (cells.length % 7 !== 0) cells.push(null);

  return (
    <div className="view">
      <header className="view-head">
        <h1>日历</h1>
        <p className="view-sub">
          {monthDays.length} 天有记录 · {formatDistance(monthDistance)}
        </p>
      </header>

      <div className="columns columns-calendar">
        <section className="panel">
          <div className="calendar-head">
            <button
              type="button"
              className="btn ghost"
              onClick={() => setMonth(shiftMonth(month, -1))}
              disabled={shiftMonth(month, -1) < minMonth}
              aria-label="上个月"
            >
              <IconChevronLeft size={16} />
            </button>
            <h2>{formatMonthKey(month)}</h2>
            <button
              type="button"
              className="btn ghost"
              onClick={() => setMonth(shiftMonth(month, 1))}
              disabled={shiftMonth(month, 1) > maxMonth}
              aria-label="下个月"
            >
              <IconChevronRight size={16} />
            </button>
          </div>

          <div
            className="calendar-grid"
            role="group"
            aria-label={`${formatMonthKey(month)}的活动日历`}
          >
            {WEEKDAY_HEADERS.map((label) => (
              <div key={label} className="calendar-weekday" aria-hidden="true">
                {label}
              </div>
            ))}

            {cells.map((dayKey, index) => {
              if (dayKey === null) {
                return <div key={`blank-${index}`} className="calendar-cell blank" aria-hidden="true" />;
              }

              const day = byDay.get(dayKey);
              const inRange = dayKey >= analytics.range.from && dayKey <= analytics.range.to;
              const selected = dayKey === selectedDay;
              const ratio = day && monthMax > 0 ? day.distanceMeters / monthMax : 0;
              const tint = Math.round(6 + ratio * 34);

              return (
                <button
                  key={dayKey}
                  type="button"
                  disabled={!inRange || !day}
                  aria-current={selected ? "date" : undefined}
                  className={`calendar-cell${selected ? " selected" : ""}${inRange ? "" : " out"}${
                    day ? "" : " empty"
                  }`}
                  style={
                    day && inRange
                      ? {
                          background: `color-mix(in srgb, var(--accent) ${tint}%, var(--surface))`,
                        }
                      : undefined
                  }
                  onClick={() => onSelectDay(dayKey)}
                  aria-label={
                    day
                      ? `${dayKey}，${formatDistance(day.distanceMeters)}，${day.pointCount} 个采样点`
                      : `${dayKey}，没有记录`
                  }
                >
                  <span className="calendar-daynum">{Number(dayKey.slice(8))}</span>
                  {day ? <span className="calendar-km">{formatDistance(day.distanceMeters)}</span> : null}
                </button>
              );
            })}
          </div>

          <p className="panel-note">
            颜色深浅是当天里程的相对值；格子外面变淡的是这个时间范围之外的日子。
          </p>
        </section>

        <section className="panel panel-flush">
          {selectedDay ? (
            <DayDetail
              dayKey={selectedDay}
              summary={byDay.get(selectedDay) ?? null}
              bundle={bundle}
              places={analytics.places.map((entry) => entry.place)}
              amapConfig={amapConfig}
              onOpenSettings={onOpenSettings}
            />
          ) : (
            <div className="placeholder" style={{ padding: "56px 24px" }}>
              <h2>选一天看细节</h2>
              <p>点左边日历里的任意一天。</p>
            </div>
          )}
        </section>
      </div>
    </div>
  );
}
