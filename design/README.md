# Sistem desain materialForU

Satu bahasa desain untuk materialBoard, materialVault dan materialArchive. Semua angka, warna, label setelan dan ikon
ada di `design/tokens` (Kotlin murni). Dua kit membacanya:

| Modul | Untuk | Isi |
|---|---|---|
| `design/tokens` | semua | palet, algoritma tonal, pegas, bentuk, skala teks, font, **ukuran komponen** (`Components`), **label setelan** (`SettingsText`), **set ikon** (`Symbols`, `PathData`) |
| `design/view` | Board, Vault (Android View) | `SettingsKit`, `MbSwitch`, `MbButtonGroup`, `MbSlider`, `PaletteSwatch`, `SpringPreview`, `IconView`, `SymbolPainter` |
| `design/compose` | Archive (Jetpack Compose) | `Kit.kt`, `SettingsSections.kt`, `Symbol.vector`, tema |

## Halaman Setelan

Setiap aplikasi memakai kerangka yang sama. Bagian milik aplikasi selalu di atas, lalu bagian bersama dengan urutan
dan nama yang sama (`SettingsText.ORDER`):

| # | Bagian | Isi (urutan tetap) | Board | Vault | Archive |
|---|---|---|---|---|---|
| – | *bagian aplikasi* | | Mengetik | Brankas, Master password | Akun AO3, Membaca |
| 1 | **Tampilan** | Warna (grid palet) → Mode (Ikuti HP / Terang / Gelap) → Hitam pekat | baris "Tema & tombol" → halaman Tampilan (+ Tombol, Foto latar) | langsung di halaman | langsung di halaman (+ Rona kustom) |
| 2 | **Gerak & sentuhan** | Tingkat gerak (Penuh / Tenang / Mati) → Kecepatan, Pantulan, pratinjau pegas → Getaran | Tingkat gerak, Atur tiap gerak (per animasi), Getaran | lengkap | lengkap |
| 3 | **Privasi** | apa yang disimpan, dikunci atau dilupakan | Belajar & incognito | Kunci otomatis, layar mati, sidik jari, hapus clipboard | Hapus riwayat baca, cache |
| 4 | Lanjutan *(opsional)* | teknis atau merusak | – | Parameter kunci, kalibrasi, hapus brankas | – |
| 5 | **Tentang** | "‹aplikasi› ‹versi›" → Lisensi | baris → halaman Tentang | baris → halaman Tentang | langsung di halaman |

Judul halaman utama di ketiga aplikasi: **Setelan**. Label, petunjuk, dan pilihan (misalnya "Tenang: tanpa pantulan.
Mati: untuk yang sensitif gerak.") diambil dari `SettingsText`, jadi teksnya sama persis.

Pembangun bagian bersama: `SettingsKit.paletteGrid / modeRow / amoledRow / levelRow / motionSliders /
springPreviewRow / hapticsRow / aboutRow` (View) dan `PaletteGrid / ModeRow / AmoledRow / LevelRow / MotionSliders /
SpringPreviewRow / HapticsRow` (Compose).

## Komponen

Ukuran dari `Components` dan `Shapes`, dipakai kedua kit:

| Komponen | Ukuran |
|---|---|
| Halaman | margin 16 dp, judul 30 sp / 650 / −0,3 sp, inset judul 4 dp |
| Label bagian | 14 sp / 600 / primary, inset 16 dp dari tepi grup, 24 dp di atas, 10 dp di bawah |
| Grup baris | sudut luar 28 dp, dalam 4 dp, jarak 2 dp, latar surfaceContainerLow |
| Baris | tinggi min. 64 dp, padding 16 × 14 dp, ikon 24 dp + 16 dp, judul 16 sp / 500, subjudul 14 sp |
| Switch | 52 × 32 dp (M3 Expressive) |
| Tombol tersambung | tinggi 48 dp, jarak 2 dp, sudut dalam 8 dp → penuh saat dipilih, yang dipilih ×1,18 lebih lebar, ✓ 18 dp |
| Slider | trek 16 dp, celah 6 dp, pegangan 4 dp → 2 dp saat digeser, titik akhir |
| Pemilih palet | 64 dp, lingkaran → kotak membulat 30 % saat dipilih, cincin primary 2 dp, lencana ✓ kanan atas, 4 per baris |
| Pratinjau pegas | pil 64 dp, bola 48 dp, sudut 24 → 14 dp |
| Tombol | tinggi 48 dp, padding 20 dp, pil penuh |

Perbedaan yang tersisa: slider View menampilkan gelembung nilai saat digeser, slider Compose menampilkan nilai di
baris judulnya saja.

## Set ikon

Keputusan: **Material Symbols Rounded** (berat 400, ukuran optik 24, Apache 2.0) untuk ketiga aplikasi, bukan
`Icons.kt` lama milik Board dan bukan `material-icons-extended`.

- Datanya jalur SVG di `design/tokens/.../Symbols.kt` (dibuat oleh `tools/design/symbols.mjs`), diurai sekali oleh
  `PathData`. View menggambarnya dengan `SymbolPainter` / `IconView`; Compose memakai `Symbols.X.vector`.
- Board dan Vault tetap tanpa dependensi; Archive tidak lagi memakai `material-icons-extended`.
- Ikon garis untuk keadaan biasa, varian `…Filled` untuk keadaan terpilih (navigasi, favorit, bookmark, pin, bintang).
- Glyph di **tombol keyboard** Board (shift, backspace, enter, emoji, spasi) tidak termasuk: digambar parametrik di
  `design/view/.../Icons.kt` supaya tebal garisnya mengikuti ukuran tombol.
- Satu glyph buatan sendiri dengan grid yang sama: `Ghost` (incognito Board), karena Material Symbols tidak punya.
- `IconView` menggambar glyph 24 dp di tengah (atau seukuran view bila lebih kecil), jadi target sentuh 48 dp
  menampilkan ikon 24 dp seperti di Material 3.

Menambah ikon: tambahkan satu baris di `SET` pada `tools/design/symbols.mjs`, lalu jalankan ulang (cara pakai di
kepala berkas).

## Keluarga ikon aplikasi

Ketiga ikon dibuat oleh `tools/design/app_icons.mjs` dengan resep yang sama:

| Lapisan | Isi |
|---|---|
| background | `primaryContainer` (terang) palet aplikasi, penuh |
| foreground | cookie Expressive 9 lekuk, jari-jari 30 dp (di dalam lingkaran aman 33 dp), warna `primary`, dengan glyph 34 dp warna `onPrimary` |
| monochrome | glyph saja, 46 dp (ikon bertema Android 13+) |

| Aplikasi | Palet | Glyph |
|---|---|---|
| materialBoard | Biru tinta | `keyboard` |
| materialVault | Ungu Keqing | `key` |
| materialArchive | Merah arsip | `auto_stories` |

Warna dibaca langsung dari `Palettes.kt`, jadi ikon selalu cocok dengan palet di aplikasi.
