#!/usr/bin/env python3
"""
Packs the trained model for the phone.

  python export_lm.py --model model --data data --words_en words_en.txt --words_id words_id.txt --out nekolm.bin

  1. quantises the weights to int8 (one scale per row) and writes the .bin the keyboard reads;
  2. measures how much quality the int8 step costs (perplexity before and after);
  3. calibrates how strongly the keyboard should trust the model (calibrate.py) and stores that in the file;
  4. optionally writes --fixtures: expected numbers for the Kotlin tests (tools/jvm-tests/Test15.kt).
Copy the resulting nekolm.bin to board/src/main/assets/ and build the app.
"""
import argparse
import json
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from nekolm_common import BOS, np_hidden, np_logits, np_step, read_bin, write_bin  # noqa: E402
from calibrate import calibrate  # noqa: E402


def np_perplexity(p, val, T=32, windows=300, seed=1):
    rng = np.random.default_rng(seed)
    idx = rng.integers(0, max(1, len(val) - T - 1), windows)
    b = val[idx[:, None] + np.arange(T + 1)[None, :]].astype(np.int64)
    h = np.zeros((windows, p["Wh"].shape[0]), np.float32)
    nll, cnt = 0.0, 0
    for t in range(T):
        h = np_step(p, h, b[:, t])
        e = h @ p["proj"] + p["pb"]
        lg = e @ p["emb"].T + p["ob"]
        lg = lg - lg.max(1, keepdims=True)
        lp = lg - np.log(np.exp(lg).sum(1, keepdims=True))
        tgt = b[:, t + 1]
        m = tgt != BOS
        nll -= lp[np.arange(windows), tgt][m].sum()
        cnt += m.sum()
    return math.exp(nll / max(1, cnt))


def write_fixtures(path, p, vocab):
    index = {w: i for i, w in enumerate(vocab)}
    wanted = [["<s>"], ["<s>", "ayo", "kita"], ["<s>", "i", "want", "to"], ["<s>", "thank", "you"],
              ["we", "should", "meet", "at", "the", "station"], ["selamat"], ["<s>", "aku", "mau"]]
    lines = []
    for ctx in wanted:
        ctx = [w for w in ctx if w in index]
        if not ctx:
            continue
        h = np_hidden(p, [index[w] for w in ctx])
        lg = np_logits(p, h)
        top = [int(i) for i in np.argsort(-lg)[:5]]
        pick = sorted(set(top + list(range(0, len(vocab), max(1, len(vocab) // 12)))))
        lines.append("CTX " + " ".join(ctx))
        lines.append("H " + " ".join(f"{float(v):.7e}" for v in h[:8]))
        lines.append("L " + " ".join(f"{i}:{float(lg[i]):.7e}" for i in pick))
        lines.append("TOP " + " ".join(vocab[i] for i in top))
    open(path, "w", encoding="utf-8").write("\n".join(lines) + "\n")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--model", default="model")
    ap.add_argument("--data", default="data")
    ap.add_argument("--words_en", required=True)
    ap.add_argument("--words_id", required=True)
    ap.add_argument("--out", default="nekolm.bin")
    ap.add_argument("--fixtures", default=None)
    ap.add_argument("--calib_samples", type=int, default=1200)
    a = ap.parse_args()

    p = {k: v.astype(np.float32) for k, v in np.load(os.path.join(a.model, "lm_params.npz")).items()}
    vocab = open(os.path.join(a.data, "vocab.txt"), encoding="utf-8").read().split("\n")
    val = np.load(os.path.join(a.data, "val.npy"))
    cfg = json.load(open(os.path.join(a.model, "lm_config.json")))
    tmp = a.out + ".tmp"
    write_bin(tmp, p, vocab, {"stage": "calibrating"})
    q, _, _ = read_bin(tmp)                                  # what the phone will actually compute with

    ppl_f, ppl_q = np_perplexity(p, val), np_perplexity(q, val)
    print(f"perplexity: float32 {ppl_f:.2f}  ->  int8 {ppl_q:.2f}  ({100 * (ppl_q / ppl_f - 1):+.1f}%)")

    cal = calibrate(q, vocab, os.path.join(a.data, "eval_sentences.txt"), a.words_en, a.words_id, n=a.calib_samples)
    nw = cal["report"].get("next_word", {})
    use_next = 1 if nw and nw["model_top3"] > nw["most_common_words_top3"] + 0.02 else 0   # only if it beats "most common words"
    meta = {"lmWCorrect": cal["lmWCorrect"], "lmWComplete": cal["lmWComplete"], "lpOov": cal["lpOov"], "lmNext": use_next,
            "vocab": len(vocab), "embed": cfg["E"], "hidden": cfg["H"], "steps": cfg["steps"],
            "perplexity_int8": round(ppl_q, 2)}
    size = write_bin(a.out, p, vocab, meta)
    os.remove(tmp)
    json.dump({"meta": meta, "validation": cfg["val"], "perplexity_float": ppl_f, "perplexity_int8": ppl_q,
               "calibration": cal["report"], "bytes": size},
              open(os.path.splitext(a.out)[0] + "_report.json", "w"), indent=1)
    if a.fixtures:
        write_fixtures(a.fixtures, q, vocab)
    print(f"written {a.out}: {size / 1e6:.2f} MB, {len(vocab)} words")
    print("next: copy it to board/src/main/assets/nekolm.bin and build the app")


if __name__ == "__main__":
    main()
