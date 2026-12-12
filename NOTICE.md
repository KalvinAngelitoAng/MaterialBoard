# Sumber data kamus

`board/src/main/assets/words_en.txt` (60.001 kata) dan `words_id.txt` (50.003 kata) adalah daftar kata yang
disusun oleh `tools/build_dictionaries.py` dari:

- **FrequencyWords** oleh Hermit Dave (https://github.com/hermitdave/FrequencyWords), frekuensi kata dari
  korpus subtitle **OpenSubtitles** (Tiedemann, 2016). Lisensi data: **CC BY-SA 4.0**.
  Dari sumber ini hanya urutan frekuensi kata yang dipakai. Karena itu kedua file kamus di atas
  diturunkan dari data CC BY-SA 4.0 dan dibagikan dengan lisensi yang sama.
- **Hunspell en_US** (wooorm/dictionaries) dan **hunspell-id** (LibreOffice/dictionaries, LGPL-3.0),
  serta daftar kata **KBBI** (damzaky/kumpulan-kata-bahasa-indonesia-KBBI) dan geovedi/indonesian-wordlist:
  hanya dipakai saat build sebagai penyaring ejaan (membuang typo, nama, dan sampah OCR).
  Data kamus ejaan itu sendiri tidak ikut dikirim di dalam aplikasi.

Frekuensi kontraksi Inggris yang terpecah di subtitle ("don" + "t") direkonstruksi dan sebagian diestimasi,
lihat komentar di `tools/build_dictionaries.py`.

Aplikasi tidak mengunduh apa pun: kamus hanya dibaca dari dalam APK.

# Sumber data emoji

`board/src/main/assets/emoji.tsv` (1.914 emoji sampai Emoji 17.0) dibuat oleh `tools/build_emoji.py` dari
**muan/unicode-emoji-json** (MIT), yang dihasilkan dari daftar emoji resmi **Unicode Consortium**.
Emoji yang tidak bisa digambar oleh font HP disaring otomatis saat dijalankan.

`board/src/main/assets/emoji_names.tsv` (nama dan kata kunci pencarian emoji, bahasa Inggris dan Indonesia) dibuat oleh
`tools/build_emoji_names.py` dari **Unicode CLDR annotations** (paket npm `cldr-annotations-full` dan
`cldr-annotations-derived-full`, lisensi **Unicode-3.0**). File ini hanya dibaca dari dalam APK, tidak ada yang diunduh.

# Sumber data bahasa Jepang

`board/src/main/assets/ja_dict.bin` (kamus Jepang: bacaan, tulisan, kelas kata, biaya) dan `ja_conn.bin` (matriks biaya
sambungan kelas kata) dibuat oleh `tools/build_japanese.py` dari data **Mozc** (https://github.com/google/mozc):
`src/data/dictionary_oss/` (dictionary00-09.txt, connection_single_column.txt, id.def, aux_dictionary.tsv,
dictionary_filter.tsv), `src/data/dictionary_manual/`, `src/data/single_kanji/single_kanji.tsv` dan `src/data/symbol/symbol.tsv`.
Data diubah formatnya, sebagian nama orang/tempat/organisasi yang jarang dibuang, dan biaya sambungan dibulatkan ke kelipatan 64.

Mozc dilisensikan **BSD-3-Clause**:

    Copyright 2010-2018, Google Inc.
    All rights reserved.

    Redistribution and use in source and binary forms, with or without modification, are permitted provided that
    the following conditions are met:
      * Redistributions of source code must retain the above copyright notice, this list of conditions and the
        following disclaimer.
      * Redistributions in binary form must reproduce the above copyright notice, this list of conditions and the
        following disclaimer in the documentation and/or other materials provided with the distribution.
      * Neither the name of Google Inc. nor the names of its contributors may be used to endorse or promote products
        derived from this software without specific prior written permission.

    THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES,
    INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
    DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
    SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
    SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY,
    WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE
    USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.

Kamus Mozc OSS sebagian besar berasal dari **IPAdic** (mecab-ipadic-2.7.0-20070801) dan **kamus Okinawa**
(http://sourceforge.jp/projects/o-dic/). Lisensi IPAdic:

    Copyright 2000, 2001, 2002, 2003 Nara Institute of Science and Technology. All Rights Reserved.

    Use, reproduction, and distribution of this software is permitted. Any copy of this software, whether in its
    original form or modified, must include both the above copyright notice and the following paragraphs.

    Nara Institute of Science and Technology (NAIST), the copyright holders, disclaims all warranties with regard to
    this software, including all implied warranties of merchantability and fitness, in no event shall NAIST be liable
    for any special, indirect or consequential damages or any damages whatsoever resulting from loss of use, data or
    profits, whether in an action of contract, negligence or other tortuous action, arising out of or in connection
    with the use or performance of this software.

    A large portion of the dictionary entries originate from ICOT Free Software. The following conditions for ICOT
    Free Software applies to the current dictionary as well.

    Each User may also freely distribute the Program, whether in its original form or modified, to any third party or
    parties, PROVIDED that the provisions of Section 3 ("NO WARRANTY") will ALWAYS appear on, or be attached to, the
    Program, which is distributed substantially in the same form as set out herein and that such intended
    distribution, if actually made, will neither violate or otherwise contravene any of the laws and regulations of
    the countries having jurisdiction over the User or the intended distribution itself.

    NO WARRANTY

    The program was produced on an experimental basis in the course of the research and development conducted during
    the project and is provided to users as so produced on an experimental basis. Accordingly, the program is provided
    without any warranty whatsoever, whether express, implied, statutory or otherwise. The term "warranty" used herein
    includes, but is not limited to, any warranty of the quality, performance, merchantability and fitness for a
    particular purpose of the program and the nonexistence of any infringement or violation of any right of any third
    party.

    Each user of the program will agree and understand, and be deemed to have agreed and understood, that there is no
    warranty whatsoever for the program and, accordingly, the entire risk arising from or associated with the use of
    the program is borne by the user. Therefore, neither ICOT, the copyright holder, or any other organization that
    participated in or was otherwise related to the development of the program and their respective officials,
    directors, officers and other employees shall be held liable for any and all damages, including, without
    limitation, general, special, incidental and consequential damages, arising out of or otherwise in connection
    with the use or inability to use the program or any product, material or result produced or otherwise obtained by
    using the program, regardless of whether they have been advised of, or otherwise had knowledge of, the possibility
    of such damages at any time during the project or thereafter. Each user will be deemed to have agreed to the
    foregoing by his or her use of the program.

Kamus Jepang juga hanya dibaca dari dalam APK (disalin sekali ke penyimpanan pribadi aplikasi); tidak ada yang diunduh.

# Huruf

`design/view/src/main/assets/fonts/mb_sans.ttf` adalah **Google Sans Flex** (Copyright 2015 The Google Sans Flex Authors,
https://github.com/googlefonts/googlesans-flex), dilisensikan **SIL Open Font License 1.1** (teks lengkap di
`tools/OFL-GoogleSansFlex.txt`). File ini dipangkas ke huruf Latin dan dua sumbu (berat dan kebulatan) oleh
`tools/build_font.py`. Lisensi ini tidak memiliki Reserved Font Name. "Google Sans Flex" adalah merek dagang Google LLC;
materialBoard tidak berafiliasi dengan Google.


# materialVault

- `vault/src/main/assets/psl.txt` adalah **Public Suffix List** (https://publicsuffix.org/), © kontributor Mozilla,
  dilisensikan **Mozilla Public License 2.0**. Diubah ke ASCII oleh `tools/vault/build_autofill_data.py`; sumber asli
  ada di `tools/vault/src/psl.dat`.
- `vault/src/main/assets/wordlist.txt` (4.096 kata) disusun oleh `tools/vault/build_wordlist.py` dari `words_id.txt`
  di atas, sehingga ikut berlisensi **CC BY-SA 4.0** (FrequencyWords / OpenSubtitles).
- `vault/.../autofill/BrowserList.kt` memuat sidik jari sertifikat rilis browser dari daftar aplikasi istimewa Google
  untuk Credential Manager (salinan di `tools/vault/src/privileged_browsers.json`, diambil dari repo Bitwarden Android).
  Isinya fakta teknis (nama paket dan hash sertifikat).
- `design/view/.../InlineUi.kt` menulis ulang format slice dan bundle gaya dari `androidx.autofill` 1.1
  (Apache License 2.0) agar materialBoard dan materialVault tetap tanpa dependensi; tidak ada kode AndroidX yang
  disalin ke APK.

# Ikon

`design/tokens/.../Symbols.kt` dan ikon aplikasi (`*/src/main/res/drawable/ic_launcher_*.xml`) memuat data jalur dari
**Material Symbols** (Rounded, berat 400, ukuran optik 24), © Google LLC, dilisensikan **Apache License 2.0**
(https://github.com/google/material-design-icons). Diambil dari paket npm `@material-symbols/svg-400` 0.51.0 oleh
`tools/design/symbols.mjs` dan `tools/design/app_icons.mjs`. Glyph `Ghost` digambar sendiri dengan grid yang sama.
