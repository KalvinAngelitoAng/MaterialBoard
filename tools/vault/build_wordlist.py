#!/usr/bin/env python3
"""
Builds vault/src/main/assets/wordlist.txt for the passphrase generator: exactly 4096 common Indonesian words
(12 bits of entropy per word), 4-8 letters a-z, easy to type on a phone.

Source: materialBoard's own board/src/main/assets/words_id.txt (frequency order from FrequencyWords / OpenSubtitles,
CC BY-SA 4.0), so the list is CC BY-SA 4.0 as well (see NOTICE.md).

Filters: words that are also common English (removes names and loanwords such as "john", "okay"), interjections with
repeated letters ("hahaha"), and a blocklist of rude, sexual or violent words, because the passphrase is shown on
screen and maybe read out loud.

    python3 tools/vault/build_wordlist.py
"""
import os
import re

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..')
N = 4096

BLOCK = set('''
anjing anjir bangsat babi kontol memek ngentot entot jancok jancuk goblok goblog tolol bajingan kampret perek pelacur
lonte sialan brengsek keparat tahi taik pantat kelamin seks seksi bugil telanjang perkosa memperkosa bunuh membunuh
dibunuh pembunuh pembunuhan mati kematian mayat darah bercinta ciuman mencium payudara penis vagina pelacuran
setan iblis neraka bodoh idiot sinting gila kafir haram mampus modar tembak menembak ditembak senjata bom racun
narkoba ganja mabuk jalang bencong banci homo lesbi waria cabul mesum porno bokep sundal laknat terkutuk monyet
'''.split())


def main():
    en = set(w.strip() for w in open(os.path.join(ROOT, 'board/src/main/assets/words_en.txt'), encoding='utf-8').readlines()[:30000])
    out, seen = [], set()
    for line in open(os.path.join(ROOT, 'board/src/main/assets/words_id.txt'), encoding='utf-8'):
        w = line.strip().lower()
        if not re.fullmatch(r'[a-z]{4,8}', w) or w in seen or w in BLOCK or w in en:
            continue
        if re.search(r'(.)\1\1', w) or re.fullmatch(r'(..)\1+', w) or re.fullmatch(r'(.{3})\1', w):
            continue                                    # haha, hahaha, wkwk
        if any(b in w for b in ('kontol', 'memek', 'ngent', 'bangsat', 'anjing', 'perkosa', 'bunuh', 'bugil', 'pantat', 'siksa',
                                'mayat', 'darah', 'racun', 'tembak', 'neraka', 'setan', 'babi', 'tolol', 'goblo', 'mesum')):
            continue
        seen.add(w)
        out.append(w)
        if len(out) == N:
            break
    if len(out) != N:
        raise SystemExit(f'only {len(out)} words')
    # no word may be a prefix of another? Not needed: words are joined with a separator.
    path = os.path.join(ROOT, 'vault/src/main/assets/wordlist.txt')
    with open(path, 'w') as f:
        f.write('\n'.join(sorted(out)) + '\n')
    print(f'wordlist.txt: {len(out)} words, {os.path.getsize(path)} bytes; sample: {out[:12]} ... {out[-6:]}')


if __name__ == '__main__':
    main()
