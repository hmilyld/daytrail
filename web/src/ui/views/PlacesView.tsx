import { useEffect, useMemo, useState } from "react";
import type { AnalyticsPayload } from "../../db/protocol";
import type { PlaceStat, PlaceVisit } from "../../domain/analytics";
import { dayKeyOf, formatClock, formatDuration } from "../../domain/dayKeys";
import { formatDayKeyShort, formatMonthKey, formatRangeLabel } from "../labels";

interface Props {
  readonly analytics: AnalyticsPayload;
}

type SortKey = "time" | "days" | "recent";

const SORTS: { id: SortKey; label: string }[] = [
  { id: "time", label: "按停留时长" },
  { id: "days", label: "按天数" },
  { id: "recent", label: "按最近访问" },
];

/**
 * 地点页的形态是「目录 + 详情」，两栏各自滚动、整页高度固定在视口内。
 *
 * 为什么不用表格铺在页面上：地点数量和到访次数都是只增不减的，
 * 一个 200 个地点 × 每个几百次到访的表格会把页面拉成几万像素，
 * 而且"表格滚动"和"页面滚动"混在一起，滚着滚着就不知道自己在哪一格。
 *
 * 右侧刻意按**月**分组：到访记录再多，先按月看趋势（柱状），
 * 再看某个月的具体几天，比一条平铺的长列表好定位得多。
 */
export function PlacesView({ analytics }: Props) {
  const [query, setQuery] = useState("");
  const [sort, setSort] = useState<SortKey>("time");
  const [selectedId, setSelectedId] = useState<number | null>(null);

  const sorted = useMemo(() => {
    const list = [...analytics.places];
    switch (sort) {
      case "days":
        list.sort((left, right) => right.visits - left.visits || right.totalMillis - left.totalMillis);
        break;
      case "recent":
        list.sort((left, right) => right.lastSeenMs - left.lastSeenMs);
        break;
      default:
        list.sort((left, right) => right.totalMillis - left.totalMillis);
    }
    const keyword = query.trim();
    if (!keyword) return list;
    return list.filter((entry) => (entry.place.label ?? "未命名地点").includes(keyword));
  }, [analytics.places, sort, query]);

  const selected: PlaceStat | null = useMemo(
    () => sorted.find((entry) => entry.place.id === selectedId) ?? sorted[0] ?? null,
    [sorted, selectedId],
  );

  // 选中项被搜索过滤掉（或者第一次进来）时，落回列表第一条
  useEffect(() => {
    if (selected && selected.place.id !== selectedId) setSelectedId(selected.place.id);
  }, [selected, selectedId]);

  const visits = useMemo(
    () =>
      selected ? analytics.visits.filter((visit) => visit.placeId === selected.place.id) : [],
    [analytics.visits, selected],
  );

  const months = useMemo(() => {
    const counts = new Map<string, number>();
    for (const visit of visits) {
      const month = visit.dayKey.slice(0, 7);
      counts.set(month, (counts.get(month) ?? 0) + 1);
    }
    return [...counts.entries()]
      .map(([key, count]) => ({ key, count }))
      .sort((left, right) => (left.key < right.key ? -1 : 1));
  }, [visits]);

  const grouped = useMemo(() => {
    const byMonth = new Map<string, Map<string, PlaceVisit[]>>();
    for (const visit of visits) {
      const month = visit.dayKey.slice(0, 7);
      let days = byMonth.get(month);
      if (!days) {
        days = new Map();
        byMonth.set(month, days);
      }
      const list = days.get(visit.dayKey);
      if (list) list.push(visit);
      else days.set(visit.dayKey, [visit]);
    }

    return [...byMonth.entries()]
      // 月份倒序：最近的在上
      .sort((left, right) => (left[0] < right[0] ? 1 : -1))
      .map(([month, days]) => ({
        month,
        count: [...days.values()].reduce((sum, list) => sum + list.length, 0),
        days: [...days.entries()]
          .sort((left, right) => (left[0] < right[0] ? 1 : -1))
          // 一天里可能有多段停留，按时间正序读起来才顺
          .map(([dayKey, list]) => ({ dayKey, items: [...list].sort((a, b) => a.startMs - b.startMs) })),
      }));
  }, [visits]);

  if (analytics.places.length === 0) {
    return (
      <div className="view">
        <header className="view-head">
          <h1>地点</h1>
          <p className="view-sub">{formatRangeLabel(analytics.range)}</p>
        </header>
        <section className="panel">
          <p className="hint">
            这个范围里没有识别到停留。数据缺失很多，或者时间范围太短（少于 8 分钟的停留不算停留）。
          </p>
        </section>
      </div>
    );
  }

  const totalMillis = analytics.places.reduce((sum, entry) => sum + entry.totalMillis, 0);
  const maxMillis = Math.max(...analytics.places.map((entry) => entry.totalMillis), 1);

  return (
    <div className="view view-places">
      <header className="view-head">
        <h1>地点</h1>
        <p className="view-sub">
          {formatRangeLabel(analytics.range)} · {analytics.places.length} 个地点 ·{" "}
          {formatDuration(totalMillis)} 在停留
        </p>
      </header>

      <div className="places-workbench">
        <section className="places-pane" aria-label="地点列表">
          <div className="places-pane-head">
            <div className="places-tools">
              <input
                className="field"
                type="search"
                value={query}
                placeholder="搜索地点"
                aria-label="搜索地点"
                onChange={(event) => setQuery(event.target.value)}
              />
              <select
                className="field"
                value={sort}
                aria-label="排序方式"
                onChange={(event) => setSort(event.target.value as SortKey)}
              >
                {SORTS.map((item) => (
                  <option key={item.id} value={item.id}>
                    {item.label}
                  </option>
                ))}
              </select>
            </div>
            <p className="places-count">
              {query.trim() ? `${sorted.length} / ${analytics.places.length}` : `${sorted.length}`} 个地点
            </p>
          </div>

          <div className="places-scroll">
            {sorted.map((entry) => {
              const label = entry.place.label ?? "未命名地点";
              return (
                <button
                  key={entry.place.id}
                  type="button"
                  className="place-row"
                  aria-current={entry.place.id === selected?.place.id ? "true" : undefined}
                  onClick={() => setSelectedId(entry.place.id)}
                >
                  <span className="place-name">{label}</span>
                  <span className="place-days">{entry.visits} 天</span>
                  <span className="place-bar">
                    <i style={{ width: `${Math.max(3, (entry.totalMillis / maxMillis) * 100)}%` }} />
                  </span>
                  <span className="place-sub">{formatDuration(entry.totalMillis)}</span>
                </button>
              );
            })}
            {sorted.length === 0 ? (
              <p className="hint" style={{ padding: "16px 10px" }}>
                没有匹配「{query.trim()}」的地点。
              </p>
            ) : null}
          </div>
        </section>

        <section className="places-pane" aria-label="地点详情">
          {selected ? (
            <>
              <header className="place-detail-head">
                <div className="place-detail-title">
                  <h2>{selected.place.label ?? "未命名地点"}</h2>
                  {selected.place.labelSource === "auto" ? <span className="tag">自动命名</span> : null}
                </div>
                <div className="place-detail-stats">
                  <span>
                    天数<b>{selected.visits}</b>
                  </span>
                  <span>
                    停留<b>{visits.length} 次</b>
                  </span>
                  <span>
                    共<b>{formatDuration(selected.totalMillis)}</b>
                  </span>
                  <span>
                    平均每天<b>{formatDuration(selected.averageMillis)}</b>
                  </span>
                  <span>
                    最近<b>{formatDayKeyShort(dayKeyOf(selected.lastSeenMs))}</b>
                  </span>
                </div>
              </header>

              {/* 只有一个月份时这张图没有信息量，省掉 */}
              {months.length > 1 ? <MonthBars months={months} /> : null}

              <div className="places-scroll">
                {grouped.map((group) => (
                  <div key={group.month}>
                    <div className="visit-month">
                      {formatMonthKey(group.month)} · {group.count} 次
                    </div>
                    {group.days.map((day) => (
                      <div key={day.dayKey} className="visit-day">
                        <div className="visit-day-head">
                          <span>{formatDayKeyShort(day.dayKey)}</span>
                          <em>{weekdayOf(day.dayKey)}</em>
                          {day.items.length > 1 ? <b>· {day.items.length} 段</b> : null}
                        </div>
                        <ol className="visitlist">
                          {day.items.map((visit) => (
                            <li key={`${visit.dayKey}-${visit.startMs}`}>
                              <span className="visitlist-time">
                                {formatClock(visit.startMs)} – {formatClock(visit.endMs)}
                              </span>
                              <span className="visitlist-duration">
                                {formatDuration(visit.endMs - visit.startMs)}
                              </span>
                            </li>
                          ))}
                        </ol>
                      </div>
                    ))}
                  </div>
                ))}
                {visits.length === 0 ? (
                  <p className="hint" style={{ padding: "16px 18px" }}>
                    这个地点在这个范围里没有停留记录。
                  </p>
                ) : null}
              </div>
            </>
          ) : (
            <div className="placeholder">
              <h2>选一个地点</h2>
              <p>左边列表里的地点会显示每一次到访的时间段。</p>
            </div>
          )}
        </section>
      </div>
    </div>
  );
}

/** 每月到访次数。次数只是"来过几次"，时长在列表里另有显示。 */
function MonthBars({ months }: { months: { key: string; count: number }[] }) {
  const max = Math.max(...months.map((month) => month.count), 1);
  // 月份多了就隔一个标一次，否则标签会挤成一团
  const labelEvery = months.length > 12 ? 2 : 1;

  return (
    <div
      className="monthbars"
      role="img"
      aria-label={`按月到访次数：${months.map((month) => `${formatMonthKey(month.key)} ${month.count} 次`).join("，")}`}
    >
      {months.map((month, index) => (
        <div key={month.key} className="monthbar" title={`${formatMonthKey(month.key)} · ${month.count} 次`}>
          <div className="monthbar-track">
            <i style={{ height: `${Math.max(6, (month.count / max) * 100)}%` }} />
          </div>
          <span>{index % labelEvery === 0 ? `${Number(month.key.slice(5))}月` : ""}</span>
        </div>
      ))}
    </div>
  );
}

function weekdayOf(dayKey: string): string {
  const [year, month, day] = dayKey.split("-").map(Number);
  return ["周日", "周一", "周二", "周三", "周四", "周五", "周六"][
    new Date(year!, month! - 1, day!).getDay()
  ]!;
}
