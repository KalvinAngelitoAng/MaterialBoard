#!/usr/bin/env python3
"""
Trains the NekoKeys language model (one GRU layer, tied embeddings) with JAX. Runs on CPU, GPU or TPU;
on Colab choose a GPU runtime (Runtime > Change runtime type > T4 GPU).

  python train_lm.py --data data --out model --steps 60000

Writes into --out:  lm_params.npz (best weights), lm_config.json, train_log.txt
Model size = vocab x embed + 3 x hidden x (embed + hidden + 1) + hidden x embed  (about 2.4M numbers for the defaults).
"""
import argparse
import json
import math
import os
import sys
import time

import numpy as np

import jax
import jax.numpy as jnp

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from nekolm_common import BOS, UNK, init_params, np_hidden  # noqa: E402


def forward(params, tokens, key=None, drop=0.0):
    """tokens (B,T) int32 -> logits (B,T,V); position t scores the word that follows tokens[:, t]."""
    emb = params["emb"]
    H = params["Wh"].shape[0]
    x = emb[tokens]
    if drop > 0.0 and key is not None:
        x = x * jax.random.bernoulli(key, 1.0 - drop, x.shape) / (1.0 - drop)
    gx = x @ params["Wx"] + params["bx"]                  # input half of the gates for every position at once

    def step(h, g):
        gh = h @ params["Wh"] + params["bh"]
        r = jax.nn.sigmoid(g[:, :H] + gh[:, :H])
        z = jax.nn.sigmoid(g[:, H:2 * H] + gh[:, H:2 * H])
        n = jnp.tanh(g[:, 2 * H:] + r * gh[:, 2 * H:])
        h2 = (1.0 - z) * n + z * h
        return h2, h2

    h0 = jnp.zeros((tokens.shape[0], H), x.dtype)
    _, hs = jax.lax.scan(step, h0, jnp.swapaxes(gx, 0, 1))
    hs = jnp.swapaxes(hs, 0, 1)
    e = hs @ params["proj"] + params["pb"]
    return e @ emb.T + params["ob"], hs


def loss_fn(params, batch, key, drop):
    inp, tgt = batch[:, :-1], batch[:, 1:]
    logits, _ = forward(params, inp, key, drop)
    logp = jax.nn.log_softmax(logits, axis=-1)
    nll = -jnp.take_along_axis(logp, tgt[..., None], axis=-1)[..., 0]
    mask = (tgt != BOS).astype(jnp.float32)               # the start marker is never something to predict
    return (nll * mask).sum() / mask.sum()


def make_train_step(drop, wd, clip=1.0, b1=0.9, b2=0.98, eps=1e-8):
    def step(params, opt, batch, key, lr):
        loss, grads = jax.value_and_grad(loss_fn)(params, batch, key, drop)
        gn = jnp.sqrt(sum(jnp.sum(g * g) for g in jax.tree_util.tree_leaves(grads)))
        scale = jnp.minimum(1.0, clip / (gn + 1e-6))
        grads = jax.tree_util.tree_map(lambda g: g * scale, grads)
        t = opt["t"] + 1.0
        m = jax.tree_util.tree_map(lambda m_, g: b1 * m_ + (1 - b1) * g, opt["m"], grads)
        v = jax.tree_util.tree_map(lambda v_, g: b2 * v_ + (1 - b2) * g * g, opt["v"], grads)
        c1 = 1.0 - b1 ** t
        c2 = 1.0 - b2 ** t

        def upd(p, m_, v_):
            decay = wd * p if p.ndim >= 2 else 0.0        # weight decay on matrices only
            return p - lr * ((m_ / c1) / (jnp.sqrt(v_ / c2) + eps) + decay)

        params = jax.tree_util.tree_map(upd, params, m, v)
        return params, {"m": m, "v": v, "t": t}, loss, gn

    return jax.jit(step)


def make_eval_step():
    @jax.jit
    def ev(params, batch):
        inp, tgt = batch[:, :-1], batch[:, 1:]
        logits, _ = forward(params, inp)
        logp = jax.nn.log_softmax(logits, axis=-1)
        nll = -jnp.take_along_axis(logp, tgt[..., None], axis=-1)[..., 0]
        mask = (tgt != BOS).astype(jnp.float32)
        real = ((tgt != BOS) & (tgt != UNK)).astype(jnp.float32)   # accuracy only on real words
        top3 = jax.lax.top_k(logits, 3)[1]
        hit1 = (top3[..., 0] == tgt).astype(jnp.float32)
        hit3 = (top3 == tgt[..., None]).any(-1).astype(jnp.float32)
        return (nll * mask).sum(), mask.sum(), (hit1 * real).sum(), (hit3 * real).sum(), real.sum()
    return ev


def evaluate(ev, params, val, T, batch=128, max_windows=4000):
    n = (len(val) - 1) // T
    n = min(n, max_windows)
    idx = np.arange(n) * T
    tot = np.zeros(5)
    for s in range(0, n, batch):
        rows = idx[s:s + batch]
        b = val[rows[:, None] + np.arange(T + 1)[None, :]].astype(np.int32)
        tot += np.array([float(x) for x in ev(params, jnp.asarray(b))])
    nll, cnt, h1, h3, real = tot
    return {"loss": nll / max(cnt, 1), "ppl": math.exp(nll / max(cnt, 1)),
            "top1": h1 / max(real, 1), "top3": h3 / max(real, 1)}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--data", default="data")
    ap.add_argument("--out", default="model")
    ap.add_argument("--embed", type=int, default=128)
    ap.add_argument("--hidden", type=int, default=256)
    ap.add_argument("--seq", type=int, default=32)
    ap.add_argument("--batch", type=int, default=256)
    ap.add_argument("--steps", type=int, default=60000)
    ap.add_argument("--lr", type=float, default=3e-3)
    ap.add_argument("--warmup", type=int, default=500)
    ap.add_argument("--drop", type=float, default=0.1)
    ap.add_argument("--wd", type=float, default=0.01)
    ap.add_argument("--eval_every", type=int, default=2000)
    ap.add_argument("--log_every", type=int, default=200)
    ap.add_argument("--seed", type=int, default=0)
    a = ap.parse_args()
    os.makedirs(a.out, exist_ok=True)

    vocab = open(os.path.join(a.data, "vocab.txt"), encoding="utf-8").read().split("\n")
    train = np.load(os.path.join(a.data, "train.npy"))
    val = np.load(os.path.join(a.data, "val.npy"))
    V, E, H, T = len(vocab), a.embed, a.hidden, a.seq
    n_params = V * E + 3 * H * (E + H + 1) + H * E + E + V
    print(f"devices: {jax.devices()}")
    print(f"vocab {V}, train {len(train) / 1e6:.1f}M tokens, validation {len(val) / 1e3:.0f}K tokens")
    print(f"model: embed {E}, hidden {H}, {n_params / 1e6:.2f}M numbers (about {n_params / 1e6:.1f} MB as int8)")
    print(f"training: {a.steps} steps x {a.batch} x {T} tokens = {a.steps * a.batch * T / 1e6:.0f}M tokens "
          f"({a.steps * a.batch * T / max(len(train), 1):.1f} passes over the data)")
    if len(train) < 10 * T:
        sys.exit("training data too small")

    params = jax.tree_util.tree_map(jnp.asarray, init_params(V, E, H, a.seed))
    opt = {"m": jax.tree_util.tree_map(jnp.zeros_like, params),
           "v": jax.tree_util.tree_map(jnp.zeros_like, params), "t": jnp.float32(0)}
    step_fn = make_train_step(a.drop, a.wd)
    ev = make_eval_step()
    rng = np.random.default_rng(a.seed)
    key = jax.random.PRNGKey(a.seed)
    offs = np.arange(T + 1)[None, :]
    log = open(os.path.join(a.out, "train_log.txt"), "w")

    def lr_at(s):
        if s < a.warmup:
            return a.lr * (s + 1) / a.warmup
        p = (s - a.warmup) / max(1, a.steps - a.warmup)
        return a.lr * (0.05 + 0.95 * 0.5 * (1 + math.cos(math.pi * p)))

    best = float("inf")
    t0 = time.time()
    run_loss, run_n = 0.0, 0
    for s in range(a.steps):
        idx = rng.integers(0, len(train) - T - 1, a.batch)
        batch = jnp.asarray(train[idx[:, None] + offs].astype(np.int32))
        key, sub = jax.random.split(key)
        params, opt, loss, gn = step_fn(params, opt, batch, sub, jnp.float32(lr_at(s)))
        run_loss += float(loss)
        run_n += 1
        if (s + 1) % a.log_every == 0:
            sec = time.time() - t0
            msg = (f"step {s + 1}/{a.steps}  loss {run_loss / run_n:.3f}  lr {lr_at(s):.5f}  "
                   f"{(s + 1) * a.batch * T / sec / 1000:.0f}K tokens/s  {sec / 60:.1f} min")
            print(msg, flush=True)
            log.write(msg + "\n")
            run_loss, run_n = 0.0, 0
        if (s + 1) % a.eval_every == 0 or s + 1 == a.steps:
            m = evaluate(ev, params, val, T)
            msg = (f"  VALIDATION  perplexity {m['ppl']:.1f}   next word right: {100 * m['top1']:.1f}% (top 1), "
                   f"{100 * m['top3']:.1f}% (top 3)")
            print(msg, flush=True)
            log.write(msg + "\n")
            if m["loss"] < best:
                best = m["loss"]
                np.savez(os.path.join(a.out, "lm_params.npz"), **{k: np.asarray(v) for k, v in params.items()})
                json.dump({"V": V, "E": E, "H": H, "val": m, "steps": s + 1},
                          open(os.path.join(a.out, "lm_config.json"), "w"))
    log.close()

    # the numpy reference (used to test the phone code) must agree with the JAX model
    p = {k: np.asarray(v) for k, v in np.load(os.path.join(a.out, "lm_params.npz")).items()}
    ids = [int(x) for x in val[:12]]
    jp = {k: jnp.asarray(v) for k, v in p.items()}
    _, hs = forward(jp, jnp.asarray([ids], dtype=jnp.int32))
    diff = float(np.abs(np.asarray(hs[0, -1]) - np_hidden(p, ids)).max())
    print(f"numpy reference agrees with JAX: max difference {diff:.2e} " + ("(OK)" if diff < 1e-3 else "(PROBLEM!)"))
    print(f"best validation perplexity {math.exp(best):.1f}. Next: python export_lm.py")


if __name__ == "__main__":
    main()
