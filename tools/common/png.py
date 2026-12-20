"""Tiny stdlib-only PNG writer (no Pillow needed)."""
import struct
import zlib


def write_png(path, pixels):
    """pixels: list of rows, each a list of (r, g, b, a) tuples."""
    h, w = len(pixels), len(pixels[0])
    raw = b"".join(b"\x00" + b"".join(bytes(p) for p in row) for row in pixels)

    def chunk(kind, data):
        c = kind + data
        return struct.pack(">I", len(data)) + c + struct.pack(">I", zlib.crc32(c) & 0xFFFFFFFF)

    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n")
        f.write(chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0)))
        f.write(chunk(b"IDAT", zlib.compress(raw, 9)))
        f.write(chunk(b"IEND", b""))


def upscale(pixels, factor, background=(48, 48, 56, 255)):
    """Nearest-neighbour upscale for previews; transparent pixels get a checker background."""
    out = []
    for y, row in enumerate(pixels):
        for sy in range(factor):
            line = []
            for x, p in enumerate(row):
                for sx in range(factor):
                    if p[3] == 0:
                        checker = ((x * factor + sx) // 8 + (y * factor + sy) // 8) % 2
                        line.append((64, 64, 72, 255) if checker else background)
                    else:
                        line.append(p)
            out.append(line)
    return out
