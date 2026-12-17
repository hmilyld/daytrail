/**
 * 总览页「年轮」示意数据：纯函数、确定性，构建期算好并输出静态 SVG。
 * 一天一柱、柱长按活动量的平方根分级——与 App 年轮的视觉口径一致；
 * 这里只用于产品介绍页展示，不是真实用户数据。
 */
export interface YearRingBar {
  x1: number;
  y1: number;
  x2: number;
  y2: number;
  opacity: number;
  width: number;
  today: boolean;
}

export interface YearRingData {
  size: number;
  center: number;
  innerRadius: number;
  guides: number[];
  bars: YearRingBar[];
  activeDays: number;
  km: number;
}

export const RING_SIZE = 240;
const CENTER = RING_SIZE / 2;
const INNER_RADIUS = 63;
const GUIDES = [63, 78, 92, 106];
const TODAY_INDEX = 350;

function round(value: number): number {
  return Math.round(value * 100) / 100;
}

export function buildYearRing(): YearRingData {
  const bars: YearRingBar[] = [];
  let activeDays = 0;

  for (let day = 0; day < 365; day++) {
    const angle = ((-90 + (day / 365) * 360) * Math.PI) / 180;
    const wave = 0.5 + 0.5 * Math.sin(day * 0.081 + 0.7) * Math.cos(day * 0.031 + 0.25);
    const weekendFactor = day % 7 === 5 || day % 7 === 6 ? 0.74 : 1;
    const jitter = 0.12 * Math.sin(day * 1.7 + 0.4);
    const score = Math.max(0, Math.min(1, wave * weekendFactor + jitter));
    const active = score > 0.24;
    if (active) activeDays++;

    const length = active
      ? 4.5 + 44 * Math.sqrt(Math.max(0.12, (score - 0.24) / 0.76))
      : 2.2;
    const outer = INNER_RADIUS + length;
    const cos = Math.cos(angle);
    const sin = Math.sin(angle);
    const today = day === TODAY_INDEX;

    bars.push({
      x1: round(CENTER + cos * INNER_RADIUS),
      y1: round(CENTER + sin * INNER_RADIUS),
      x2: round(CENTER + cos * outer),
      y2: round(CENTER + sin * outer),
      opacity: active ? (today ? 1 : round(0.32 + 0.6 * score)) : 0.2,
      width: today ? 2.2 : 1.3,
      today,
    });
  }

  return {
    size: RING_SIZE,
    center: CENTER,
    innerRadius: INNER_RADIUS,
    guides: GUIDES,
    bars,
    activeDays,
    km: Math.round(activeDays * 12.6),
  };
}
