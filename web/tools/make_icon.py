"""生成站点图标（favicon），不依赖任何第三方库。

产物（都在 `public/`）：
  favicon.png  64×64
  favicon.ico  内含同一张 64×64 PNG（供直接请求 /favicon.ico 的浏览器）

图形：品牌蓝圆角方块 + 一条上升的白色轨迹 + 起点圆点。
先在 256×256 上画再 4×4 平均降采样，这样 16px 下边缘也不会毛糙。
"""
from __future__ import annotations

import math
import os
import struct
import zlib

HERE = os.path.dirname(os.path.abspath(__file__))
PUBLIC = os.path.abspath(os.path.join(HERE, "..", "public"))

SCALE = 4  # 超采样倍数
SIZE = 64
SUPER = SIZE * SCALE

BG = (0x2F, 0x6B, 0xFF)
FG = (0xFF, 0xFF, 0xFF)

# 在 64×64 坐标系里定义，绘制时整体放大 SCALE 倍
CORNER_RADIUS = 14.0
STROKE = 5.0
POINTS = [(17.0, 47.0), (28.0, 29.0), (39.0, 36.5), (48.0, 17.0)]
START_DOT = (POINTS[0], 5.2)


def inside_rounded_rect(x: float, y: float, size: float, radius: float) -> bool:
    if x < 0 or y < 0 or x > size or y > size:
        return False
    # 把点折进右上角那个象限，判断是否在圆角内
    cx = min(max(x, radius), size - radius)
    cy = min(max(y, radius), size - radius)
    return math.hypot(x - cx, y - cy) <= radius


def distance_to_segment(px: float, py: float, ax: float, ay: float, bx: float, by: float) -> float:
    vx, vy = bx - ax, by - ay
    length_sq = vx * vx + vy * vy
    if length_sq == 0:
        return math.hypot(px - ax, py - ay)
    t = max(0.0, min(1.0, ((px - ax) * vx + (py - ay) * vy) / length_sq))
    return math.hypot(px - (ax + t * vx), py - (ay + t * vy))


def render_super() -> bytearray:
    """在 SIZE*SCALE 的网格上画，返回 RGBA。"""
    pixels = bytearray(SUPER * SUPER * 4)
    half = STROKE / 2.0
    (dot_x, dot_y), dot_r = START_DOT

    for y in range(SUPER):
        for x in range(SUPER):
            # 换回到 64 坐标系，边缘留半个像素
            px = (x + 0.5) / SCALE
            py = (y + 0.5) / SCALE

            if not inside_rounded_rect(px, py, SIZE, CORNER_RADIUS):
                continue

            r, g, b = BG

            on_line = False
            for index in range(len(POINTS) - 1):
                ax, ay = POINTS[index]
                bx, by = POINTS[index + 1]
                if distance_to_segment(px, py, ax, ay, bx, by) <= half:
                    on_line = True
                    break
            if on_line or math.hypot(px - dot_x, py - dot_y) <= dot_r:
                r, g, b = FG

            offset = (y * SUPER + x) * 4
            pixels[offset] = r
            pixels[offset + 1] = g
            pixels[offset + 2] = b
            pixels[offset + 3] = 255
    return pixels


def downsample(source: bytearray) -> bytearray:
    """4×4 平均，抗锯齿。"""
    out = bytearray(SIZE * SIZE * 4)
    block = SCALE * SCALE
    for y in range(SIZE):
        for x in range(SIZE):
            total = [0, 0, 0, 0]
            for dy in range(SCALE):
                for dx in range(SCALE):
                    offset = ((y * SCALE + dy) * SUPER + (x * SCALE + dx)) * 4
                    for channel in range(4):
                        total[channel] += source[offset + channel]
            offset = (y * SIZE + x) * 4
            for channel in range(4):
                out[offset + channel] = total[channel] // block
    return out


def encode_png(width: int, height: int, rgba: bytearray) -> bytes:
    stride = width * 4
    raw = b"".join(b"\x00" + bytes(rgba[y * stride : (y + 1) * stride]) for y in range(height))

    def chunk(tag: bytes, data: bytes) -> bytes:
        return (
            struct.pack(">I", len(data))
            + tag
            + data
            + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)
        )

    header = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    return (
        b"\x89PNG\r\n\x1a\n"
        + chunk(b"IHDR", header)
        + chunk(b"IDAT", zlib.compress(raw, 9))
        + chunk(b"IEND", b"")
    )


def wrap_ico(png: bytes, size: int) -> bytes:
    """单张 PNG 的 ICO（Vista 之后支持）。"""
    header = struct.pack("<HHH", 0, 1, 1)
    entry = struct.pack("<BBBBHHII", size, size, 0, 0, 1, 32, len(png), 22)
    return header + entry + png


def main() -> None:
    os.makedirs(PUBLIC, exist_ok=True)
    png = encode_png(SIZE, SIZE, downsample(render_super()))

    png_path = os.path.join(PUBLIC, "favicon.png")
    with open(png_path, "wb") as handle:
        handle.write(png)

    ico_path = os.path.join(PUBLIC, "favicon.ico")
    with open(ico_path, "wb") as handle:
        handle.write(wrap_ico(png, SIZE))

    for path in (png_path, ico_path):
        print(f"{path} ({os.path.getsize(path)} B)")


if __name__ == "__main__":
    main()
