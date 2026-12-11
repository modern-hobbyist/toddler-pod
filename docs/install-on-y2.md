# Putting Toddler Pod on your Innioasis Y2

**Install one 6 MB package with Innioasis Updater CE, the community's flashing tool.** No Terminal, and your music stays where it is.

- **Time:** about 10 minutes.
- **You need:** a computer, a USB-C cable that carries data (not a charge-only one), and a paper clip or pin in case the screen stays black.
- **Your Y2 must be on Innioasis Original Software.** If you installed Classy, Rockbox or anything else, go back to Original Software in Updater CE first.
- **Status:** early. Tested on one Y2 running Original Software 3.2.9, with Updater CE 2.5.6.5 on an Apple Silicon Mac, December 2026. Windows and Linux use the same package but haven't been tried.

> [!warning]
> This writes to the Y2's flash. Updater CE's "Original Software" restores the whole player, so the risk is low, but it's your player and your call.

## What the package changes

| Question | Answer |
|---|---|
| Is this a whole new firmware? | **No.** It writes only the 16 MB startup partition. The Innioasis system, music player, Bluetooth, settings and your music stay as they are |
| Why not just download the app? | The Y2 has Android's app installer, but nothing in the stock menus reaches it: the built-in File Manager ignores `.apk` files, and Android's own settings are hidden |
| What does it add? | USB debugging, and a startup step that installs Toddler Pod from the `ToddlerPod` folder and makes it the home screen. Also a small helper so parent mode can open the USB storage screen |
| Can I undo it? | **Yes.** Updater CE, Innioasis Y2, Original Software |
| Will an Innioasis update undo it? | **Yes.** Install the package again afterwards. Leaving Wi-Fi off avoids surprise updates |

## Install

1. **Get the two downloads** from the Toddler Pod releases page (link once the repo is public): `rom_y2.zip` and the `ToddlerPod` folder.
2. **Copy the `ToddlerPod` folder onto the Y2.** Plug it in, press OK on the "USB connected" screen to turn on USB storage, and drag the folder onto the drive that shows up (NO NAME). Put your music and audiobooks inside it now or later (layout in the [README](../README.md#putting-music-on-it)). Eject the drive, then press "Turn off USB storage".
3. **Install [Innioasis Updater CE](https://innioasis.app/)** (Mac: [DMG](https://github.com/y1-community/Innioasis-Updater/releases/latest/download/Innioasis.Updater.for.Mac.dmg)).
4. **In Updater CE:** set Device Model to **Innioasis Y2**, choose the **local package** option, and pick `rom_y2.zip`. Click Install.
5. **Power the Y2 off and plug it in only when Updater CE asks.** Leave it alone until it reports success.
6. **Unplug it and turn it on.** If the screen stays black, press the **reset button on the bottom** with the paper clip, then turn it on.
7. **Wait about a minute.** It starts on the stock home screen, then installs Toddler Pod and switches over by itself.

**Parent mode:** hold both volume buttons for 3 seconds. "USB storage (copy music)" in parent mode opens the USB screen for adding more music.

**Updating the app later:** replace `ToddlerPod/toddlerpod.apk` on the Y2 with the new one and restart it.

## Building the package yourself

```bash
python3 tools/y2/make_package.py <your Y2's stock boot partition .bin> out/
```

It writes `out/rom_y2.zip` and `out/ToddlerPod/toddlerpod.apk`. How to read the boot partition off your Y2 is in step 2 of the manual install below.

## Advanced: manual install with Terminal

The same changes by hand, with MTKClient and `adb`. Useful for developers, or if Updater CE won't take the package.

### 1. Install the tools

1. **Innioasis Updater CE**, the community's official flashing tool: [download the Mac DMG](https://github.com/y1-community/Innioasis-Updater/releases/latest/download/Innioasis.Updater.for.Mac.dmg) and drag it into Applications. You won't flash anything with it. It's here for **MTKClient**, the tool inside it that reads and writes the Y2's flash.
2. **adb**, to install the app: `brew install android-platform-tools`
3. **This repo**, for the patch tool and the app (the link goes here once the repo is public).

In Terminal, set a shortcut for MTKClient (paste all three lines):

```bash
MTKDIR="/Applications/Innioasis Updater.app/Contents/Resources/app/vendor/mtkclient"
MTKPY="/Applications/Innioasis Updater.app/Contents/Resources/python/bin/python3"
mtk() { (cd "$MTKDIR" && "$MTKPY" mtk.pyc "$@"); }
```

### 2. Save a copy of the startup partition

```bash
mtk ro 0x2900000 0x1000000 ~/y2-boot-original.bin
```

1. It says it's waiting for the device. **Turn the Y2 fully off.**
2. **Plug it into the Mac** while it's off, directly, not through a hub.
3. It reads 16 MB in a few seconds.

**Keep `~/y2-boot-original.bin` somewhere safe.** It's your undo.

### 3. Make the patched copy

```bash
python3 tools/y2/patch_boot.py ~/y2-boot-original.bin ~/y2-boot-adb.bin
```

It refuses if your firmware's settings differ from the tested version, or if the image is already patched.

### 4. Write it to the Y2

```bash
mtk wo 0x2900000 0x1000000 ~/y2-boot-adb.bin
```

Same as before: Y2 off, plug it in, wait for "Wrote ... to offset 0x2900000".

### 5. Reset and start it

**The Y2 stays black after MTKClient until you reset it.** That's normal, and it looks exactly like a dead player.

1. Unplug it.
2. **Press the reset button on the bottom** with the paper clip. Holding power is not enough.
3. Turn it on and wait for the home screen.
4. Plug it in. If the Mac asks to allow the accessory, click Allow.

Check it worked:

```bash
adb devices
```

You should see a line ending in `device`. If it says `offline`, `adbd` isn't running: start again from step 2.

### 6. Install Toddler Pod and make it the home screen

```bash
adb install -r build/toddlerpod.apk
adb shell pm disable com.innioasis.y2/com.innioasis.y1.activity.SplashActivity
adb shell pm disable com.innioasis.y2/com.innioasis.y1.activity.MainActivity
adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME
```

Lines two and three switch off the stock home screen and its main screen, so Toddler Pod comes back after unplugging, sleeping and restarting. (With only the first, the stock screen sometimes came back after a long sleep on the charger.) The stock app stays installed. To get it back:

```bash
adb shell pm enable com.innioasis.y2/com.innioasis.y1.activity.SplashActivity
adb shell pm enable com.innioasis.y2/com.innioasis.y1.activity.MainActivity
```

### 7. Add music and audiobooks

Plug the Y2 in and copy folders into `ToddlerPod/` on its storage. The folder layout is in the [README](../README.md#putting-music-on-it).

> [!note]
> File names with `?`, `"`, `:` or `*` won't copy to the Y2. Rename them first.

**Parent mode:** hold both volume buttons for 3 seconds.

### Undo the manual install

```bash
adb shell pm enable com.innioasis.y2/com.innioasis.y1.activity.SplashActivity
adb shell pm enable com.innioasis.y2/com.innioasis.y1.activity.MainActivity
mtk wo 0x2900000 0x1000000 ~/y2-boot-original.bin
```

Then reset with the pin as in step 5. If anything goes wrong, Innioasis Updater CE, then Device Model "Innioasis Y2", then "Original Software", reinstalls the whole stock system.

## Credits

- [Innioasis Updater CE](https://innioasis.app/) and the y1-community, for the flashing tool and the Y2 engineering ROM that `adbd` comes from.
- [MTKClient](https://github.com/bkerler/mtkclient) by Bjoern Kerler.
