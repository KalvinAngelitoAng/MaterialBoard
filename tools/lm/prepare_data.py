#!/usr/bin/env python3
"""
Turns plain-text corpora into what train_lm.py needs.

  python prepare_data.py --en en.txt --id id.txt --words_en words_en.txt --words_id words_id.txt --out data

Inputs may be .txt or .txt.gz, one subtitle line / sentence per line.
The vocabulary only contains words that are in the app's own dictionaries, so every word the model can
suggest or score is a word the keyboard knows; everything else becomes <unk>.

Writes into --out:
  vocab.txt          <pad> <unk> <s> then the words (the line number is the token id)
  train.npy, val.npy token streams (uint16); every sentence starts with <s>
  eval_sentences.txt held-out sentences used to calibrate the model:   lang <TAB> w1 w2 w3 ...
"""
import argparse
import collections
import gzip
import os
import sys
import zlib
from array import array

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from nekolm_common import BOS, SPECIAL, UNK, sentences  # noqa: E402


def open_text(path):
    if path.endswith(".gz"):
        return gzip.open(path, "rt", encoding="utf-8", errors="ignore")
    return open(path, "r", encoding="utf-8", errors="ignore")


def load_words(path):
    out = set()
    for line in open(path, encoding="utf-8"):
        t = line.strip().split()
        if t and not t[0].startswith("#"):
            out.add(t[0].lower())
    return out


def read_sentences(path, max_tokens):
    """Yield sentences (lists of words) until max_tokens words have been read."""
    seen = 0
    with open_text(path) as f:
        for n, line in enumerate(f):
            for s in sentences(line):
                yield s
                seen += len(s)
            if seen >= max_tokens:
                return
            if n and n % 2_000_000 == 0:
                print(f"    {n / 1e6:.0f}M lines, {seen / 1e6:.0f}M words", flush=True)


def is_heldout(sent):
    return zlib.crc32(" ".join(sent).encode()) % 200 == 0       # about 0.5% of sentences


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--en", required=True)
    ap.add_argument("--id", required=True)
    ap.add_argument("--words_en", required=True)
    ap.add_argument("--words_id", required=True)
    ap.add_argument("--out", default="data")
    ap.add_argument("--vocab_per_lang", type=int, default=8000)
    ap.add_argument("--max_tokens", type=int, default=100_000_000, help="words to read per language")
    ap.add_argument("--eval_sentences", type=int, default=3000, help="held-out sentences kept per language")
    a = ap.parse_args()
    os.makedirs(a.out, exist_ok=True)

    langs = [("en", a.en, load_words(a.words_en)), ("id", a.id, load_words(a.words_id))]

    # ---- pass 1: count words (only words that are in the app dictionary of that language)
    counts = {}
    for lang, path, dic in langs:
        print(f"[1/2] counting {lang}: {path}", flush=True)
        c = collections.Counter()
        total = 0
        for s in read_sentences(path, a.max_tokens):
            total += len(s)
            for w in s:
                if w in dic:
                    c[w] += 1
        counts[lang] = c
        print(f"    {total / 1e6:.1f}M words read, {len(c)} different dictionary words")

    top = {lang: [w for w, _ in counts[lang].most_common(a.vocab_per_lang)] for lang in counts}
    merged = collections.Counter()
    for lang in counts:
        for w in top[lang]:
            merged[w] += counts[lang][w]
    if len(counts["en"]) == 0 or len(counts["id"]) == 0:
        sys.exit("no dictionary words found in one of the corpora: check the file paths and the language")
    words = [w for w, _ in merged.most_common()]
    vocab = SPECIAL + words
    index = {w: i + len(SPECIAL) for i, w in enumerate(words)}
    open(os.path.join(a.out, "vocab.txt"), "w", encoding="utf-8").write("\n".join(vocab))
    print(f"vocabulary: {len(vocab)} entries ({len(top['en'])} en + {len(top['id'])} id, shared words counted once)")

    # ---- pass 2: encode
    train_parts, val_parts, eval_lines = [], [], []
    inv, known, total_tokens = 0, 0, 0
    for lang, path, dic in langs:
        print(f"[2/2] encoding {lang}", flush=True)
        tr, va = array("H"), array("H")        # 2 bytes per token (a Python list would need about 36)
        kept_eval = 0
        for s in read_sentences(path, a.max_tokens):
            if len(s) < 2:
                continue
            ids = [index.get(w, UNK) for w in s]
            hit = sum(1 for i in ids if i != UNK)
            if hit * 2 < len(ids):                       # mostly unknown words: names, noise, wrong language
                continue
            known += hit
            total_tokens += len(ids)
            target = va if is_heldout(s) else tr
            target.append(BOS)
            target.extend(ids)
            if target is va and kept_eval < a.eval_sentences and hit == len(ids) and len(s) >= 5:
                eval_lines.append(f"{lang}\t{' '.join(s)}")
                kept_eval += 1
        train_parts.append(np.frombuffer(tr, dtype=np.uint16))
        val_parts.append(np.frombuffer(va, dtype=np.uint16))
        print(f"    {len(tr) / 1e6:.1f}M train tokens, {len(va) / 1e3:.0f}K validation tokens, {kept_eval} eval sentences")

    train = np.concatenate(train_parts)
    val = np.concatenate(val_parts)
    np.save(os.path.join(a.out, "train.npy"), train)
    np.save(os.path.join(a.out, "val.npy"), val)
    open(os.path.join(a.out, "eval_sentences.txt"), "w", encoding="utf-8").write("\n".join(eval_lines))
    print(f"vocabulary covers {100.0 * known / max(1, total_tokens):.1f}% of the words in the kept sentences")
    print(f"saved: train {len(train) / 1e6:.1f}M tokens, validation {len(val) / 1e3:.0f}K tokens -> {a.out}/")


if __name__ == "__main__":
    main()
