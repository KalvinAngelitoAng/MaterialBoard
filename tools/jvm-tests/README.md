# Tes logika di JVM (tanpa HP)
Menguji tata letak, autocorrect, glide typing, kamus, penyimpanan clipboard dan data belajar memakai
Context palsu. Butuh `kotlinc` (1.9 atau 2.x) dan `android.jar` (API 34 atau lebih baru).

**Semua tes cepat sekaligus** (yang juga dijalankan GitHub Actions di setiap push dan pull request):

    sh tools/jvm-tests/run_ci.sh path/ke/android.jar path/ke/kotlin-stdlib.jar

## design/tokens (Test28)

Kotlin murni, tidak butuh android.jar. Memastikan 19 warna lama materialBoard tidak berubah, Keqing sama dengan milik
materialArchive, id lama Archive (`tinta`, `zaitun`, …) tetap dikenali, kontras on-color ≥ 4,5:1 di semua palet dan di
Kustom untuk setiap rona, pegas Compose sama dengan pegas Archive sebelumnya, dan level Tenang/Mati:

    kotlinc -no-stdlib -cp kotlin-stdlib.jar -d tokensout $(find design/tokens/src/main/java -name '*.kt')
    kotlinc -no-stdlib -cp tokensout:kotlin-stdlib.jar -d testout28 tools/jvm-tests/Test28.kt
    java -cp testout28:tokensout:kotlin-stdlib.jar Test28Kt

## materialBoard

Komponen desain ada di modul `:design:view`, dan `:design:view` membaca `:design:tokens`, jadi kompilasi keduanya dulu
dan taruh di class path (`out` di perintah-perintah di bawah berarti `out:mbuiout:tokensout`):

    kotlinc -no-stdlib -cp kotlin-stdlib.jar -d tokensout $(find design/tokens/src/main/java -name '*.kt')
    kotlinc -no-stdlib -cp tokensout:android.jar:kotlin-stdlib.jar -d mbuiout $(find design/view/src/main/java -name '*.kt')
    kotlinc -no-stdlib -cp mbuiout:tokensout:android.jar:kotlin-stdlib.jar -d out $(find board/src/main/java -name '*.kt')
    kotlinc -no-stdlib -cp out:mbuiout:tokensout:android.jar:kotlin-stdlib.jar -d testout tools/jvm-tests/Test.kt tools/jvm-tests/Test2.kt tools/jvm-tests/Test7.kt tools/jvm-tests/Test8.kt tools/jvm-tests/Test10.kt
    java -cp testout:out:android.jar:kotlin-stdlib.jar TestKt     # layout, autocorrect, glide
    java -cp testout:out:android.jar:kotlin-stdlib.jar Test2Kt    # clipboard + data belajar
    java -cp testout:out:android.jar:kotlin-stdlib.jar Test7Kt    # kamus: ukuran, memori, isi
    java -cp testout:out:android.jar:kotlin-stdlib.jar Test8Kt    # emoji: kelengkapan dan warna kulit
    java -cp testout:out:android.jar:kotlin-stdlib.jar Test10Kt   # ketahanan: mati mendadak, file rusak, data lama, thread, batas clipboard

`Test15` menguji mesin AI kecil di sisi HP (`NekoLM.kt`): angkanya harus sama dengan acuan numpy yang membuat file modelnya, berkas rusak harus
ditolak, dan `Predictor` harus memakainya untuk menebak kata, mengurutkan awalan, dan memilih koreksi. `Test16` menguji `WordContext`
(kata mana yang dilihat AI: batas kalimat, 6 kata terakhir). Keduanya berdiri sendiri; `Test15` memakai `tools/lm/testdata/`:

    kotlinc -no-stdlib -cp out:android.jar:kotlin-stdlib.jar -d testout15 tools/jvm-tests/Test15.kt && java -cp testout15:out:android.jar:kotlin-stdlib.jar Test15Kt
    kotlinc -no-stdlib -cp out:android.jar:kotlin-stdlib.jar -d testout16 tools/jvm-tests/Test16.kt && java -cp testout16:out:android.jar:kotlin-stdlib.jar Test16Kt

`Test14` adalah "ujian" autocorrect: ia mengukur berapa typo yang benar diperbaiki, berapa yang salah diperbaiki, dan berapa
**kata benar yang tidak ada di kamus** (nama, gaul, kata langka) yang salah diubah. Ia juga melatih bobot gate keyakinan
(`Tune.gateW`) dari separuh data dan mengujinya di separuh lainnya. Jalankan ulang setelah mengubah kamus atau skor, lalu
salin baris `Tune.gateW = ...` di akhir keluarannya ke `Predictor.kt`. Data dibuat dengan `python3 tools/build_eval_data.py`
(`pip install codespell faker`). Butuh sekitar 3 menit dan `-Xmx2g`:

    kotlinc -no-stdlib -cp out:android.jar:kotlin-stdlib.jar -d testout14 tools/jvm-tests/Test14.kt
    java -Xmx2g -cp testout14:out:android.jar:kotlin-stdlib.jar Test14Kt 800

`Test12` (pencarian emoji) dan `Test13` (tata letak grid emoji: judul kategori, tiap kategori mulai di baris baru) berdiri sendiri
dan dikompilasi terpisah, karena fungsi bantunya bernama sama dengan tes lain:

    kotlinc -no-stdlib -cp out:android.jar:kotlin-stdlib.jar -d testout12 tools/jvm-tests/Test12.kt && java -cp testout12:out:android.jar:kotlin-stdlib.jar Test12Kt
    kotlinc -no-stdlib -cp out:android.jar:kotlin-stdlib.jar -d testout13 tools/jvm-tests/Test13.kt && java -cp testout13:out:android.jar:kotlin-stdlib.jar Test13Kt

Simulasi pemakaian 10 tahun (7,3 juta kata, sekitar 40 detik) dan ukuran memori data belajar:

    kotlinc ... -d testout9 tools/jvm-tests/Test9.kt && java -Xmx2g -cp testout9:out:android.jar:kotlin-stdlib.jar Test9Kt 2000 10
    kotlinc ... -d testout11 tools/jvm-tests/Test11.kt && java -cp testout11:out:android.jar:kotlin-stdlib.jar Test11Kt

`Test3` (akurasi massal), `Test5` (penyetelan autocorrect) dan `Test6` (penyetelan glide) dikompilasi terpisah
karena nama fungsi bantunya sama. Jalankan semua perintah dari akar proyek (path aset bersifat relatif).

`Test17` menguji input bahasa Jepang: aturan romaji → kana (seperti Gboard), konversi kana → kanji, isi daftar kandidat
(frasa pertama, katakana, angka, kanji tunggal, prediksi), belajar dari pilihan, dan kecepatan. Butuh `ja_dict.bin` dan
`ja_conn.bin` (`python3 tools/build_japanese.py path/ke/mozc`). Argumen opsional: `evaluation.tsv` milik Mozc untuk set uji regresinya.
Tidak butuh android.jar:

    kotlinc -d testout17 board/src/main/java/com/nekokeys/keyboard/{Ja{Dict,Romaji,Converter},Layouts}.kt tools/jvm-tests/Test17.kt
    java -cp testout17:kotlin-stdlib.jar Test17Kt mozc/src/data/dictionary_oss/evaluation.tsv

`Test18` menguji mesin pegas (`Motion.kt`): setiap animasi berhenti di tujuannya, pantulan 0 % tidak pernah melewati
tujuan, kecepatan 200 % kira-kira dua kali lebih cepat, gerak sama di 30 dan 120 fps, dan animasi yang disela tidak melompat:

    kotlinc -no-stdlib -cp out:android.jar:kotlin-stdlib.jar -d testout18 tools/jvm-tests/Test18.kt && java -cp testout18:out:android.jar:kotlin-stdlib.jar Test18Kt

`Test19` menguji layar data belajar (`LearnedDataActivity` + `Predictor`): daftar kata dan pasangan, hapus, blokir,
buka blokir, tambah kata manual, dan data tetap tersimpan setelah dimuat ulang:

    kotlinc -no-stdlib -cp out:android.jar:kotlin-stdlib.jar -d testout19 tools/jvm-tests/Test19.kt && java -cp testout19:out:android.jar:kotlin-stdlib.jar Test19Kt

## materialVault (Test20–Test27)

Satu perintah mengompilasi `:design:view` dan seluruh `:vault`, lalu menjalankan semua tes vault (sekitar 2 menit):

    sh tools/jvm-tests/run_vault_tests.sh android.jar kotlin-stdlib.jar

| Tes | Yang dibuktikan |
| --- | --- |
| Test20 | BLAKE2b (RFC 7693) dan Argon2d/i/id (RFC 9106 bagian 5) + 325 vektor dari implementasi referensi C (`tools/vault/testdata/crosscheck.tsv`, dibuat `tools/vault/make_vectors.py`); lantai dan batas parameter KDF; kalibrasi |
| Test21 | AES-256-GCM: vektor uji GCM 13–16 dan OpenSSL; setiap bit yang dibalik ditolak; wrap/unwrap VK; PBKDF2 (RFC 7914 + hashlib); 100.000 nonce tanpa ulang; kode pemulihan |
| Test22 | Format `.mvlt`: round-trip, setiap bit header/badan dibalik = gagal, password salah = file rusak, tulis atomik, riwayat 5 password, ganti password tanpa ganti VK, kunci pemulihan, biometrik, impor/ekspor (gabung/ganti), kunci otomatis, jeda percobaan, JSON |
| Test23 | Fixture v1 yang dibekukan (`tools/vault/testdata/v1_sample.mvlt`) tetap terbaca; rehash otomatis; vault PBKDF2; pembaca Python independen (`tools/vault/mvlt_inspect.py`) mendekripsi file buatan Kotlin |
| Test24 | `FieldParser` pada 20 fixture layar login (`tools/vault/testdata/login_screens.json`) |
| Test25 | Public Suffix List dan `Matcher`: `login.bank.co.id` cocok dengan `bank.co.id`, `bank.co.id.evil.com` tidak; sertifikat berbeda ditolak; `webDomain` hanya dari browser yang dikunci |
| Test26 | Pembuat password: chi-square seragam, panjang dan set karakter, passphrase; meteran kekuatan |
| Test27 | Impor CSV Google Password Manager / Chrome, Bitwarden, Firefox, duplikat, CSV rusak |

Test23 memanggil `python3` dengan `argon2-cffi` dan `cryptography` bila tersedia (`pip install argon2-cffi cryptography`);
tanpa itu bagian silang-cek Python dilewati dengan keterangan SKIP.
