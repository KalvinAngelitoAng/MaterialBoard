#!/usr/bin/env python3
"""Shows what the exported model thinks: the five most likely next words after some contexts.
   python demo_predict.py nekolm.bin  ["context words" ...]"""
import sys
import numpy as np
from nekolm_common import read_bin, np_hidden, np_logits, log_softmax

path = sys.argv[1] if len(sys.argv) > 1 else "nekolm.bin"
p, vocab, meta = read_bin(path)
index = {w: i for i, w in enumerate(vocab)}
contexts = sys.argv[2:] or ["ayo kita", "aku mau", "selamat", "terima kasih", "i want to", "thank you", "see you", "how are",
                            "kamu lagi", "what do you", "makan siang di", "good"]
print(f"model: {len(vocab)} words, {meta}")
for c in contexts:
    words = ["<s>"] + c.lower().split()
    h = np_hidden(p, [index.get(w, 1) for w in words])
    lp = log_softmax(np_logits(p, h))
    best = [j for j in np.argsort(-lp) if j >= 3][:5]
    print(f"  {c!r:22} ->  " + ", ".join(f"{vocab[j]} ({100 * np.exp(lp[j]):.0f}%)" for j in best))
