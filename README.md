# materialForU

Ekosistem aplikasi Android **material**: satu bahasa desain (Material 3 Expressive, pegas, palet bernama, font
Google Sans Flex), satu repo, banyak aplikasi kecil yang masing-masing melakukan satu hal dengan baik.

| Aplikasi | Modul | applicationId | Isi | Teknologi | Jaringan |
|---|---|---|---|---|---|
| **materialBoard** | `:board` | `com.nekokeys.keyboard` | Keyboard (EN, ID, 日本語), geser, belajar kata | Android View | Tidak ada |
| **materialVault** | `:vault` | `com.materialvault` | Pengelola kata sandi offline + autofill | Android View | Tidak ada |
| **materialArchive** | `:archive` | `com.materialarchive` | Pembaca Archive of Our Own (AO3) | Jetpack Compose | Ya (AO3) |

Dokumentasi tiap aplikasi: [board/README.md](board/README.md) · [vault/README.md](vault/README.md) ·
[vault/SECURITY.md](vault/SECURITY.md) · [archive/README.md](archive/README.md) · lisensi pihak ketiga di
[NOTICE.md](NOTICE.md).

## Struktur repo

```
MaterialForU/
├── settings.gradle.kts     daftar semua modul
├── build.gradle.kts        versi plugin (AGP 9.2.1) untuk semua modul + penjaga "nol dependensi"
├── gradle.properties       setelan build bersama (tanpa rahasia)
├── gradle/                 wrapper Gradle 9.4.1, JDK daemon
├── board/                  materialBoard
├── vault/                  materialVault
├── archive/                materialArchive
├── design/
│   └── view/               kit desain untuk aplikasi berbasis View (board, vault)
└── tools/                  skrip pembuat data (kamus, emoji, font, data autofill) dan tes JVM
```

## Build

Buka folder utama repo di Android Studio (butuh dukungan AGP 9.2 dan Android SDK Platform 37), lalu pilih
konfigurasi run `board`, `vault` atau `archive`. Dari terminal:

```bash
./gradlew :board:assembleRelease
./gradlew :vault:assembleRelease
./gradlew :archive:assembleRelease
```

Tanda tangan rilis board dan vault memakai kunci yang sama, dibaca dari `local.properties` atau variabel
lingkungan (`mb.keystore`, `mb.storePassword`, `mb.keyAlias`, `mb.keyPassword`). Lihat
[vault/README.md](vault/README.md).

## Aturan ekosistem

1. **applicationId tidak pernah diganti.** Android menganggap id baru sebagai aplikasi baru, dan data pengguna
   (kamus belajar, brankas, pustaka) akan hilang.
2. **materialBoard dan materialVault tetap tanpa dependensi pihak ketiga dan tanpa izin INTERNET.** Setiap build
   keduanya menjalankan `checkZeroDependency` lebih dulu (lihat `build.gradle.kts`) dan gagal kalau janji ini
   dilanggar. Dependensi yang dipakai materialArchive tidak ikut masuk ke keduanya.
3. **Satu sumber desain.** Warna, pegas, bentuk, tipografi, dan ikon diambil dari modul `design/`, bukan ditulis
   ulang di tiap aplikasi (sedang disatukan, lihat di bawah).
4. **Versi build satu untuk semua**, diatur di `build.gradle.kts` utama.

## Rencana penyatuan desain

| Fase | Isi | Status |
|---|---|---|
| 1 | Gabung repo: `board/`, `vault/`, `archive/`, `design/view/`, satu build AGP 9.2.1 | ✅ |
| 2 | `design/tokens`: palet, algoritma tonal, pegas, bentuk, skala teks, font dalam Kotlin murni. `design/view` dan `design/compose` membaca dari sana | ⏳ |
| 3 | Komponen dan pola yang sama di semua aplikasi: halaman setelan, grup baris, switch, slider, pemilih palet, ikon | ⏳ |
| 4 | Identitas: keluarga ikon aplikasi, CI GitHub Actions untuk semua aplikasi, tag rilis per aplikasi (`board-v…`, `vault-v…`, `archive-v…`) | ⏳ |
