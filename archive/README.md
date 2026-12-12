# materialArchive — Dokumentasi Teknis

Aplikasi Android pribadi untuk membaca **Archive of Our Own (AO3)** dengan navigasi yang lebih nyaman.
Ditulis dengan **Kotlin + Jetpack Compose**, memakai **Material 3 Expressive**, dan bahasa desain yang sama dengan
**materialBoard** dan **materialVault** (grup baris tersambung, tombol yang berubah bentuk, pegas, palet bernama,
font Google Sans Flex).

Dokumen ini ditujukan untuk tim IT/developer yang akan membangun, memelihara, atau mengembangkan aplikasi.
Isinya: fitur, arsitektur, spesifikasi tiap bagian (sampai ukuran dp dan nama selector HTML), cara build,
daftar jebakan yang sudah pernah terjadi, dan daftar uji sebelum rilis.

> Aplikasi ini **tidak resmi** dan dipakai untuk keperluan pribadi. Tidak berafiliasi dengan AO3 atau
> Organization for Transformative Works (OTW).

---

## Daftar isi

1. [Ringkasan fitur](#1-ringkasan-fitur)
2. [Teknologi dan versi](#2-teknologi-dan-versi)
3. [Cara build dan instal](#3-cara-build-dan-instal)
4. [Struktur proyek](#4-struktur-proyek)
5. [Arsitektur](#5-arsitektur)
6. [Lapisan data: komunikasi dengan AO3](#6-lapisan-data-komunikasi-dengan-ao3)
7. [Mengurai HTML AO3 (parser)](#7-mengurai-html-ao3-parser)
8. [Teks bab: HTML ke paragraf](#8-teks-bab-html-ke-paragraf)
9. [Akun: login, sesi, kudos](#9-akun-login-sesi-kudos)
10. [Penyimpanan lokal](#10-penyimpanan-lokal)
11. [Tema, warna, font, gerak](#11-tema-warna-font-gerak)
12. [Kit UI ala materialBoard](#12-kit-ui-ala-materialboard)
13. [Navigasi dan layar](#13-navigasi-dan-layar)
14. [Pembaca: mode Gulir, Geser, Balik](#14-pembaca-mode-gulir-geser-balik)
15. [Aturan beban ke server AO3](#15-aturan-beban-ke-server-ao3)
16. [Jebakan yang sudah pernah terjadi](#16-jebakan-yang-sudah-pernah-terjadi)
17. [Daftar uji sebelum rilis](#17-daftar-uji-sebelum-rilis)
18. [Pengembangan berikutnya](#18-pengembangan-berikutnya)
19. [Lisensi pihak ketiga](#19-lisensi-pihak-ketiga)

---

## 1. Ringkasan fitur

| Area | Fitur |
|---|---|
| **Jelajah** | Kolom cari, kartu *Lanjutkan membaca* (dari riwayat), chip *Fandom populer* (diambil dari halaman `/media` AO3), 11 kategori media AO3 sebagai grup baris |
| **Fandom** | Daftar fandom per kategori, header huruf yang menempel saat digulir, saringan teks, jumlah karya per fandom |
| **Tag / fandom** | Daftar karya; urut Terbaru / Kudos / Hits / Bookmark; filter Semua / Selesai / Berlanjut; gulir tanpa akhir; tarik untuk muat ulang |
| **Cari** | Pencarian AO3 (sintaks AO3 didukung, mis. `words>10000`, `-angst`); urutan Relevan + 4 urutan di atas; filter yang sama |
| **Detail karya** | Badge rating dengan bentuk Material berbeda per rating, statistik, ringkasan yang bisa dibuka-tutup, tag yang bisa diketuk (membuka daftar karya tag itu), daftar bab, simpan ke pustaka, bagikan, buka di browser, **kudos** |
| **Pembaca** | 3 mode: **Gulir**, **Geser** (halaman), **Balik** (halaman berputar seperti buku, dengan bayangan). Bar atas dan toolbar mengambang, persen bacaan, daftar bab, catatan penulis, posisi baca tersimpan otomatis, layar tetap menyala |
| **Tampilan teks** | Ukuran huruf 14–28 sp, jarak baris 1.2–2.2×, huruf Serif / Flex / Mono, latar Tema / Kertas / Malam, rata kanan-kiri |
| **Pustaka** | Riwayat baca (dengan progres per karya) dan karya tersimpan; semua di ponsel saja |
| **Akun AO3** | Masuk memakai form login AO3 sendiri; kata sandi tidak disimpan, hanya cookie sesi; keluar; karya khusus anggota bisa dibaca |
| **Setelan** | Tema sistem/terang/gelap; palet Wallpaper, **Ungu Keqing** (bawaan), Biru tinta, Teal, Zaitun, Bata, Grafit, Merah arsip, Kustom (pilih rona); hitam pekat (AMOLED); kecepatan animasi dan pantulan; getaran; opsi membaca; hapus riwayat/cache |
| **Tautan masuk** | Tautan `https://archiveofourown.org/works/...` (juga `/collections/x/works/...`) dari browser atau chat, atau teks yang dibagikan (*Bagikan → materialArchive*), langsung membuka halaman karya di aplikasi |

---

## 2. Teknologi dan versi

| Komponen | Versi | Catatan |
|---|---|---|
| Android Gradle Plugin (AGP) | **9.2.1** | Kotlin sudah bawaan AGP 9 (*built-in Kotlin*). **Jangan** tambahkan plugin `org.jetbrains.kotlin.android`. |
| Gradle | **9.4.1** | Minimal untuk AGP 9.2 |
| Kotlin Compose compiler plugin | **2.3.10** | Harus sama dengan versi Kotlin Gradle Plugin (KGP) yang dibawa AGP 9.2 |
| JDK | 17 | `compileOptions` source/target 17 |
| compileSdk / targetSdk / minSdk | **37 / 36 / 29** | Android 10 ke atas. compileSdk 37 diwajibkan oleh metadata library terbaru |
| Compose BOM | 2026.09.00 | Untuk modul Compose selain Material3 |
| Material3 | **1.5.0** | Rilis stabil pertama yang memuat komponen Expressive (`MaterialExpressiveTheme`, `MotionScheme.expressive()`, `LoadingIndicator`, `MaterialShapes`) |
| activity-compose | 1.11.0 | `enableEdgeToEdge`, `BackHandler` |
| navigation-compose | 2.9.5 | Rute berbasis string |
| lifecycle (viewmodel/runtime compose) | 2.9.4 | `viewModel { }`, `collectAsStateWithLifecycle` |
| datastore-preferences | 1.1.7 | Setelan |
| OkHttp | 4.12.0 | HTTP + `CookieJar` |
| Jsoup | 1.21.2 | Membaca HTML |

Opt-in API eksperimental diatur sekali di `archive/build.gradle.kts` (`kotlin.compilerOptions.optIn`), **bukan** dengan
anotasi `@OptIn` di tiap file:
`ExperimentalMaterial3Api`, `ExperimentalMaterial3ExpressiveApi`, `ExperimentalFoundationApi`,
`ExperimentalLayoutApi`, `ExperimentalTextApi`. Penanda yang tidak dikenal hanya memberi *warning*, tidak membuat build gagal.

---

## 3. Cara build dan instal

### 3.1 Persiapan

1. Pasang **Android Studio versi terbaru** (harus mendukung AGP 9.2).
2. Lewat **Settings → Languages & Frameworks → Android SDK**, pastikan terpasang:
   - **Android SDK Platform 37**
   - **Android SDK Build-Tools 36.0.0** atau lebih baru
3. RAM komputer minimal 8 GB (`gradle.properties` memakai `-Xmx4g`).

### 3.2 Membuka proyek

1. Clone repo `https://github.com/KalvinAngelitoAng/MaterialForU`. materialArchive adalah modul `:archive` di dalamnya.
2. Android Studio → **File → Open** → pilih folder **utama** repo (`MaterialForU`, yang berisi `settings.gradle.kts`),
   bukan folder `archive/`. Pilih konfigurasi run **archive**.
3. Tunggu **Gradle sync** selesai (5–15 menit pertama kali).

### 3.3 Lokasi SDK (`local.properties`)

File `local.properties` **tidak** ada di zip karena isinya berbeda di tiap komputer. Android Studio biasanya
membuatnya sendiri. Kalau muncul *"SDK location not found"*:

- **File → Project Structure → SDK Location** → isi lokasi SDK → OK → Sync; atau
- buat `local.properties` di folder utama proyek:
  ```properties
  # Windows
  sdk.dir=C\:\\Users\\NAMA\\AppData\\Local\\Android\\Sdk
  # macOS
  # sdk.dir=/Users/NAMA/Library/Android/sdk
  # Linux
  # sdk.dir=/home/NAMA/Android/Sdk
  ```


### 3.4 Menjalankan

- **Lewat kabel:** aktifkan *Opsi pengembang → Debugging USB* di HP, sambungkan, pilih perangkat, tekan ▶ **Run**.
- **APK:** **Build → Generate App Bundles or APKs → Generate APKs** →
  `archive/build/outputs/apk/debug/archive-debug.apk`, lalu kirim ke HP dan pasang.
- **Terminal:** `./gradlew :archive:assembleDebug` (Windows: `gradlew.bat :archive:assembleDebug`).
- **Rilis:** `./gradlew :archive:assembleRelease`. Build ini memakai R8 dan penyusutan resource, dan ditandatangani dengan
  kunci rilis yang sama dengan materialBoard dan materialVault (`mb.keystore`, `mb.storePassword`, `mb.keyAlias`,
  `mb.keyPassword` di `local.properties` atau variabel lingkungan). Tanpa kunci itu, build memakai kunci *debug* supaya
  tetap bisa dipasang. **Catatan:** APK yang dulu ditandatangani kunci debug tidak bisa diperbarui oleh APK berkunci
  rilis; copot dulu (pustaka dan setelan ikut terhapus) atau pindahkan lewat transfer HP.

---

## 4. Struktur proyek

```
MaterialForU/                      repo ekosistem (lihat README utama)
├── settings.gradle.kts            repositori (google, mavenCentral), semua modul
├── build.gradle.kts               plugin untuk semua modul + penjaga nol dependensi
├── gradle/libs.versions.toml      SEMUA versi (AGP, Kotlin, Compose BOM, library Archive)
├── gradle.properties              memori Gradle, AndroidX, cache
├── gradle/wrapper/                Gradle 9.4.1
├── design/tokens/                 palet, algoritma tonal, pegas, bentuk, skala teks, font (Kotlin murni)
├── design/compose/                tema + komponen Compose dari tokens (dulu di archive/ui/theme dan Kit.kt)
│   ├── res/font/                  google_sans_flex.ttf (252 KB, Latin, sumbu wght + ROND)
│   ├── …/ui/theme/Theme.kt        font, tipografi, bentuk, MotionPrefs (Penuh/Tenang/Mati), MaterialForUTheme
│   ├── …/ui/theme/Palettes.kt     palet dari tokens → ColorScheme Compose
│   └── …/ui/components/Kit.kt     komponen inti ala materialBoard
├── board/  vault/  design/view/   aplikasi View dan kit desainnya
└── archive/
    ├── build.gradle.kts           SDK, dependensi, opt-in
    ├── proguard-rules.pro         -dontwarn untuk dependensi opsional Jsoup/OkHttp
    └── src/main/
        ├── AndroidManifest.xml    INTERNET, Application, Activity + intent-filter tautan AO3
        ├── assets/licenses/       lisensi OFL Google Sans Flex
        ├── res/values*/           tema jendela sebelum Compose, warna ikon, nama aplikasi
        ├── res/drawable/, mipmap-anydpi-v26/   ikon adaptif (vektor buatan sendiri)
        └── java/com/materialarchive/
            ├── ArchiveApp.kt          wadah objek global + cek sesi saat start
            ├── MainActivity.kt        edge-to-edge, tema, tautan masuk
            ├── data/
            │   ├── Models.kt              model data + Ao3Exception
            │   ├── Ao3Client.kt           HTTP, antrean, cache, login, kudos, URL AO3
            │   ├── Ao3Parser.kt           selector HTML → model
            │   ├── HtmlBlocks.kt          HTML bab → daftar paragraf AnnotatedString
            │   ├── SessionCookies.kt      CookieJar persisten (SharedPreferences privat)
            │   ├── LibraryRepository.kt   riwayat + simpanan (library.json)
            │   └── SettingsRepository.kt  DataStore setelan
            └── ui/
                ├── AppRoot.kt             rute, NavHost, transisi, navigasi pil
                ├── theme/ArchiveTheme.kt  AppSettings → MaterialForUTheme (design/compose)
                ├── components/Common.kt   panel loading/error, badge rating, kartu karya
                └── screens/               Home, Fandoms, WorkLists (tag+cari), Work,
                                           Reader, PagedReader, Library, Settings, Login
```

---

## 5. Arsitektur

### 5.1 Pola umum

- **Satu Activity**, seluruh UI di Compose.
- **Wadah objek manual** di `ArchiveApp`, tanpa Hilt/Koin:
  `client` (`Ao3Client`), `library` (`LibraryRepository`), `settings` (`SettingsRepository`).
  Composable mengambilnya lewat `app()` (`LocalContext.current.applicationContext as ArchiveApp`).
- **ViewModel per layar**, dibuat dengan `viewModel { XxxVm(...) }`. Karena tiap entri NavHost adalah
  `ViewModelStoreOwner`, satu layar mendapat satu ViewModel tanpa perlu `key`.
- **State** berupa `MutableStateFlow<State>` (data class), dibaca di UI dengan `collectAsStateWithLifecycle()`.
- **Error jaringan** selalu berupa `Ao3Exception(message, code)` berbahasa Indonesia, siap ditampilkan apa adanya.

### 5.2 Alur data

```
UI (Composable) ──event──▶ ViewModel ──suspend──▶ Ao3Client ──OkHttp──▶ archiveofourown.org
       ▲                       │                       │
       └──── StateFlow ◀───────┘                       └── Jsoup → Ao3Parser / HtmlBlocks → model
LibraryRepository (StateFlow riwayat/simpanan)  ◀── ReaderVm.save(), WorkScreen (simpan)
SettingsRepository (StateFlow<AppSettings>)     ──▶ MainActivity → ArchiveTheme, ReaderScreen
Ao3Client.user (StateFlow<String?>)             ──▶ Setelan, Login (status akun)
```

### 5.3 ViewModel yang ada

| ViewModel | File | Tugas |
|---|---|---|
| `HomeVm` | HomeScreen.kt | Ambil `/media` (fandom populer per kategori) |
| `FandomsVm` | FandomsScreen.kt | Ambil daftar fandom satu kategori |
| `WorkListVm` | WorkLists.kt | Daftar karya berhalaman untuk **tag** (`WorkSource.Tag`) dan **cari** (`WorkSource.Search`) |
| `WorkVm` | WorkScreen.kt | Detail karya, kudos, pesan snackbar |
| `ReaderVm` | ReaderScreen.kt | Muat karya + bab, pindah bab, simpan progres |

---

## 6. Lapisan data: komunikasi dengan AO3

AO3 **tidak punya API publik**. Aplikasi membaca halaman HTML dan mengirim form yang sama seperti browser.

### 6.1 `Ao3Client` — dasar

| Hal | Nilai |
|---|---|
| Base URL | `https://archiveofourown.org` |
| Timeout | connect 20 s, read 40 s |
| Redirect | diikuti |
| Cookie | `SessionCookies` (lihat §9) |
| Antrean | `Mutex`, **satu permintaan dalam satu waktu** |
| Jeda minimum | **350 ms** antar-permintaan |
| Cache | LRU **40 halaman** di memori (kunci = URL, isi = HTML + URL akhir) |
| Header | `Accept-Language: en`. Tidak ada User-Agent khusus; OkHttp memakai bawaannya (`okhttp/4.12.0`) |

Semua permintaan lewat `send()`, satu-satunya pintu ke jaringan. `document(url, force)` memakai cache kecuali
`force = true` (dipakai oleh tarik-untuk-muat-ulang, login, kudos). Permintaan memakai `Call.enqueue` sehingga bisa
dibatalkan bersama coroutine-nya; penguraian HTML (Jsoup, `Ao3Parser`, `HtmlBlocks`) selalu di `Dispatchers.Default`.

### 6.2 Pemetaan error

| Kondisi | Pesan ke pengguna |
|---|---|
| `IOException` saat koneksi | "Tidak bisa terhubung ke AO3. Periksa koneksi internet lalu coba lagi." |
| 404 | "Halaman tidak ditemukan. Karya ini mungkin sudah dihapus." |
| 429, atau halaman pendek berisi "Retry later" | "AO3 sedang membatasi permintaan. Tunggu sebentar lalu coba lagi." |
| ≥ 500 | "Server AO3 sedang sibuk atau dalam perawatan (kode)…" |
| Halaman karya tanpa `#chapters` + form login | "Karya ini khusus pengguna AO3. Masuk lewat Setelan → Akun…" (atau "Sesi AO3 berakhir…" bila sebelumnya masuk) |

Aplikasi **tidak pernah** mengulang otomatis setelah 429. Pengguna menekan "Coba lagi" sendiri.

### 6.3 URL yang dipakai

| Keperluan | URL |
|---|---|
| Kategori + fandom populer | `GET /media` |
| Fandom satu kategori | `GET /media/{escapeTag(nama)}/fandoms` |
| Karya per tag | `GET /works?commit=Sort+and+Filter&work_search[sort_column]=…&work_search[complete]=…&tag_id={tagId}&page={n}` |
| Pencarian | `GET /works/search?commit=Search&work_search[query]=…&work_search[sort_column]=…&work_search[sort_direction]=desc&work_search[complete]=…&page={n}` |
| Detail karya + bab pertama | `GET /works/{id}?view_adult=true` |
| Daftar bab | Dari halaman karya (dropdown `#chapter_index select`, atau judul `div.chapter` di mode seluruh karya). `GET /works/{id}/navigate` hanya sebagai cadangan |
| Satu bab | `GET /works/{id}/chapters/{chapterId}?view_adult=true`. Bab pertama dan one-shot (`chapterId = 0`) memakai halaman karya yang sudah ada di cache, jadi tanpa permintaan tambahan |
| Login | `GET /users/login`, lalu `POST /users/login` |
| Logout | `GET /users/logout`, lalu `POST /users/logout` (`_method=delete`) |
| Kudos | `POST /kudos` |
| Cek sesi | `GET /` |

**Nilai `sort_column`:** `_score` (relevan, hanya pencarian), `revised_at`, `kudos_count`, `hits`, `bookmarks_count`.
**Nilai `complete`:** `""` (semua), `T` (selesai), `F` (berlanjut).

### 6.4 ID tag

Tag di URL AO3 di-*escape* khusus (`Tag#to_param`): `/` → `*s*`, `&` → `*a*`, `.` → `*d*`, `?` → `*q*`, `#` → `*h*`.

- Dari tautan (`/tags/Foo%20*a*%20Bar/works`), ID diambil dengan `tagIdFromHref()`: segmen setelah `/tags/`,
  di-*decode* dengan `Uri.decode`. **Jangan** memakai `URLDecoder`, karena ia mengubah `+` menjadi spasi.
- Dari nama (kategori media), pakai `escapeTag(nama)` lalu `Uri.encode`.
- `tag_id` dikirim sebagai query parameter lewat `HttpUrl.Builder`, yang meng-*encode* otomatis.

### 6.5 Konten dewasa

Halaman karya/bab selalu diminta dengan `view_adult=true`. Jika halaman yang datang tetap tidak berisi `#chapters`
(misalnya setelah redirect yang membuang parameter), klien mencari tautan `a[href*=view_adult=true]` dan memuatnya.

---

## 7. Mengurai HTML AO3 (parser)

Selector diambil dari template sumber AO3 (repositori `otwcode/otwarchive`), bukan tebakan. File-file rujukannya:
`works/_work_blurb`, `works/_work_module`, `works/_meta`, `works/_preface`, `chapters/_chapter`,
`works/navigate`, `media/index`, `fandoms/index`, `users/sessions/_greeting`, `layouts/application`.

### 7.1 Daftar karya (`Ao3Parser.workPage` / `blurb`)

| Data | Selector |
|---|---|
| Item | `li.work.blurb, li.blurb[id^=work_]` (ID dari `id="work_123"`) |
| Judul | `div.header h4.heading a[href^=/works/]` |
| Penulis | `h4.heading a[rel=author]` (kosong + kelas `anonymous` → "Anonim") |
| Fandom | `h5.fandoms a.tag` |
| Rating | kelas pada `ul.required-tags span.rating`: `rating-general-audience`, `rating-teen`, `rating-mature`, `rating-explicit`, `rating-notrated` |
| Ada peringatan | `span.warning-yes` |
| Selesai | `span.complete-yes` |
| Tanggal | `p.datetime` |
| Tag | `ul.tags li.warnings / relationships / characters / freeforms` → `a.tag` |
| Ringkasan | `blockquote.summary` (paragraf `p` digabung dengan baris kosong) |
| Statistik | `dl.stats dd.language / words / chapters / kudos / hits / comments / bookmarks` |
| Ada halaman berikutnya | `ol.pagination li.next a` |
| Total | `#main h2.heading`, regex `of ([\d,]+) Work` atau `^([\d,]+) Work` |

### 7.2 Detail karya (`Ao3Parser.work`)

| Data | Selector |
|---|---|
| Pembuka karya | `div.preface.group:not(.chapter)` |
| Judul | `h2.title` |
| Penulis | `h3.byline a[rel=author]` (cadangan: teks `h3.byline`) |
| Ringkasan | `div.summary blockquote.userstuff` |
| Meta | `dl.work.meta` → `dd.rating`, `dd.warning`, `dd.category`, `dd.fandom`, `dd.relationship`, `dd.character`, `dd.freeform` (masing-masing `a.tag`) |
| Bahasa / seri | `dd.language`, `dd.series span.position` |
| Statistik | `dd.stats dd.published / status / words / chapters / kudos / hits / bookmarks / comments` |
| Selesai | `chapters` berbentuk `x/y` dengan x = y |
| Daftar bab | 1) `#chapter_index select option` (value = ID bab); 2) `#chapters > div.chapter h3.title a`; 3) one-shot → satu entri ID 0; 4) cadangan `/navigate`: `ol.chapter.index li a` + `span.datetime` |

### 7.3 Isi bab (`Ao3Parser.chapter`)

| Bagian | Selector |
|---|---|
| Wadah | `#chapters` |
| **Teks** | anak langsung `div.userstuff` dari `#chapters > div.chapter` (multi-bab, kelas `userstuff module`) atau dari `#chapters` (one-shot, kelas `userstuff` saja). Teks bab adalah **`div`**, sedangkan ringkasan dan catatan adalah **`blockquote`** |
| Judul bab | `div.chapter.preface h3.title` (one-shot: judul karya) |
| Ringkasan bab | `div.chapter.preface #summary blockquote.userstuff` |
| Catatan awal | `div.preface.group:not(.chapter):not(.afterword) div.notes blockquote.userstuff` (pembuka karya, hanya muncul di bab 1) + `div.chapter.preface #notes blockquote.userstuff` (bab) |
| Catatan akhir | `div.end.notes blockquote.userstuff` di dalam bab + `#work_endnotes blockquote.userstuff` (**hanya di bab terakhir**) |
| Dibuang | elemen `.landmark` (judul tersembunyi "Chapter Text" untuk pembaca layar) |

### 7.4 Jelajah

| Data | Selector |
|---|---|
| Kategori | `ul.media li.medium` → `h3.heading a`; fandom teratas `ol.index li a` + angka `(123)` |
| Fandom per huruf | `ol.alphabet li.letter` → huruf `h3.heading` (ownText), item `ul.tags li a.tag` + angka `(123)` |
| Status login | `body.logged-in` / `body.logged-out`; nama pengguna dari `#greeting a[href^=/users/]` |

> **Kalau AO3 mengubah tampilan**, yang perlu diperbarui hanya `Ao3Parser.kt` (dan tabel ini). Uji dengan menyimpan
> HTML halaman asli lalu menjalankan parser di unit test JVM (Jsoup berjalan tanpa Android, kecuali `Uri.decode`;
> ganti sementara dengan dekoder persen yang tidak mengubah `+`).

---

## 8. Teks bab: HTML ke paragraf

`HtmlBlocks.convert(element)` mengubah HTML bab menjadi `List<Block>`:

- `Block.Para(text: AnnotatedString, style: ParaStyle)` dengan `ParaStyle` berupa `Normal`, `Heading`, `Quote`, `Center`, atau `End`
- `Block.Rule` (dari `<hr>`)
- `Block.Image(src, alt)` (dari `<img>`)

Tujuannya: satu paragraf = satu baris `LazyColumn`, sehingga bab panjang tetap ringan dan posisi baca bisa disimpan
sebagai "paragraf ke-N".

Aturan:

| HTML | Hasil |
|---|---|
| `p div blockquote h1–h6 li ul ol dl dt dd center table tr pre section article details summary figure address` | memutus paragraf |
| `br` | baris baru di dalam paragraf |
| `b strong` / `i em cite dfn var` / `u ins` / `s strike del` | tebal / miring / garis bawah / coret |
| `sup sub small big` | ukuran relatif (`em`) dan pergeseran garis dasar |
| `code tt kbd samp` | monospace |
| `span font` dengan `font-weight:bold`, `font-style:italic`, `text-decoration:underline` | gaya yang sesuai |
| `a[href]` (http/https) | `LinkAnnotation.Url` bergaris bawah; diketuk akan membuka browser. Jangkar di halaman yang sama (`href="#…"`) **tidak** dijadikan tautan |
| `align="center"` / `text-align:center` | `ParaStyle.Center` (kanan → `End`) |
| `h*` | `Heading`; `blockquote` → `Quote` (diwariskan ke paragraf di dalamnya) |
| `li` | awalan `•  ` atau `1. ` (bertingkat dengan indentasi) |
| `script style noscript iframe audio video object form button input` | dibuang |

Spasi dirapikan (spasi beruntun jadi satu, `&nbsp;` jadi spasi), dan paragraf kosong dibuang. Gambar tidak diunduh;
yang tampil kartu "Gambar · ketuk untuk membuka".

---

## 9. Akun: login, sesi, kudos

### 9.1 Login (`Ao3Client.login`)

1. `GET /users/login` (tanpa cache), lalu ambil token CSRF dari `meta[name=csrf-token]`
   (cadangan: `input[name=authenticity_token]`).
2. `POST /users/login`, form-urlencoded:
   ```
   authenticity_token=<token>
   user[login]=<nama pengguna atau email>
   user[password]=<kata sandi>
   user[remember_me]=1|0
   commit=Log In
   ```
3. Halaman balasan diperiksa: `body.logged-in` → berhasil, nama dari `#greeting`.
   Kalau gagal, pesan diambil dari `div.flash.error` / `p.error` / `div.error`, atau pesan umum.
4. Cache dikosongkan, karena isi halaman berbeda antara keadaan masuk dan keluar.

**Keamanan:**
- Kata sandi hanya ada di memori layar Login (`remember`, bukan `rememberSaveable`) dan dikosongkan setelah berhasil.
  Ia **tidak pernah** ditulis ke disk atau log.
- Kolom isian ditandai `ContentType.Username` / `ContentType.Password`, sehingga pengelola kata sandi (autofill) bisa mengisinya.

### 9.2 Cookie (`SessionCookies`)

- `CookieJar` OkHttp. Semua cookie dari `archiveofourown.org` disimpan di SharedPreferences **privat**
  `ao3_session`, kunci `cookies` (Set<String> berisi format `Set-Cookie`).
- Cookie kedaluwarsa dibuang saat dimuat dan saat ditulis.
- Cookie sesi (tanpa tanggal kedaluwarsa) ikut disimpan, sehingga login bertahan setelah aplikasi ditutup
  (server tetap yang menentukan sah atau tidaknya).

### 9.3 Status sesi

- `Ao3Client.user: StateFlow<String?>` diperbarui dari **setiap** halaman penuh yang diterima
  (`body.logged-in` → nama, `body.logged-out` → null), jadi sesi yang kedaluwarsa terdeteksi sendiri.
- Saat aplikasi dibuka (`ArchiveApp.onCreate`), kalau ada cookie, klien memanggil `GET /` sekali untuk memastikan status.

### 9.4 Logout

`GET /users/logout` → token → `POST /users/logout` dengan `_method=delete` (dicoba sebisanya). Apa pun hasilnya,
cookie lokal dihapus, cache dikosongkan, dan `user = null`.

### 9.5 Kudos (`Ao3Client.kudos`)

1. `GET /works/{id}?view_adult=true` (tanpa cache) untuk token CSRF.
2. `POST /kudos` dengan header `Accept: text/javascript, application/javascript, application/json`,
   `X-Requested-With: XMLHttpRequest`, `X-CSRF-Token: <token>`, dan form:
   ```
   authenticity_token=<token>
   kudo[commentable_id]=<id karya>
   kudo[commentable_type]=Work
   ```
3. `2xx` → berhasil. `422` → JSON `{"error_message": "..."}` ditampilkan apa adanya (misalnya kudos sudah pernah diberikan).

Kudos bisa diberikan sebagai tamu maupun saat masuk, sama seperti di situs AO3.

---

## 10. Penyimpanan lokal

### 10.1 Pustaka (`library.json` di `filesDir`)

```json
{
  "version": 1,
  "saved": [
    {"id": 123, "title": "...", "author": "...", "fandom": "...", "rating": "Teen",
     "chapters": "12/12", "words": "84,120", "savedAt": 1765280000000}
  ],
  "history": [
    {"workId": 123, "title": "...", "author": "...", "fandom": "...", "rating": "Teen",
     "chapterIndex": 6, "chapterCount": 12, "chapterTitle": "...",
     "itemIndex": 41, "itemOffset": 120, "fraction": 0.54, "updatedAt": 1765280000000}
  ]
}
```

- Ditulis secara atomik: tulis ke `library.json.tmp`, lalu `renameTo`. Penulisan diserialkan dengan `Mutex`.
- Riwayat dibatasi **200** karya; yang terbaru di atas.
- **`itemIndex` = indeks paragraf isi bab** (`chapter.body`), bukan indeks baris LazyColumn. Dengan begitu posisi
  baca berarti sama di mode Gulir, Geser, dan Balik (lihat §14.4).
- `fraction` = posisi di dalam bab (0–1). Progres seluruh karya = `(chapterIndex + fraction) / chapterCount`.
- `awaitLoaded()` dipakai `ReaderVm` sebelum membaca progres, supaya posisi tidak hilang di start pertama.

### 10.2 Setelan (DataStore `settings`)

| Kunci | Tipe | Bawaan | Arti |
|---|---|---|---|
| `theme_mode` | Int | 0 | 0 sistem, 1 terang, 2 gelap |
| `palette` | String | `keqing` | `dynamic`, id palet, atau `custom` |
| `custom_hue` | Float | 280 | rona palet Kustom (0–360) |
| `amoled` | Boolean | false | hitam pekat di mode gelap |
| `motion_speed` | Int | 100 | kecepatan animasi % (40–250) |
| `motion_bounce` | Int | 45 | pantulan % (0–85) |
| `haptics` | Boolean | true | getaran |
| `reader_mode` | String | `scroll` | `scroll`, `slide`, `flip` |
| `font_size` | Float | 18 | sp |
| `line_height` | Float | 1.6 | kelipatan ukuran huruf |
| `reader_font` | String | `serif` | `serif`, `sans` (Google Sans Flex), `mono` |
| `reader_bg` | String | `theme` | `theme`, `paper`, `night` |
| `justify` | Boolean | false | rata kanan-kiri |
| `show_notes` | Boolean | true | ringkasan dan catatan penulis |
| `keep_screen_on` | Boolean | true | layar menyala selama membaca |

`SettingsRepository.state` adalah `StateFlow` dengan `SharingStarted.Eagerly`. Penulisan dilakukan lewat `setXxx()`.

---

## 11. Tema, warna, font, gerak

### 11.1 Tema

`ArchiveTheme(settings)` = `CompositionLocalProvider(LocalMotionPrefs)` + **`MaterialExpressiveTheme`**
(`colorScheme`, `motionScheme = MotionScheme.expressive()`, `shapes = AppShapes`, `typography = AppTypography`).

Bentuk: extraSmall 8, small 12, medium 20, large **28**, extraLarge 36 dp.

### 11.2 Palet

| id | Nama | Benih | Catatan |
|---|---|---|---|
Sejak `design/tokens`, ketiga aplikasi memakai **daftar palet yang sama dan tabel warna tetap yang sama**
(`design/tokens/.../Palettes.kt`, 36 peran per mode). Id lama Archive tetap dikenali dan disimpan ulang dengan id bersama.

| id (id lama) | Nama | Catatan |
|---|---|---|
| `dynamic` | Wallpaper | Android 12+ (`dynamicLight/DarkColorScheme`). Tanpa warna wallpaper (Android 10–11): **Biru tinta**, sama di semua aplikasi |
| `ink` (`tinta`) | Biru tinta | |
| `keqing` | **Ungu Keqing** | **Bawaan Archive.** Sama persis dengan materialBoard/materialVault (tabel di bawah) |
| `teal` | Teal | |
| `olive` (`zaitun`) | Zaitun | |
| `brick` (`bata`) | Bata | |
| `graphite` (`grafit`) | Grafit | |
| `merah` | Merah arsip | sekarang juga ada di materialBoard dan materialVault |
| `custom` | Kustom | slider rona → warna benih tone 40, kroma 48 → algoritma Kustom yang sama dengan materialBoard |

**Ungu Keqing (dikunci):**

| Peran | Terang | Gelap |
|---|---|---|
| primary / onPrimary | `#6A4CA8` / `#FFFFFF` | `#D1BCFF` / `#3B1D74` |
| primaryContainer / on | `#EADDFF` / `#24005B` | `#52368F` / `#EADDFF` |
| secondary | `#625B71` | `#CCC2DC` |
| secondaryContainer / on | `#E9DEF8` / `#1F1A2B` | `#4A4458` / `#E9DEF8` |
| tertiaryContainer / on | `#FFD8E4` / `#3B0A1F` | `#6E2F48` / `#FFD8E4` |
| surface (= background) | `#FEF7FF` | `#141218` |
| containerLowest / Low / – / High / Highest | `#FFFFFF` `#F8F2FA` `#F2ECF6` `#ECE6F0` `#E6E0EA` | `#0F0D13` `#1D1B20` `#211F26` `#2B2930` `#36343B` |
| onSurface / onSurfaceVariant | `#1D1B20` / `#49454F` | `#E6E0E9` / `#CAC4CF` |
| outline / outlineVariant | `#7A757F` / `#CAC4D0` | `#948F99` / `#49454F` |

**Generator Kustom** (`Tonal` di `design/tokens`): warna benih diubah ke CIE LCh. *Tone* = L* (0–100).
Bila suatu tone tidak muat dalam sRGB, kroma diturunkan (pencarian biner 18 langkah) supaya rona tetap.
- Primary: rona benih, kroma maks(benih, 40). Secondary: kroma 16. Tertiary: rona + 60°, kroma 28.
  Neutral: kroma 4. Neutral variant: kroma 9.
- Tone peran terang: P40/100/90/10; surface N98; container N100/96/94/92/90.
  Peran gelap: P80/20/30/90; surface N6; container N4/10/12/17/22.
- Palet bernama tidak dihitung lagi: tabelnya tetap (dibuat sekali oleh `tools/design/palettes.mjs`).

**Hitam pekat:** di mode gelap, `background`, `surface`, `surfaceDim`, `containerLowest` = `#000000`;
Low `#0C0C0E`, Container `#111114`, High `#18181C`, Highest `#222227` (supaya grup tetap terlihat).

### 11.3 Font

- **Google Sans Flex** (SIL OFL 1.1), sama dengan materialBoard. File `res/font/google_sans_flex.ttf` sudah diproses dari
  font variabel resmi (repositori `google/fonts`, `ofl/googlesansflex`):
  - sumbu `opsz=17`, `slnt=0`, `wdth=100` dibekukan; yang tersisa **`wght` (1–1000)** dan **`ROND` (0–100)**;
  - dipangkas ke Latin (U+0000–024F, diakritik, tanda baca umum, panah, `✦`), sehingga ukurannya 3,9 MB → **252 KB**.
- Dua keluarga font: `SansFlex` (ROND 0) dan `SansFlexRounded` (ROND 100), masing-masing berbobot 300, 400, 500,
  600, 650, 700, dan 800, lewat `FontVariation.Settings`.
- Tipografi: semua gaya memakai Google Sans Flex. Display/headline/title SemiBold dengan tracking negatif.
  **Label** (tombol, chip, navigasi) memakai versi **bulat**.
- Huruf pembaca: Serif (sistem), Flex (Google Sans Flex), atau Mono.

Cara membuat ulang file font (Python + fonttools):
```bash
pip install fonttools
python - <<'EOF'
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer
f = TTFont("GoogleSansFlex[ROND,opsz,slnt,wdth,wght].ttf")
f = instancer.instantiateVariableFont(f, {"opsz": 17, "slnt": 0, "wdth": 100})
f.save("gsf_2axis.ttf")
EOF
pyftsubset gsf_2axis.ttf \
  --unicodes="U+0000-024F,U+0300-036F,U+2000-206F,U+20A0-20CF,U+2100-214F,U+2190-21FF,U+2212,U+2215,U+25CF,U+2726,U+2733,U+2042" \
  --layout-features='*' --output-file=google_sans_flex.ttf
```

### 11.4 Gerak (seperti materialBoard)

`MotionPrefs(speed, bounce, haptics)` disediakan lewat `LocalMotionPrefs` dari setelan:
- `speed` = `motion_speed / 100` (0,4–2,5). **Kekakuan pegas dikali `speed²`**, sehingga waktu selesai sebanding dengan `1/speed`.
- `bounce` = `motion_bounce / 100` (0–0,85). **Rasio redaman = `1 − bounce`**; 0 berarti tidak memantul sama sekali.

| Pegas | Redaman | Kekakuan | Dipakai untuk |
|---|---|---|---|
| `bouncy()` | `1 − bounce` (min 0,15) | `400 × speed²` (MediumLow) | tekan, pilihan, ukuran, sudut |
| `snappy()` | `1 − bounce/2` (min 0,3) | `1500 × speed²` (Medium) | warna, gerakan kecil |
| Transisi layar | `1 − 0,35·bounce` (min 0,5) | `380 × speed²` | NavHost, navigasi pil |

`bouncy()`/`snappy()` adalah fungsi `@Composable` karena membaca `LocalMotionPrefs`. Di dalam lambda transisi
NavHost (yang **bukan** composable), nilai pegas dihitung lebih dulu di `AppRoot` lalu dipakai di lambda.

Getaran: `rememberTick()` → `HapticFeedbackType.TextHandleMove`, hanya kalau `haptics = true`.

---

## 12. Kit UI ala materialBoard

Semua di `ui/components/Kit.kt` dan `Common.kt`. Ukuran berikut adalah spesifikasi desainnya.

| Komponen | Spesifikasi |
|---|---|
| **PageTitle** | 34 sp, tinggi baris 40 sp, bobot 650, tracking −0,5 sp; padding 20/28/20/12 dp; subjudul bodyLarge onSurfaceVariant |
| **SectionLabel** | labelLarge 14 sp, warna **primary**; padding 20/24/20/10 dp |
| **Grup baris** (`groupShape`, `GroupItem`, `GroupRow`, `GroupBlock`, `SwitchRow`) | warna `surfaceContainerLow`; **sudut luar 28 dp, sudut dalam 4 dp, jarak antarbaris 2 dp**; baris min 64 dp, padding 16×12 dp; ikon 24 dp + jarak 16 dp |
| **Pressable** | mengecil ke 0,97 (baris 0,98, chip 0,92) dengan `bouncy()`; ripple dipotong ke bentuknya; mendukung tekan lama |
| **ConnectedButtonGroup** | tinggi 48 (atau 44) dp, jarak 2 dp; ujung luar penuh membulat; sudut dalam **8 dp → penuh** saat dipilih; segmen terpilih melebar **×1,18**, warna primary/onPrimary, ikon ✓ muncul; ditekan mengecil ke 0,94 |
| **MorphButton** | tinggi 56 dp, pil penuh; saat ditekan **sudut 28 → 14 dp** dan mengecil ke **0,95**, lalu memantul kembali; label 16 sp versi bulat |
| **MorphFab** | primaryContainer, sudut **20 → 12 dp** saat ditekan, mengecil ke 0,93; label terlipat saat daftar digulir |
| **ExpressiveSlider** | trek 16 dp membulat (aktif primary, sisa secondaryContainer); pegangan tegak setinggi 44 dp, lebar 4 dp (3 dp saat diseret), celah 6 dp di kedua sisi; mendukung langkah (`step`) dengan getaran per langkah |
| **FloatingNavBar** | pil `surfaceContainerHighest` dengan bayangan 8 dp, mengambang 12 dp di atas navigation bar; item 48 dp tinggi; item terpilih = kapsul primary berlabel, label muncul/menghilang dengan pegas; ditekan mengecil ke 0,9 |
| **PaletteSwatch** | 64 dp: lingkaran dibagi (atas primary, kiri-bawah secondaryContainer, kanan-bawah tertiaryContainer); terpilih: sudut 32 → 20 dp, cincin primary 2 dp, ✓ muncul dengan skala pegas |
| **RatingBadge** | bentuk `MaterialShapes`: G = Cookie12Sided (hijau), T = Cookie9Sided (kuning), M = Cookie6Sided (oranye), E = Cookie4Sided (merah), ? = Clover4Leaf (netral); warna punya varian terang/gelap |
| **WorkCard** | baris grup: badge 44 dp, judul titleMedium (2 baris), penulis primary, fandom bodySmall, tanggal; chip "Peringatan" + 6 tag; ringkasan 4 baris; statistik kata/bab/kudos/hits; ikon selesai/berlanjut |
| **LoadingPanel / LoadingFooter** | `ContainedLoadingIndicator` 72 dp / `LoadingIndicator` 48 dp |
| **MessagePanel / ErrorPanel** | ikon di dalam bentuk `SoftBurst` 104 dp, judul, pesan, `MorphButton` "Coba lagi" |

---

## 13. Navigasi dan layar

### 13.1 Rute

| Rute | Layar | Argumen |
|---|---|---|
| `home` | Jelajah (tab) | — |
| `search` | Cari (tab) | — |
| `library` | Pustaka (tab) | — |
| `settings` | Setelan (tab) | — |
| `fandoms?medium={medium}` | Daftar fandom | nama media AO3 (String, ter-encode) |
| `tag?name={name}&id={id}` | Karya per tag | nama tampilan + ID tag |
| `work/{id}` | Detail karya | Long |
| `reader/{id}?ch={ch}` | Pembaca | Long, Int (−1 = lanjut dari posisi terakhir) |
| `login` | Masuk AO3 | — |

- Pindah tab: `popUpTo(start) { saveState = true }`, `launchSingleTop`, `restoreState` (posisi gulir tiap tab tetap).
- Navigasi pil hanya tampil di 4 rute tab; muncul dan hilang dengan pegas.
- Transisi: layar biasa bergeser horizontal + fade; tab memakai scale 0,96 + fade; pembaca naik dari bawah.
- Tautan AO3 masuk: `MainActivity` membaca ID karya dari `intent.data` (`onCreate` dan `onNewIntent`, `launchMode="singleTask"`)
  → `AppRoot` membuka `work/{id}`.

### 13.2 Ringkasan per layar

- **Jelajah:** judul besar, kolom cari palsu (ketuk → tab Cari), `LazyRow` *Lanjutkan membaca* (10 riwayat terbaru,
  ketuk → pembaca lanjut), `FlowRow` fandom populer (2 per kategori, maks 14), grup 11 kategori media.
  Tarik untuk memuat ulang `/media`.
- **Fandom:** `LargeTopAppBar` yang menciut, kolom saring (lokal, tanpa permintaan ke server), `stickyHeader` per huruf.
- **Tag / Cari:** dua `ConnectedButtonGroup` (urutan, status selesai), jumlah karya, `WorkCard`, gulir tanpa akhir
  (memuat halaman berikutnya saat item terlihat ≥ total − 4), footer berisi loading, error halaman (dengan tombol coba lagi),
  atau "Itu semua karyanya ✦". Cari baru berjalan setelah tombol Search di keyboard ditekan.
- **Detail karya:** bar atas (kudos ♥ yang memantul, simpan, bagikan, buka di browser), header (badge 60 dp, status, judul
  headlineMedium, penulis, fandom), grid statistik 3 kolom, tanggal/bahasa, ringkasan (3 paragraf, bisa dibuka),
  grup tag (peringatan diberi warna error kecuali "No Archive Warnings Apply"; maks 12 lalu "+N lagi"),
  seri, daftar bab (nomor dalam lingkaran; bab yang sedang dibaca diberi warna primary), `MorphFab` "Mulai membaca" / "Lanjut · Bab N".
- **Pustaka:** button group Riwayat/Disimpan; riwayat (ketuk → lanjut baca, tekan lama → detail karya, ✕ hapus); simpanan.
- **Setelan:** Akun AO3 · Tampilan (tema, palet, rona kustom, hitam pekat) · Gerak & sentuhan (kecepatan, pantulan,
  pratinjau pegas, getaran) · Membaca · Data · Tentang. Dialog konfirmasi untuk hapus riwayat dan keluar.
- **Login:** lihat §9.1. Layar tertutup sendiri begitu `user` tidak null.

---

## 14. Pembaca: mode Gulir, Geser, Balik

### 14.1 `ReaderVm`

1. Tunggu `library.awaitLoaded()`.
2. `client.work(id)` (detail + daftar bab).
3. Bab yang dibuka: argumen `ch` jika ≥ 0; jika tidak, `progress.chapterIndex`; jika tidak ada, 0. Nilainya dibatasi ke rentang yang sah.
4. Posisi dipulihkan hanya bila progres tersimpan berada di bab yang sama.
5. Setiap bab selesai dimuat, `token` bertambah. UI memakai `key(token, readerMode)` untuk membuat ulang state daftar/pager.

### 14.2 Mode Gulir

- `LazyColumn`, padding 24 dp kiri-kanan, 120 dp atas, 160 dp bawah; jarak antar-paragraf = `fontSize × 0,7` dp.
- Item: judul (label "BAB x DARI y" + judul 1,5× ukuran), kartu Catatan (bisa dilipat), paragraf, catatan akhir,
  dan penutup (✦ ✦ ✦ + "Bab berikutnya" / "Tamat untuk saat ini").
- Bar atas dan toolbar disembunyikan saat menggulir ke bawah (`NestedScrollConnection`, ambang 12 px) dan muncul lagi saat menggulir ke atas.
  Ketukan di teks juga menampilkan/menyembunyikannya.
- Progres disimpan dengan **debounce 700 ms**.

### 14.3 Mode Geser dan Balik (`PagedReader.kt`)

**Pembagian halaman (`paginate`)**

- Area teks = ukuran layar − padding (24 dp kiri-kanan, **104 dp atas**, **112 dp bawah**). Batas tinggi = **97%** area
  (cadangan untuk selisih kecil antara pengukuran dan tampilan).
- Setiap paragraf diukur dengan `TextMeasurer` memakai **gaya yang sama persis** dengan yang digambar
  (termasuk perataan). Lebar kutipan dikurangi 17 dp.
- Paragraf dipotong **di batas baris** (`getLineStart/getLineEnd/getLineTop/getLineBottom`). Potongan diberi `trim()`
  supaya tidak ada baris kosong tambahan.
- Satu baris yang lebih tinggi dari halaman tetap ditaruh supaya tidak terjadi perulangan tanpa akhir.
- Garis pemisah (40 dp), kartu gambar (64 dp), dan penutup bab (190 dp) tidak dipotong; kalau tidak muat, mereka pindah ke halaman berikutnya.
- Pembagian dihitung ulang bila bab, ukuran layar, atau setelan berubah (`remember(chapter, widthPx, heightPx, settings)`).

**Pager**

- `HorizontalPager`, `beyondViewportPageCount = 1`. Nomor halaman "x / y" tampil 92 dp dari bawah.
- Ketukan: **25% kiri** = mundur, **25% kanan** = maju, **tengah** = tampilkan/sembunyikan bar.
- Halaman awal = halaman terakhir yang paragraf pertamanya ≤ `startBlock`.

**Efek Balik (`Modifier.pageTurn`)**, sepenuhnya di `graphicsLayer`/`drawWithContent` tanpa rekomposisi saat diseret:

- `o = (currentPage − page) + currentPageOffsetFraction`.
- `translationX = o × lebar`: semua halaman diam di tempat; yang bergerak hanya rotasinya.
- `o > 0` (halaman sedang diangkat): `transformOrigin = (0, 0,5)` (tepi kiri sebagai punggung buku),
  `rotationY = −90° × o`, `cameraDistance = 14 × density`, ditambah lapisan gelap `0,35 × o`; disembunyikan saat o ≈ 1.
- `−1 < o < 0` (halaman di bawahnya): gradien bayangan dari kiri, kekuatan `4·(1+o)·(−o)` (paling kuat di tengah putaran).
- `zIndex = −page`: halaman berindeks kecil selalu berada di atas, seperti lembaran buku.
- Setiap halaman diberi latar penuh supaya halaman di bawahnya tidak tembus.

Mode **Geser** memakai pager yang sama tanpa `pageTurn`.

### 14.4 Posisi baca lintas mode

`itemIndex` disimpan sebagai **indeks paragraf isi** (lihat §10.1):
- Mode Gulir: `itemIndex = indeksBaris − jumlahHeader` (header = judul + kartu catatan, jika tampil).
  Posisi di dalam header disimpan sebagai `0, 0`.
- Mode halaman: `itemIndex = paragraf pertama di halaman`; `itemOffset = 0`.

### 14.5 Warna latar pembaca

| Latar | Latar belakang | Teks | Redup |
|---|---|---|---|
| Tema | `surface` | `onSurface` | `onSurfaceVariant` |
| Kertas | `#F4ECDD` | `#3A2E22` | `#7A6A58` |
| Malam | `#000000` | `#CFCBC4` | `#8A867F` |

Gaya teks: ukuran `font_size` sp, tinggi baris `font_size × line_height` sp, `Hyphens.Auto`, `LineBreak.Paragraph`.

---

## 15. Aturan beban ke server AO3

AO3 dikelola relawan. Aturan berikut **wajib dipertahankan**:

1. **Satu permintaan dalam satu waktu**, dengan jeda minimal 350 ms.
2. **Cache 40 halaman**; memuat ulang hanya lewat tarik-untuk-muat-ulang, login, atau kudos.
3. **Tidak ada percobaan ulang otomatis** saat HTTP 429/5xx. Pengguna sendiri yang menekan "Coba lagi".

Jangan menambah fitur yang memuat banyak halaman sekaligus (misalnya memuat semua bab di latar belakang).
Kalau nanti diperlukan, lakukan satu per satu dengan jeda dan beri batas jumlah.

---

## 16. Jebakan yang sudah pernah terjadi

Daftar ini dari pengalaman build sebelumnya. Bacalah sebelum mengubah kode.

| # | Gejala | Penyebab | Cara benar |
|---|---|---|---|
| 1 | `No value passed for parameter 'onSelect'` + `Function0 … but 'Modifier' was expected` | Lambda di akhir pemanggilan masuk ke parameter **terakhir**, yaitu `modifier`, bukan `onSelect` | Untuk composable yang parameter terakhirnya `modifier`, tulis callback dengan nama: `FloatingNavBar(items = …, current = …, onSelect = { … })` |
| 2 | `'fun ColumnScope.AnimatedVisibility(…)' can't be called in this context by implicit receiver` | `AnimatedVisibility` dipanggil di dalam `Box` yang berada di dalam `Column`/`Row`; Kotlin memilih versi milik scope luar | Pakai `AnimatedVisibility` hanya langsung di dalam `Row`/`Column`/composable sendiri, **atau** ganti dengan animasi skala/alpha lewat `graphicsLayer` (seperti centang `PaletteSwatch`) |
| 3 | `SDK location not found` | `local.properties` tidak ada (terhapus bersama folder lama) | Lihat §3.3; timpa file saat memperbarui, jangan hapus folder |
| 4 | `checkDebugAarMetadata` dengan banyak masalah | compileSdk lebih rendah dari yang diminta library | `compileSdk = 37`, pasang SDK Platform 37 |
| 5 | `GroupRow("Judul", "Subjudul", 0, 2)` gagal compile | Urutan parameter `GroupRow` adalah `(title, index, count, modifier, subtitle, …)` | Isi subjudul dengan nama: `GroupRow("Judul", 0, 2, subtitle = "…")` |
| 6 | Variabel bernama `remember` membuat `remember { }` sesudahnya gagal | Nama variabel menutupi fungsi | Jangan pakai nama fungsi Compose (`remember`, `key`, `state`) sebagai nama variabel |
| 7 | Tipe pegas tidak bisa disimpulkan di `if/else` | Fungsi generik `bouncy()` / `spring()` di dalam percabangan | Tulis tipenya: `spring<Float>(…)`, `bouncy<Float>()` |
| 8 | `Syntax error: Expecting a top level declaration` | Sisa `}` setelah mengedit blok secara manual | Saat mengganti satu blok, ganti seluruh file dari versi yang benar, atau periksa pasangan kurung di Android Studio (klik kurung → pasangannya disorot) |
| 9 | Error `kotlin-android` / `kotlinOptions` | AGP 9 sudah membawa Kotlin | Jangan tambahkan plugin `org.jetbrains.kotlin.android`; pakai blok `kotlin { compilerOptions { … } }` |
| 10 | `toShape()` di dalam `remember { }` | `RoundedPolygon.toShape()` sudah `@Composable` dan mengingat hasilnya sendiri | Panggil langsung: `MaterialShapes.Cookie9Sided.toShape()` |
| 11 | Callback slider menulis nilai lama | `pointerInput` menyimpan lambda lama | Bungkus callback dengan `rememberUpdatedState` (sudah dilakukan di `ExpressiveSlider`) |
| 12 | Rekomposisi tiap frame saat menggulir | Membaca `listState.layoutInfo` langsung di komposisi | Baca di dalam `snapshotFlow` atau `derivedStateOf` |
| 13 | Crash `Corner size in Px can't be negative` saat pantulan tinggi | Pegas `bouncy()` memantul melewati target, radius sudut sesaat negatif | Radius hasil animasi selalu di-`coerceAtLeast(0.dp)` (sudah di Kit) |
| 14 | Posisi bab lama tercatat dengan nomor bab baru | Pembaca lama menyimpan posisi saat dibuang, setelah bab baru mulai dimuat | `token` naik saat bab **mulai** dimuat dan saat selesai; `save(token, …)` mengabaikan token usang |
| 15 | Teks keluar halaman di mode Geser/Balik | Ukuran dp dibulatkan berbeda antara pengukuran dan tampilan | Semua jarak di `paginate` memakai `roundToPx()`, sama seperti modifier padding/height |

Aturan umum yang mencegah bug:
- Untuk composable buatan sendiri, **taruh `modifier` sebagai parameter opsional pertama setelah parameter wajib**,
  dan callback utama sebagai parameter **terakhir** jika ingin bisa ditulis sebagai lambda di akhir.
- Semua tanggapan jaringan melewati `Ao3Exception`; jangan menampilkan `e.toString()` ke pengguna.
- Jangan memanggil jaringan dari composable; selalu lewat ViewModel/`viewModelScope`.
- Perubahan pada `Ao3Parser` harus disertai pembaruan tabel §7.

---

## 17. Daftar uji sebelum rilis

**Build**
- [ ] `./gradlew :archive:assembleDebug` dan `:archive:assembleRelease` berhasil tanpa error.
- [ ] APK rilis terpasang dan terbuka (R8 tidak membuang kelas Jsoup/OkHttp).

**Jelajah dan daftar**
- [ ] Jelajah memuat fandom populer; tarik untuk muat ulang berfungsi.
- [ ] Kategori → daftar fandom → saring → tag → daftar karya.
- [ ] Ganti urutan dan filter selesai → daftar dimuat ulang dari halaman 1.
- [ ] Gulir sampai habis → halaman berikutnya dimuat; di akhir muncul "Itu semua karyanya ✦".
- [ ] Mode pesawat → pesan error + "Coba lagi" berfungsi setelah online.

**Karya dan pembaca**
- [ ] Karya one-shot, karya berbab banyak, karya Explicit (tanpa layar peringatan AO3), karya yang sudah dihapus (404).
- [ ] Tag di halaman karya bisa diketuk.
- [ ] Mode Gulir: posisi tersimpan, tutup aplikasi, buka lagi → kembali ke paragraf yang sama.
- [ ] Mode Geser dan Balik: tidak ada teks yang terpotong atau keluar halaman di ukuran huruf 14, 18, dan 28,
      dengan jarak baris 1,2 dan 2,2, rata kanan-kiri aktif dan mati, serta di layar kecil dan tablet.
- [ ] Pindah mode di tengah bab → posisi kira-kira sama.
- [ ] Putar layar → halaman dihitung ulang tanpa crash.
- [ ] Ketuk tepi kiri/kanan/tengah sesuai fungsinya; tautan di teks tetap bisa diketuk.
- [ ] Bab terakhir → "Tamat untuk saat ini".

**Akun**
- [ ] Login benar → nama muncul di Setelan; login salah → pesan error AO3 tampil.
- [ ] Tutup dan buka aplikasi → masih masuk (jika "Tetap masuk").
- [ ] Karya khusus anggota terbaca setelah login, dan muncul pesan yang jelas saat belum login.
- [ ] Kudos sekali → "Kudos terkirim"; kedua kalinya → pesan "already left kudos" dari AO3.
- [ ] Keluar → nama hilang, karya khusus anggota tidak bisa dibuka lagi.

**Tampilan dan gerak**
- [ ] Semua palet di mode terang dan gelap; hitam pekat; Kustom dengan beberapa rona.
- [ ] Ungu Keqing sama persis dengan materialBoard (bandingkan warna di kedua aplikasi).
- [ ] Kecepatan 40% dan 250%, pantulan 0% dan 85% terasa di tombol, navigasi, dan transisi.
- [ ] Getaran mati → tidak ada getaran sama sekali.
- [ ] TalkBack membaca tombol ikon (kudos, simpan, bagikan, navigasi).

**Tautan masuk**
- [ ] Buka `https://archiveofourown.org/works/<id>` dari browser → "Buka dengan materialArchive" → halaman karya.

---

## 18. Pengembangan berikutnya

| Prioritas | Fitur | Catatan teknis |
|---|---|---|
| Tinggi | **Baca offline** | AO3 menyediakan `/downloads/{id}/{judul}.html` (juga EPUB). Simpan HTML-nya di `filesDir`, lalu urai dengan `HtmlBlocks` yang sama |
| Tinggi | Unit test parser | Simpan contoh HTML asli di `src/test/resources`, lalu uji `Ao3Parser` di JVM |
| Sedang | Bookmark & riwayat akun AO3 | `/users/{nama}/bookmarks`, `/users/{nama}/readings` (blurb mirip daftar karya) |
| Sedang | Filter lanjutan | `work_search[language_id]`, `rating_ids`, `excluded_tag_names`, `words_from/to` |
| Sedang | Komentar | Baca: `/works/{id}?show_comments=true`; kirim: form dengan token CSRF |
| Rendah | Efek kertas melengkung | Ganti `pageTurn` dengan `RuntimeShader` (AGSL, Android 13+) dan pertahankan rotasi sebagai cadangan |
| Rendah | Widget layar utama | "Lanjutkan membaca" lewat Glance |

---

## 19. Lisensi pihak ketiga

| Komponen | Lisensi |
|---|---|
| Google Sans Flex | SIL Open Font License 1.1 (`archive/src/main/assets/licenses/GoogleSansFlex-OFL.txt`) |
| AndroidX / Jetpack Compose / Material3 | Apache 2.0 |
| OkHttp | Apache 2.0 |
| Jsoup | MIT |

Ikon aplikasi termasuk keluarga ikon materialForU (bentuk dan tata letak yang sama dengan materialBoard dan materialVault,
dengan palet Merah arsip dan glyph buku dari set ikon bersama), dibuat oleh `tools/design/app_icons.mjs`. Ikon di dalam
aplikasi adalah Material Symbols Rounded (Apache 2.0) dari `design/tokens`, lihat [design/README.md](../design/README.md).
