"""
Chooses how much weight the keyboard should give the language model, by simulation.

For held-out sentences it takes a word, hides it behind a realistic keyboard slip (or only its first 1-3 letters),
builds the same kind of candidate list the keyboard builds (dictionary words close to what was typed, scored by
frequency and keyboard-aware distance) and asks: does adding the model's opinion about the context put the right
word first more often?  The best weight is stored in the model file; weight 0 means "do not use the model".

The candidate scoring here is a simplified copy of Predictor.kt (no bigram or language boosts), so the weight is a
sensible starting point, not an exact optimum.
"""
import bisect
import math
import random

import numpy as np

from nekolm_common import BOS, np_hidden, np_logits, log_softmax

LP_OOV = -14.0          # log probability given to a candidate the model does not know
GRID = [0.0, 0.15, 0.3, 0.5, 0.75, 1.0, 1.5]
ROWS = ["qwertyuiop", "asdfghjkl", "zxcvbnm"]
OFF = [0.0, 0.25, 0.75]
POS = {c: (i + OFF[r], r) for r, row in enumerate(ROWS) for i, c in enumerate(row)}

ADJ_SUB, OTHER_SUB, INDEL, DBL, TRANS, APOS = 0.5, 1.0, 0.9, 0.4, 0.7, 0.15


def neighbors(c):
    if c not in POS:
        return []
    x0, y0 = POS[c]
    return [d for d, (x, y) in POS.items() if d != c and (x - x0) ** 2 + (y - y0) ** 2 <= 2.0]


def sub_cost(a, b):
    if a not in POS or b not in POS:
        return OTHER_SUB
    return ADJ_SUB if (POS[a][0] - POS[b][0]) ** 2 + (POS[a][1] - POS[b][1]) ** 2 <= 2.0 else OTHER_SUB


def del_cost(a, i):
    c = a[i - 1]
    if c == "'":
        return APOS
    return DBL if i > 1 and a[i - 2] == c else INDEL


def kbdist(a, b):
    """Keyboard-aware edit distance (same costs as Predictor.editDist)."""
    n, m = len(a), len(b)
    M = [[0.0] * (m + 1) for _ in range(n + 1)]
    for i in range(1, n + 1):
        M[i][0] = M[i - 1][0] + del_cost(a, i)
    for j in range(1, m + 1):
        M[0][j] = M[0][j - 1] + del_cost(b, j)
    for i in range(1, n + 1):
        for j in range(1, m + 1):
            ca, cb = a[i - 1], b[j - 1]
            v = min(M[i - 1][j - 1] + (0.0 if ca == cb else sub_cost(ca, cb)),
                    M[i - 1][j] + del_cost(a, i), M[i][j - 1] + del_cost(b, j))
            if i > 1 and j > 1 and ca == b[j - 2] and a[i - 2] == cb:
                v = min(v, M[i - 2][j - 2] + TRANS)
            M[i][j] = v
    return M[n][m]


def slip(w, rnd):
    def one(s):
        if len(s) < 3:
            return s
        i = 1 + rnd.randrange(len(s) - 1)
        k = rnd.randrange(7)
        nb = neighbors(s[i])
        if k == 0 and nb:
            return s[:i] + rnd.choice(nb) + s[i + 1:]
        if k == 1:
            return s[:i] + s[i + 1:]
        if k == 2 and nb:
            return s[:i] + rnd.choice(nb) + s[i:]
        if k == 3 and i < len(s) - 1 and s[i] != s[i + 1]:
            return s[:i] + s[i + 1] + s[i] + s[i + 2:]
        if k == 4:
            return s[:i] + s[i] + s[i:]
        if k == 5 and neighbors(s[0]):
            return rnd.choice(neighbors(s[0])) + s[1:]
        if k == 6 and neighbors(s[-1]):
            return s[:-1] + rnd.choice(neighbors(s[-1]))
        return s
    t = one(w)
    if rnd.random() < 0.15:
        t = one(t)
    return t


def load_freq(path):
    f, rank = {}, 0
    for line in open(path, encoding="utf-8"):
        t = line.strip().split()
        if t and not t[0].startswith("#"):
            rank += 1
            f[t[0].lower()] = max(f.get(t[0].lower(), 0), 1_000_000 // (rank + 9))
    return f


class Context:
    """Caches the model's opinion (log probabilities) for each context."""
    def __init__(self, p, vocab):
        self.p, self.index, self.cache = p, {w: i for i, w in enumerate(vocab)}, {}

    def logprobs(self, ctx_words):
        key = tuple(ctx_words)
        if key not in self.cache:
            ids = [self.index.get(w, 1) for w in ctx_words]
            self.cache[key] = log_softmax(np_logits(self.p, np_hidden(self.p, ids)))
            if len(self.cache) > 4000:
                self.cache.pop(next(iter(self.cache)))
        return self.cache[key]

    def lp_of(self, lps, word):
        i = self.index.get(word)
        return LP_OOV if i is None else float(lps[i])


def runtime_context(words):
    """Same rule as the keyboard: the last 6 words, with <s> in front when they start the sentence."""
    w = words[-6:]
    return (["<s>"] + w) if len(words) <= 6 else w


def calibrate(p, vocab, eval_path, words_en, words_id, n=1200, seed=0, log=print):
    from rapidfuzz import distance, process
    rnd = random.Random(seed)
    freq = load_freq(words_en)
    for w, f in load_freq(words_id).items():
        freq[w] = max(freq.get(w, 0), f)
    allw = sorted(freq)
    index = {w: i for i, w in enumerate(vocab)}
    sents = [l.split("\t")[1].split() for l in open(eval_path, encoding="utf-8").read().split("\n") if "\t" in l]
    sents = [s for s in sents if len(s) >= 5]
    if not sents:
        log("no evaluation sentences: the model will not be used for re-ranking")
        return {"lmWCorrect": 0.0, "lmWComplete": 0.0, "lpOov": LP_OOV, "report": {}}
    ctxs = Context(p, vocab)

    def sample():
        s = rnd.choice(sents)
        for _ in range(8):
            i = rnd.randrange(1, len(s))
            if len(s[i]) >= 4 and s[i] in index and s[i] in freq:
                return s[i], runtime_context(s[:i])
        return None

    def adjust(cands, base, lps, lam):
        lp = [ctxs.lp_of(lps, c) for c in cands]
        top = max(lp)
        return [b + lam * (l - top) for b, l in zip(base, lp)]

    # ---- 1) typos: is the right word first after re-ranking?
    fix_stats = {lam: [0, 0] for lam in GRID}
    tries = 0
    while fix_stats[0.0][1] < n and tries < n * 6:
        tries += 1
        smp = sample()
        if not smp:
            continue
        w, ctx = smp
        typed = slip(w, rnd)
        if typed == w or typed in freq or len(typed) < 3:
            continue
        maxd = 1.0 if len(typed) <= 3 else 1.6
        cands, base = [], []
        for c, _d, _i in process.extract(typed, allw, scorer=distance.Levenshtein.distance, score_cutoff=2, limit=None):
            if abs(len(c) - len(typed)) > 2 or not (c[0] == typed[0] or (len(c) > 1 and len(typed) > 1 and c[1] == typed[1])):
                continue
            d = kbdist(typed, c)
            if d <= maxd:
                cands.append(c)
                base.append(0.6 * math.log(freq[c] + 1) - 5.0 * d)
        if w not in cands:
            continue                                         # the candidate search cannot find it: no model could help
        order = sorted(range(len(cands)), key=lambda k: -base[k])[:30]
        cands, base = [cands[k] for k in order], [base[k] for k in order]
        if w not in cands:
            continue
        lps = ctxs.logprobs(ctx)
        for lam in GRID:
            sc = adjust(cands, base, lps, lam)
            fix_stats[lam][0] += cands[int(np.argmax(sc))] == w
            fix_stats[lam][1] += 1

    # ---- 2) typed prefix: is the right word among the first three completions?
    comp_stats = {lam: [0, 0] for lam in GRID}
    tries = 0
    while comp_stats[0.0][1] < n and tries < n * 6:
        tries += 1
        smp = sample()
        if not smp:
            continue
        w, ctx = smp
        k = rnd.choice([1, 2, 3])
        if len(w) <= k:
            continue
        pre = w[:k]
        lo = bisect.bisect_left(allw, pre)
        cands = []
        while lo < len(allw) and allw[lo].startswith(pre):
            cands.append(allw[lo])
            lo += 1
        base = [math.log(freq[c] + 1) for c in cands]
        lps = ctxs.logprobs(ctx)
        for lam in GRID:
            sc = adjust(cands, base, lps, lam)
            top3 = np.argsort(-np.array(sc))[:3]
            comp_stats[lam][0] += w in [cands[j] for j in top3]
            comp_stats[lam][1] += 1

    # ---- 3) no letters typed yet: is the next word among the model's three best guesses?
    next_hit = next_n = 0
    uni = sorted(freq, key=lambda w: -freq[w])[:3]
    uni_hit = 0
    for _ in range(n):
        smp = sample()
        if not smp:
            continue
        w, ctx = smp
        lps = ctxs.logprobs(ctx)
        top3 = [vocab[j] for j in np.argsort(-lps)[:6] if vocab[j] not in ("<pad>", "<unk>", "<s>")][:3]
        next_hit += w in top3
        uni_hit += w in uni
        next_n += 1

    def best(stats):
        acc = {lam: s[0] / max(1, s[1]) for lam, s in stats.items()}
        lam = max(GRID, key=lambda l: (round(acc[l], 4), -l))
        return lam, acc

    lam_fix, acc_fix = best(fix_stats)
    lam_comp, acc_comp = best(comp_stats)
    rep = {
        "typos": {"samples": fix_stats[0.0][1], "without_model": acc_fix[0.0], "with_model": acc_fix[lam_fix], "weight": lam_fix,
                  "by_weight": {str(l): acc_fix[l] for l in GRID}},
        "completion": {"samples": comp_stats[0.0][1], "without_model": acc_comp[0.0], "with_model": acc_comp[lam_comp],
                       "weight": lam_comp, "by_weight": {str(l): acc_comp[l] for l in GRID}},
        "next_word": {"samples": next_n, "model_top3": next_hit / max(1, next_n), "most_common_words_top3": uni_hit / max(1, next_n)},
    }
    log(f"typos ({rep['typos']['samples']} tests): right word first {100 * acc_fix[0.0]:.1f}% -> {100 * acc_fix[lam_fix]:.1f}%  (weight {lam_fix})")
    log(f"typed first letters ({rep['completion']['samples']} tests): right word in top 3 {100 * acc_comp[0.0]:.1f}% -> {100 * acc_comp[lam_comp]:.1f}%  (weight {lam_comp})")
    log(f"next word, nothing typed ({next_n} tests): model top 3 {100 * rep['next_word']['model_top3']:.1f}%  "
        f"(just the most common words: {100 * rep['next_word']['most_common_words_top3']:.1f}%)")
    return {"lmWCorrect": lam_fix, "lmWComplete": lam_comp, "lpOov": LP_OOV, "report": rep}
