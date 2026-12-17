"""生成站点图标（favicon），不依赖任何第三方库。

产物（都在 `public/`）：
  favicon.png  64×64
  favicon.ico  内含同一张 64×64 PNG（供直接请求 /favicon.ico 的浏览器）

图形：燕麦纸圆角方块 + 三块软陶路石（两块苔石、一块赤陶）。
先在 256×256 上画，再 4×4 平均降采样，这样 16px 下边缘也不会毛糙。
依赖：无（只用标准库 math / os / struct / zlib）。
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
RADIUS = 14.0

# (cx, cy, rx, ry, rotation_deg, top_color, mid_color, bottom_color, shadow_strength)
PEBBLES = [
    (32.0, 43.3, 15.25, 6.25, -3.0, (0x7E, 0xA5, 0x8D), (0x4C, 0x76, 0x62), (0x29, 0x45, 0x38), 0.34),
    (30.5, 30.25, 10.75, 5.25, 5.0, (0x8D, 0xB3, 0x9B), (0x53, 0x7D, 0x68), (0x2E, 0x4C, 0x3E), 0.30),
    (33.75, 19.75, 5.75, 4.0, -8.0, (0xF5, 0x9C, 0x7B), (0xDD, 0x68, 0x47), (0xB2, 0x3F, 0x26), 0.26),
]


def inside_rounded_rect(x: float, y: float, size: float, radius: float) -> bool:
    if x < 0 or y < 0 or x > size or y > size:
        return False
    cx = min(max(x, radius), size - radius)
    cy = min(max(y, radius), size - radius)
    return math.hypot(x - cx, y - cy) <= radius


def mix(a: tuple[int, int, int], b: tuple[int, int, int], t: float) -> tuple[int, int, int]:
    t = max(0.0, min(1.0, t))
    return (
        int(round(a[0] + (b[0] - a[0]) * t)),
        int(round(a[1] + (b[1] - a[1]) * t)),
        int(round(a[2] + (b[2] - a[2]) * t)),
    )


def local_coords(px: float, py: float, pebble: tuple) -> tuple[float, float, float, float]:
    cx, cy, rx, ry, deg = pebble[:5]
    theta = math.radians(-deg)
    dx = px - cx
    dy = py - cy
    lx = dx * math.cos(theta) - dy * math.sin(theta)
    ly = dx * math.sin(theta) + dy * math.cos(theta)
    return lx, ly, rx, ry


def pebble_shadow_alpha(px: float, py: float, pebble: tuple) -> float:
    """椭圆外缘向外的柔和投影，往下略偏，近似 SVG feDropShadow。"""
    cx, cy, rx, ry, deg, shadow = pebble[0], pebble[1] + 1.15, pebble[2] + 0.35, pebble[3] + 0.35, pebble[4], pebble[8]
    theta = math.radians(-deg)
    dx = px - cx
    dy = py - cy
    lx = dx * math.cos(theta) - dy * math.sin(theta)
    ly = dx * math.sin(theta) + dy * math.cos(theta)
    d = math.hypot(lx / rx, ly / ry)
    if d < 1.0:
        return shadow
    edge = (d - 1.0) * min(rx, ry)
    return shadow * math.exp(-((edge / 1.7) ** 2))


def pebble_color(lx: float, ly: float, rx: float, ry: float, pebble: tuple) -> tuple[int, int, int]:
    top, mid, bottom = pebble[5], pebble[6], pebble[7]
    q = lx / rx
    r = ly / ry
    # 光从左上来：左上亮、右下深
    t = max(0.0, min(1.0, 0.5 + 0.36 * q + 0.36 * r))
    if t < 0.5:
        return mix(top, mid, 0.5 + (t - 0.5) * 2.0)
    return mix(mid, bottom, (t - 0.5) * 2.0)


def blend(buf: bytearray, offset: int, r: int, g: int, b: int, alpha: float) -> None:
    """src-over 合成到非预乘 RGBA 缓冲。"""
    if alpha <= 0.0:
        return
    alpha = min(1.0, alpha)
    da = buf[offset + 3] / 255.0
    out_a = alpha + da * (1.0 - alpha)
    if out_a <= 0.0:
        return
    src = (r, g, b)
    for channel in range(3):
        dst = buf[offset + channel]
        buf[offset + channel] = int(round((src[channel] * alpha + dst * da * (1.0 - alpha)) / out_a))
    buf[offset + 3] = int(round(out_a * 255.0))


def render_super() -> bytearray:
    """在 SIZE*SCALE 的网格上画，返回 RGBA。"""
    pixels = bytearray(SUPER * SUPER * 4)

    for y in range(SUPER):
        for x in range(SUPER):
            px = (x + 0.5) / SCALE
            py = (y + 0.5) / SCALE
            if not inside_rounded_rect(px, py, SIZE, RADIUS):
                continue

            offset = (y * SUPER + x) * 4

            # 燕麦纸底：左上亮、右下略深，再叠一层柔光
            paper_top = (0xF7, 0xEF, 0xE1)
            paper_bottom = (0xE4, 0xD0, 0xB2)
            base_t = (px * 0.45 + py * 0.55) / SIZE
            r, g, b = mix(paper_top, paper_bottom, base_t)
            glow = math.exp(-(((px / SIZE - 0.28) / 0.5) ** 2 + ((py / SIZE - 0.22) / 0.5) ** 2))
            r, g, b = mix((r, g, b), (0xFF, 0xF9, 0xEF), 0.34 * glow)
            pixels[offset] = r
            pixels[offset + 1] = g
            pixels[offset + 2] = b
            pixels[offset + 3] = 255

            for pebble in PEBBLES:
                # 1. 投影先落到纸上/下层石头上
                shadow_alpha = pebble_shadow_alpha(px, py, pebble)
                blend(pixels, offset, 0x3C, 0x28, 0x19, shadow_alpha)

                # 2. 石头本体
                lx, ly, rx, ry = local_coords(px, py, pebble)
                if (lx / rx) ** 2 + (ly / ry) ** 2 <= 1.0:
                    r, g, b = pebble_color(lx, ly, rx, ry, pebble)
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
    """单张 PNG 装进 ICO（Vista 之后支持）。"""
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
