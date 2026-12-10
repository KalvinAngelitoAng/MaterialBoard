# materialVault

Password manager Android offline yang mengisi login lewat Android Autofill Framework dan tampil sebagai chip di bar
saran materialBoard. Kotlin murni, tanpa library pihak ketiga, tanpa izin `INTERNET`. Implementasi dari
*materialVault — Rencana & Rancangan Teknis* (8 Des 2026).

## Struktur

```
vault/src/main/java/com/materialvault/
├─ crypto/    Blake2b, Argon2 (d/i/id, RFC 9106), VaultCrypto (AES-256-GCM, wrap/unwrap VK, PBKDF2, kalibrasi),
│             RecoveryKey (kode grup 28 karakter), BioKey (Keystore + BiometricPrompt)
├─ store/     VaultFile (format .mvlt, tulis atomik), VaultStore (status buka/kunci, ganti password, pemulihan,
│             rehash, impor/ekspor), Entry/VaultDoc, Json, CsvImport, VaultSession, VaultPrefs, Clip
├─ autofill/  MvAutofillService, FieldParser, StructureReader, Matcher, PublicSuffix, BrowserList, FillBuilder
├─ gen/       Generator (password/passphrase), Strength (meteran kekuatan master password)
└─ ui/        Kit, VaultActivity, Panels (buka, password baru, meteran), MainActivity, Sheets (autofill, simpan,
              tile Quick Settings)
design/view/…/InlineUi.kt   format slice + gaya chip inline (dipakai keyboard dan vault)
```

Aset: `psl.txt` (Public Suffix List), `wordlist.txt` (4.096 kata Indonesia), font dari `:design:view`.

## Build dan tes

    ./gradlew :vault:assembleRelease          # butuh Android SDK; tanda tangan rilis lihat di bawah
    sh tools/jvm-tests/run_vault_tests.sh path/ke/android.jar path/ke/kotlin-stdlib.jar

Tes JVM (Test20–Test27) mencakup semua tes otomatis di rencana: vektor RFC 7693/9106 dan 325 vektor dari implementasi
referensi C, vektor NIST GCM, 100.000 nonce tanpa ulang, setiap bit header/badan yang dibalik ditolak, password salah
tidak bisa dibedakan dari file rusak, migrasi dari fixture v1 yang dibekukan, rehash otomatis, 20 fixture layar login,
pencocokan PSL, chi-square pembuat password, impor CSV. `tools/vault/mvlt_inspect.py` adalah pembaca `.mvlt` kedua
(Python + Argon2 referensi + OpenSSL) yang ditulis hanya dari dokumentasi format; Test23 memakainya untuk memastikan
format sama dengan dokumentasinya.

**Penandatanganan rilis** (kedua aplikasi): isi `local.properties` (tidak di-commit) atau variabel lingkungan:
`mb.keystore`, `mb.storePassword`, `mb.keyAlias`, `mb.keyPassword` (atau `MB_KEYSTORE`, `MB_STORE_PASSWORD`,
`MB_KEY_ALIAS`, `MB_KEY_PASSWORD`). Tanpa itu, build rilis memakai kunci debug seperti sebelumnya.

## Keputusan pemilik proyek (default yang dipakai, mudah diganti)

| Keputusan | Dipakai | Tempat mengganti |
| --- | --- | --- |
| Gaya chip inline | **B**: slice manual di `InlineUi` (`:design:view`), fallback gaya bawaan sistem lewat sakelar di Privasi materialBoard | Ganti isi `InlineUi` dengan `androidx.autofill` bila perlu (A); kode lain tidak berubah |
| Package id | `com.materialvault` | `vault/build.gradle.kts` (`applicationId`), sebelum rilis pertama |
| Repo | Modul `:vault` di repo materialForU | `settings.gradle.kts` |
| Kunci otomatis default | 5 menit (pilihan: segera, 1, 5, 15) | `VaultPrefs.autoLockMinutes` |
| Kunci pemulihan | Opsional, **aktif secara default** di onboarding | `MainActivity.obWithRecovery` |

## Perbedaan dari rencana (dan alasannya)

- **Format file**: satu byte *flags* di offset 6 menandai ada/tidaknya bagian kunci pemulihan. Format lengkap ada di
  komentar `VaultFile.kt`.
- **KDF kunci pemulihan tetap** (Argon2id 32 MiB, t = 2), terpisah dari parameter master password. Kunci pemulihan
  128 bit acak tidak perlu disetel per HP, dan rehash master password tidak pernah membuat kunci pemulihan tak berlaku.
- **Kunci pemulihan** ditampilkan sebagai kode grup Crockford Base32 (`XXXX-XXXX-…`, 7 grup) dengan checksum 10 bit,
  bukan 12 kata (rencana mengizinkan keduanya; kode grup tidak butuh daftar kata berlisensi dan salah ketik
  langsung ketahuan sebelum KDF dijalankan).
- **Autofill saat terkunci**: satu autentikasi tingkat respons ("materialVault · Buka untuk mengisi"), bukan label per
  entri. Daftar situs/aplikasi ikut dienkripsi (model ancaman), jadi saat terkunci aplikasi memang tidak tahu entri mana
  yang cocok. Setelah dibuka, `AutofillActivity` mengembalikan dataset yang sebenarnya.
- **Login dua langkah** (layar username saja, mis. Google/Microsoft) didukung bila field-nya ditandai eksplisit
  (`autofillHints` atau `autocomplete="username"`). Tanpa tanda eksplisit tetap `null`, sesuai rencana.
- **Entri aplikasi hasil impor tanpa sertifikat** (mis. `androidapp://` dari Bitwarden) diisi hanya setelah pengguna
  mengonfirmasi sekali; saat itu sertifikat aplikasi dicatat. `android://<hash>@paket` dari Chrome/GPM langsung
  terkunci ke sertifikatnya.
- **Daftar izin browser** dikunci ke SHA-256 sertifikat rilis (dari daftar aplikasi istimewa Google), jadi aplikasi
  palsu bernama `com.android.chrome` tidak dipercaya. Ditambah kanal beta dan Firefox Nightly.
- **JSON sendiri** (`store/Json.kt`) menggantikan `org.json`, supaya parser yang sama berjalan di tes JVM.
- **`InlineUi` di `:design:view`**, bukan `vault/autofill`, karena keyboard butuh separuh gaya-nya.

## Yang belum bisa diverifikasi di sini

Lingkungan pengerjaan tidak punya Android SDK atau perangkat, jadi: APK belum di-build dengan Gradle/aapt2 (semua kode
Kotlin sudah dikompilasi terhadap `android.jar` API 34 tanpa error dan tanpa peringatan; XML resource dicek
kerapiannya), dan uji manual di Pixel 8 / S24 Ultra (matriks aplikasi, browser, chip inline di materialBoard dan Gboard)
masih harus dijalankan. Fixture layar login dibuat tangan meniru struktur tipikal; tambahkan struktur asli dari
perangkat saat uji manual. Kode kripto idealnya ditinjau orang kedua sebelum dipakai untuk akun penting (rencana,
bagian Tinjauan keamanan). Checklist MASVS: [SECURITY.md](SECURITY.md).
