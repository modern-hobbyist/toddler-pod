<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/images/logo-dark.svg">
    <img src="docs/images/logo.svg" alt="Toddler Pod" width="420">
  </picture>
</p>

<p align="center"><b>A toddler-proof music and audiobook player, built on a $66 click-wheel MP3 player.</b><br>
Big covers, nothing to read, no menus, no subscription. Your files, on her player.</p>

<p align="center"><img src="docs/images/ui.gif" alt="Spinning through covers, picking a song, opening an audiobook" width="476"></p>

| Spin to pick | Albums: the wheel highlights a song, center plays it | Audiobooks resume where she left off | Parent mode, behind a 3-second button hold |
|---|---|---|---|
| ![Cover carousel](docs/images/screen-home.png) | ![Picking a song](docs/images/screen-album-pick.png) | ![Audiobook playing](docs/images/screen-book.png) | ![Parent mode](docs/images/screen-parent.png) |

<sub>Screenshots use the made-up sample library (`tools/make-sample-library.py`).</sub>

## Designed for a 3-year-old

Every choice is matched to what toddlers can do yet, with the research behind it in [docs/design-for-toddlers.md](docs/design-for-toddlers.md).

| At this age she... | So Toddler Pod... |
|---|---|
| Can't read | Uses covers as the only navigation. Titles are small and faint, for grown-ups |
| Can't coordinate two things at once (under 5) | Needs only a wheel and one big button. Parent mode sits behind holding two buttons for 3 seconds, which she can't do |
| Learns new controls from watching you, not from on-screen hints (under 3) | Has no hints. Show her once |
| Likes lots of choices (toddlers don't get overloaded, per the research) | Puts the whole library in one endless row, favorites first |
| Wants the same story again and again | Resumes everything where she left off. Repetition is how 3-year-olds learn words |
| Turns everything up | Caps the volume where only a grown-up can change it |

## What's here

| Part | What it is | Start here |
|---|---|---|
| **The app** | A home screen for the Innioasis Y2 (and Y1) that a 3-year-old can run. Hard volume cap, audiobook chapters and resume, favorites and hiding in parent mode | [Install on a Y2](docs/install-on-y2.md): one package in Innioasis Updater CE |
| **The card box** | A 3D-printed NFC box. Slide a card in and the Y2 plays it; pull it out and it pauses. Like a Yoto, with your own files | [Hardware](hardware/nfc-box/README.md), [firmware](firmware/toddlerpod-box/README.md) |
| **Test tools** | A Mac stand-in for the card box over Bluetooth | `tools/fakebox/box.sh` |
| **Logo and icons** | The bear-eared click-wheel logo, as SVG and transparent PNGs (logo for light and dark backgrounds, square icon from 16 to 1024 px) | [docs/images](docs/images), [PNGs](docs/images/png) |

## Controls

| Wheel/button | Home (cover row) | Playing |
|---|---|---|
| Turn wheel | Previous/next cover (wraps around) | Highlight a song or story; center plays it, or it slides back after 3 s. Single-file books: volume |
| Center | Play this one | Play the highlighted song, else pause/play |
| Next/previous | Previous/next cover | Next/previous song or story |
| Menu/back | (nothing) | Back to the cover row |
| Hold both volume buttons 3 s | Parent mode (a ring fills while held). Works on the Y2; the emulator's Android swallows this combo | same |
| Hold Volume Up, press Back twice | Parent mode, the other way in (works on the emulator) | same |

Parent mode is an iPod-style list: wheel moves, center picks, Back goes up a level. It has Favorites (shown first in the carousel, reorderable), Hidden, Max volume, Display timeout, Wheel click, Sleep timer, Background, Rescan, Android Settings, and other home screens.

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
