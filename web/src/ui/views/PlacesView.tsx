import { useMemo, useState } from "react";
import type { AnalyticsPayload } from "../../db/protocol";
import { dayKeyOf, formatClock, formatDuration } from "../../domain/dayKeys";
import { HeatCanvas } from "../HeatCanvas";
import { formatDayKeyShort, formatRangeLabel } from "../labels";

interface Props {
  readonly analytics: AnalyticsPayload;
}

/**
 * 地点排行。
 *
 * 排序用"总停留时长"而不是"次数"：每天回家两次、去公司一次，
 * 按次数排会把家排到公司前面，但用户想知道的是"我把时间花在哪了"。
 * 选中一个地点后，右侧列的是**每一次到访**的具体日期与时间段 ——
 * "上周三下午我在客户现场待了三个小时"这类问题只能这样回答。
 */
export function PlacesView({ analytics }: Props) {
  const [selectedId, setSelectedId] = useState<number | null>(null);

  const selected = useMemo(() => {
    if (analytics.places.length === 0) return null;
    return analytics.places.find((entry) => entry.place.id === selectedId) ?? analytics.places[0]!;
  }, [analytics.places, selectedId]);

  const visits = useMemo(() => {
    if (!selected) return [];
    return analytics.visits.filter((visit) => visit.placeId === selected.place.id);
  }, [analytics.visits, selected]);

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

  return (
    <div className="view">
      <header className="view-head">
        <h1>地点</h1>
        <p className="view-sub">
          {formatRangeLabel(analytics.range)} · {analytics.places.length} 个地点 ·{" "}
          {formatDuration(totalMillis)} 在停留
        </p>
      </header>

      <div className="columns columns-wide-left">
        <section className="panel panel-flush">
          <table className="table">
            <thead>
              <tr>
                <th scope="col">地点</th>
                <th scope="col" className="numeric">
                  天数
                </th>
                <th scope="col" className="numeric">
                  总时长
                </th>
                <th scope="col" className="numeric">
                  平均每次
                </th>
                <th scope="col">最近一次</th>
              </tr>
            </thead>
            <tbody>
              {analytics.places.map((entry) => {
                const isSelected = selected?.place.id === entry.place.id;
                return (
                  <tr
                    key={entry.place.id}
                    aria-selected={isSelected}
                    className={isSelected ? "selected" : undefined}
                  >
                    <th scope="row">
                      <button
                        type="button"
                        className="linkish"
                        onClick={() => setSelectedId(entry.place.id)}
                      >
                        {entry.place.label ?? "未命名地点"}
                      </button>
                      {entry.place.labelSource === "auto" ? (
                        <span className="tag">自动命名</span>
                      ) : null}
                    </th>
                    <td className="numeric">{entry.visits}</td>
                    <td className="numeric">{formatDuration(entry.totalMillis)}</td>
                    <td className="numeric">{formatDuration(entry.averageMillis)}</td>
                    <td>{formatDayKeyShort(dayKeyOf(entry.lastSeenMs))}</td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </section>

        <div className="stack">
          <section className="panel">
            {selected ? (
              <>
                <div className="panel-head">
                  <h2>{selected.place.label ?? "未命名地点"}</h2>
                  <p className="panel-note">
                    去过 {selected.visits} 天 · 平均每次 {formatDuration(selected.averageMillis)}
                  </p>
                </div>
                <HeatCanvas
                  cells={analytics.heat}
                  height={190}
                  interactive={false}
                  highlight={{
                    point: selected.place.point,
                    radiusMeters: selected.place.radiusMeters,
                  }}
                  caption={`${selected.place.label ?? "未命名地点"}在热区图上的位置，圆圈是该地点的归并半径。`}
                />
                <p className="panel-note">
                  虚线圈是归并半径 {Math.round(selected.place.radiusMeters)} 米 ——
                  落在这个圈里的停留都算作同一个地点。
                </p>
              </>
            ) : null}
          </section>

          <section className="panel panel-flush">
            <div className="panel-head" style={{ padding: "18px 20px 0" }}>
              <h2>到访记录</h2>
              <p className="panel-note">{visits.length} 次</p>
            </div>

            <ol className="visitlist">
              {visits.map((visit) => (
                <li key={`${visit.dayKey}-${visit.startMs}`}>
                  <span className="visitlist-date">
                    {formatDayKeyShort(visit.dayKey)}
                    <em>{weekdayOf(visit.dayKey)}</em>
                  </span>
                  <span className="visitlist-time">
                    {formatClock(visit.startMs)} – {formatClock(visit.endMs)}
                  </span>
                  <span className="visitlist-duration">
                    {formatDuration(visit.endMs - visit.startMs)}
                  </span>
                </li>
              ))}
              {visits.length === 0 ? <li className="hint">这个地点在这个范围里没有停留记录。</li> : null}
            </ol>
          </section>
        </div>
      </div>
    </div>
  );
}

function weekdayOf(dayKey: string): string {
  const [year, month, day] = dayKey.split("-").map(Number);
  return ["周日", "周一", "周二", "周三", "周四", "周五", "周六"][
    new Date(year!, month! - 1, day!).getDay()
  ]!;
}
