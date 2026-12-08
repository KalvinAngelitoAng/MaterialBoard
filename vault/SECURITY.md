# materialVault — checklist keamanan (OWASP MASVS)

Per butir MASVS v2 yang relevan untuk STORAGE, CRYPTO, AUTH dan PLATFORM. "Bukti" menunjuk ke kode atau tes; status
"manual" berarti harus dicek di perangkat (belum bisa dilakukan di lingkungan pengerjaan ini).

## MASVS-STORAGE

| Butir | Status | Bukti |
| --- | --- | --- |
| STORAGE-1: data sensitif disimpan aman | Terpenuhi | Satu-satunya file berisi rahasia adalah `vault.mvlt` (AES-256-GCM, AAD = header). VK hanya tersimpan terbungkus (password, pemulihan, Keystore). `VaultFile.kt`, Test22 |
| STORAGE-1: tulis atomik, tidak ada sisa setengah jadi | Terpenuhi | temp + `fsync` + `rename` (`VaultFile.writeAtomic`); Test22 "save after a crashed write", "failed edit is rolled back" |
| STORAGE-2: tidak bocor lewat backup | Terpenuhi | `allowBackup=false`, `fullBackupContent=false`, `data_extraction_rules.xml` mengecualikan semua domain |
| STORAGE-2: tidak bocor lewat log | Terpenuhi (kode) / manual (`logcat`) | Tidak ada `Log.*` di modul vault (`grep -r "Log\." vault/` kosong). Cek `logcat` di perangkat |
| STORAGE-2: clipboard | Sebagian (sesuai model ancaman) | `Clip.copy`: `EXTRA_IS_SENSITIVE`, dihapus otomatis (default 30 dtk) dan saat terkunci. Autofill diutamakan |
| STORAGE-2: notifikasi | Terpenuhi | Aplikasi tidak membuat notifikasi |
| STORAGE-2: keyboard tidak mempelajari isi | Terpenuhi | Semua field vault `importantForAutofill=no`, field password memakai `inputType` password; materialBoard tidak belajar di kolom aman; autofill mengisi tanpa lewat IME |
| STORAGE-2: file sementara CSV | Sebagian | Setelah impor CSV, aplikasi menawarkan menghapus file aslinya (`DocumentsContract.deleteDocument`), dan menjelaskan risikonya bila gagal |

## MASVS-CRYPTO

| Butir | Status | Bukti |
| --- | --- | --- |
| CRYPTO-1: primitif kuat dan modern | Terpenuhi | AES-256-GCM (`javax.crypto`), Argon2id v1.3, PBKDF2-HMAC-SHA256 ≥ 600.000 iterasi sebagai cadangan terdokumentasi |
| CRYPTO-1: implementasi sendiri teruji | Terpenuhi (otomatis) / perlu tinjauan orang kedua | BLAKE2b dan Argon2 lulus vektor RFC 7693/9106 dan 325 vektor implementasi referensi C (Test20) |
| CRYPTO-1: nonce tidak berulang | Terpenuhi | Nonce 96 bit acak per penulisan; Test21 "no repeated nonce in 100,000 writes" |
| CRYPTO-1: parameter KDF | Terpenuhi | Kalibrasi 0,5–1 dtk per HP, lantai m ≥ 32 MiB dan t ≥ 2 untuk vault baru/rehash; batas atas saat membaca header (m ≤ 256 MiB) agar header rusak tidak memicu OOM; rehash transparan (Test23) |
| CRYPTO-2: manajemen kunci | Terpenuhi | Hierarki VK + KEK; ganti password hanya membungkus ulang VK; VK `ByteArray` di-nol-kan saat kunci; kunci biometrik di Keystore (StrongBox bila ada), `setUserAuthenticationRequired`, `setInvalidatedByBiometricEnrollment` |
| CRYPTO-2: keacakan | Terpenuhi | `SecureRandom` untuk VK, salt, nonce, kunci pemulihan, pembuat password (chi-square di Test26) |
| Integritas file | Terpenuhi | Setiap bit header/badan yang dibalik ditolak (Test22, 8.496 bit) |

## MASVS-AUTH

| Butir | Status | Bukti |
| --- | --- | --- |
| AUTH-1/2: autentikasi lokal | Terpenuhi | Master password (KDF) atau biometrik Strong dengan `CryptoObject` (bukan sekadar callback sukses); kunci pemulihan opsional |
| AUTH-2: brute force online | Terpenuhi | Jeda 30 dtk / 1 mnt / 5 mnt setelah 5 percobaan salah (`Lockout`, Test22) |
| AUTH-2: pesan galat tidak membocorkan | Terpenuhi | Password salah dan file rusak memberi exception dan pesan yang sama (Test21, Test22) |
| AUTH-3: sesi | Terpenuhi | Kunci otomatis (default 5 mnt), saat layar mati, "Kunci sekarang" + tile Quick Settings, proses mati = terkunci |
| AUTH-3: operasi sensitif | Terpenuhi | Ganti master password, kalibrasi ulang, hapus brankas meminta master password; lihat password dapat meminta biometrik ulang |

## MASVS-PLATFORM

| Butir | Status | Bukti |
| --- | --- | --- |
| PLATFORM-1: IPC aman | Terpenuhi | Activity autofill/simpan `exported=false`; service autofill dilindungi `BIND_AUTOFILL_SERVICE`; tile dilindungi `BIND_QUICK_SETTINGS_TILE`; tidak ada rahasia di Intent (data simpan menunggu di memori proses, hanya token di Intent) |
| PLATFORM-1: autofill hanya ke penerima yang benar | Terpenuhi | Aplikasi: nama paket **dan** SHA-256 sertifikat; web: eTLD+1 persis (PSL lengkap, termasuk bagian PRIVATE); `webDomain` hanya dipercaya dari browser yang sertifikatnya dikunci; iframe dari domain lain dipisahkan (Test24, Test25) |
| PLATFORM-1: tidak ada rahasia dalam respons saat terkunci | Terpenuhi | `FillBuilder.locked` hanya berisi autentikasi, tanpa nama entri |
| PLATFORM-2: WebView | Tidak berlaku | Tidak ada WebView |
| PLATFORM-3: UI | Terpenuhi | `FLAG_SECURE` di semua jendela (termasuk dialog), `setRecentsScreenshotEnabled(false)` di Android 13+, password tidak pernah tampil di daftar |
| Jaringan | Terpenuhi | Tidak ada izin `INTERNET` di manifest |
| Visibilitas paket | Terpenuhi | Tanpa `QUERY_ALL_PACKAGES`; `<queries>` untuk intent launcher |

## Di luar cakupan (dinyatakan di rencana)

Perangkat yang di-root atau malware dengan hak root dapat membaca memori proses selama brankas terbuka. String di JVM
tidak bisa dihapus dari memori; isi entri menjadi tidak terjangkau saat terkunci, tetapi belum tentu langsung tertimpa.
