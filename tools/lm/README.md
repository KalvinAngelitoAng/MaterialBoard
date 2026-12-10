# NekoKeys small language model

A word-level GRU language model (about 2.4M numbers, int8, about 2.6 MB) that the keyboard uses to re-rank suggestions and
corrections given the words before the cursor. Step by step instructions for non-experts: `PANDUAN.md`.

| File | Role |
|---|---|
| `nekolm_common.py` | tokenizer (must match the keyboard), parameters, numpy reference forward pass, int8 `.bin` writer/reader |
| `prepare_data.py` | vocabulary (only words of the app dictionaries) and token streams from text corpora |
| `train_lm.py` | JAX training (CPU/GPU/TPU), validation perplexity and next-word accuracy, parity check against numpy |
| `calibrate.py` | simulates typos / typed prefixes on held-out sentences to choose the model's weight |
| `export_lm.py` | int8 quantisation, quality check, calibration, writes `nekolm.bin` (+ test fixtures) |
| `demo_predict.py` | prints the most likely next words after some contexts |
| `build_notebook.py` | writes `NekoKeys_LM_Training.ipynb` (Google Colab) |
| `make_toy_corpus.py`, `testdata/` | made-up corpus and a tiny trained model used by `tools/jvm-tests/Test15.kt` |

Phone side: `NekoLM.kt` (engine), `WordContext.kt` (which words the model sees), `Predictor.kt` (uses it in `suggest`, `rank`).

## Model
`emb (V x E)` tied with the output layer, one GRU layer (hidden H), `proj (H x E)`. Defaults V~16K, E=128, H=256.
Logit of word v = `emb[v] . (proj h + pb) + ob[v]`. PyTorch GRU equations (gate order r, z, n).
File: `NKLM`, version, V, E, H, flags, meta JSON (`lmWCorrect`, `lmWComplete`, `lpOov`, `lmNext`), vocabulary text, then
int8 matrices with one float32 scale per row (emb, Wx^T, Wh^T, proj^T) and float32 biases.

## How the keyboard uses it
- Nothing typed yet: the model's 16 most likely words get score `9 + 1.2 ln p` and are merged with your own habits
  (only if calibration says the model beats "most common words").
- Letters typed: completions are re-ordered by `score += wComplete * (ln p - best ln p)`; words you taught the keyboard are exempt.
- Autocorrect: the 30 best candidates are re-ranked with `wCorrect`; the existing confidence gate then decides whether to apply.
- No `assets/nekolm.bin`, or the setting is off: behaviour is exactly as before.

## Pipeline test (no GPU needed)
```
python3 make_toy_corpus.py /tmp/toy
python3 prepare_data.py --en /tmp/toy/en.txt --id /tmp/toy/id.txt --words_en ../../board/src/main/assets/words_en.txt --words_id ../../board/src/main/assets/words_id.txt --out /tmp/toy/data
python3 train_lm.py --data /tmp/toy/data --out /tmp/toy/model --embed 32 --hidden 64 --seq 16 --batch 64 --steps 1200 --lr 5e-3 --warmup 100
python3 export_lm.py --model /tmp/toy/model --data /tmp/toy/data --words_en ../../board/src/main/assets/words_en.txt --words_id ../../board/src/main/assets/words_id.txt --out testdata/toy_nekolm.bin --fixtures testdata/toy_fixtures.txt --calib_samples 300
```
then `Test15` (phone engine equals the numpy reference to about 1e-5) and `Test16` (context logic).
