import { useMemo } from "react";
import type { DayBundle } from "../db/repository";
import { formatClock, formatDayTitle, formatDistance, formatDuration } from "../domain/dayKeys";
import { displaySegments } from "../domain/display";
import type { DaySummary, Place } from "../domain/types";
import type { AmapConfig } from "../map/amap";
import { TrackMap } from "./TrackMap";
import { NO_STAYS } from "./TraceMap";

interface Props {
  readonly dayKey: string;
  readonly summary: DaySummary | null;
  readonly bundle: DayBundle | null;
  readonly places: readonly Place[];
  readonly amapConfig: AmapConfig | null;
  readonly onOpenSettings: () => void;
}

type Entry = {
  readonly key: string;
  /** 排序用时间戳。绝不能用格式化后的 "HH:mm" 排序（跨天或同分钟会排错）。 */
  readonly sortKeyMs: number;
  readonly kind: "stay" | "gap";
  readonly title: string;
  readonly startMs: number;
  readonly durationMs: number;
};

export function DayDetail({ dayKey, summary, bundle, places, amapConfig, onOpenSettings }: Props) {
  const labelByPlaceId = useMemo(() => {
    const map = new Map<number, string>();
    for (const place of places) {
      if (place.label) map.set(place.id, place.label);
    }
    return map;
  }, [places]);

  const segments = useMemo(() => {
    if (!bundle) return [];
    return displaySegments(bundle.points, bundle.stays, bundle.override, bundle.edit);
  }, [bundle]);

  const entries = useMemo<Entry[]>(() => {
    if (!bundle) return [];
    const stays: Entry[] = bundle.stays.map((stay, index) => ({
      key: `stay-${index}`,
      sortKeyMs: stay.startMs,
      kind: "stay",
      title:
        (stay.placeId !== null ? labelByPlaceId.get(stay.placeId) : undefined) ?? "未命名地点",
      startMs: stay.startMs,
      durationMs: stay.endMs - stay.startMs,
    }));
    const gaps: Entry[] = bundle.gaps.map((gap, index) => ({
      key: `gap-${index}`,
      sortKeyMs: gap.startMs,
      kind: "gap",
      title: "数据缺失",
      startMs: gap.startMs,
      durationMs: gap.endMs - gap.startMs,
    }));
    return [...stays, ...gaps].sort((left, right) => left.sortKeyMs - right.sortKeyMs);
  }, [bundle, labelByPlaceId]);

  const gapTotal = useMemo(
    () => (bundle ? bundle.gaps.reduce((sum, gap) => sum + (gap.endMs - gap.startMs), 0) : 0),
    [bundle],
  );

  const startMs = summary?.startedAt ?? null;
  const endMs = summary?.endedAt ?? null;

  const description = [
    `${formatDayTitle(dayKey)}的轨迹。`,
    summary ? `共 ${formatDistance(summary.distanceMeters)}。` : "",
    startMs !== null && endMs !== null
      ? `从 ${formatClock(startMs)} 到 ${formatClock(endMs)}。`
      : "",
    entries.filter((entry) => entry.kind === "stay").length > 0
      ? `${entries.filter((entry) => entry.kind === "stay").length} 处停留。`
      : "",
    bundle && bundle.gaps.length > 0 ? `有 ${bundle.gaps.length} 段数据缺失。` : "",
  ]
    .filter(Boolean)
    .join("");

  return (
    <section className="detail" aria-busy={bundle === null}>
      <div className="detail-head">
        <h1>{formatDayTitle(dayKey)}</h1>
        {startMs !== null && endMs !== null ? (
          <span className="clock">
            {formatClock(startMs)} – {formatClock(endMs)}
          </span>
        ) : null}
      </div>

      <div className="card">
        <div className="metrics">
          <div className="metric">
            <span>里程</span>
            <b>{summary ? formatDistance(summary.distanceMeters) : "—"}</b>
          </div>
          <div className="metric">
            <span>移动</span>
            <b>{summary ? formatDuration(summary.movingMillis) : "—"}</b>
          </div>
          <div className="metric">
            <span>停留</span>
            <b>{summary ? formatDuration(summary.stoppedMillis) : "—"}</b>
          </div>
          <div className="metric">
            <span>采样点</span>
            <b>{summary ? summary.pointCount : "—"}</b>
          </div>
        </div>
      </div>

      <TrackMap
        segments={segments}
        stays={bundle?.stays ?? NO_STAYS}
        height={360}
        config={amapConfig}
        caption={description}
        onOpenSettings={onOpenSettings}
      />

      {bundle && bundle.gaps.length > 0 ? (
        <p className="hint">
          有 {bundle.gaps.length} 段数据缺失（合计 {formatDuration(gapTotal)}）。地图上线的断开是数据缺失，
          不是绘制错误。
        </p>
      ) : null}

      <div className="card">
        <div className="card-header">
          <h2>时间轴</h2>
          <span className="hint">
            {bundle ? `${entries.length} 条` : "加载中…"}
          </span>
        </div>
        {entries.length === 0 ? (
          <div className="card-body">
            <p className="hint">这一天既没有识别到停留，也没有数据缺失。</p>
          </div>
        ) : (
          <div className="timeline">
            {entries.map((entry) => (
              <div className={`tl-row${entry.kind === "gap" ? " gap" : ""}`} key={entry.key}>
                <span className="tl-time">{formatClock(entry.startMs)}</span>
                <span
                  className="tl-mark"
                  style={{
                    background: entry.kind === "gap" ? "var(--amber)" : "var(--accent)",
                    opacity: entry.kind === "gap" ? 0.55 : 1,
                  }}
                />
                <span className="tl-title">{entry.title}</span>
                <span className="tl-dur">
                  {entry.kind === "gap" ? "缺失 " : ""}
                  {formatDuration(entry.durationMs)}
                </span>
              </div>
            ))}
          </div>
        )}
      </div>
    </section>
  );
}
