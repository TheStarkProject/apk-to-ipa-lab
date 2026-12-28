#!/usr/bin/env python3
"""Fixes MobiVM's boxing of the cached small numbers (rvmBoxByte/Short/Int/Long in librobovm-core.a, arm64; Int and Long on the Intel Simulator).

MobiVM's C code looks a value up in the Integer/Long cache with a signed check on value+128: an int from
0x7fffff80 to 0x7fffffff (Integer.MAX_VALUE included) wraps negative, passes the check, and is read far past
the cache, so the app closes with SIGBUS (React Native boxes Integer.MAX_VALUE when it reads its @ReactProp
annotations). rvmBoxLong checks only the low 32 bits, so a long such as 0x100000005 came back as 5.
The check becomes unsigned (b.ge -> b.hs), and the long one uses all 64 bits. Run again, it changes nothing.
"""
import struct, sys

CMP_W, BGE, BHS = 0x6b0a011f, 0x5400008a, 0x54000082   # cmp w8,w10 ; b.ge +16 ; b.hs +16
LDR_W10 = 0xb940112a                                     # ldr w10,[x9,#0x10]  (the cache's length)
ADDS_W, ADDS_X, CMP_X = 0x31020028, 0xb1020028, 0xeb0a011f

def word(d, i): return struct.unpack_from('<I', d, i)[0]

X86_OLD, X86_NEW = bytes.fromhex('3b41107d0c89c0'), bytes.fromhex('3b4110730c89c0')   # cmpl 0x10(%rcx),%eax ; jge -> jae

def fix_x86(path):   # Intel Simulator: rvmBoxInt and rvmBoxLong's signed jge becomes jae (the long's low-32-bit check stays)
    d = open(path, 'rb').read(); n = d.count(X86_OLD) + d.count(X86_NEW)
    if n != 2: print(f"MobiVM boxing fix: {path}: found {n} checks, not the 2 expected; left as it is"); return
    if X86_OLD in d:
        open(path, 'wb').write(d.replace(X86_OLD, X86_NEW))
        print(f"MobiVM boxing fix: {path.split('/lib/vm/')[-1]}: {d.count(X86_OLD)} instructions changed")

def fix(path):
    if '/x86_64' in path: return fix_x86(path)
    d = bytearray(open(path, 'rb').read()); n = 0; done = 0
    i = 0
    while True:
        i = d.find(struct.pack('<I', LDR_W10), i)
        if i < 0: break
        a, b = word(d, i + 4), word(d, i + 8)
        if a in (CMP_W, CMP_X) and b in (BGE, BHS):
            n += 1
            if b == BGE: struct.pack_into('<I', d, i + 8, BHS); done += 1
            # rvmBoxLong: adds w8,w1,#0x80 ; b.mi ; adrp ; ldr x9 ; ldr w10  -> 64-bit add and compare
            if word(d, i - 16) in (ADDS_W, ADDS_X) and (word(d, i - 12) & 0xff00001f) == 0x54000004:
                if word(d, i - 16) == ADDS_W: struct.pack_into('<I', d, i - 16, ADDS_X); done += 1
                if a == CMP_W: struct.pack_into('<I', d, i + 4, CMP_X); done += 1
        i += 4
    if n != 4:
        print(f"MobiVM boxing fix: {path}: found {n} checks, not the 4 expected; left as it is"); return
    if done:
        open(path, 'wb').write(d)
        print(f"MobiVM boxing fix: {path.split('/lib/vm/')[-1]}: {done} instructions changed (numbers near Integer.MAX_VALUE box without a crash)")

for p in sys.argv[1:]: fix(p)
