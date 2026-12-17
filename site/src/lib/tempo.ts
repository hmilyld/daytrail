/** 采样档位文案与节拍图的共享类型；服务端渲染与客户端脚本都从这里取。 */
export type TierKey = "saver" | "balanced" | "high";

export interface TempoTierRow {
  label: string;
  /** 分钟数，用于节拍图上的圆点位置（0–10 分钟轨道） */
  stepMin: number;
  duration: string;
}

export interface TempoTier {
  key: TierKey;
  button: string;
  label: string;
  note: string;
  rows: TempoTierRow[];
}

/** 节拍图轨道代表 10 分钟；刻度分别在 1、2、5 分钟。 */
export const TEMPO_RAIL_MINUTES = 10;
export const TEMPO_TICKS = [10, 20, 50] as const;

/** 按「每多久记一个点」算出圆点在 0–100% 轨道上的位置。 */
export function dotPositions(stepMin: number): number[] {
  const positions: number[] = [];
  for (let index = 0; index * stepMin <= TEMPO_RAIL_MINUTES + 1e-9; index++) {
    positions.push(
      Number((((index * stepMin) / TEMPO_RAIL_MINUTES) * 100).toFixed(2)),
    );
  }
  return positions;
}
