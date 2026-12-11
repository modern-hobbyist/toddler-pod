# Toddler Pod NFC card box

> **Version 1**, the round puck as printed 2026-12-04. Kept as its own version. V2 (rounded square, flush USB-C) is in [../nfc-box](../nfc-box/README.md).

A 120 mm round puck with a card slot on top. Push a printed card in, a lever microswitch at the slot end wakes the ESP32, the PN532 reads the sealed NTAG215 through a 1.2 mm wall, and the box tells Toddler Pod what to play. Pull the card out and the switch opens again.

- **Status (2026-12-04):** modeled and checked by geometry only. Nothing printed, nothing wired.
- **Change on 2026-12-04 (Charlie):** no power switch. The box relies on deep sleep and the card switch.

> [!important]
> Print one card and the shell first, and test the card fit and the switch before printing a batch of cards.

## Files

| What | Path |
|---|---|
| Editable SolidCraft design (all four bodies, 73 named features, every sketch at dof 0) | [cad/nfc-box.sc](cad/nfc-box.sc) |
| STEP, whole assembly in use position | [export/nfc-box.step](export/nfc-box.step) |
| STEP, card only | [export/nfc-card.step](export/nfc-card.step) |
| Print-ready 3MF: shell, light ring, base on one plate, two filaments, prime tower set | [export/nfc-box.3mf](export/nfc-box.3mf) |
| Print-ready 3MF: one card | [export/nfc-card.3mf](export/nfc-card.3mf) |
| STLs in print orientation | [export/stl/](export/stl/) |
| Renders | [renders/](renders/) |
| Check results (clashes, fits, distances) | [work/check.json](work/check.json) |
| Scripts: reference geometry, part proxies, checks, renders, 3MF builder | [scripts/](scripts/) |

## Parts list

| Part | Pick | Buy | Key numbers used, with source |
|---|---|---|---|
| Card switch | **Omron SS-5GL** (hinge lever, SPDT, solder tabs). SS-5GL-F (0.16 N) has the same body and lever and also fits | [DigiKey SS-5GL](https://www.digikey.com/en/products/detail/aratas-formerly-omron-components/SS-5GL/272367) | Body 19.8 x 10.2 x 6.4, holes 2.35 at 9.5 pitch, OF max 0.49 N, OT min 1.2 mm, MD max 0.8 mm, FP max 13.6, OP 8.8 ± 0.8 mm from the hole centerline ([Omron SS datasheet](https://omronfs.omron.com/en_US/ecb/products/pdf/en-ss.pdf), pages 4 and 5) |
| Controller | Adafruit ESP32 Feather V2 | [Adafruit 5400](https://www.adafruit.com/product/5400) | 52.3 x 22.8 x 7.2 mm (product page); holes 2.5 mm at (2.54, 2.54), (2.54, 20.32), (48.26, 2.54), (48.26, 20.32), USB-C and NeoPixel positions measured from [Adafruit's own CAD model](https://github.com/adafruit/Adafruit_CAD_Parts/tree/main/5400%20ESP32%20Feather%20V2) |
| NFC reader | Red "PN532 NFC RFID Module V3" (Elechouse design) | [Amazon search](https://www.amazon.com/s?k=PN532+NFC+RFID+Module+V3) (no single listing checked) | 42.7 x 40.4 mm, antenna loop around the board edge ([Elechouse V3 manual](https://components101.com/sites/default/files/component_datasheet/PN532%20NFC%20RFID%20Module%20Datasheet.pdf)). PCB thickness 1.6 mm assumed |
| Battery | Adafruit 3.7 V 2000 mAh LiPo, JST-PH | [Adafruit 2011](https://www.adafruit.com/product/2011) | 60 x 36 x 7 mm (product page). Lead length not published |
| Tags | 25 mm round NTAG215 stickers, Tvnbyrds 30-pack (confirmed by Charlie) | Already bought | Pocket allows up to 0.6 mm thick. Reference sticker: GoToTags 25 mm, 0.35 mm ([GoToTags](https://store.gototags.com/nfc-sticker-ntag215-25-mm-circle/)) |
| Lock screw | One M3 x 8 to M3 x 10 pan or button head, self-taps into PLA | Any | |
| Switch pin | 13 mm piece of 1.75 mm filament | Your spool | |
| Feet | Four 1/2 in (12.7 mm) round rubber bumpers | Any | Recesses are 13.5 mm across, 1.0 mm deep |

No power switch (Charlie, 2026-12-04). Hookup wire, solder, heat-shrink.

## How it fits together

| Interface | Function | Design | Checked |
|---|---|---|---|
| Card in slot | Slides, then seats without rattle | Slot 3.8 x 57.4 mm for a 3.0 x 56 mm card (0.4 mm per side across, 0.7 mm per side along). 2 mm 45° lead-in at the mouth. The card's 3 mm 45° bottom corners sit on matching 45° slopes at both slot ends, so it centers itself and stops at a fixed depth | No overlap at any depth from seated to 40 mm up; 0.3 mm lower it overlaps the slopes, so it really bottoms on them. Card stands 24 mm proud |
| Crumbs | Fall through | Below the seat the slot is open, 48 mm long, and a 54 x 5.2 mm slot in the base lines up with it when locked. The lever window drains through the same base slot | Base slot position checked against the reference geometry |
| Card switch | Closes when a card is in | SS-5GL stands vertically beside the +X slot end, lever pivot up. The card corner rides the lever down its length, then the card's straight edge holds the lever flat. Seated: lever at 7.8 mm from the hole centerline | See "Switch travel" below |
| Tag to antenna | Reads every time | Tag center lines up with the PN532 board center (both at z 24.2 mm). Reader wall 1.2 mm | 4.2 mm card centered, 3.8 to 4.6 mm card pushed to either wall. Card in backwards: 5.2 mm |
| USB-C | Charging from outside | 16 x 9 mm tunnel through the right wall, centered on the receptacle, which sits 3 mm inside the wall | A 12.4 x 6.5 mm overmold reaches the receptacle with no clash |
| Light | Shows a read | Feather NeoPixel faces up into a 4.6 mm light tube under a translucent stadium ring that frames the slot | Tube clears every Feather part by 0.5 mm or more (from Adafruit's model) |
| Base | Toddler can't open it | 3-lug bayonet with 45° bearing faces, 30° twist, then one M3 screw through the base into a boss | Base clears the shell all through the 30° twist and drops out at the entry angle |

### Switch travel

- **Seated card:** the lever is pressed to 7.8 mm above the hole centerline. Omron gives OP 8.8 ± 0.8 mm, so the switch is 0.2 to 1.8 mm past its operating point (1.0 mm nominal).
- **Within spec for most switches:** Omron guarantees 1.2 mm of overtravel. A switch whose OP sits above 9.0 mm runs up to 0.6 mm past that guarantee, on a spring-steel lever that still has about 0.9 mm before it touches the body.
- **When it closes:** about 5 to 12 mm before the card bottoms out, depending on the switch, and it opens again once the card is lifted that far. The lever is pivoted at its top, so contact starts near the pivot. This is not "at the very bottom" as the brief says. The firmware should retry the tag read for about 3 seconds after waking.
- **Force:** under 0.5 N on the card edge. Nothing a toddler will feel.

## Print settings (Bambu X2D, 0.4 mm nozzle)

| Part | Orientation | Filament | Settings |
|---|---|---|---|
| Shell plus light ring | **Top face on the bed** (as in the 3MF) | Shell: any PLA on filament 1 (left nozzle). Ring: translucent PLA on filament 2 (right nozzle) | 0.2 mm layers, 3 walls, 15% infill, no supports. The ring is the first 12 layers only (0 to 2.4 mm). Prime tower at (110, 200) |
| Base | Bottom on the bed | Filament 1 | 0.2 mm layers, 3 walls, 15% infill, no supports |
| Card | **Back face on the bed** (art recess on top) | Any PLA, one color | **0.2 mm layers, 0.2 mm first layer, 100% infill.** Pause, see below |

- **Nozzle map in the box 3MF:** filament 1 on the left nozzle, filament 2 on the right (`filament_map` 1/2, `physical_extruder_map` 1/0, Manual). The 3MF is written as a BambuStudio project, the same way as the PS5 holder v14.1 file that opened correctly.
- **Overhangs (measured on the print STLs):** no supports needed. What remains is the USB tunnel's roof (a 16 mm arch, about 35 mm²), the battery pocket's end walls (8 mm bridges), and the base's foot recesses (bridges at 1 mm).

### Card pause height

> [!important]
> Pause at the layer whose top is **1.60 mm** (layer 8). It prints after the 1.40 mm layer, which finishes the tag pocket.

1. In BambuStudio's preview, drag the layer slider to **1.60 mm** and use "Add pause" there. Check that 1.40 mm still shows the round 26 mm pocket open and 1.60 mm covers it.
2. When it pauses, peel a tag and stick it flat in the center of the pocket, adhesive side down. It must sit flat and below the pocket top (tag 0.6 mm thick at most).
3. Resume. The tag is now sealed under 1.6 mm of plastic, with no opening.

- **Not in the 3MF:** the pause itself. I had no BambuStudio reference file containing a pause to copy its format from, so you add it in the slicer.
- **Cover art sticker:** 50 x 56 mm with 3.5 mm corner radius. The recess is 50.6 x 56.6 x 0.4 mm. The bottom 40 mm goes into the slot, so the top 20 mm of the art shows when the card is in.

## Assembly order

1. **PN532:** set the DIP switch to I2C (channel 1 ON, channel 2 OFF, per the Elechouse manual). Solder 4 wires straight to the I2C pads (GND, VCC, SDA, SCL), with no header. **Trim every lead flush on the back:** the back sits flat against the slot wall.
2. **Card switch:** solder wires to COM and NO. Slide the switch up into its pocket from the open bottom of the shell, lever first toward the slot and terminals out through the slit. Push the 13 mm filament pin in from the back (+Y) side through the lower mounting hole.
3. **PN532 into the shell:** slide it up the two rails, back side against the slot wall and I2C pads toward the left (seen from the front). It rests on the base once the base is in.
4. **Feather:** component side up, toward the top skin, with USB-C toward the tunnel. Press it onto the 4 pins, then melt the pin tips over with a soldering iron (heat staking).
5. **Wire up:** PN532 I2C to the Feather. Switch COM to GND, NO to an RTC-capable GPIO (pick it from the Feather V2 pinout). Route the PN532 wires around the left slot end.
6. **Battery:** stand it in its pocket at the back, then plug its JST into the Feather last.
7. **Base:** line up the 3 lugs with the 3 entry notches, push up, and twist 30° clockwise as seen from below until it stops. Drive the M3 screw into the boss. Stick on the 4 feet.

## Risks to test

1. **Card fit in the slot** (0.4 mm per side, no coupon printed): print the shell and one card first.
2. **Switch actuation:** check with a meter that it closes with a card seated, using your actual SS-5GL. A genuine Omron is recommended; Amazon clones may differ. If it doesn't close, bend the lever tip slightly toward the slot.
3. **Lever width:** Omron doesn't give it. The window is 5.2 mm wide.
4. **Read range through the wall,** both card directions. The read happens while the card may still be moving.
5. **Bayonet:** feel, and whether the 45° faces hold without the screw. The screw self-tapping into the printed boss.
6. **Battery lead length** from the battery pocket to the Feather's JST (about 60 mm route; Adafruit doesn't publish the length).
7. **Light ring brightness** through 2.4 mm of translucent PLA, lit by the NeoPixel from 6 mm away.
8. **Sleep current without a power switch,** including PN532 power-down. The LiPo can only be disconnected by opening the box.
9. **Crumbs:** what gets into the lever window and switch pocket over weeks of use.
10. **Grip:** the back-face grip grooves are subtle (0.6 mm). The 24 mm proud height is the real grip.
11. **BambuStudio keeps the nozzle map and prime tower on open:** checked by structure only.
