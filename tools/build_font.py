#!/usr/bin/env python3
"""
Builds design/view/src/main/assets/fonts/mb_sans.ttf from Google Sans Flex (SIL Open Font License 1.1, see OFL-GoogleSansFlex.txt).

    git clone --depth 1 --filter=blob:none --sparse https://github.com/google/fonts
    (cd fonts && git sparse-checkout set ofl/googlesansflex)
    pip install fonttools
    python3 tools/build_font.py "fonts/ofl/googlesansflex/GoogleSansFlex[ROND,opsz,slnt,wdth,wght].ttf"

Keeps Latin (+ Latin-1, Latin Extended-A, common symbols) and the weight and roundness axes; optical size, width
and slant are fixed at their defaults. 3.9 MB -> about 220 KB. Kana / kanji use the phone's own fonts.
"""
import os
import sys

from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

src = sys.argv[1]
out = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'design/view/src/main/assets/fonts/mb_sans.ttf')
font = TTFont(src, lazy=False)
opts = subset.Options()
opts.layout_features = ['*']
opts.name_IDs = ['*']
opts.notdef_outline = True
sub = subset.Subsetter(opts)
cps = list(range(0x20, 0x7F)) + list(range(0xA0, 0x180)) + [
    0x2013, 0x2014, 0x2018, 0x2019, 0x201C, 0x201D, 0x2022, 0x2026, 0x2190, 0x2191, 0x2192, 0x2193, 0x20AC, 0x20B9,
    0x20A9, 0x2122, 0x2713, 0x2212, 0x221A, 0x03C0, 0x0394, 0x2264, 0x2265, 0x2260, 0x2248, 0x2030]
sub.populate(unicodes=cps)
sub.subset(font)
font = instancer.instantiateVariableFont(font, {'opsz': 18, 'slnt': 0, 'wdth': 100})
os.makedirs(os.path.dirname(out), exist_ok=True)
font.save(out)
print(out, os.path.getsize(out), 'bytes')
