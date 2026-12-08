#!/usr/bin/env python3
"""
Independent reader for materialVault's vault.mvlt (format version 1), written only from the format description in
vault/src/main/java/com/materialvault/store/VaultFile.kt. Uses the reference Argon2 (argon2-cffi) and OpenSSL
(cryptography), so it checks the Kotlin code from the outside: if both agree, the format is what the doc says.

    pip install argon2-cffi cryptography
    python3 tools/vault/mvlt_inspect.py vault.mvlt                  # header only (no password needed)
    python3 tools/vault/mvlt_inspect.py vault.mvlt --password ...   # also decrypt and print entry titles
    python3 tools/vault/mvlt_inspect.py vault.mvlt --password ... --json   # print the decrypted JSON (careful!)

Exit code 0 = parsed (and decrypted when a password was given), 1 = wrong password or damaged file.
"""
import argparse
import hashlib
import json
import struct
import sys

from argon2.low_level import Type, hash_secret_raw
from cryptography.exceptions import InvalidTag
from cryptography.hazmat.primitives.ciphers.aead import AESGCM

FIXED = 96
REC = 76
RECOVERY_KDF = (1, 32 * 1024, 2, 1)


def parse(data):
    if len(data) < FIXED + 28 or data[:4] != b'MVLT':
        raise ValueError('not a materialVault file')
    version, flags, kdf_id, m, t, p = struct.unpack('>HBBIII', data[4:20])
    if version != 1 or flags & 0xFE:
        raise ValueError('unsupported version/flags')
    hdr = dict(version=version, flags=flags, kdf=(kdf_id, m, t, p), salt=data[20:36], pw_wrap=data[36:96])
    off = FIXED
    if flags & 1:
        hdr['rec_salt'] = data[96:112]
        hdr['rec_wrap'] = data[112:172]
        off += REC
    hdr['size'] = off
    return hdr


def kdf(secret, salt, params):
    kid, m, t, p = params
    if kid == 1:
        return hash_secret_raw(secret, salt, time_cost=t, memory_cost=m, parallelism=p, hash_len=32, type=Type.ID)
    if kid == 2:
        return hashlib.pbkdf2_hmac('sha256', secret, salt, t, 32)
    raise ValueError('unknown KDF')


def unwrap(kek, wrapped, aad):
    return AESGCM(kek).decrypt(wrapped[:12], wrapped[12:], aad)


def decrypt(data, password=None, recovery_key=None):
    h = parse(data)
    if password is not None:
        kdf_block = data[7:36]
        vk = unwrap(kdf(password, h['salt'], h['kdf']), h['pw_wrap'], b'MVLT-pw' + kdf_block)
    else:
        vk = unwrap(kdf(recovery_key, h['rec_salt'], RECOVERY_KDF), h['rec_wrap'], b'MVLT-rk' + h['rec_salt'])
    body = data[h['size']:]
    plain = AESGCM(vk).decrypt(body[:12], body[12:], data[:h['size']])
    return h, json.loads(plain.decode('utf-8'))


ALPHA = '0123456789ABCDEFGHJKMNPQRSTVWXYZ'


def decode_recovery(code):
    """Crockford Base32 group code -> 16 bytes, checksum verified (same rules as RecoveryKey.kt)."""
    tr = {'I': '1', 'L': '1', 'O': '0', 'U': 'V'}
    c = ''.join(tr.get(ch, ch) for ch in code.upper() if ch not in '- \t\n')
    if len(c) != 28 or any(ch not in ALPHA for ch in c):
        raise ValueError('malformed recovery code')
    n = 0
    for ch in c[:26]:
        n = (n << 5) | ALPHA.index(ch)
    key = (n >> 2).to_bytes(16, 'big')            # 26*5 = 130 bits, the last 2 are padding
    d = hashlib.sha256(key).digest()
    if ((d[0] << 2) | (d[1] >> 6)) & 0x3FF != (ALPHA.index(c[26]) << 5) | ALPHA.index(c[27]):
        raise ValueError('recovery code checksum failed')
    return key


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('file')
    ap.add_argument('--password')
    ap.add_argument('--recovery', help='open with the recovery code instead of the password')
    ap.add_argument('--json', action='store_true')
    a = ap.parse_args()
    data = open(a.file, 'rb').read()
    try:
        h = parse(data)
    except ValueError as e:
        print('error:', e)
        return 1
    names = {1: 'Argon2id', 2: 'PBKDF2-HMAC-SHA256'}
    kid, m, t, p = h['kdf']
    print(f"format v{h['version']}  KDF {names.get(kid, kid)} m={m} KiB t={t} p={p}  recovery={'yes' if h['flags'] & 1 else 'no'}"
          f"  header={h['size']} B  body={len(data) - h['size']} B")
    if a.password is None and a.recovery is None:
        return 0
    try:
        if a.password is not None:
            _, doc = decrypt(data, password=a.password.encode('utf-8'))
        else:
            _, doc = decrypt(data, recovery_key=decode_recovery(a.recovery))
    except (InvalidTag, ValueError, KeyError):
        print('Password salah atau file rusak')
        return 1
    if a.json:
        print(json.dumps(doc, indent=2, ensure_ascii=False))
    else:
        print(f"schemaVersion={doc.get('schemaVersion')}  entries={len(doc.get('entries', []))}")
        for e in doc.get('entries', []):
            print('  -', e.get('title') or e.get('urls') or e.get('id'))
    return 0


if __name__ == '__main__':
    sys.exit(main())
