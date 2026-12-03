/**
 * 跟随镜头的死区推进。
 *
 * 指针在 [deadZonePx] 内时镜头不动；超出后镜头**只推超出部分**，让指针停在
 * 死区边缘，而不是把镜头拉回中心。拉回中心会让镜头在高速段反复"追"指针：
 * 指针先往前漂一段、镜头再猛地拉回，看起来就是前进—后退地抖（App 回放踩过）。
 *
 * 纯函数，坐标单位由调用方决定：画布用的是投影后的基准坐标，高德用的是容器像素。
 */
export interface FollowPoint {
  readonly x: number;
  readonly y: number;
}

/**
 * @param pointer 指针当前坐标
 * @param center 上一次的镜头中心；null 表示还没有中心，直接把指针当中心
 * @param deadZonePx 死区半径，单位与坐标一致
 */
export function pushFollowCenter(
  pointer: FollowPoint,
  center: FollowPoint | null,
  deadZonePx: number,
): FollowPoint {
  if (!center) return pointer;
  const dx = pointer.x - center.x;
  const dy = pointer.y - center.y;
  const distance = Math.hypot(dx, dy);
  if (distance <= deadZonePx) return center;
  const ratio = (distance - deadZonePx) / distance;
  return { x: center.x + dx * ratio, y: center.y + dy * ratio };
}
