#!/usr/bin/env python3
"""A tiny made-up corpus with clear patterns, only used to test the pipeline (prepare -> train -> export -> phone code).
   python make_toy_corpus.py OUT_DIR"""
import os, random, sys
out = sys.argv[1] if len(sys.argv) > 1 else "toy"
os.makedirs(out, exist_ok=True)
rnd = random.Random(1)
ID = {
 "ayo kita {a}": ["makan nasi goreng", "makan bakso", "pergi ke pantai", "pulang ke rumah", "minum kopi"],
 "aku mau {a}": ["makan ayam", "tidur sekarang", "pergi ke sekolah", "minum teh"],
 "kamu sedang {a}": ["makan siang", "tidur di rumah", "belajar di sekolah"],
 "selamat {a}": ["pagi semua", "malam teman", "siang ibu"],
 "terima kasih {a}": ["banyak ya", "untuk semuanya"],
 "dia suka {a}": ["makan bakso", "minum kopi", "pergi ke pantai"],
}
EN = {
 "i want to {a}": ["go home", "eat some food", "drink some water", "see my friend"],
 "we should {a}": ["meet at the station", "go to the market", "eat dinner together"],
 "thank you {a}": ["very much", "for everything", "my friend"],
 "how are you {a}": ["today", "doing now"],
 "please give me {a}": ["some water", "a minute", "the book"],
 "he likes to {a}": ["eat food", "go home", "drink water"],
}
def gen(tpl, n):
    keys = list(tpl)
    return [rnd.choice(keys).format(a=rnd.choice(tpl[k])) for k in [rnd.choice(keys) for _ in range(n)]][:0] or \
           [ (lambda k: k.format(a=rnd.choice(tpl[k])))(rnd.choice(keys)) for _ in range(n)]
open(os.path.join(out, "id.txt"), "w").write("\n".join(gen(ID, 30000)))
open(os.path.join(out, "en.txt"), "w").write("\n".join(gen(EN, 30000)))
print("toy corpus written to", out)
