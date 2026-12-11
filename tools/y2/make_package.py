#!/usr/bin/env python3
"""Build the Toddler Pod firmware package for Innioasis Updater CE ("local package" install).

    python3 tools/y2/make_package.py <stock boot partition .bin> <out dir>

Writes <out dir>/rom_y2.zip. It flashes ONLY the boot partition: the scatter file switches every
other partition off, so the stock system, music player, settings and music stay as they are.
MBR and EBR1 are in the zip (not written) so Updater CE can check the player has the stock layout.

Also writes <out dir>/ToddlerPod/ with the app, for the user to copy onto the player.
"""
import os
import re
import shutil
import subprocess
import sys
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(os.path.dirname(HERE))

# Stock Y2 layout (Innioasis Original Software, MT6582), as in the y2-ata engineering ROM's scatter.
# On the flash, user-area offset = linear - 0x880000 (boot: 0x2900000).
PARTS = [  # name, file, write?, type, linear, physical, size, region, operation
    ('PRELOADER', 'NONE', False, 'SV5_BL_BIN', 0x0, 0x0, 0x1400000, 'EMMC_BOOT_1', 'BOOTLOADERS'),
    ('MBR', 'MBR', False, 'NORMAL_ROM', 0x1400000, 0x0, 0x80000, 'EMMC_USER', 'UPDATE'),
    ('EBR1', 'EBR1', False, 'NORMAL_ROM', 0x1480000, 0x80000, 0x80000, 'EMMC_USER', 'UPDATE'),
    ('PRO_INFO', 'NONE', False, 'NONE', 0x1500000, 0x100000, 0x300000, 'EMMC_USER', 'PROTECTED'),
    ('NVRAM', 'NONE', False, 'NONE', 0x1800000, 0x400000, 0x500000, 'EMMC_USER', 'BINREGION'),
    ('PROTECT_F', 'NONE', False, 'NONE', 0x1d00000, 0x900000, 0xa00000, 'EMMC_USER', 'PROTECTED'),
    ('PROTECT_S', 'NONE', False, 'NONE', 0x2700000, 0x1300000, 0xa00000, 'EMMC_USER', 'PROTECTED'),
    ('SECCFG', 'NONE', False, 'NONE', 0x3100000, 0x1d00000, 0x20000, 'EMMC_USER', 'INVISIBLE'),
    ('UBOOT', 'NONE', False, 'NORMAL_ROM', 0x3120000, 0x1d20000, 0x60000, 'EMMC_USER', 'UPDATE'),
    ('BOOTIMG', 'boot.img', True, 'NORMAL_ROM', 0x3180000, 0x1d80000, 0x1000000, 'EMMC_USER', 'UPDATE'),
    ('RECOVERY', 'NONE', False, 'NORMAL_ROM', 0x4180000, 0x2d80000, 0x1000000, 'EMMC_USER', 'UPDATE'),
    ('SEC_RO', 'NONE', False, 'YAFFS_IMG', 0x5180000, 0x3d80000, 0x600000, 'EMMC_USER', 'UPDATE'),
    ('MISC', 'NONE', False, 'NONE', 0x5780000, 0x4380000, 0x80000, 'EMMC_USER', 'INVISIBLE'),
    ('LOGO', 'NONE', False, 'NORMAL_ROM', 0x5800000, 0x4400000, 0x300000, 'EMMC_USER', 'UPDATE'),
    ('EXPDB', 'NONE', False, 'NONE', 0x5b00000, 0x4700000, 0xa00000, 'EMMC_USER', 'INVISIBLE'),
    ('ANDROID', 'NONE', False, 'YAFFS_IMG', 0x6500000, 0x5100000, 0x33400000, 'EMMC_USER', 'UPDATE'),
    ('CACHE', 'NONE', False, 'YAFFS_IMG', 0x39900000, 0x38500000, 0x7e00000, 'EMMC_USER', 'UPDATE'),
    ('USRDATA', 'NONE', False, 'YAFFS_IMG', 0x41700000, 0x40300000, 0x32000000, 'EMMC_USER', 'UPDATE'),
    ('BMTPOOL', 'NONE', False, 'NONE', 0xFFFF00a8, 0xffff00a8, 0x1500000, 'EMMC_USER', 'RESERVED'),
]

HEADER = """############################################################################################################
#
#  General Setting
#
############################################################################################################
- general: MTK_PLATFORM_CFG
  info:
    - config_version: V1.1.1
      platform: MT6582
      project: eastaeon82_wet_kk
      storage: EMMC
      boot_channel: MSDC_0
      block_size: 0x20000
############################################################################################################
#
#  Layout Setting: Toddler Pod package. Only BOOTIMG is written.
#
############################################################################################################
"""


def scatter():
    out = HEADER
    for i, (name, fn, dl, typ, lin, phys, size, region, op) in enumerate(PARTS):
        out += (f"- partition_index: SYS{i}\n  partition_name: {name}\n  file_name: {fn}\n"
                f"  is_download: {'true' if dl else 'false'}\n  type: {typ}\n"
                f"  linear_start_addr: 0x{lin:x}\n  physical_start_addr: 0x{phys:x}\n  partition_size: 0x{size:x}\n"
                f"  region: {region}\n  storage: HW_STORAGE_EMMC\n  boundary_check: true\n  is_reserved: false\n"
                f"  operation_type: {op}\n  reserve: 0x00\n\n")
    return out


def main(stock_boot, out_dir):
    os.makedirs(out_dir, exist_ok=True)
    stage = os.path.join(out_dir, 'stage')
    os.makedirs(stage, exist_ok=True)
    full = os.path.join(stage, 'boot-full.bin')
    subprocess.run([sys.executable, os.path.join(HERE, 'patch_boot.py'), stock_boot, full], check=True)
    img = open(full, 'rb').read()
    end = len(img.rstrip(b'\0'))
    end = (end + 2047) // 2048 * 2048
    open(os.path.join(stage, 'boot.img'), 'wb').write(img[:end])
    os.remove(full)
    shutil.copy(os.path.join(HERE, 'stock-MBR'), os.path.join(stage, 'MBR'))
    shutil.copy(os.path.join(HERE, 'stock-EBR1'), os.path.join(stage, 'EBR1'))
    open(os.path.join(stage, 'MT6582_Android_scatter.txt'), 'w').write(scatter())
    open(os.path.join(stage, 'README.txt'), 'w').write(
        "Toddler Pod for the Innioasis Y2.\n"
        "Install with Innioasis Updater CE: Device Model Innioasis Y2, choose this rom_y2.zip as a local package.\n"
        "Writes only the boot partition. Needs the Y2 on Innioasis Original Software first.\n"
        "Undo: Updater CE > Original Software.\n")
    zpath = os.path.join(out_dir, 'rom_y2.zip')
    with zipfile.ZipFile(zpath, 'w', zipfile.ZIP_DEFLATED) as z:
        for n in sorted(os.listdir(stage)):
            z.write(os.path.join(stage, n), n)
    shutil.rmtree(stage)

    tp = os.path.join(out_dir, 'ToddlerPod')
    os.makedirs(tp, exist_ok=True)
    shutil.copy(os.path.join(REPO, 'build', 'toddlerpod.apk'), os.path.join(tp, 'toddlerpod.apk'))
    print(f'wrote {zpath} and {tp}/toddlerpod.apk')


if __name__ == '__main__':
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2])
