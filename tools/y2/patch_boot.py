#!/usr/bin/env python3
"""Turn on USB debugging (adb) in an Innioasis Y2 boot partition image.

    python3 tools/y2/patch_boot.py boot-original.bin boot-adb.bin

The stock Y2 firmware has adb switched off and ships without /sbin/adbd. This adds both, and
changes nothing else: same kernel, same files, same owners and permissions.

  default.prop  ro.debuggable=1, ro.adb.secure=0 (no "allow this computer" prompt; the Y2
                can't show it), persist.sys.usb.config=mass_storage,adb
  init.usb.rc   re-applies the USB config at every boot, in case a saved setting says otherwise
  sbin/toddlerpod-setup.sh  run once per boot: installs ToddlerPod/toddlerpod.apk from the player's
                storage when it changes, and makes Toddler Pod the home screen (tools/y2/toddlerpod-setup.sh)
  sbin/toddlerpod-helper.sh  runs from boot to shutdown: opens the "USB connected" screen when
                Toddler Pod asks (ordinary apps may not open it) (tools/y2/toddlerpod-helper.sh)
  sbin/adbd     from the Y2 engineering ROM (github.com/y1-community/y2-ata-rom, release y2-ata),
                a static ARM build of AOSP 4.4 adbd (Apache 2.0). Copy: tools/y2/adbd

Input and output are the full 16 MB boot partition (offset 0x2900000 on the Y2's flash).
Verified on one Y2 with Original Software 3.2.9, 2026-12-09.
"""
import gzip
import hashlib
import os
import struct
import sys

HERE = os.path.dirname(os.path.abspath(__file__))


def main(src_path, out_path):
    src = open(src_path, 'rb').read()
    if src[:8] != b'ANDROID!':
        sys.exit(f'{src_path}: not an Android boot image (no ANDROID! header)')
    hdr = src[:2048]
    ks, ka, rs, ra, ss, sa, ta, ps = struct.unpack('<8I', hdr[8:40])
    pg = lambda n: (n + ps - 1) // ps * ps
    kernel = src[ps:ps + ks]
    r0 = ps + pg(ks)
    rd = src[r0:r0 + rs]
    if rd[:4] != b'\x88\x16\x88\x58':
        sys.exit('ramdisk has no MediaTek header; not a Y2 boot image?')
    mtk, cpio = rd[:512], gzip.decompress(rd[512:])

    ents, i = [], 0
    while True:
        h = cpio[i:i + 110]
        assert h[:6] == b'070701', 'not a newc cpio ramdisk'
        f = [int(h[6 + 8 * k:14 + 8 * k], 16) for k in range(13)]
        ns, fs = f[11], f[6]
        name = cpio[i + 110:i + 110 + ns - 1]
        j = (i + 110 + ns + 3) & ~3
        ents.append([f, name, cpio[j:j + fs]])
        i = (j + fs + 3) & ~3
        if name == b'TRAILER!!!':
            break
    names = [e[1] for e in ents]
    if b'sbin/adbd' in names:
        sys.exit('this boot image already has sbin/adbd; already patched?')

    def edit(name, fn):
        for e in ents:
            if e[1] == name:
                e[2] = fn(e[2])
                return
        sys.exit(f'{name.decode()} missing from the ramdisk')

    def props(d):
        for a, b in [(b'ro.debuggable=0', b'ro.debuggable=1'), (b'ro.adb.secure=1', b'ro.adb.secure=0'),
                     (b'persist.sys.usb.config=mass_storage\n', b'persist.sys.usb.config=mass_storage,adb\n')]:
            if d.count(a) != 1:
                sys.exit(f'default.prop: expected one "{a.decode().strip()}"; firmware differs from the tested one')
            d = d.replace(a, b)
        return d

    edit(b'default.prop', props)
    edit(b'init.usb.rc', lambda d: d + b'\n# Toddler Pod: keep USB debugging on even if a saved setting says otherwise\n'
                                       b'on boot\n    setprop persist.sys.usb.config mass_storage,adb\n'
                                       b'\n# Toddler Pod: install the app from storage and make it the home screen\n'
                                       b'service tpsetup /system/bin/sh /sbin/toddlerpod-setup.sh\n'
                                       b'    class main\n    user root\n    group root\n    oneshot\n    disabled\n'
                                       b'\nservice tphelper /system/bin/sh /sbin/toddlerpod-helper.sh\n'
                                       b'    class main\n    user root\n    group root\n    disabled\n'
                                       b'\non property:sys.boot_completed=1\n    start tpsetup\n    start tphelper\n')
    ref = next(e for e in ents if e[1] == b'sbin/healthd')
    f = list(ref[0])
    f[0] = max(e[0][0] for e in ents) + 1  # new inode
    f[1] = 0o100750                        # rwxr-x---, root:root like the other sbin tools
    ents.insert(len(ents) - 1, [f, b'sbin/adbd', open(os.path.join(HERE, 'adbd'), 'rb').read()])
    g = list(f)
    g[0] = f[0] + 1
    ents.insert(len(ents) - 1, [g, b'sbin/toddlerpod-setup.sh', open(os.path.join(HERE, 'toddlerpod-setup.sh'), 'rb').read()])
    k = list(f)
    k[0] = f[0] + 2
    ents.insert(len(ents) - 1, [k, b'sbin/toddlerpod-helper.sh', open(os.path.join(HERE, 'toddlerpod-helper.sh'), 'rb').read()])

    out = b''
    for f, name, data in ents:
        f[6], f[11] = len(data), len(name) + 1
        b = b'070701' + b''.join(b'%08x' % v for v in f) + name + b'\0'
        b += b'\0' * (-len(b) % 4) + data
        b += b'\0' * (-len(b) % 4)
        out += b
    out += b'\0' * (-len(out) % 512)
    gz = gzip.compress(out, 9, mtime=0)
    newrd = mtk[:4] + struct.pack('<I', len(gz)) + mtk[8:] + gz

    sha = hashlib.sha1()
    for blob in (kernel, newrd, b''):
        sha.update(blob)
        sha.update(struct.pack('<I', len(blob)))
    nh = bytearray(hdr)
    nh[16:20] = struct.pack('<I', len(newrd))
    nh[576:608] = sha.digest() + b'\0' * 12
    img = bytes(nh) + b'\0' * (ps - len(nh)) + kernel + b'\0' * (pg(ks) - ks) + newrd + b'\0' * (pg(len(newrd)) - len(newrd))
    if len(img) > len(src):
        sys.exit('patched image is bigger than the partition')
    img += b'\0' * (len(src) - len(img))
    open(out_path, 'wb').write(img)
    print(f'wrote {out_path}: ramdisk {rs} -> {len(newrd)} bytes, kernel unchanged')


if __name__ == '__main__':
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2])
