"""font/panel.json + textures/font/panel.png: 8x8 letters of a code page 850 console font. Usage: panel_font.py <cp850-8x8.psfu.gz>"""
import gzip
import json
import os
import sys

from PIL import Image

ASSETS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/main/resources/assets/wfcore")
raw = gzip.open(sys.argv[1]).read()
start, size = (4, raw[3]) if raw[:2] == b"\x36\x04" else (int.from_bytes(raw[8:12], "little"), int.from_bytes(raw[20:24], "little"))
assert size == 8
codes = [c for c in range(0x21, 0x100) if c != 0x7F and bytes([c]).decode("cp850").isprintable()]
codes += [0x20] * (-len(codes) % 16)
sheet = Image.new("RGBA", (128, len(codes) // 2))
for i, code in enumerate(codes):
    for y, row in enumerate(raw[start + code * 8:start + code * 8 + 8]):
        for x in range(8):
            if row & 128 >> x:
                sheet.putpixel((i % 16 * 8 + x, i // 16 * 8 + y), (255, 255, 255, 255))
sheet.save(os.path.join(ASSETS, "textures/font/panel.png"), optimize=True)
chars = "".join("\0" if c == 0x20 else bytes([c]).decode("cp850") for c in codes)
font = {"providers": [{"type": "space", "advances": {" ": 8}},
                      {"type": "bitmap", "file": "wfcore:font/panel.png", "height": 8, "ascent": 7, "chars": [chars[i:i + 16] for i in range(0, len(chars), 16)]},
                      {"type": "reference", "id": "minecraft:default"}]}
with open(os.path.join(ASSETS, "font/panel.json"), "w") as f:
    json.dump(font, f, indent=2)
    f.write("\n")
