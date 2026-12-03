import { describe, expect, it } from "vitest";
import { pushFollowCenter } from "./follow";

describe("pushFollowCenter", () => {
  it("指针在死区内时镜头不动", () => {
    expect(pushFollowCenter({ x: 30, y: 0 }, { x: 0, y: 0 }, 76)).toEqual({ x: 0, y: 0 });
  });

  it("指针刚好在死区边缘时镜头不动", () => {
    expect(pushFollowCenter({ x: 76, y: 0 }, { x: 0, y: 0 }, 76)).toEqual({ x: 0, y: 0 });
  });

  it("超出死区时只推超出部分，指针回到边缘", () => {
    const center = pushFollowCenter({ x: 200, y: 0 }, { x: 0, y: 0 }, 76);

    expect(center.x).toBeCloseTo(124, 6);
    expect(center.y).toBeCloseTo(0, 6);
    expect(Math.hypot(200 - center.x, 0 - center.y)).toBeCloseTo(76, 6);
  });

  it("推进方向与指针一致", () => {
    // 3-4-5 直角三角形：指针离中心 50，死区 20，只推 30。
    const center = pushFollowCenter({ x: 30, y: 40 }, { x: 0, y: 0 }, 20);

    expect(center.x).toBeCloseTo(18, 6);
    expect(center.y).toBeCloseTo(24, 6);
    expect(Math.hypot(30 - center.x, 40 - center.y)).toBeCloseTo(20, 6);
  });

  it("第一次没有中心时直接把指针当中心", () => {
    expect(pushFollowCenter({ x: 12, y: 34 }, null, 76)).toEqual({ x: 12, y: 34 });
  });

  it("死区为 0 时中心就是指针", () => {
    expect(pushFollowCenter({ x: 12, y: 34 }, { x: 0, y: 0 }, 0)).toEqual({ x: 12, y: 34 });
  });

  it("指针在中心时镜头不动", () => {
    expect(pushFollowCenter({ x: 0, y: 0 }, { x: 0, y: 0 }, 76)).toEqual({ x: 0, y: 0 });
  });
});
