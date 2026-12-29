#!/usr/bin/env python3
"""Fixes how MobiVM passes arguments on the stack when it calls a Java method from C (librobovm-core.a, arm64 and the
Apple-chip Simulator): reflection (Method.invoke, Constructor.newInstance) and JNI's Call...Method calls from native code.

Apple's arm64 calling convention gives each argument past the eighth integer one a stack slot of its own size, at its
own alignment: a boolean or byte takes 1 byte, a char or short 2, an int 4, a long or reference 8. MobiVM's setArgs
(vm/core/src/method.c) gives booleans, bytes, chars and shorts 4 bytes each and doesn't align ints, so every argument
after one of them is read from the wrong place. Kotlin's constructors with default values have this shape (their bit
mask of unset arguments comes last): Antimine's ACRA set-up got its mask from the wrong bytes and stopped with "Parameter
specified as non-null is null" (Dec 29).

The integer path of setArgs is rewritten in place: every integer kind goes through one path that knows its size (in
w11, as size - 1), aligns the stack offset to it and stores the value there; floats and doubles are left as they are.
Only the exact instructions expected are changed; run again, it changes nothing. Intel Simulator builds pass every stack
argument in 8 bytes, as MobiVM does there, so they are left alone.
"""
import struct, sys

# _setArgs from its 0x164th byte to 0x214 (MobiVM 2.3.24, arm64 and arm64-simulator are the same)
ANCHOR = bytes.fromhex(
    "890a80b93f1d0071ac0000542a0500118a0a00b9a87a29f826000014899e80b9291d009129f17d928a5240f9486929f8282100111e000014"
    "17050011087d7d93686ae8380d0000141705001160da68fc885280b91f1d00710c05005409050011895200b9c07a28fc1200001417050011"
    "087d7d93686ae878890a80b93f1d0071cc0000542a0500118a0a00b929f17dd3a86a29b807000014895240f98a9e80b928692ab8889e40b9"
    "08110011889e00b9")
A0 = 0x164   # the anchor's place in _setArgs
NOP = 0xd503201f
PATCH = {   # offset in _setArgs: (old word, new word)
    0x0f8: (0x14000039, 0x1400003d),   # int: b fb4 -> b (size 4)
    0x128: (0x1400002d, 0x1400002f),   # boolean: b fb4 -> b (size 1)
    0x1a8: (0x1400000d, 0x1400000f),   # byte: b fb4 -> b (size 1)
    # long and reference (falls in from their load): size 8, then the shared path
    0x164: (None, 0x528000eb),   # mov w11, #7
    0x168: (None, 0xb9800a89),   # ldrsw x9, [x20, #8]          integer registers used so far
    0x16c: (None, 0x71001d3f),   # cmp w9, #7
    0x170: (None, 0x5400042c),   # b.gt stack
    0x174: (None, 0x1100052a),   # add w10, w9, #1
    0x178: (None, 0xb9000a8a),   # str w10, [x20, #8]
    0x17c: (None, 0xf8297aa8),   # str x8, [x21, x9, lsl #3]    into its register
    0x180: (None, 0x14000025),   # b next
    0x184: (None, NOP), 0x188: (None, NOP), 0x18c: (None, NOP), 0x190: (None, NOP), 0x194: (None, NOP), 0x198: (None, NOP),
    0x1dc: (None, 0x5280002b),   # char, short (short falls in): mov w11, #1
    0x1e0: (None, 0x17ffffe2),   # b shared
    0x1e4: (None, 0x5280000b),   # boolean, byte: mov w11, #0
    0x1e8: (None, 0x17ffffe0),   # b shared
    0x1ec: (None, 0x5280006b),   # int: mov w11, #3
    0x1f0: (None, 0x17ffffde),   # b shared
    0x1f4: (None, 0xf9405289),   # stack: ldr x9, [x20, #0xa0]
    0x1f8: (None, 0xb9809e8a),   # ldrsw x10, [x20, #0x9c]
    0x1fc: (None, 0x0b0b014a),   # add w10, w10, w11
    0x200: (None, 0x0a2b014a),   # bic w10, w10, w11             aligned to the argument's size
    0x204: (None, 0xf82ac928),   # str x8, [x9, w10, sxtw]
    0x208: (None, 0x0b0b0148),   # add w8, w10, w11
    0x20c: (None, 0x11000508),   # add w8, w8, #1                 (0x210 stores the new offset, as before)
}


def word(d, i): return struct.unpack_from('<I', d, i)[0]


def fix(path):
    if '/x86_64' in path: return
    d = bytearray(open(path, 'rb').read()); name = path.split('/lib/vm/')[-1]
    n = d.count(ANCHOR)
    if n == 0:
        S = None   # already done? look for the patched words instead
        i = d.find(struct.pack('<IIII', 0x528000eb, 0xb9800a89, 0x71001d3f, 0x5400042c))
        if i >= 0 and all(word(d, i - A0 + o) == w for o, (_, w) in PATCH.items()): return
        print(f"MobiVM argument fix: {name}: setArgs not found as expected; left as it is"); return
    if n != 1: print(f"MobiVM argument fix: {name}: setArgs found {n} times; left as it is"); return
    S = d.find(ANCHOR) - A0
    for o, (old, _) in PATCH.items():
        if old is not None and word(d, S + o) != old:
            print(f"MobiVM argument fix: {name}: unexpected instruction at setArgs+{o:#x}; left as it is"); return
    for o, (_, new) in PATCH.items(): struct.pack_into('<I', d, S + o, new)
    open(path, 'wb').write(d)
    print(f"MobiVM argument fix: {name}: {len(PATCH)} instructions changed (booleans, bytes, chars and shorts take their own size on the stack)")


for p in sys.argv[1:]: fix(p)
