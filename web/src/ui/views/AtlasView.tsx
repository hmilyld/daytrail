import { useMemo, useState } from "react";
import type { AnalyticsPayload } from "../../db/protocol";
import { HEAT_CELL_METERS } from "../../domain/analytics";
import { formatDistance, formatDuration } from "../../domain/dayKeys";
import type { AmapConfig } from "../../map/amap";
import { HeatCanvas } from "../HeatCanvas";
import { TrackMap } from "../TrackMap";
import { formatRangeLabel } from "../labels";
import { IconLayers, IconMap } from "../icons";

type Mode = "density" | "map";

interface Props {
  readonly analytics: AnalyticsPayload;
  readonly amapConfig: AmapConfig | null;
  readonly onOpenSettings: () => void;
}

/**
 * 整个时间段的点位放在一张图上。
 *
 * 两种看法各有各的用处，不能互相替代：
 * - **密度图**（无底图）：同一点被采样几十次，格子深浅就是"在那儿待了多久"，
 *   这是底图给不了的信息；
 * - **地图**（高德）：看得懂那是哪条街、哪个区。
 *
 * 所以做成两个图层而不是一个开关：需要底图时切过去，需要比较密度时切回来。
 */
export function AtlasView({ analytics, amapConfig, onOpenSettings }: Props) {
  // 配了 Key 就直接进真实地图：接了底图却默认还停在无底图画布上，等于白接。
  const [mode, setMode] = useState<Mode>(amapConfig ? "map" : "density");

  const { totals } = analytics;

  const allSegments = useMemo(
    () => analytics.tracks.flatMap((track) => track.segments),
    [analytics.tracks],
  );

  const caption = `${formatRangeLabel(analytics.range)}的所有轨迹与热区，共 ${analytics.heat.length} 个格子、${allSegments.length} 段折线。`;

  return (
    <div className="view">
      <header className="view-head">
        <h1>地图</h1>
        <p className="view-sub">
          {formatRangeLabel(analytics.range)} · {totals.recordedDays} 天 ·{" "}
          {formatDistance(totals.distanceMeters)}
        </p>
      </header>

      <div className="atlas-toolbar">
        <div className="segmented" role="group" aria-label="图层">
          <button type="button" aria-pressed={mode === "density"} onClick={() => setMode("density")}>
            <IconLayers size={15} />
            密度
          </button>
          <button type="button" aria-pressed={mode === "map"} onClick={() => setMode("map")}>
            <IconMap size={15} />
            地图
          </button>
        </div>
        <p className="panel-note" style={{ margin: 0 }}>
          {mode === "density"
            ? "格子越深，在那儿待得越久；细线是当天真实的轨迹"
            : amapConfig
              ? "高德底图 · 轨迹按天叠加"
              : "还没有配置高德 Key，先用无底图画布"}
        </p>
      </div>

      {mode === "density" ? (
        <section className="panel panel-flush">
          <HeatCanvas
            cells={analytics.heat}
            track={allSegments}
            showTrack
            height={600}
            caption={caption}
            places={analytics.places.map((entry) => entry.place)}
          />
        </section>
      ) : (
        <TrackMap
          segments={allSegments}
          stays={[]}
          height={600}
          config={amapConfig}
          caption={caption}
          onOpenSettings={onOpenSettings}
          showEndpoints={false}
        />
      )}

      <div className="legend-row">
        {mode === "density" ? (
          <span className="legend-scale">
            少
            <i style={{ opacity: 0.18 }} />
            <i style={{ opacity: 0.38 }} />
            <i style={{ opacity: 0.58 }} />
            <i style={{ opacity: 0.78 }} />
            <i style={{ opacity: 0.95 }} />
            多
          </span>
        ) : null}
        <span className="panel-note" style={{ margin: 0 }}>
          {analytics.heat.length} 个 {HEAT_CELL_METERS} 米格子 · {allSegments.length} 段有效折线
        </span>
        {totals.gapCount > 0 ? (
          <span className="panel-note" style={{ margin: 0 }}>
            另有 {totals.gapCount} 段数据缺失（合计 {formatDuration(totals.gapMillis)}），
            那几处不会连线
          </span>
        ) : null}
      </div>
    </div>
  );
}
