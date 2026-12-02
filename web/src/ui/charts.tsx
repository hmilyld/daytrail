import type { CalendarPoint, PlaceStat, TimeBucket } from "../domain/analytics";
import { formatDistance, formatDuration } from "../domain/dayKeys";

/** 对数压缩后的不透明度：同一张图上既有几分钟也有几小时，线性刻度会把小的全压成一条线。 */
function rampAlpha(value: number, max: number): number {
  if (value <= 0 || max <= 0) return 0;
  return Math.min(0.95, 0.14 + 0.8 * (Math.log1p(value) / Math.log1p(max)));
}

// ── 每日里程 ────────────────────────────────────────────────────────────

interface DailyDistanceProps {
  readonly series: readonly CalendarPoint[];
  readonly height?: number;
}

const WIDTH = 760;
const PAD_TOP = 10;
const PAD_BOTTOM = 20;

/**
 * 每日里程柱状图。
 *
 * 用柱不用面积：一天是一个离散的单位，柱子的空隙本身就在表达"这一天没有"
 * 或者"这一天很少"。面积图会把缺数据的日子连成一段平滑的斜坡。
 *
 * 周末的浅色底纹不是为了好看：工作日通勤和周末外出的节奏差异，
 * 一眼就能看出"这周是不是没怎么出门"。
 */
export function DailyDistanceChart({ series, height = 148 }: DailyDistanceProps) {
  if (series.length === 0) return null;

  const plotHeight = height - PAD_TOP - PAD_BOTTOM;
  const max = Math.max(...series.map((point) => point.distanceMeters), 1000);
  // 左右各留一点余量：柱子的中心落在 i*step 上时，第一根和最后一根会被裁掉一半
  const inset = 6;
  const plotWidth = WIDTH - inset * 2;
  const step = series.length > 1 ? plotWidth / (series.length - 1) : 0;
  const barWidth = Math.max(1.5, Math.min(step * 0.62, 22));

  const xOf = (index: number): number =>
    series.length > 1 ? inset + index * step : WIDTH / 2;

  const monthMarks: { index: number; label: string }[] = [];
  let lastMonth = "";
  series.forEach((point, index) => {
    const month = point.dayKey.slice(0, 7);
    if (month !== lastMonth) {
      monthMarks.push({ index, label: `${Number(month.slice(5))}月` });
      lastMonth = month;
    }
  });

  const total = series.reduce((sum, point) => sum + point.distanceMeters, 0);
  const recordedDays = series.filter((point) => point.recorded).length;
  const peak = series.reduce(
    (best, point) => (point.distanceMeters > best.distanceMeters ? point : best),
    series[0]!,
  );

  return (
    <svg
      className="chart"
      viewBox={`0 0 ${WIDTH} ${height}`}
      style={{ aspectRatio: `${WIDTH} / ${height}` }}
      role="img"
      aria-label={`每日里程：${series.length} 天中记录了 ${recordedDays} 天，合计 ${formatDistance(
        total,
      )}，最多的一天 ${formatDistance(peak.distanceMeters)}。`}
    >
      {series.map((point, index) => {
        const weekday = new Date(`${point.dayKey}T00:00:00`).getDay();
        if (weekday !== 0 && weekday !== 6) return null;
        // 只在基线下方点一个小刻度：整列底纹会把柱子压过去，读起来像"两套柱子"
        return (
          <rect
            key={`weekend-${point.dayKey}`}
            x={xOf(index) - 1}
            y={PAD_TOP + plotHeight + 4}
            width={2}
            height={4}
            rx={1}
            fill="var(--muted)"
            opacity={0.7}
          />
        );
      })}

      {monthMarks.map((mark) => (
        <g key={mark.label + mark.index}>
          {mark.index > 0 ? (
            <line
              x1={xOf(mark.index)}
              y1={PAD_TOP}
              x2={xOf(mark.index)}
              y2={PAD_TOP + plotHeight}
              stroke="var(--border)"
              strokeWidth={1}
            />
          ) : null}
          <text x={xOf(mark.index) + 7} y={height - 6} className="axis-label">
            {mark.label}
          </text>
        </g>
      ))}

      <line
        x1={0}
        y1={PAD_TOP + plotHeight}
        x2={WIDTH}
        y2={PAD_TOP + plotHeight}
        stroke="var(--border)"
        strokeWidth={1}
      />

      {series.map((point, index) => {
        const barHeight = Math.max(point.recorded ? 1.5 : 1, (point.distanceMeters / max) * plotHeight);
        return (
          <rect
            key={point.dayKey}
            x={xOf(index) - barWidth / 2}
            y={PAD_TOP + plotHeight - barHeight}
            width={barWidth}
            height={barHeight}
            rx={Math.min(1.5, barWidth / 3)}
            fill={point.recorded ? "var(--accent)" : "var(--border)"}
            opacity={point.recorded ? 0.82 : 1}
          >
            <title>
              {point.dayKey} · {point.recorded ? formatDistance(point.distanceMeters) : "没有记录"}
            </title>
          </rect>
        );
      })}
    </svg>
  );
}

// ── 时段分布 ────────────────────────────────────────────────────────────

interface HourProps {
  readonly buckets: readonly TimeBucket[];
}

/**
 * 两个"时段"图的画布尺寸。
 *
 * 高度给到 150（原来 92）是为了让它在右侧竖排的两格里撑起来，
 * 和左边热区面板齐平；柱子的可用高度也从 62 提到 112。
 */
const BARS_VIEW = { width: 360, height: 150, baseline: 132, maxBar: 112, labelY: 146 };

/** 一天里什么时候在外面跑。值取"移动时长"，点数会被采样频率带偏。 */
export function HourBars({ buckets }: HourProps) {
  const max = Math.max(...buckets.map((bucket) => bucket.movingMillis), 1);
  const total = buckets.reduce((sum, bucket) => sum + bucket.movingMillis, 0);
  const peak = buckets.reduce((best, bucket) => (bucket.movingMillis > best.movingMillis ? bucket : best), buckets[0]!);

  return (
    <svg
      className="chart"
      viewBox={`0 0 ${BARS_VIEW.width} ${BARS_VIEW.height}`}
      style={{ aspectRatio: `${BARS_VIEW.width} / ${BARS_VIEW.height}` }}
      preserveAspectRatio="xMidYMid meet"
      role="img"
      aria-label={`时段分布：最常走动的是 ${peak.index} 点前后，共 ${formatDuration(total)} 在路上。`}
    >
      {buckets.map((bucket, index) => {
        const slot = BARS_VIEW.width / 24;
        const barHeight = Math.max(
          bucket.movingMillis > 0 ? 2 : 0,
          (bucket.movingMillis / max) * BARS_VIEW.maxBar,
        );
        return (
          <g key={bucket.index}>
            <rect
              x={index * slot + slot * 0.16}
              y={BARS_VIEW.baseline - barHeight}
              width={slot * 0.68}
              height={barHeight}
              rx={1.5}
              fill="var(--accent)"
              opacity={rampAlpha(bucket.movingMillis, max)}
            >
              <title>
                {index} 点 · {formatDuration(bucket.movingMillis)}
              </title>
            </rect>
            {index % 6 === 0 ? (
              <text
                x={index * slot + slot / 2}
                y={BARS_VIEW.labelY}
                textAnchor="middle"
                className="axis-label axis-label-lg"
              >
                {index}
              </text>
            ) : null}
          </g>
        );
      })}
    </svg>
  );
}

// ── 周内分布 ────────────────────────────────────────────────────────────

const WEEKDAY_LABELS = ["日", "一", "二", "三", "四", "五", "六"];

/**
 * 显示顺序：周一到周日。
 *
 * 数据本身按 `getDay()` 索引（0 = 周日），只在**渲染时**重排 ——
 * 改数据顺序会让所有按 `getDay()` 取值的调用点一起错位。
 */
const WEEK_ORDER = [1, 2, 3, 4, 5, 6, 0] as const;

export function WeekdayBars({ buckets }: HourProps) {
  const max = Math.max(...buckets.map((bucket) => bucket.movingMillis), 1);
  const total = buckets.reduce((sum, bucket) => sum + bucket.movingMillis, 0);

  return (
    <svg
      className="chart"
      viewBox={`0 0 ${BARS_VIEW.width} ${BARS_VIEW.height}`}
      style={{ aspectRatio: `${BARS_VIEW.width} / ${BARS_VIEW.height}` }}
      preserveAspectRatio="xMidYMid meet"
      role="img"
      aria-label={`周内分布：一周共 ${formatDuration(total)} 在路上。`}
    >
      {WEEK_ORDER.map((weekday, slot) => {
        const bucket = buckets[weekday]!;
        const cell = BARS_VIEW.width / 7;
        const barHeight = Math.max(
          bucket.movingMillis > 0 ? 2 : 0,
          (bucket.movingMillis / max) * BARS_VIEW.maxBar,
        );
        const isWeekend = weekday === 0 || weekday === 6;
        return (
          <g key={weekday}>
            <rect
              x={slot * cell + cell * 0.24}
              y={BARS_VIEW.baseline - barHeight}
              width={cell * 0.52}
              height={barHeight}
              rx={2}
              fill="var(--accent)"
              opacity={isWeekend ? rampAlpha(bucket.movingMillis, max) * 0.55 : rampAlpha(bucket.movingMillis, max)}
            >
              <title>
                {WEEKDAY_LABELS[weekday]} · {formatDuration(bucket.movingMillis)}
              </title>
            </rect>
            <text
              x={slot * cell + cell / 2}
              y={BARS_VIEW.labelY}
              textAnchor="middle"
              className="axis-label axis-label-lg"
            >
              {WEEKDAY_LABELS[weekday]}
            </text>
          </g>
        );
      })}
    </svg>
  );
}

// ── 7×24 作息矩阵 ───────────────────────────────────────────────────────

interface GridProps {
  readonly matrix: readonly number[][];
}

/**
 * 星期 × 小时。
 *
 * 这是整页信息密度最高的一张图：通勤族的"两条竖带"、周末的"一片空白"、
 * 夜里的零星活动，都会直接显形。比 24 根柱子和 7 根柱子分开看有用得多。
 */
export function RhythmGrid({ matrix }: GridProps) {
  // 格子放大到接近显示宽度：原来 308px 的 viewBox 被拉到面板宽度会整体放大 2 倍多，
  // 轴上的字跟着变成 20px，看着像没设字号。
  const cellWidth = 26;
  const cellHeight = 19;
  const labelWidth = 26;
  const top = 16;
  const width = labelWidth + cellWidth * 24;
  const height = top + cellHeight * 7;

  let max = 0;
  for (const row of matrix) for (const value of row) max = Math.max(max, value);

  return (
    <svg
      className="chart"
      viewBox={`0 0 ${width} ${height}`}
      style={{ aspectRatio: `${width} / ${height}` }}
      role="img"
      aria-label="作息矩阵：横轴是一天中的 24 小时，纵轴是周一到周日，颜色越深表示那个时段在路上越久。"
    >
      {Array.from({ length: 24 }, (_, hour) =>
        hour % 6 === 0 ? (
          <text
            key={`h-${hour}`}
            x={labelWidth + hour * cellWidth + cellWidth / 2}
            y={10}
            textAnchor="middle"
            className="axis-label"
          >
            {hour}
          </text>
        ) : null,
      )}

      {WEEK_ORDER.map((weekday, row) => {
        const values = matrix[weekday] ?? [];
        return (
          <g key={`row-${weekday}`}>
            <text
              x={0}
              y={top + row * cellHeight + cellHeight * 0.75}
              className="axis-label"
            >
              {WEEKDAY_LABELS[weekday]}
            </text>
            {values.map((value, hour) => (
              <rect
                key={`${weekday}-${hour}`}
                x={labelWidth + hour * cellWidth + 0.75}
                y={top + row * cellHeight + 0.75}
                width={cellWidth - 1.5}
                height={cellHeight - 1.5}
                rx={2}
                fill={value > 0 ? "var(--accent)" : "var(--surface-alt)"}
                opacity={value > 0 ? rampAlpha(value, max) : 1}
              >
                <title>
                  {WEEKDAY_LABELS[weekday]} {hour} 点 · {formatDuration(value)}
                </title>
              </rect>
            ))}
          </g>
        );
      })}
    </svg>
  );
}

// ── 地点排行 ────────────────────────────────────────────────────────────

interface PlaceProps {
  readonly stats: readonly PlaceStat[];
  readonly limit?: number;
}

export function PlaceBars({ stats, limit = 6 }: PlaceProps) {
  const rows = stats.slice(0, limit);
  if (rows.length === 0) {
    return <p className="hint">这个时间范围内还没有识别到停留。</p>;
  }
  const max = Math.max(...rows.map((row) => row.totalMillis), 1);

  return (
    <ul className="placebars">
      {rows.map((row) => (
        <li key={row.place.id}>
          <span className="placebars-name">{row.place.label ?? "未命名地点"}</span>
          <span className="placebars-track">
            <i style={{ width: `${Math.max(3, (row.totalMillis / max) * 100)}%` }} />
          </span>
          <span className="placebars-value">
            {row.visits} 天 · {formatDuration(row.totalMillis)}
          </span>
        </li>
      ))}
    </ul>
  );
}
