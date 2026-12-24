#!/usr/bin/env python3
"""Local dev helper: print the current 6-digit TOTP code (SHA1, 30 s) for a base32 secret: totp.py SECRET"""
import base64, hmac, hashlib, struct, sys, time
key = base64.b32decode(sys.argv[1].replace(" ", "").upper() + "=" * (-len(sys.argv[1]) % 8))
c = struct.pack(">Q", int(time.time()) // 30)
h = hmac.new(key, c, hashlib.sha1).digest()
o = h[-1] & 15
print(f"{(struct.unpack('>I', h[o:o+4])[0] & 0x7fffffff) % 1000000:06d}")
