# Panduan: melatih AI kecil untuk NekoKeys

Panduan ini untuk kamu yang tidak perlu mengerti cara kerja AI-nya. Cukup ikuti langkahnya satu per satu.

## Gambaran besar

1. Kamu menjalankan notebook di **Google Colab** (komputer gratis milik Google dengan GPU). Ia mengunduh data subtitle,
   melatih AI kecil, lalu menghasilkan **satu file bernama `nekolm.bin`** (sekitar 2,6 MB).
2. Kamu menaruh file itu di proyek NekoKeys, build aplikasinya, dan pasang ke HP.
3. Keyboard otomatis memakai AI itu. **Kalau file-nya tidak ada, keyboard bekerja persis seperti sebelumnya**, jadi tidak ada risiko merusak.

Total waktu: sekitar **2 sampai 3 jam**, tapi hampir semuanya menunggu. Kamu hanya perlu menekan tombol sesekali.

## Yang kamu butuhkan

- Akun Google (untuk Colab dan Google Drive, gratis).
- Koneksi internet yang stabil dan komputer yang tidak tidur selama latihan.
- Ruang kosong di Google Drive sekitar 100 MB.
- Berkas **`NekoKeys-LM-kit.zip`** dari Claude (isinya skrip, notebook, dan kamus).
- Proyek NekoKeys yang sudah kamu update dengan `NekoKeys-update.zip` terbaru (yang ada AI-nya).

## Langkah 1. Buka notebook di Colab

1. Buka <https://colab.research.google.com> dan masuk dengan akun Google.
2. Ekstrak `NekoKeys-LM-kit.zip` di komputermu. Di dalamnya ada berkas **`NekoKeys_LM_Training.ipynb`**.
3. Di Colab pilih **File → Upload notebook**, lalu pilih berkas `.ipynb` tadi.
4. Pilih **Runtime → Change runtime type → T4 GPU → Save**.

## Langkah 2. Jalankan sel satu per satu

Notebook terdiri dari "sel" (kotak kode). Tekan tombol **▶** di sebelah kiri sel untuk menjalankannya. Tunggu sampai
muncul tanda ✓ sebelum lanjut. **Jangan melompati sel.** Judul tiap sel diawali "Sel 1", "Sel 2", dan seterusnya.

| Sel | Apa yang terjadi | Yang harus kamu lihat |
|---|---|---|
| 1 | Mengecek GPU | Tulisan "GPU terdeteksi, lanjut." |
| 2 | Meminta kamu mengunggah `NekoKeys-LM-kit.zip` | Pilih berkas zip itu. Setelahnya muncul daftar berkas (`train_lm.py` dan lainnya). |
| 3 | Pengaturan | Tidak ada keluaran. Biarkan nilai bawaan. |
| 4 | Mengunduh data Indonesia | Jumlah baris (sekitar 8 juta) dan 5 contoh kalimat. |
| 5 | Mengunduh data Inggris (**paling lama**, 15 sampai 40 menit) | Jumlah baris (sekitar 12 juta) dan 5 contoh kalimat. |
| 6 | Pemeriksaan | "data siap". Kalau muncul galat, lihat bagian "Kalau unduhan gagal". |
| 7 | Menyiapkan data | Beberapa menit. Di akhir ada "vocabulary covers ... %" (angka di atas 85% itu baik). |
| 8 | Tes cepat | Beberapa menit. Harus berakhir dengan "numpy reference agrees with JAX ... (OK)". |
| 9 | Menghitung perkiraan waktu latihan penuh | Misalnya "sekitar 50 menit". |
| 10 | Menghubungkan Google Drive | Muncul jendela izin. Setujui. |
| 11 | **Latihan penuh** | Baris "step ... loss ..." terus bertambah. Jangan tutup tab. |
| 12 | Ekspor dan kalibrasi | Akhirnya muncul "written nekolm.bin". |
| 13 | Ringkasan hasil | Lihat bagian "Cara membaca hasilnya". |
| 14 | Mencoba AI-nya | Daftar tebakan kata berikutnya. |
| 15 | Mengunduh hasil | Dua berkas terunduh: `nekolm.bin` dan `nekolm_report.json`. |

Kalau waktu latihan di sel 9 terlalu lama bagimu, ubah `STEPS = 60000` di sel 3 menjadi `30000`, jalankan ulang sel 3, lalu
lanjut. Hasilnya sedikit kurang pintar tapi jauh lebih cepat.

## Cara membaca hasilnya (sel 13)

Contoh yang diharapkan (angkanya akan berbeda):

```
menebak kata berikutnya (data uji): benar 18% di tebakan pertama, 38% dalam 3 tebakan
koreksi typo      : kata benar di urutan pertama 70.0% -> 76.0%
melengkapi kata   : kata benar di 3 teratas      80.0% -> 85.0%
kata berikutnya   : model 38.0% vs kata paling umum 5.0%
```

- Menebak kata berikutnya selalu sulit. **15 sampai 25% di tebakan pertama dan 30 sampai 45% dalam 3 tebakan itu normal.**
- Angka sesudah tanda panah (`->`) seharusnya **lebih besar** daripada sebelumnya. Kalau tidak lebih besar, model belum membantu dan
  keyboard otomatis tidak memakainya untuk bagian itu.
- Kalau "model" di baris terakhir tidak lebih besar daripada "kata paling umum", keyboard tidak memakai model untuk menebak kata berikutnya.

## Langkah 3. Pasang di aplikasi

1. Letakkan **`nekolm.bin`** di folder `board/src/main/assets/` proyek (di samping `words_en.txt` dan `words_id.txt`).
2. Build aplikasi dan **pasang di atas yang lama** (jangan uninstall, supaya data belajarmu tetap aman).
3. Buka **Pengaturan NekoKeys**. Pastikan saklar **"Prediksi pintar (AI kecil)"** menyala.
4. Coba ketik beberapa kalimat. Contoh: `ayo kita ` lalu lihat saran di bar (seharusnya muncul kata seperti "makan" atau "pergi"). Coba juga
   typo seperti `makn` setelah "ayo kita".

## Kalau hasilnya tidak enak

- Matikan saklar **"Prediksi pintar (AI kecil)"** di pengaturan. Keyboard kembali ke perilaku lama seketika.
- Atau hapus `nekolm.bin` dari `assets` dan build ulang.

Tidak ada data pribadimu yang dipakai melatih model ini. Ia hanya belajar dari subtitle film. Keyboard tetap tidak membutuhkan internet.

## Kalau unduhan gagal

Sel 4 atau 5 mungkin gagal kalau alamat file di server OPUS berubah (saya tidak bisa memverifikasi alamat itu dari sisi saya).

1. Buka <https://opus.nlpl.eu/OpenSubtitles/> di browser. Pilih bahasa (Indonesian atau English) dan versi yang ada, lalu cari
   tautan **"Monolingual" / "mono"** berformat `.txt.gz`. Salin alamatnya.
2. Di sel 3, ganti `EN_URL` atau `ID_URL` dengan alamat itu, jalankan ulang sel 3, lalu ulangi sel 4 atau 5.
3. Alternatif: unggah sendiri berkas teks (satu kalimat per baris) bernama `corpus/en.txt` dan `corpus/id.txt` lewat panel berkas
   di sisi kiri Colab, lalu lompat ke sel 6.

## Kalau sesi Colab terputus saat latihan

Hasil terbaik sampai saat itu tersimpan di Google Drive (folder `NekoKeys_LM`). Mulai sesi baru, jalankan ulang **sel 1, 2, 3 dan 10**,
lalu jalankan **sel pemulihan** (di bawah sel 11) dan lanjut ke sel 12. Modelnya belum selesai dilatih tapi biasanya sudah berguna.

## Tentang data dan lisensi

Data latih berasal dari **OpenSubtitles** (<http://www.opensubtitles.org>) lewat proyek **OPUS**. Untuk pemakaian pribadi tidak ada masalah.
Kalau kamu berencana membagikan atau menjual aplikasinya, periksa dulu syarat lisensi data OpenSubtitles/OPUS dan sebutkan sumbernya.
