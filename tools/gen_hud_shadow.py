#!/usr/bin/env python3
"""Rebuild the original HUD shadow atlas (stdlib; no external assets). Run with --check to verify."""
import argparse
import math
from pathlib import Path
import struct
import zlib

SCALE = 3
MAX_R = 10
# pad, ambient sigma, ambient offset, contact sigma, contact offset, ambient/contact opacity
PROFILES = ((12, 3.8, 1.15, 1.75, 2.0, 0.28, 0.32),
            (8, 2.55, 0.75, 1.15, 1.35, 0.22, 0.30))
OUT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/chromavisuals/textures/hud/soft_shadow.png"


def width(pad):
    return (MAX_R + 1) * (2 * pad + MAX_R + 1)


def height(pad):
    return 2 * (MAX_R + pad) + 1


def alpha(x, y, r, profile):
    # Local coordinates relative to the centre of a rounded square with a
    # one-GUI-unit straight centre. Its middle strip stretches to any length.
    # Distance and normal agree across each straight/quarter-circle junction.
    pad, amb_sigma, amb_dy, con_sigma, con_dy, amb, con = profile
    dx, dy = abs(x) - 0.5, abs(y) - 0.5
    ex, ey = max(dx, 0), max(dy, 0)
    length = math.hypot(ex, ey)
    d = length + min(max(dx, dy), 0) - r
    if d <= -0.5 / SCALE:
        return 0
    ny = math.copysign(ey / length if length else float(dy > dx), y)
    # Two Gaussian edge responses: broad cool ambient and tighter lower contact.
    ambient = amb * 0.5 * math.erfc((d - amb_dy * ny) / (math.sqrt(2) * amb_sigma))
    contact = con * 0.5 * math.erfc((d - con_dy * ny) / (math.sqrt(2) * con_sigma))
    outside = min(1, max(0, 0.5 + d * SCALE))
    return round(255 * (1 - (1 - ambient) * (1 - contact)) * outside)


def chunk(tag, payload):
    return (struct.pack(">I", len(payload)) + tag + payload
            + struct.pack(">I", zlib.crc32(tag + payload) & 0xffffffff))


def render():
    w = width(PROFILES[0][0]) * SCALE
    h = sum(height(p[0]) for p in PROFILES) * SCALE
    rows = [bytearray(b'\xff\x00' * w) for _ in range(h)]  # white, alpha
    row_base = 0
    for profile in PROFILES:
        pad = profile[0]
        left = 0
        for r in range(MAX_R + 1):
            n = (2 * (pad + r) + 1) * SCALE
            for iy in range(n):
                yy = (iy + 0.5 - n / 2) / SCALE
                for ix in range(n):
                    xx = (ix + 0.5 - n / 2) / SCALE
                    rows[row_base + iy][(left + ix) * 2 + 1] = alpha(xx, yy, r, profile)
            left += n
        row_base += height(pad) * SCALE
    raw = b''.join(b'\x00' + row for row in rows)
    return (b'\x89PNG\r\n\x1a\n'
            + chunk(b'IHDR', struct.pack(">2I5B", w, h, 8, 4, 0, 0, 0))
            + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    data = render()
    if args.check:
        if OUT.read_bytes() != data:
            raise SystemExit("HUD shadow atlas differs; regenerate using this script")
        print("HUD shadow atlas verified")
    else:
        OUT.write_bytes(data)
