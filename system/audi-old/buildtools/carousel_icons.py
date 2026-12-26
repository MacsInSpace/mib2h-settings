#!/usr/bin/env python3
"""The rocket for the A6/A7 C7.5 main menu: system/audi/icons/rocket.svg drawn at 80 x 49, twice (normal, selected).

    carousel_icons.py <rocket.svg> <output folder>          (needs rsvg-convert)

carousel.sh puts them over two pictures of the same size in the car's scene file, so each must be exactly as long as the
car's (18518 bytes), with the picture data in the same place. PNG allows that: the data is stored unpacked, and a
comment fills the room of the car's colour profile. The comment also marks the picture as ours."""
import pathlib, re, struct, subprocess, sys, tempfile, zlib
W, H, LONG, FILL = 80, 49, 18518, 2639
svg, out = pathlib.Path(sys.argv[1]).read_text(), pathlib.Path(sys.argv[2])

def rows(path):
    b = path.read_bytes(); p = 8; z = b''
    while p < len(b):
        n, = struct.unpack_from('>I', b, p); kind = b[p + 4:p + 8]
        if kind == b'IHDR' and struct.unpack_from('>IIBBBBB', b, p + 8) != (W, H, 8, 6, 0, 0, 0): sys.exit('FAIL: not 80 x 49 RGBA')
        if kind == b'IDAT': z += b[p + 8:p + 8 + n]
        p += 12 + n
    raw = zlib.decompress(z); s = W * 4; prev = bytearray(s); r = []
    for y in range(H):
        f, l = raw[y * (s + 1)], bytearray(raw[y * (s + 1) + 1:(y + 1) * (s + 1)])
        for i in range(s):
            a = l[i - 4] if i >= 4 else 0; u = prev[i]; c = prev[i - 4] if i >= 4 else 0
            q = a + u - c; pa, pb, pc = abs(q - a), abs(q - u), abs(q - c)
            l[i] = (l[i] + [0, a, u, (a + u) // 2, a if pa <= pb and pa <= pc else u if pb <= pc else c][f]) & 255
        r.append(bytes(l)); prev = l
    return r

def chunk(kind, data): return struct.pack('>I', len(data)) + kind + data + struct.pack('>I', zlib.crc32(kind + data))

for name, top in (('carousel.png', 0), ('carousel_on.png', 88)):
    with tempfile.TemporaryDirectory() as t:
        t = pathlib.Path(t)
        # one cell of the drawing (88 x 88) in the middle, as high as the picture
        w = 88 * W / H
        s, n = re.subn(r'width="88" height="176" viewBox="0 0 88 176"',
                       'width="%d" height="%d" viewBox="%.3f %d %.3f 88"' % (W, H, 44 - w / 2, top, w), svg)
        # without the other cell's rocket: the tip of its fin reaches in
        other = 'translate(6 86.500)' if top == 0 else 'translate(6 -1.500)'
        s, m = re.subn(r'\n  <g transform="' + re.escape(other) + r'.*?\n  </g>', '', s, flags=re.S)
        if (n, m) != (1, 1): sys.exit('FAIL: the drawing changed')
        (t / 'r.svg').write_text(s)
        subprocess.run(['rsvg-convert', '-w', str(W), '-h', str(H), '-o', str(t / 'r.png'), str(t / 'r.svg')], check=True)
        raw = b''.join(b'\0' + l for l in rows(t / 'r.png'))
    c = zlib.compressobj(0); z = c.compress(raw) + c.flush()
    note = b'Comment\0mib-settings rocket, own drawing, CC0'
    png = (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', W, H, 8, 6, 0, 0, 0))
           + chunk(b'pHYs', struct.pack('>IIB', 2835, 2835, 1)) + chunk(b'tEXt', note.ljust(FILL)))
    end = chunk(b'IEND', b'')
    # what is left goes in a second comment, so that the picture data ends where the car's does
    left = LONG - len(png) - len(chunk(b'IDAT', z)) - len(end) - 12
    if left < 8: sys.exit('FAIL: no room (%d)' % left)
    png += chunk(b'tEXt', b'Comment\0'.ljust(left)) + chunk(b'IDAT', z) + end
    if len(png) != LONG or zlib.decompress(z) != raw: sys.exit('FAIL: length %d' % len(png))
    (out / name).write_bytes(png); print(name, len(png), 'crc %08x' % zlib.crc32(png), 'data at', png.index(b'IDAT'))
