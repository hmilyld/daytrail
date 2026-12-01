import type { GeoPoint } from "../domain/types";
import { buildProjection } from "./projection";

const WIDTH = 900;
const HEIGHT = 520;

export interface MapStay {
  readonly point: GeoPoint;
  readonly radiusMeters: number;
}

interface Props {
  readonly segments: readonly GeoPoint[][];
  readonly stays: readonly MapStay[];
  /** 回放用的背景轨迹（更早的日子），画得很淡。 */
  readonly history?: readonly GeoPoint[][];
  readonly description: string;
}

/**
 * 无底图的轨迹画布（高德未启用时的默认视图）。
 *
 * 为什么不默认用在线底图：任何瓦片请求都会把"你在看哪"发给第三方，
 * 而这个站点的前提是数据不出本机。底图是可选增强，见 TrackMap。
 *
 * 坐标系是 GCJ-02，与 Room 库内一致；这里不做任何坐标转换。
 */
export function TraceMap({ segments, stays, history = [], description }: Props) {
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
            strokeWidth={2.8}
            strokeLinecap="round"
            strokeLinejoin="round"
          />
        ))}

        {first ? (
          <circle
            cx={project(first).x}
            cy={project(first).y}
            r={6.5}
            fill="var(--green)"
            stroke="var(--surface)"
            strokeWidth={2.5}
          />
        ) : null}
        {last ? (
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

      <div className="map-legend">
        <span>
          <i style={{ background: "var(--green)" }} />
          起点
        </span>
        <span>
          <i style={{ background: "var(--accent)" }} />
          终点
        </span>
        <span>
          <i style={{ background: "var(--amber)" }} />
          停留
        </span>
      </div>
    </div>
  );
}
