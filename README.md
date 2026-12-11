# Toddler Pod

A home-screen app for the Innioasis Y1/Y2 that a 3-year-old can run: a row of big covers, the wheel slides it, the center button plays. No text, no menus, a hard volume cap, and audiobooks resume where she left off.

Install on a Y2: [docs/install-on-y2.md](docs/install-on-y2.md). NFC card box: [hardware/nfc-box](hardware/nfc-box/README.md).

## Controls

| Wheel/button | Home (cover row) | Playing |
|---|---|---|
| Turn wheel | Previous/next cover (wraps around) | Highlight a song or story; center plays it, or it slides back after 3 s. Single-file books: volume |
| Center | Play this one | Play the highlighted song, else pause/play |
| Next/previous | Previous/next cover | Next/previous song or story |
| Menu/back | (nothing) | Back to the cover row |
| Hold both volume buttons 3 s | Parent mode (a ring fills while held). Works on the Y2; the emulator's Android swallows this combo | same |
| Hold Volume Up, press Back twice | Parent mode, the other way in (works on the emulator) | same |

Parent mode is an iPod-style list: wheel moves, center picks, Back goes up a level. It has Favorites (shown first in the carousel, reorderable), Hidden, Max volume, Display timeout, Sleep timer, Background, Rescan, Android Settings, and other home screens.

Emulator keys: arrows = wheel, Enter = center, Esc = back, Space = play/pause, Page Up/Down or P/N = previous/next, M = parent mode. Mouse: drag = wheel, click = center, drag down = back, click the left/right edge while playing = previous/next.

## Putting music on it

One folder per item under `ToddlerPod/` on the player's storage or microSD card:

```
ToddlerPod/
  01 Frozen/              sorted by folder name
    cover.jpg             what she sees (or embedded art from the first track)
    01 Let It Go.mp3      tracks play in file-name order
  02 Gruffalo.book/       ".book" = audiobook: skip buttons ignored
  Backgrounds/            optional .jpg/.png pictures for the Background setting
```

## Build and run

Needs `brew install openjdk@17` and `brew install --cask android-commandlinetools` with `platforms;android-34` and `build-tools;34.0.0`.

```
./build.sh                                  # build/toddlerpod.apk
python3 tools/make-sample-library.py        # placeholder covers + tones
adb install -r -g build/toddlerpod.apk
adb push sample-library/ToddlerPod /sdcard/
```

Emulator: AVD `toddlerpod` (API 30 arm64, 480x360, density 240).

Click wheel for the emulator: `python3 tools/wheel/server.py`, then open http://127.0.0.1:8737. It mirrors the screen live (needs ffmpeg) with a Y2-style wheel and side volume buttons under it. Drag around the wheel or scroll over it to turn it; buttons can be held; shift-click a volume button to latch it.

## Settings in code

- Volume cap: parent mode, Max volume (default 60% of the device maximum, `Prefs.DEFAULT_VOLUME_CAP`).
- Display timeout writes the system setting. The Y2 grants that at install; on the emulator run `adb shell appops set app.toddlerpod WRITE_SETTINGS allow` once.
- Wheel key codes: `KeyMap.java`. **Unverified on hardware.** Run `adb logcat -s ToddlerPodKeys` on the real device, turn the wheel and press each button, then fix that file.
