#!/usr/bin/env python3
"""Writes NekoKeys_LM_Training.ipynb (the Google Colab notebook). Run:  python3 build_notebook.py"""
import json
import os

cells = []


def md(text):
    cells.append({"cell_type": "markdown", "id": f"cell{len(cells):02d}", "metadata": {}, "source": text.strip("\n").split("\n")})


def code(text):
    cells.append({"cell_type": "code", "id": f"cell{len(cells):02d}", "metadata": {}, "execution_count": None, "outputs": [],
                  "source": text.strip("\n").split("\n")})


md("""
# NekoKeys: melatih AI kecil untuk keyboard

Notebook ini melatih model bahasa kecil (sekitar 2,4 juta angka, hasil akhirnya satu file `nekolm.bin` sekitar 2,6 MB)
dari subtitle film Inggris dan Indonesia. Model itu nanti dipakai keyboard untuk menebak kata berikutnya dan memilih
koreksi yang cocok dengan kalimat.

**Cara memakai:** jalankan sel dari atas ke bawah dengan menekan tombol ▶ di sebelah kiri tiap sel, tunggu sampai
selesai (tanda ✓), lalu lanjut ke sel berikutnya. Jangan melompati sel.

| Bagian | Perkiraan waktu |
|---|---|
| Mengunduh dan mengambil sampel data (sel 4 dan 5) | 15 sampai 45 menit, tergantung kecepatan unduh |
| Menyiapkan data (sel 7) | 5 sampai 15 menit |
| Tes cepat (sel 8 dan 9) | 3 menit |
| Latihan penuh (sel 11) | sekitar 40 sampai 90 menit di GPU T4 (sel 9 menghitung perkiraan untukmu) |
| Mengekspor dan kalibrasi (sel 12) | 3 sampai 5 menit |

**Penting:** halaman ini harus tetap terbuka selama latihan. Kalau tab ditutup atau komputer tidur, Colab bisa memutus
sesi dan latihan hilang. Sel 11 menyimpan hasil terbaik ke Google Drive supaya aman.
""")

md("""
## Langkah 0. Pakai GPU

Menu **Runtime → Change runtime type → T4 GPU → Save**. Tanpa GPU, latihan akan jauh lebih lambat (berjam-jam).
""")

code("""
# Sel 1: cek apakah GPU dipakai
import jax
print(jax.devices())
if "cuda" not in str(jax.devices()[0]).lower() and "gpu" not in str(jax.devices()[0]).lower():
    print("\\nPERHATIAN: GPU tidak terdeteksi. Pilih Runtime > Change runtime type > T4 GPU, lalu Runtime > Restart session")
    print("dan jalankan sel ini lagi. Kalau tetap CPU, jalankan:  !pip install -U 'jax[cuda12]'  lalu restart session.")
else:
    print("\\nGPU terdeteksi, lanjut.")
""")

md("""
## Langkah 1. Unggah paket skrip

Unggah berkas **`NekoKeys-LM-kit.zip`** (yang kamu dapat dari Claude). Sel di bawah membuka jendela pilih berkas.
""")

code("""
# Sel 2: unggah NekoKeys-LM-kit.zip lalu buka isinya
from google.colab import files
up = files.upload()                      # pilih NekoKeys-LM-kit.zip
name = list(up.keys())[0]
!rm -rf kit && mkdir kit && unzip -o -q "{name}" -d kit
%cd kit
!ls
!pip install -q rapidfuzz
""")

md("""
## Langkah 2. Pengaturan

Nilai bawaan sudah masuk akal. Ubah hanya kalau kamu tahu alasannya.
""")

code("""
# Sel 3: pengaturan
EN_LINES = 12_000_000     # jumlah baris subtitle Inggris yang diambil (acak dari seluruh file)
ID_LINES = 8_000_000      # jumlah baris subtitle Indonesia
VOCAB_PER_LANG = 8000     # kata per bahasa di kosakata model (hasil akhir sekitar 14 ribu sampai 16 ribu kata)
EMBED = 128               # ukuran vektor kata
HIDDEN = 256              # ukuran memori GRU. Lebih besar = lebih pintar tapi file dan waktu naik
STEPS = 60000             # langkah latihan penuh
EN_URL = "https://object.pouta.csc.fi/OPUS-OpenSubtitles/v2018/mono/en.txt.gz"
ID_URL = "https://object.pouta.csc.fi/OPUS-OpenSubtitles/v2018/mono/id.txt.gz"
""")

md("""
## Langkah 3. Mengunduh data

Data berasal dari **OpenSubtitles** (lewat proyek OPUS). Sel ini mengalirkan file besar, mengambil sampel acak
yang seragam dari seluruh file (bukan hanya bagian awalnya), dan menyimpan hasilnya. Tidak ada file raksasa yang
disimpan di Colab. **Ini bagian paling lama, sabar ya.**

Kalau muncul galat unduhan atau file hasilnya kosong, alamat OPUS mungkin berubah. Lihat bagian "Kalau unduhan gagal"
di `PANDUAN.md`.
""")

code("""
# Sel 4: bahasa Indonesia dulu (file lebih kecil, jadi cepat ketahuan kalau ada masalah)
SAMPLER = "BEGIN{srand(7)} NR<=n{a[NR]=$0; next} {j=int(rand()*NR)+1; if (j<=n) a[j]=$0} END{m=(NR<n)?NR:n; for(i=1;i<=m;i++) print a[i]}"
!mkdir -p corpus
!curl -L -sS "{ID_URL}" | gunzip -c | awk -v n={ID_LINES} '{SAMPLER}' > corpus/id.txt
!wc -l corpus/id.txt
!head -n 5 corpus/id.txt
""")

code("""
# Sel 5: bahasa Inggris (file jauh lebih besar, bisa 15 sampai 40 menit)
!curl -L -sS "{EN_URL}" | gunzip -c | awk -v n={EN_LINES} '{SAMPLER}' > corpus/en.txt
!wc -l corpus/en.txt
!head -n 5 corpus/en.txt
""")

code("""
# Sel 6: pemeriksaan. Kalau ada galat di sini, jangan lanjut; baca PANDUAN.md bagian "Kalau unduhan gagal".
import os
for f in ("corpus/id.txt", "corpus/en.txt"):
    size = os.path.getsize(f) if os.path.exists(f) else 0
    print(f, f"{size / 1e6:.0f} MB")
    assert size > 20_000_000, f"{f} terlalu kecil atau kosong: unduhan gagal"
print("data siap")
""")

md("""
## Langkah 4. Menyiapkan data

Membuat kosakata (hanya kata yang ada di kamus aplikasi) dan mengubah teks menjadi angka.
""")

code("""
# Sel 7: persiapan data
!python prepare_data.py --en corpus/en.txt --id corpus/id.txt --words_en words_en.txt --words_id words_id.txt \\
    --out data --vocab_per_lang {VOCAB_PER_LANG} --max_tokens 150000000
""")

md("""
## Langkah 5. Tes cepat, lalu latihan penuh

Tes cepat berjalan beberapa menit. Gunanya memastikan semuanya benar **dan** mengukur kecepatan GPU-mu.
""")

code("""
# Sel 8: tes cepat
!python train_lm.py --data data --out model_quick --embed {EMBED} --hidden {HIDDEN} --steps 1500 --eval_every 500 --log_every 100
""")

code("""
# Sel 9: perkiraan waktu latihan penuh dari kecepatan tes cepat
import re
last = [l for l in open("model_quick/train_log.txt") if "tokens/s" in l][-1]
tps = float(re.search(r"([0-9.]+)K tokens/s", last).group(1)) * 1000
tokens = STEPS * 256 * 32
print(f"kecepatan: {tps / 1000:.0f} ribu kata per detik")
print(f"latihan penuh ({STEPS} langkah): sekitar {tokens / tps / 60:.0f} menit")
print("Kalau terlalu lama, kecilkan STEPS di sel pengaturan (misalnya 30000) lalu jalankan lagi sel pengaturan.")
""")

md("""
**Sebelum menjalankan sel berikutnya:** hubungkan Google Drive. Latihan penuh menyimpan hasil terbaik ke Drive,
sehingga kalau sesi Colab terputus, hasilnya tidak hilang.
""")

code("""
# Sel 10: hubungkan Google Drive (akan muncul jendela izin)
from google.colab import drive
drive.mount("/content/drive")
!mkdir -p /content/drive/MyDrive/NekoKeys_LM
""")

code("""
# Sel 11: LATIHAN PENUH (jangan tutup tab). Hasil terbaik disalin ke Drive setiap kali ada kemajuan.
import subprocess, shutil, threading, time, os

proc = subprocess.Popen(["python", "-u", "train_lm.py", "--data", "data", "--out", "model", "--embed", str(EMBED),
                         "--hidden", str(HIDDEN), "--steps", str(STEPS), "--eval_every", "2000", "--log_every", "500"],
                        stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
backup = "/content/drive/MyDrive/NekoKeys_LM"
for f in ("vocab.txt", "val.npy", "eval_sentences.txt"):          # yang dibutuhkan untuk mengekspor, jaga-jaga sesi putus
    shutil.copy(f"data/{f}", backup)
for line in proc.stdout:
    print(line, end="")
    if "VALIDATION" in line or "agrees with JAX" in line:
        for f in ("lm_params.npz", "lm_config.json", "train_log.txt"):
            if os.path.exists(f"model/{f}"):
                shutil.copy(f"model/{f}", backup)
proc.wait()
print("selesai, keluar kode", proc.returncode)
""")

md("""
### Hanya kalau sesi Colab terputus saat latihan

Hasil terbaik sampai saat itu aman di Google Drive (folder `NekoKeys_LM`). Mulai sesi baru, jalankan ulang **sel 1, 2, 3
dan 10** (GPU, unggah paket, pengaturan, hubungkan Drive), lalu jalankan sel di bawah ini. Setelah itu lompat ke sel 12
(ekspor). Modelnya belum selesai dilatih, tapi biasanya sudah berguna; sel 13 menunjukkan seberapa bagus.
""")

code("""
# Sel pemulihan (lewati kalau latihan penuh tadi selesai)
import os, shutil
backup = "/content/drive/MyDrive/NekoKeys_LM"
os.makedirs("data", exist_ok=True); os.makedirs("model", exist_ok=True)
for f in ("vocab.txt", "val.npy", "eval_sentences.txt"):
    shutil.copy(f"{backup}/{f}", f"data/{f}")
for f in ("lm_params.npz", "lm_config.json", "train_log.txt"):
    shutil.copy(f"{backup}/{f}", f"model/{f}")
print("dipulihkan dari Drive:", os.listdir("model"))
""")

md("""
## Langkah 6. Mengekspor model

Mengubah bobot ke int8, mengukur kehilangan kualitasnya, dan **mengkalibrasi** seberapa besar keyboard boleh
mempercayai model (lewat simulasi typo pada kalimat uji).
""")

code("""
# Sel 12: ekspor dan kalibrasi
!python export_lm.py --model model --data data --words_en words_en.txt --words_id words_id.txt --out nekolm.bin
""")

code("""
# Sel 13: ringkasan hasil dalam bahasa manusia
import json
r = json.load(open("nekolm_report.json"))
v = r["validation"]
print(f"ukuran file       : {r['bytes'] / 1e6:.2f} MB")
print(f"menebak kata berikutnya (data uji): benar {100 * v['top1']:.1f}% di tebakan pertama, {100 * v['top3']:.1f}% dalam 3 tebakan")
print(f"kehilangan kualitas karena int8   : perplexity {r['perplexity_float']:.1f} -> {r['perplexity_int8']:.1f}")
c = r["calibration"]
if c:
    print(f"koreksi typo      : kata benar di urutan pertama {100 * c['typos']['without_model']:.1f}% -> {100 * c['typos']['with_model']:.1f}%")
    print(f"melengkapi kata   : kata benar di 3 teratas      {100 * c['completion']['without_model']:.1f}% -> {100 * c['completion']['with_model']:.1f}%")
    print(f"kata berikutnya   : model {100 * c['next_word']['model_top3']:.1f}% vs kata paling umum {100 * c['next_word']['most_common_words_top3']:.1f}%")
print("pengaturan yang disimpan di file:", r["meta"])
""")

code("""
# Sel 14: coba sendiri. Ubah daftar konteks sesukamu.
!python demo_predict.py nekolm.bin "ayo kita" "aku mau" "terima kasih" "selamat" "kamu lagi" "makan siang di" "i want to" "thank you" "see you" "what do you"
""")

md("""
## Langkah 7. Unduh hasilnya

Dua berkas ini yang kamu butuhkan. Letakkan **`nekolm.bin`** di folder `board/src/main/assets/` proyek NekoKeys
(di samping `words_en.txt`), lalu build aplikasinya. Berkas laporan hanya untuk dibaca.
""")

code("""
# Sel 15: unduh
from google.colab import files
import shutil
shutil.copy("nekolm.bin", "/content/drive/MyDrive/NekoKeys_LM/nekolm.bin")
shutil.copy("nekolm_report.json", "/content/drive/MyDrive/NekoKeys_LM/nekolm_report.json")
files.download("nekolm.bin")
files.download("nekolm_report.json")
""")

nb = {
    "cells": cells,
    "metadata": {"accelerator": "GPU", "colab": {"provenance": [], "gpuType": "T4"},
                 "kernelspec": {"display_name": "Python 3", "name": "python3"}, "language_info": {"name": "python"}},
    "nbformat": 4, "nbformat_minor": 5,
}
out = os.path.join(os.path.dirname(os.path.abspath(__file__)), "NekoKeys_LM_Training.ipynb")
json.dump(nb, open(out, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
print("written", out, len(cells), "cells")
