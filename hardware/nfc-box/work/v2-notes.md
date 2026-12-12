# NFC box V2: notes for the animation session

Kif, 2026-12-04. Full detail: [README](../README.md), design note in the vault (`03-Projects/3d-printing/designs/2026-12-04-toddler-nfc-box.md`).

## What changed for the animations

| Item | V1 | V2 |
|---|---|---|
| Outer size | 120 mm round, 47.3 tall | 101.7 x 75.0 x 47.3 mm, 14 mm corners in plan |
| Frame | Origin on the slot centre, Z up, z 0 = table | Same |
| Base | Twist-lock bayonet, 30° twist, 1 screw | Inset plate, **straight up into the rebate, no twist**, 2 M3 screws at (+44.5, +11) and (-44.5, -11), driven up from below |
| Feather | Pressed straight up onto 4 pins | **Tilted 4.5° (far end down) about (49.4, -16.016, 36.3), slid +X about 3 mm into the wall pocket, then swung up to level onto 2 pins.** `FEATHER_T` (final position) is unchanged |
| Battery plug | Plugged last | Plugged last, from the front, into the Feather's side-entry JST |
| Card, switch, PN532, battery, light ring | | Unchanged positions |
| Battery, switch (2026-12-12) | | Proxies now Charlie's measured parts: battery 54 x 34.34 x 10.38 at y 24, switch body 10.5 x 6.44 x 20 (housing 1 mm longer), plus battery extension proxies `batt_lead_tube`, `ext_tube`, `ext_connector`, `ext_coil_zone`. `video/blender/meshes/battery.stl` and `switch.stl` are the old sizes: re-run `export_meshes.py`. See [2026-12-12-fit-fixes.md](2026-12-12-fit-fixes.md) |

## parts.py

- Same API: `load('shell.stl' | 'ring.stl' | 'base.stl' | 'card.stl' | 'feather-v2-adafruit.stl')`, `card_seated_T(lift)`, `proxies()`, `FEATHER_T`.
- `proxies()` keys: as before (`pn532_pcb`, `pn532_parts`, `switch`, `lever_seated`, `lever_free`, `battery`, `usb_plug`, `feather`) plus new `usb_plug_shell`, `jst_plug`, `jst_wire_bend`.
- `usb_plug` moved: the overmold now starts on the flat wall at x 50.86, centred y -16.016, z 38.725 (V1 used z 38.23, which included the receptacle's legs).
- New optional env var `NFC_WORK` points `load()` at another folder for shell/ring/base only. Unset, it reads `work/` as before.

## Results

- **USB-C receptacle face to outer face:** 0.255 mm behind (receptacle face x 50.595, wall face x 50.85).
- **Opening as built:** 9.54 x 3.86 mm, corner radius 1.56 mm, through a 1.15 mm skin; 0.6 mm 45° bevel, 10.72 x 5.04 mm measured at the face.
- **Gap round the receptacle:** 0.30 mm minimum, by section at x 49.8, 50.0 and 50.2 (0.30 per side in Y, 0.325 top and bottom against Adafruit's 3.21 mm part).
- **check.py (on the SolidCraft STLs):** zero clash for every bought-part proxy and every Feather component; switch crush ribs 1.2 mm³ as intended; card clear at all 8 depths and stops on its seat; base clear in place and straight in, stopped by the ledge; Feather fitting path clear at all 9 steps; difference from the reference geometry 15.5 / 0.4 / 37.8 mm³ (shell / ring / base).
- **Fixed a V1 clash:** the switch housing overlapped the Feather's board edge by 0.2 mm. V1's check hid it inside a bounding box.

## Not verified

- Nothing printed or fitted. The Feather path and the receptacle gap are against Adafruit's model only.
- JST plug length is from JST's drawing.
- `cad_check_fit` refused to run (its output folder is not allowed for this server); manifold3d checks cover the same fit.
- V2 CAD is `cad/nfc-box-v2.sc`. V1 lives in `../nfc-box-v1/` (restored 2026-12-05). The SolidCraft app may still have the old `cad/nfc-box.sc` path open; if it saves, it only recreates that stale V1 path, it cannot touch V2.
