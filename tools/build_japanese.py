#!/usr/bin/env python3
"""
Builds the offline Japanese conversion data for NekoKeys from the open-source Mozc dictionary.

    git clone --depth 1 --filter=blob:none --sparse https://github.com/google/mozc
    (cd mozc && git sparse-checkout set src/data/dictionary_oss src/data/dictionary_manual src/data/single_kanji src/data/symbol)
    python3 tools/build_japanese.py path/to/mozc

Writes two files to board/src/main/assets/:

  ja_dict.bin   readings -> words (with Mozc POS ids and costs), single kanji, prediction table
  ja_conn.bin   the full Mozc POS connection matrix (2672 x 2672), one byte per cell (cost / 64)

Both are copied once to the app's private storage at first use and memory-mapped, so they cost
almost no Java heap. Format (little endian) is documented in JaDict.kt; keep the two in step.

License: Mozc (BSD-3-Clause, Google) + IPAdic (NAIST) + Okinawa dictionary, see NOTICE.md.
"""
import collections
import glob
import os
import re
import struct
import sys

STEP = 64           # connection cost quantisation (tested: 99/100 identical conversions vs. the exact matrix)
BLOCK = 16          # readings per front-coded block
PRED_TOP = 14       # predictions kept per short prefix
PRED_MAX_COST = 9000  # rarer (or long proper-noun) completions are not worth a slot
MAX_READING = 24    # longer readings are dropped (they are never typed as one word)


def kata(s):
    return ''.join(chr(ord(c) + 0x60) if 'ぁ' <= c <= 'ゖ' else c for c in s)


def varint(n):
    out = bytearray()
    while True:
        b = n & 0x7F
        n >>= 7
        if n:
            out.append(b | 0x80)
        else:
            out.append(b)
            return bytes(out)


def main():
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    mozc = sys.argv[1]
    D = os.path.join(mozc, 'src/data/dictionary_oss/')
    here = os.path.dirname(os.path.abspath(__file__))
    out_dir = sys.argv[2] if len(sys.argv) > 2 else os.path.join(here, '..', 'board/src/main/assets')

    # ---------- POS ids ----------
    ids = {}
    for line in open(D + 'id.def', encoding='utf-8'):
        a, b = line.rstrip('\n').split(' ', 1)
        ids[int(a)] = b

    def pos_id(prefix):
        for i in sorted(ids):
            if ids[i].startswith(prefix) and ids[i].endswith(',*'):
                return i
        raise KeyError(prefix)

    # ---------- entries ----------
    entries = {}          # (reading, surface, lid, rid) -> cost

    def add(r, s, l, ri, c):
        if not r or not s or len(r) > MAX_READING:
            return
        # combining (semi-)voiced marks on kana that do not take them (お゙, き゚) and historic hentaigana are noise
        if any(ch in '\u3099\u309a' or 0x1B000 <= ord(ch) <= 0x1B16F for ch in s):
            return
        k = (r, s, l, ri)
        if k not in entries or c < entries[k]:
            entries[k] = c

    files = sorted(glob.glob(D + 'dictionary0*.txt'))
    if os.path.exists(D + '../dictionary_manual/domain.txt'):
        files.append(D + '../dictionary_manual/domain.txt')
    for f in files:
        for line in open(f, encoding='utf-8'):
            p = line.rstrip('\n').split('\t')
            if len(p) < 5 or line.startswith('#'):
                continue
            add(p[0], p[4], int(p[1]), int(p[2]), int(p[3]))

    # filters
    filt = []
    for line in open(D + 'dictionary_filter.tsv', encoding='utf-8'):
        if line.startswith('#') or not line.strip():
            continue
        k, v = line.rstrip('\n').split('\t')[:2]
        filt.append((re.compile('^' + k + '$'), re.compile('^' + v + '$')))
    if filt:
        for key in [k for k in entries if any(a.match(k[0]) and b.match(k[1]) for a, b in filt)]:
            del entries[key]

    # aux dictionary: copy POS/cost from a base word
    by_rs = collections.defaultdict(list)
    for (r, s, l, ri), c in entries.items():
        by_rs[(r, s)].append((l, ri, c))
    for line in open(D + 'aux_dictionary.tsv', encoding='utf-8'):
        if line.startswith('#') or not line.strip():
            continue
        k, v, bk, bv, off = line.rstrip('\n').split('\t')[:5]
        for l, ri, c in by_rs.get((bk, bv), []):
            add(k, v, l, ri, c + int(off))

    # manual words: POS name -> id, cost = median of that POS
    manual_pos = {
        '名詞': '名詞,一般', '名詞サ変': '名詞,サ変接続', '名詞形動': '名詞,形容動詞語幹', '固有名詞': '名詞,固有名詞,一般',
        '地名': '名詞,固有名詞,地域,一般', '人名': '名詞,固有名詞,人名,一般', '姓': '名詞,固有名詞,人名,姓',
        '名': '名詞,固有名詞,人名,名', '組織': '名詞,固有名詞,組織', '副詞': '副詞,一般',
    }
    costs_by_pos = collections.defaultdict(list)
    for (r, s, l, ri), c in entries.items():
        costs_by_pos[l].append(c)
    med = {l: sorted(v)[len(v) // 2] for l, v in costs_by_pos.items()}
    existing = set((r, s) for (r, s, l, ri) in entries)
    for name in ('words.tsv', 'places.tsv'):
        p = os.path.join(D, '../dictionary_manual', name)
        if not os.path.exists(p):
            continue
        for line in open(p, encoding='utf-8'):
            if line.startswith('#') or not line.strip():
                continue
            k, v, pos = line.rstrip('\n').split('\t')[:3]
            if (k, v) in existing or pos not in manual_pos:
                continue
            i = pos_id(manual_pos[pos])
            add(k, v, i, i, med.get(i, 6000))

    # symbols: reachable from the candidate list, but expensive so they rarely enter a sentence
    sym_id = pos_id('記号,一般')
    sym = os.path.join(mozc, 'src/data/symbol/symbol.tsv')
    if os.path.exists(sym):
        for line in open(sym, encoding='utf-8'):
            p = line.rstrip('\n').split('\t')
            if len(p) < 3 or p[0] == 'POS' or not p[1]:
                continue
            for r in p[2].split(' '):
                if r and all('ぁ' <= ch <= 'ゖ' or ch == 'ー' for ch in r):
                    add(r, p[1], sym_id, sym_id, 9500)

    # ---------- pruning ----------
    # Person names are the bulk of the dictionary; keep the common ones (they are still reachable
    # through learning once picked from the candidate list as plain kana/kanji segments).
    person = {i for i, n in ids.items() if n.startswith('名詞,固有名詞,人名')}
    region = {i for i, n in ids.items() if n.startswith('名詞,固有名詞,地域')}
    org = {i for i, n in ids.items() if n.startswith('名詞,固有名詞,組織')}
    pruned = {}
    for k, c in entries.items():
        l = k[2]
        if l in person and c > 7200:
            continue
        if l in region and c > 7600:
            continue
        if l in org and c > 7600:
            continue
        if c > 12000:
            continue
        pruned[k] = c
    entries = pruned

    # ---------- alphabet for readings ----------
    freq = collections.Counter(ch for (r, s, l, ri) in entries for ch in r)
    alpha = [ch for ch, _ in freq.most_common(255)]
    # keep the code order equal to Unicode order so byte comparison == string comparison
    alpha.sort()
    code = {ch: i + 1 for i, ch in enumerate(alpha)}
    entries = {k: c for k, c in entries.items() if all(ch in code for ch in k[0])}

    # surface char table (UTF-16 code units, most frequent first -> 1-byte varints)
    def units(s):
        b = s.encode('utf-16-le')
        return [b[i] | (b[i + 1] << 8) for i in range(0, len(b), 2)]

    sfreq = collections.Counter()
    for (r, s, l, ri) in entries:
        if s != r and s != kata(r):
            sfreq.update(units(s))
    stable = [u for u, _ in sfreq.most_common()]
    sidx = {u: i for i, u in enumerate(stable)}

    # ---------- group by reading ----------
    byr = collections.defaultdict(list)
    for (r, s, l, ri), c in entries.items():
        byr[r].append((c, s, l, ri))
    readings = sorted(byr, key=lambda r: bytes(code[ch] for ch in r))
    for r in readings:
        byr[r].sort()

    def enc_entry(r, c, s, l, ri):
        if s == r:
            t, head, tail = 0, '', 0
        elif s == kata(r):
            t, head, tail = 1, '', 0
        else:
            tail = 0
            while tail < len(s) - 1 and tail < len(r) - 1 and s[-1 - tail] == r[-1 - tail] and 'ぁ' <= s[-1 - tail] <= 'ゖ':
                tail += 1
            head = s[:len(s) - tail] if tail else s
            t = 3 if tail else 2
        flags = t | (4 if l == ri else 0)
        b = bytearray([flags])
        b += struct.pack('<HH', l, max(0, min(c, 65535)))
        if l != ri:
            b += struct.pack('<H', ri)
        if t >= 2:
            u = units(head)
            b += varint(len(u))
            for x in u:
                b += varint(sidx[x])
            if t == 3:
                b.append(tail)
        return bytes(b)

    data = bytearray()
    block_offs = []
    prev = b''
    for i, r in enumerate(readings):
        rb = bytes(code[ch] for ch in r)
        if i % BLOCK == 0:
            block_offs.append(len(data))
            shared = 0
        else:
            shared = 0
            while shared < min(len(prev), len(rb)) and prev[shared] == rb[shared]:
                shared += 1
        data += bytes([shared, len(rb) - shared]) + rb[shared:]
        es = byr[r]
        data += varint(len(es))
        for c, s, l, ri in es:
            data += enc_entry(r, c, s, l, ri)
        prev = rb

    # ---------- prediction table for short prefixes ----------
    # For each prefix of 1..3 kana: the cheapest words that are longer than the prefix.
    # Particles, auxiliaries, suffixes and verb stems are not good predictions on their own.
    bad_pos = {i for i, n in ids.items() if n.startswith(('助詞', '助動詞', '記号', '名詞,接尾', '接頭詞', 'フィラー', 'その他'))
               or ('連用' in n and n.startswith('動詞,非自立'))}
    nonbasic = {i for i, n in ids.items() if (n.startswith(('動詞', '形容詞')) and '基本形' not in n
                                           and '連用タ接続' not in n and '連用形' not in n)}
    cand = collections.defaultdict(list)
    for ri_, r in enumerate(readings):
        best = {}
        for j, (c, s, l, rr) in enumerate(byr[r]):
            if l in bad_pos or l in nonbasic:
                continue
            if l in person or l in region or l in org:
                c += 2500
            if s not in best:
                best[s] = (c, j)
        for s, (c, j) in best.items():
            for plen in range(1, min(3, len(r) - 1) + 1):
                cand[r[:plen]].append((c + 350 * (len(r) - plen), ri_, j))
    # only keep the prefixes where scanning would be slow or poor (always keep length 1-2)
    span = collections.Counter()
    for r in readings:
        for plen in range(1, min(3, len(r)) + 1):
            span[r[:plen]] += 1
    pred = []
    for p in sorted(cand, key=lambda p: bytes(code[ch] for ch in p)):
        if len(p) == 3 and span[p] < 200:
            continue
        top = [x for x in sorted(cand[p]) if x[0] <= PRED_MAX_COST][:PRED_TOP]
        if not top:
            continue
        pred.append((p, top))
    pdata = bytearray()
    pindex = []
    for p, top in pred:
        pindex.append(len(pdata))
        pb = bytes(code[ch] for ch in p)
        pdata += bytes([len(pb)]) + pb + bytes([len(top)])
        for c, ri_, j in top:
            pdata += struct.pack('<IB', ri_, j)

    # ---------- single kanji ----------
    kdata = bytearray()
    kindex = []
    skf = os.path.join(mozc, 'src/data/single_kanji/single_kanji.tsv')
    sk = []
    if os.path.exists(skf):
        for line in open(skf, encoding='utf-8'):
            if line.startswith('#') or '\t' not in line:
                continue
            r, ks = line.rstrip('\n').split('\t')[:2]
            if all(ch in code for ch in r):
                sk.append((bytes(code[ch] for ch in r), ks))
    sk.sort()
    for rb, ks in sk:
        kindex.append(len(kdata))
        u = ks.encode('utf-16-le')
        kdata += bytes([len(rb)]) + rb + struct.pack('<H', len(u) // 2) + u

    # ---------- write ----------
    HDR = 64
    alpha_bytes = b''.join(struct.pack('<H', ord(ch)) for ch in alpha) + b'\0\0' * (255 - len(alpha))
    stable_bytes = b''.join(struct.pack('<H', u) for u in stable)
    off = HDR
    o_alpha = off; off += len(alpha_bytes)
    o_stable = off; off += len(stable_bytes)
    o_bidx = off; off += 4 * len(block_offs)
    o_data = off; off += len(data)
    o_pidx = off; off += 4 * len(pindex)
    o_pdata = off; off += len(pdata)
    o_kidx = off; off += 4 * len(kindex)
    o_kdata = off; off += len(kdata)
    hdr = struct.pack('<4sIIIIIIIIIIIIII', b'NKJ1', len(readings), len(block_offs), len(stable),
                      o_alpha, o_stable, o_bidx, o_data, len(pindex), o_pidx, o_pdata, len(kindex), o_kidx, o_kdata, BLOCK)
    hdr += b'\0' * (HDR - len(hdr))
    os.makedirs(out_dir, exist_ok=True)
    with open(os.path.join(out_dir, 'ja_dict.bin'), 'wb') as f:
        f.write(hdr + alpha_bytes + stable_bytes)
        f.write(b''.join(struct.pack('<I', x) for x in block_offs))
        f.write(data)
        f.write(b''.join(struct.pack('<I', x) for x in pindex))
        f.write(pdata)
        f.write(b''.join(struct.pack('<I', x) for x in kindex))
        f.write(kdata)

    # ---------- connection matrix ----------
    vals = open(D + 'connection_single_column.txt').read().split()
    n = int(vals[0])
    m = bytearray(n * n)
    for i in range(n * n):
        v = (int(vals[1 + i]) + STEP // 2) // STEP
        m[i] = 255 if v > 255 else v
    # one flag byte per POS id (see JaDict.kt): 1 = function word (joins the word before it into one
    # phrase), 2 = proper noun, 4 = prefix, 8 = symbol, 16 = not offered as a prediction on its own
    flags = bytearray(n)
    for i in range(n):
        name = ids.get(i, '')
        f = 0
        if name.startswith(('助詞', '助動詞', '名詞,接尾', '動詞,非自立', '動詞,接尾', '形容詞,非自立', '形容詞,接尾')):
            f |= 1
        if name.startswith('名詞,固有名詞'):
            f |= 2
        if name.startswith('接頭詞'):
            f |= 4
        if name.startswith('記号'):
            f |= 8
        if i in bad_pos or i in nonbasic:
            f |= 16
        flags[i] = f
    with open(os.path.join(out_dir, 'ja_conn.bin'), 'wb') as f:
        f.write(struct.pack('<4sHH', b'NKC1', n, STEP))
        f.write(m)
        f.write(flags)

    print('readings', len(readings), 'entries', len(entries), 'surface chars', len(stable),
          'pred prefixes', len(pred), 'single kanji', len(sk))
    print('ja_dict.bin', os.path.getsize(os.path.join(out_dir, 'ja_dict.bin')), 'bytes;',
          'ja_conn.bin', os.path.getsize(os.path.join(out_dir, 'ja_conn.bin')), 'bytes')
    print('POS ids: noun', pos_id('名詞,一般'), 'number', pos_id('名詞,数'), 'symbol', sym_id)


if __name__ == '__main__':
    main()
