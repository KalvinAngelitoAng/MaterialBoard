#!/usr/bin/env python3
"""
Reference vectors for materialVault's Kotlin crypto (tools/jvm-tests/Test20.kt, Test21.kt).

Every value here comes from an independent implementation, never from the Kotlin code:
  - Argon2d/i/id: the reference C implementation (phc-winner-argon2) through argon2-cffi, including the
    secret/associated-data inputs via argon2_ctx, so the RFC 9106 section 5 vectors are recomputed too
  - BLAKE2b: Python's hashlib (also the reference C code)
  - PBKDF2-HMAC-SHA256: hashlib.pbkdf2_hmac
  - AES-256-GCM: the `cryptography` package (OpenSSL)

    pip install argon2-cffi cryptography
    python3 tools/vault/make_vectors.py            # writes tools/vault/testdata/crosscheck.tsv

Line format (tab separated, hex fields):
    blake2b   outlen  key  msg  digest
    argon2    type    m  t  p  taglen  password  salt  secret  ad  tag
    pbkdf2    iter    password  salt  outlen  out
    gcm       key  nonce  aad  plain  sealed(ct||tag)
"""
import hashlib
import os
import random
import sys

from _argon2_cffi_bindings import ffi, lib
from cryptography.hazmat.primitives.ciphers.aead import AESGCM

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, 'testdata', 'crosscheck.tsv')


def argon2_ref(typ, pwd, salt, m, t, p, taglen, secret=b'', ad=b''):
    """Calls argon2_ctx from the reference implementation (supports secret and associated data)."""
    out = ffi.new('uint8_t[]', taglen)
    keep = []

    def buf(b):
        if not b:
            return ffi.NULL
        c = ffi.new('uint8_t[]', b)
        keep.append(c)
        return c

    ctx = ffi.new('argon2_context *', dict(
        out=out, outlen=taglen,
        pwd=buf(pwd), pwdlen=len(pwd),
        salt=buf(salt), saltlen=len(salt),
        secret=buf(secret), secretlen=len(secret),
        ad=buf(ad), adlen=len(ad),
        t_cost=t, m_cost=m, lanes=p, threads=p,
        version=0x13, allocate_cbk=ffi.NULL, free_cbk=ffi.NULL, flags=lib.ARGON2_DEFAULT_FLAGS))
    rc = lib.argon2_ctx(ctx, typ)
    if rc != lib.ARGON2_OK:
        raise RuntimeError(ffi.string(lib.argon2_error_message(rc)).decode())
    return bytes(ffi.buffer(out, taglen))


def h(b):
    return b.hex() if b else '-'


def main():
    rnd = random.Random(20261208)
    lines = []

    # RFC 9106 section 5 inputs (types: 0 = d, 1 = i, 2 = id)
    pwd, salt, secret, ad = b'\x01' * 32, b'\x02' * 16, b'\x03' * 8, b'\x04' * 12
    for typ in (0, 1, 2):
        tag = argon2_ref(typ, pwd, salt, 32, 3, 4, 32, secret, ad)
        lines.append(['argon2', typ, 32, 3, 4, 32, h(pwd), h(salt), h(secret), h(ad), h(tag)])

    # 200 random Argon2 inputs, mixed types, lanes, odd memory sizes, long tags (exercises H' > 64 bytes)
    for i in range(200):
        typ = rnd.choice((0, 1, 2, 2, 2))
        p = rnd.choice((1, 1, 1, 2, 3, 4))
        m = rnd.randint(8 * p, 300)
        t = rnd.randint(1, 4)
        taglen = rnd.choice((4, 16, 32, 32, 64, 65, 100, 128))
        pw = bytes(rnd.getrandbits(8) for _ in range(rnd.randint(0, 40)))
        sl = bytes(rnd.getrandbits(8) for _ in range(rnd.randint(8, 32)))
        sec = bytes(rnd.getrandbits(8) for _ in range(rnd.choice((0, 0, 8, 16))))
        a = bytes(rnd.getrandbits(8) for _ in range(rnd.choice((0, 0, 5, 12))))
        tag = argon2_ref(typ, pw, sl, m, t, p, taglen, sec, a)
        lines.append(['argon2', typ, m, t, p, taglen, h(pw), h(sl), h(sec), h(a), h(tag)])

    # one realistic vault-sized vector (64 MiB, t=3, p=1)
    pw, sl = 'kucing-oren-makan-tahu-123'.encode(), bytes(range(16))
    lines.append(['argon2', 2, 65536, 3, 1, 32, h(pw), h(sl), '-', '-', h(argon2_ref(2, pw, sl, 65536, 3, 1, 32))])

    # BLAKE2b: RFC 7693 appendix A ("abc") plus random lengths around block boundaries, keyed and unkeyed
    lines.append(['blake2b', 64, '-', h(b'abc'), h(hashlib.blake2b(b'abc').digest())])
    for i in range(120):
        n = rnd.choice((0, 1, 63, 64, 127, 128, 129, 255, 256, 257, rnd.randint(0, 600)))
        msg = bytes(rnd.getrandbits(8) for _ in range(n))
        outlen = rnd.randint(1, 64)
        key = bytes(rnd.getrandbits(8) for _ in range(rnd.choice((0, 0, 1, 32, 64))))
        d = hashlib.blake2b(msg, digest_size=outlen, key=key).digest()
        lines.append(['blake2b', outlen, h(key), h(msg), h(d)])

    # PBKDF2-HMAC-SHA256 (RFC 7914 section 11 vector first)
    lines.append(['pbkdf2', 1, h(b'passwd'), h(b'salt'), 64, h(hashlib.pbkdf2_hmac('sha256', b'passwd', b'salt', 1, 64))])
    for i in range(20):
        pw = bytes(rnd.getrandbits(8) for _ in range(rnd.randint(1, 100)))
        sl = bytes(rnd.getrandbits(8) for _ in range(16))
        it = rnd.randint(1, 3000)
        ol = rnd.choice((16, 32, 33, 64))
        lines.append(['pbkdf2', it, h(pw), h(sl), ol, h(hashlib.pbkdf2_hmac('sha256', pw, sl, it, ol))])

    # AES-256-GCM
    for i in range(40):
        key = bytes(rnd.getrandbits(8) for _ in range(32))
        nonce = bytes(rnd.getrandbits(8) for _ in range(12))
        aad = bytes(rnd.getrandbits(8) for _ in range(rnd.choice((0, 13, 64, 125))))
        pt = bytes(rnd.getrandbits(8) for _ in range(rnd.choice((0, 1, 16, 32, 33, 1000))))
        lines.append(['gcm', h(key), h(nonce), h(aad), h(pt), h(AESGCM(key).encrypt(nonce, pt, aad or None))])

    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, 'w') as f:
        f.write('# generated by tools/vault/make_vectors.py from reference implementations; do not edit\n')
        for l in lines:
            f.write('\t'.join(str(x) for x in l) + '\n')
    print('wrote', len(lines), 'vectors to', os.path.relpath(OUT))
    # print the RFC 9106 tags so they can be compared with the RFC text by eye
    for l in lines[:3]:
        print('RFC 9106 Argon2' + 'd i id'.split()[l[1]], l[10])


if __name__ == '__main__':
    sys.exit(main())
