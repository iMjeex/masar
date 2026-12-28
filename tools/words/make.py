"""Packs the Arabic words of wordfreq (Robyn Speer, data CC BY-SA 4.0) into app/src/main/resources/words_ar.bin.
Usage: python3 make.py large_ar.msgpack.gz. Each slot of 2^20 holds 16 bits: 12 of the word's hash, 4 of how common it is (1 most, 15 least, 0 empty)."""
import gzip, msgpack, re, sys, os
d = msgpack.load(gzip.open(sys.argv[1]), raw=False)
words = [(i, w) for i, b in enumerate(d[1:]) for w in b if re.fullmatch('[\u0621-\u064a]+', w) and i <= 715 and (len(w) > 1 or w == 'و')]
SIZE = 1 << 20; M = (1 << 64) - 1
def h(w):
    x = 0xcbf29ce484222325
    for c in w: x = ((x ^ ord(c)) * 0x100000001b3) & M
    return x ^ (x >> 29)
t = [0] * SIZE
for i, w in words:
    x = h(w); s = x & (SIZE - 1); v = ((x >> 40) & 0xfff) << 4 | max(1, min(15, (i - 130) // 40 + 1))
    while t[s] and t[s] >> 4 != v >> 4: s = (s + 1) & (SIZE - 1)
    if not t[s]: t[s] = v
out = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../app/src/main/resources/words_ar.bin'); os.makedirs(os.path.dirname(out), exist_ok=True)
open(out, 'wb').write(b''.join(v.to_bytes(2, 'big') for v in t)); print(len(words), sum(1 for v in t if v))
