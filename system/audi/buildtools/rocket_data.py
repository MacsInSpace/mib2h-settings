#!/usr/bin/env python3
"""Our rocket (system/audi/icons/rocket-*.png) as a Java class: raw pixels, deflated, base64 in string constants.
A class is the one thing that is sure to be there when the menu software starts. Makes the mirror image too."""
import base64, pathlib, struct, sys, zlib

def png(path):
    b = path.read_bytes(); p = 8; z = b''
    while p < len(b):
        n, = struct.unpack_from('>I', b, p); kind = b[p + 4:p + 8]
        if kind == b'IHDR': w, h, depth, ct, _, _, lace = struct.unpack_from('>IIBBBBB', b, p + 8)
        if kind == b'IDAT': z += b[p + 8:p + 8 + n]
        p += 12 + n
    if (depth, ct, lace) != (8, 6, 0): sys.exit('FAIL: %s is not a plain RGBA picture' % path)
    raw = zlib.decompress(z); s = w * 4; rows = []; prev = bytearray(s)
    for y in range(h):
        f, l = raw[y * (s + 1)], bytearray(raw[y * (s + 1) + 1:(y + 1) * (s + 1)])
        for i in range(s):
            a = l[i - 4] if i >= 4 else 0; u = prev[i]; c = prev[i - 4] if i >= 4 else 0
            q = a + u - c; pa, pb, pc = abs(q - a), abs(q - u), abs(q - c)
            l[i] = (l[i] + [0, a, u, (a + u) // 2, a if pa <= pb and pa <= pc else u if pb <= pc else c][f]) & 255
        rows.append(l); prev = l
    return w, h, rows

def mirror(rows):
    """Like the car's: upside down, dark, gone after 42 lines. 88 x 70 for each state, no transparency."""
    out = []
    for state in (0, 88):
        for y in range(70):
            src = 102 - y; line = bytearray()
            for x in range(88):
                r, g, b, a = rows[state + src][x * 4:x * 4 + 4] if src < 88 else (0, 0, 0, 0)
                k = .27 * a / 255 * max(0, min(1, (63 - y) / 42))
                line += bytes(int(v * k) for v in (r, g, b))
            out.append(line)
    return out

icons, dest = pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2])
w88, h88, big = png(icons / 'rocket-88.png'); w78, h78, small = png(icons / 'rocket-78.png')
if (w88, h88, w78, h78) != (88, 176, 78, 156): sys.exit('FAIL: rocket sizes')
parts = {'BIG': big, 'SMALL': small, 'MIRROR': mirror(big)}
code = ['/* Made by rocket_data.py from our own drawing (CC0). */', 'package org.mibsettings.audi;', '', 'final class RocketData {']
for name, rows in parts.items():
    t = base64.b64encode(zlib.compress(b''.join(rows), 9)).decode()
    if len(t) > 60000: sys.exit('FAIL: too long for one constant')
    code.append('    static final String %s = "%s";' % (name, t)); print('ROCKET', name, len(t))
dest.write_text('\n'.join(code + ['}', '']))
