import { useMemo } from "react";
import type { AnalyticsPayload } from "../../db/protocol";
import { calendarSeries } from "../../domain/analytics";
import { formatDistance, formatDuration } from "../../domain/dayKeys";
import type { AmapConfig } from "../../map/amap";
import { DailyDistanceChart, HourBars, PlaceBars, RhythmGrid, WeekdayBars } from "../charts";
import { TrackMap } from "../TrackMap";
import { formatRangeLabel } from "../labels";

interface Props {
  readonly analytics: AnalyticsPayload;
  readonly onOpenAtlas: () => void;
  readonly onOpenPlaces: () => void;
  readonly amapConfig: AmapConfig | null;
  readonly onOpenSettings: () => void;
}

export function OverviewView({
  analytics,
  onOpenAtlas,
  onOpenPlaces,
  amapConfig,
  onOpenSettings,
}: Props) {
  const series = calendarSeries(analytics.days, analytics.range);
  const { totals } = analytics;
  const perDay = totals.recordedDays > 0 ? totals.distanceMeters / totals.recordedDays : 0;

  const peakDay = series.reduce(
    (best, point) => (point.distanceMeters > best.distanceMeters ? point : best),
    series[0]!,
  );
  const busiestHour = analytics.hours.reduce(
    (best, bucket) => (bucket.movingMillis > best.movingMillis ? bucket : best),
    analytics.hours[0]!,
  );
  const busiestWeekday = analytics.weekdays.reduce(
    (best, bucket) => (bucket.movingMillis > best.movingMillis ? bucket : best),
    analytics.weekdays[0]!,
  );
  const weekdayNames = ["周日", "周一", "周二", "周三", "周四", "周五", "周六"];

  /** 总览只画折线，热区留给「地图」页 —— 那里才能缩放看密度。 */
  const tracks = useMemo(
    () => analytics.tracks.flatMap((track) => track.segments),
    [analytics.tracks],
  );

  return (
    <div className="view">
      <header className="view-head">
        <h1>总览</h1>
        <p className="view-sub">{formatRangeLabel(analytics.range)}</p>
      </header>

      <dl className="kpis">
        <div>
          <dt>总里程</dt>
          <dd>{formatDistance(totals.distanceMeters)}</dd>
        </div>
        <div>
          <dt>平均每天</dt>
          <dd>{formatDistance(perDay)}</dd>
        </div>
        <div>
          <dt>有记录</dt>
          <dd>
            {totals.recordedDays}
            <small> / {totals.calendarDays} 天</small>
          </dd>
        </div>
        <div>
          <dt>地点</dt>
          <dd>{analytics.places.length}</dd>
        </div>
        <div>
          <dt>数据缺失</dt>
          <dd className={totals.gapCount > 0 ? "warn" : undefined}>
            {totals.gapCount === 0 ? "无" : formatDuration(totals.gapMillis)}
          </dd>
        </div>
      </dl>

      <section className="panel">
        <div className="panel-head">
          <h2>每天走了多远</h2>
          <p className="panel-note">
            最高 {formatDistance(peakDay.distanceMeters)} · 平均 {formatDistance(perDay)}
          </p>
        </div>
        <DailyDistanceChart series={series} />
        <p className="panel-note">基线下方的小刻度是周末；灰色短柱是当天没有记录，不是走了 0 公里</p>
      </section>

      <div className="columns columns-tall">
        <section className="panel panel-heat">
          <div className="panel-head">
            <h2>活动地图</h2>
            <button type="button" className="btn ghost" onClick={onOpenAtlas}>
              打开地图
            </button>
          </div>
          <div className="map-body">
            <TrackMap
              segments={tracks}
              stays={[]}
              height={360}
              fill
              config={amapConfig}
              onOpenSettings={onOpenSettings}
              showEndpoints={false}
              caption={`这段时间的轨迹，覆盖 ${totals.recordedDays} 天、共 ${tracks.length} 段。`}
            />
          </div>
          <p className="panel-note">
            覆盖 {totals.recordedDays} 天 · {tracks.length} 段轨迹
            {amapConfig ? "" : " · 未配置高德底图，画在空白画布上"}
          </p>
        </section>

        <div className="stack stack-even">
          <section className="panel panel-even">
            <div className="panel-head">
              <h2>一天中的什么时候</h2>
              <p className="panel-note">
                {busiestHour.movingMillis > 0
                  ? `${busiestHour.index} 点最忙 · 合计 ${formatDuration(busiestHour.movingMillis)}`
                  : "没有移动记录"}
              </p>
            </div>
            <div className="chart-body">
              <HourBars buckets={analytics.hours} />
            </div>
          </section>
          <section className="panel panel-even">
            <div className="panel-head">
              <h2>一周里的哪几天</h2>
              <p className="panel-note">
                {busiestWeekday.movingMillis > 0
                  ? `${weekdayNames[busiestWeekday.index]}最多 · 合计 ${formatDuration(busiestWeekday.movingMillis)}`
                  : "没有移动记录"}
              </p>
            </div>
            <div className="chart-body">
              <WeekdayBars buckets={analytics.weekdays} />
            </div>
          </section>
        </div>
      </div>

      <div className="columns">
        <section className="panel">
          <div className="panel-head">
            <h2>作息矩阵</h2>
            <p className="panel-note">横轴是小时，纵轴是星期</p>
          </div>
          <RhythmGrid matrix={analytics.matrix} />
        </section>

        <section className="panel">
          <div className="panel-head">
            <h2>待得最久的地方</h2>
            <button type="button" className="btn ghost" onClick={onOpenPlaces}>
              全部地点
            </button>
          </div>
          <PlaceBars stats={analytics.places} />
        </section>
      </div>
    </div>
  );
}
