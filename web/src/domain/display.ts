import { distanceMeters, samePoint } from "./geo";
import { segment, GAP_MIN_DISPLACEMENT_METERS, GAP_MIN_MS } from "./segmenter";
import { smooth } from "./smoother";
import type { GeoPoint, RouteOverride, StaySegment, TrackEdit, TrackPointSample } from "./types";

/** 参与画线的精度上限（米）。超过这个值的点只入库、不上图。 */
export const MAX_LINE_ACCURACY_METERS = 120;

/**
 * 一天的采样点怎么变成地图上的线。
 *
 * 入库和画线用两套精度门槛：
 * - **入库宁多勿少**：只给「大致位置」的用户也必须有点
 * - **画线宁缺勿滥**：2 公里误差的点画上去就是一条横穿城市的乱线
 *
 * 一整天都没有足够精确的点时退回用粗点画：至少能看出「今天去了哪几个区」。
 *
 * 顺序很重要：**精度筛 → 毛刺修复 → 停留吸附 → 切段**。
 * 停留吸附放在切段之前，因为它会把一整段停留压成一个点；先切段的话，
 * 吸附完还会剩下几段只有 1 个点的碎片。
 */
export function displaySegments(
  points: readonly TrackPointSample[],
  stays: readonly StaySegment[] = [],
  override: RouteOverride | null = null,
  edit: TrackEdit | null = null,
): GeoPoint[][] {
  if (edit && edit.segments.length > 0) return withEditTail(edit, points, stays);

  if (points.length === 0) return [];

  if (!override || override.segments.length === 0) return draw(points, stays);

  // 有纠偏结果：只替换驾车时间窗内的部分，窗口外仍按原始点画，不丢数据。
  const before = points.filter((sample) => sample.timestampMs < override.startMs);
  const after = points.filter((sample) => sample.timestampMs > override.endMs);

  return [...draw(before, stays), ...override.segments, ...draw(after, stays)].filter(
    (part) => part.length >= 2,
  );
}

/**
 * 编辑线 + 编辑之后新采到的点。
 *
 * 录制中允许进编辑，所以「保存之后又来了新点」是常态：那一段必须是增量，
 * 不能烘进编辑结果。接不接上沿用断点判据（时间 > 10 分钟 **且** 位移 > 2 km），
 * 与自动画线保持一致。
 */
function withEditTail(
  edit: TrackEdit,
  points: readonly TrackPointSample[],
  stays: readonly StaySegment[],
): GeoPoint[][] {
  const tail = points.filter((sample) => sample.timestampMs > edit.cutoffMs);
  if (tail.length === 0) return edit.segments.map((part) => [...part]);

  const tailSegments = draw(tail, stays);
  const edited = edit.segments.map((part) => [...part]);
  if (tailSegments.length === 0) return edited;

  const end = edited[edited.length - 1]?.[edited[edited.length - 1]!.length - 1];
  const first = tail[0]!;
  const jumped = end !== undefined && distanceMeters(end, first.point) > GAP_MIN_DISPLACEMENT_METERS;
  const waited = first.timestampMs - edit.cutoffMs > GAP_MIN_MS;

  // 连得上就并成一段：两段折线在同一坐标上首尾相接会露出一条缝（端点都是平头）。
  if (end !== undefined && !(jumped && waited)) {
    const merged = [...edited[edited.length - 1]!, ...tailSegments[0]!];
    return [...edited.slice(0, -1), merged, ...tailSegments.slice(1)];
  }

  return [...edited, ...tailSegments];
}

/** 精度筛 → 毛刺修复 → 停留吸附 → 切段。 */
function draw(points: readonly TrackPointSample[], stays: readonly StaySegment[]): GeoPoint[][] {
  if (points.length === 0) return [];

  const precise = points.filter((sample) => sample.accuracyMeters <= MAX_LINE_ACCURACY_METERS);
  const usable = precise.length >= 2 ? precise : points;

  const smoothed = smooth(usable);
  const placed = usable.map((sample, index) => ({ ...sample, point: smoothed[index]! }));

  const anchored = snapToStays(placed, stays);
  return segment(collapseRepeats(anchored));
}

/**
 * 停留时间窗内的点全部替换成锚点。
 *
 * 按时间戳匹配而不是按索引：`points` 可能已经被精度筛过滤过，索引和停留段对不上。
 */
function snapToStays(
  samples: readonly TrackPointSample[],
  stays: readonly StaySegment[],
): TrackPointSample[] {
  if (stays.length === 0) return [...samples];

  return samples.map((sample) => {
    const stay = stays.find(
      (candidate) => sample.timestampMs >= candidate.startMs && sample.timestampMs <= candidate.endMs,
    );
    return stay ? { ...sample, point: stay.point } : sample;
  });
}

/**
 * 合并坐标完全相同的相邻点，保留**后一个**（保住停留段的结束时间）。
 *
 * 吸附后一段停留会变成几十个同坐标顶点，直接交给地图会白建几十个标记，
 * 切段也会多出一堆零长度片段。
 */
function collapseRepeats(samples: readonly TrackPointSample[]): TrackPointSample[] {
  if (samples.length < 2) return [...samples];

  const result: TrackPointSample[] = [];
  for (const sample of samples) {
    const last = result[result.length - 1];
    if (last && samePoint(last.point, sample.point)) {
      result[result.length - 1] = sample;
    } else {
      result.push(sample);
    }
  }
  return result;
}
