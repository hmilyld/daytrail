import type { GeoPoint } from "../domain/types";
import { buildProjection } from "./projection";

const WIDTH = 900;
const HEIGHT = 520;

export interface MapStay {
  readonly point: GeoPoint;
  readonly radiusMeters: number;
}

/**
 * 空数组常量。
 *
 * 地图组件的覆盖物 effect 用引用比较依赖。调用方写 `stays={[]}` 或让
 * `history` 落到默认值 `[]`，每次渲染都是新数组，effect 就会重跑 ——
 * 有高德时表现为折线被整体重建、镜头被 setFitView 拉回全览。
 */
export const NO_STAYS: readonly MapStay[] = [];
export const NO_HISTORY: readonly GeoPoint[][] = [];

interface Props {
  readonly segments: readonly GeoPoint[][];
  readonly stays: readonly MapStay[];
  /** 回放用的背景轨迹（更早的日子），画得很淡。 */
  readonly history?: readonly GeoPoint[][];
  readonly description: string;
  /**
   * 是否画起点/终点圆点。
   *
   * 多天视图（总览、地图）必须关掉：26 天的"起点"全叠在一起，
   * 那个绿点会被读成"某个特别的地方"。
   */
  readonly showEndpoints?: boolean;
}

/**
 * 无底图的轨迹画布（高德未启用时的默认视图）。
 *
 * 为什么不默认用在线底图：任何瓦片请求都会把"你在看哪"发给第三方，
 * 而这个站点的前提是数据不出本机。底图是可选增强，见 TrackMap。
 *
 * 坐标系是 GCJ-02，与 Room 库内一致；这里不做任何坐标转换。
 */
export function TraceMap({ segments, stays, history = NO_HISTORY, description, showEndpoints = true }: Props) {
  const drawable = segments.filter((segment) => segment.length >= 2);
  const ghosts = history.filter((segment) => segment.length >= 2);
  const bounds = [...ghosts.flat(), ...drawable.flat(), ...stays.map((stay) => stay.point)];
  const projection = buildProjection(bounds, {
    width: WIDTH,
    height: HEIGHT,
    padding: 30,
  });

  if (!projection) {
    return (
      <div className="mapwrap">
        <div className="map-empty">这一天没有足够的点画线。可能只采到一两个点，或者全部是粗定位。</div>
      </div>
    );
  }

  const { project, metersPerPixel } = projection;
  // 多天视图：几十条通勤完全重叠，实色画出来只是"一条线"。
  // 半透明描边让重叠次数变成深浅，常用路线自己就显出来了。
  const dense = drawable.length > 6;

  const first = drawable[0]?.[0] ?? null;
  const lastSegment = drawable[drawable.length - 1];
  const last = lastSegment ? lastSegment[lastSegment.length - 1]! : null;

  return (
    <div className="mapwrap">
      <svg
        viewBox={`0 0 ${WIDTH} ${HEIGHT}`}
        role="img"
        aria-label={description}
        preserveAspectRatio="xMidYMid meet"
      >
        {ghosts.map((segment, index) => (
          <polyline
            key={`ghost-${index}`}
            points={segment
              .map((point) => {
                const { x, y } = project(point);
                return `${x.toFixed(1)},${y.toFixed(1)}`;
              })
              .join(" ")}
            fill="none"
            stroke="var(--accent)"
            strokeOpacity={0.16}
            strokeWidth={1.2}
          />
        ))}

        {stays.map((stay, index) => {
          const { x, y } = project(stay.point);
          const radius = Math.min(Math.max(stay.radiusMeters / metersPerPixel, 5), 30);
          return (
            <circle
              key={`stay-${index}`}
              cx={x}
              cy={y}
              r={radius}
              fill="var(--amber)"
              fillOpacity={0.12}
              stroke="var(--amber)"
              strokeOpacity={0.65}
              strokeWidth={1.4}
            />
          );
        })}

        {drawable.map((segment, index) => (
          <polyline
            key={`seg-${index}`}
            points={segment
              .map((point) => {
                const { x, y } = project(point);
                return `${x.toFixed(1)},${y.toFixed(1)}`;
              })
              .join(" ")}
            fill="none"
            stroke="var(--accent)"
            strokeOpacity={dense ? 0.28 : 1}
            strokeWidth={dense ? 2 : 2.8}
            strokeLinecap="round"
            strokeLinejoin="round"
          />
        ))}

        {showEndpoints && first ? (
          <circle
            cx={project(first).x}
            cy={project(first).y}
            r={6.5}
            fill="var(--green)"
            stroke="var(--surface)"
            strokeWidth={2.5}
          />
        ) : null}
        {showEndpoints && last ? (
          <circle
            cx={project(last).x}
            cy={project(last).y}
            r={5}
            fill="var(--accent)"
            stroke="var(--surface)"
            strokeWidth={2.5}
          />
        ) : null}
      </svg>

      {showEndpoints || stays.length > 0 ? (
        <div className="map-legend">
          {showEndpoints ? (
            <>
              <span>
                <i style={{ background: "var(--green)" }} />
                起点
              </span>
              <span>
                <i style={{ background: "var(--accent)" }} />
                终点
              </span>
            </>
          ) : null}
          {stays.length > 0 ? (
            <span>
              <i style={{ background: "var(--amber)" }} />
              停留
            </span>
          ) : null}
        </div>
      ) : null}
    </div>
  );
}
