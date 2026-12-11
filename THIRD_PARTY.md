# Third-party files

Everything in this repo is MIT licensed (see [LICENSE](LICENSE)) except these files, which keep their own terms.

| File | What it is | Source | License |
|---|---|---|---|
| `tools/y2/adbd` | Android's USB debugging program, a static ARM build of AOSP 4.4 `adbd` | `boot.img` of the Y2 engineering ROM, [y1-community/y2-ata-rom](https://github.com/y1-community/y2-ata-rom), release `y2-ata` | Apache 2.0 (Android Open Source Project) |
| `tools/y2/stock-MBR`, `tools/y2/stock-EBR1` | The stock Y2 partition tables (512 bytes each), so Updater CE can check a player's layout before flashing | Read from a Y2 running Innioasis Original Software 3.2.9 | Partition layout data |
| `hardware/*/work/feather-v2-adafruit.stl`, `hardware/*/video/blender/meshes/feather.stl` | Adafruit ESP32 Feather V2 model | [adafruit/Adafruit_CAD_Parts](https://github.com/adafruit/Adafruit_CAD_Parts/tree/main/5400%20ESP32%20Feather%20V2) | MIT (Adafruit) |
| `docs/images/logo*.svg` lettering | Letter outlines from the Nunito typeface | [googlefonts/nunito](https://github.com/googlefonts/nunito) | SIL Open Font License 1.1 |

The firmware package built by `tools/y2/make_package.py` contains the Y2's own boot partition (Linux kernel and Innioasis startup files) with the changes described in [docs/install-on-y2.md](docs/install-on-y2.md). It is not stored in this repo.

Not affiliated with Innioasis. "iPod" is a trademark of Apple Inc.; this project is not affiliated with Apple.
