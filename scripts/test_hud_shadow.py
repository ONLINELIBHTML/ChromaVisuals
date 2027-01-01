#!/usr/bin/env python3
"""Verify the baked shadow texture itself, not just the generator formula. No extra dependencies."""
import json
from pathlib import Path
import struct
import zlib
import unittest

P = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/chromavisuals/textures/hud/soft_shadow.png'
S = 3
PROFILES = [(12, 0), (8, 45)]


def decode():
    data = P.read_bytes()
    assert data[:8] == b'\x89PNG\r\n\x1a\n'
    pos, compressed = 8, []
    while pos < len(data):
        n, tag = struct.unpack_from('>I4s', data, pos)
        part = data[pos+8:pos+8+n]
        assert zlib.crc32(tag+part) & 0xffffffff == struct.unpack_from('>I', data, pos+8+n)[0]
        if tag == b'IHDR':
            w, h, depth, kind, c, f, inter = struct.unpack('>2I5B', part)
            assert (w, h, depth, kind, c, f, inter) == (1155, 246, 8, 4, 0, 0, 0)
        elif tag == b'IDAT':
            compressed.append(part)
        pos += n + 12
    raw = zlib.decompress(b''.join(compressed))
    pitch = 1 + 2 * w
    assert len(raw) == pitch*h
    rows = []
    for y in range(h):
        row = raw[y*pitch:(y+1)*pitch]
        assert row[0] == 0 and row[1::2] == b'\xff' * w
        rows.append(row[2::2])
    return rows


class Shadow(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.img = decode()

    def test_metadata(self):
        self.assertEqual(json.loads(Path(str(P)+'.mcmeta').read_text())['texture'], {'clamp': True, 'blur': True})

    def test_all_profiles_and_radii(self):
        for pad, v in PROFILES:
            for r in range(11):
                with self.subTest(pad=pad, radius=r):
                    left = r * (2*pad+r) * S
                    top, n = v*S, (2*(pad+r)+1)*S
                    img = [row[left:left+n] for row in self.img[top:top+n]]
                    c = n//2
                    # Clear outer edge (tiles can't bleed into adjacent entries).
                    self.assertFalse(any(img[0]) or any(img[-1]))
                    self.assertTrue(all(not row[0] and not row[-1] for row in img))
                    self.assertEqual(img[c][c], 0)
                    # 1px source strips have constant coverage across their width.
                    self.assertTrue(all(row[c-1] == row[c] == row[c+1] for row in img))
                    self.assertEqual(img[c-1], img[c+1])
                    self.assertTrue(all(row == row[::-1] for row in img))
                    # From the exterior toward the surface: gradual, monotonic fade,
                    # not one/two flat steps. Below is denser than above or left.
                    top_line = [row[c] for row in img[:pad*S]]
                    btm_line = [row[c] for row in reversed(img[-pad*S:])]
                    side_line = img[c][:pad*S]
                    for profile in (top_line, btm_line, side_line):
                        self.assertTrue(all(a <= b for a, b in zip(profile, profile[1:])))
                        self.assertGreaterEqual(len(set(profile)), 10)
                        self.assertLessEqual(max(b-a for a,b in zip(profile,profile[1:])), 12)
                    self.assertGreater(btm_line[-1], side_line[-1])
                    self.assertGreater(side_line[-1], top_line[-1])
                    self.assertLess(btm_line[-1], 150)
                    if r >= 2:  # shadow in the rounded-off corner, not under the body
                        self.assertGreater(img[pad*S][pad*S], 0)
                        self.assertEqual(img[(pad+r)*S][(pad+1)*S], 0)


if __name__ == '__main__':
    unittest.main()
