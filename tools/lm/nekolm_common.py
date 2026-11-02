"""
Shared pieces of the NekoKeys small language model (GRU, word level, int8 on the phone).

  * tokenizer   -- must match the keyboard: lowercase words made of a-z and apostrophes
  * parameters  -- one GRU layer, embeddings tied with the output layer
  * numpy forward pass -- the reference the Kotlin engine (NekoLM.kt) is tested against
  * .bin format -- int8 weights with one scale per row, read by NekoLM.kt

The GRU equations are the ones PyTorch uses:
    r = sigmoid(x Wr + bxr + h Ur + bhr)       z = sigmoid(x Wz + bxz + h Uz + bhz)
    n = tanh(x Wn + bxn + r * (h Un + bhn))    h' = (1 - z) * n + z * h
"""
import json
import re
import struct

import numpy as np

PAD, UNK, BOS = 0, 1, 2
SPECIAL = ["<pad>", "<unk>", "<s>"]
MAGIC = b"NKLM"
VERSION = 1

WORD_RE = re.compile(r"[a-z]+(?:'[a-z]+)*")
SENT_RE = re.compile(r"[.!?\u2026]+")


def sentences(line):
    """Yield the list of words of every sentence in a line (lowercase, apostrophes normalised)."""
    line = line.lower().replace("\u2019", "'").replace("`", "'")
    for part in SENT_RE.split(line):
        toks = WORD_RE.findall(part)
        if toks:
            yield toks


# ---------------------------------------------------------------- parameters

def init_params(V, E, H, seed=0):
    rng = np.random.default_rng(seed)
    p = {
        "emb": rng.normal(0, 0.1, (V, E)),
        "Wx": rng.normal(0, 1 / np.sqrt(E), (E, 3 * H)),
        "Wh": rng.normal(0, 1 / np.sqrt(H), (H, 3 * H)),
        "bx": np.zeros(3 * H),
        "bh": np.zeros(3 * H),
        "proj": rng.normal(0, 1 / np.sqrt(H), (H, E)),
        "pb": np.zeros(E),
        "ob": np.zeros(V),
    }
    return {k: v.astype(np.float32) for k, v in p.items()}


def sigmoid(x):
    return 1.0 / (1.0 + np.exp(-x))


def np_step(p, h, tok):
    """One GRU step for a batch: h (B,H), tok (B,) -> new h."""
    H = h.shape[-1]
    gx = p["emb"][tok] @ p["Wx"] + p["bx"]
    gh = h @ p["Wh"] + p["bh"]
    r = sigmoid(gx[:, :H] + gh[:, :H])
    z = sigmoid(gx[:, H:2 * H] + gh[:, H:2 * H])
    n = np.tanh(gx[:, 2 * H:] + r * gh[:, 2 * H:])
    return ((1 - z) * n + z * h).astype(np.float32)


def np_hidden(p, ids):
    """Hidden state after reading the token ids (list) from a zero state."""
    H = p["Wh"].shape[0]
    h = np.zeros((1, H), np.float32)
    for t in ids:
        h = np_step(p, h, np.array([t]))
    return h[0]


def np_logits(p, h):
    """Unnormalised score of every vocabulary word after hidden state h (H,)."""
    e = h @ p["proj"] + p["pb"]
    return p["emb"] @ e + p["ob"]


def log_softmax(x):
    m = x.max()
    return x - (m + np.log(np.exp(x - m).sum()))


# ---------------------------------------------------------------- int8 .bin

def _quant_rows(w):
    """Symmetric int8, one scale per row. Returns (scales float32, int8 matrix)."""
    scale = np.abs(w).max(axis=1) / 127.0
    scale = np.where(scale == 0, 1e-8, scale).astype(np.float32)
    q = np.clip(np.round(w / scale[:, None]), -127, 127).astype(np.int8)
    return scale, q


def write_bin(path, p, vocab, meta):
    """Write the model. Rows are output units, so the phone reads each row contiguously."""
    V, E = p["emb"].shape
    H = p["Wh"].shape[0]
    assert vocab[:3] == SPECIAL and len(vocab) == V
    meta_b = json.dumps(meta).encode("utf-8")
    vocab_b = "\n".join(vocab).encode("utf-8")
    out = bytearray()
    out += MAGIC + struct.pack("<IIIII", VERSION, V, E, H, 0)
    out += struct.pack("<I", len(meta_b)) + meta_b
    out += struct.pack("<I", len(vocab_b)) + vocab_b
    for w in (p["emb"], p["Wx"].T, p["Wh"].T, p["proj"].T):      # (V,E) (3H,E) (3H,H) (E,H)
        s, q = _quant_rows(w.astype(np.float32))
        out += s.astype("<f4").tobytes() + q.tobytes()
    for b in (p["bx"], p["bh"], p["pb"], p["ob"]):
        out += b.astype("<f4").tobytes()
    with open(path, "wb") as f:
        f.write(out)
    return len(out)


def read_bin(path):
    """Read a .bin back into float32 parameters (dequantised) plus vocab and meta."""
    data = open(path, "rb").read()
    assert data[:4] == MAGIC, "not a NekoLM file"
    ver, V, E, H, _flags = struct.unpack_from("<IIIII", data, 4)
    assert ver == VERSION
    o = 24
    (ml,) = struct.unpack_from("<I", data, o); o += 4
    meta = json.loads(data[o:o + ml].decode("utf-8")); o += ml
    (vl,) = struct.unpack_from("<I", data, o); o += 4
    vocab = data[o:o + vl].decode("utf-8").split("\n"); o += vl

    def mat(rows, cols):
        nonlocal o
        s = np.frombuffer(data, "<f4", rows, o); o += 4 * rows
        q = np.frombuffer(data, np.int8, rows * cols, o).reshape(rows, cols); o += rows * cols
        return (q.astype(np.float32) * s[:, None]).astype(np.float32)

    emb = mat(V, E)
    WxT = mat(3 * H, E)
    WhT = mat(3 * H, H)
    projT = mat(E, H)

    def vec(n):
        nonlocal o
        v = np.frombuffer(data, "<f4", n, o).astype(np.float32); o += 4 * n
        return v

    p = {"emb": emb, "Wx": WxT.T.copy(), "Wh": WhT.T.copy(), "proj": projT.T.copy(),
         "bx": vec(3 * H), "bh": vec(3 * H), "pb": vec(E), "ob": vec(V)}
    assert o == len(data), "trailing bytes"
    return p, vocab, meta
