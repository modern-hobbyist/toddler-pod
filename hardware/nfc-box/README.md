# Toddler Pod NFC card box

> **Version 2** (rounded square, flush USB-C). V1, the round puck as printed 2026-12-04, is in [../nfc-box-v1](../nfc-box-v1/README.md).

A 101.7 x 75 x 47.3 mm rounded box with a card slot on top. Push a printed card in, a lever microswitch at the slot end wakes the ESP32, the PN532 reads the sealed NTAG215 through a 1.2 mm wall, and the box tells Toddler Pod what to play. Pull the card out and the switch opens again.

- **Status (2026-12-04):** V2 modeled and checked by geometry only. Nothing printed, nothing wired.
- **V2 (2026-12-04, Charlie approved):** rounded rectangle instead of the 120 mm round puck, so the Feather's USB-C sits in a flat wall: the receptacle face is 0.25 mm behind the outer face, in a tight opening. V1 is in git (commit d3a8534, "NFC box V1 as printed (round puck), before the V2 redesign").
- **Change on 2026-12-04 (Charlie):** no power switch. The box relies on deep sleep and the card switch.
- **Fit fixes on 2026-12-12 (Charlie's real parts):** battery pocket resized for his LiPo, switch pocket resized for his measured SS-5GL. Outer size unchanged. Details: [work/2026-12-12-fit-fixes.md](work/2026-12-12-fit-fixes.md).

> [!important]
> Print one card and the shell first, and test the card fit, the switch and a USB-C cable before printing a batch of cards.

## Files

| What | Path |
|---|---|
| Editable SolidCraft design (all four bodies, named features, every sketch at dof 0) | [cad/nfc-box-v2.sc](cad/nfc-box-v2.sc) |
| STEP, shell + light ring + base in use position | [export/nfc-box.step](export/nfc-box.step) |
| STEP, card only | [export/nfc-card.step](export/nfc-card.step) |
| Print-ready 3MF: shell, light ring, base on one plate, two filaments, prime tower set | [export/nfc-box.3mf](export/nfc-box.3mf) |
| Print-ready 3MF: one card | [export/nfc-card.3mf](export/nfc-card.3mf) |
| STLs in print orientation | [export/stl/](export/stl/) |
| Renders, including 2D sections through the USB-C opening | [renders/](renders/) |
| Check results (clashes, fits, distances, assembly paths) | [work/check.json](work/check.json) |
| Scripts: reference geometry, part proxies, checks (`check.py`, `check.py ref`), renders, 3MF builder | [scripts/](scripts/) |

## Size

| | V1 | V2 |
|---|---|---|
| Footprint | 120 mm round | 101.7 x 75.0 mm, 14 mm corner radius in plan |
| Height | 47.3 mm | 47.3 mm |
| Edges | 2.5 mm top chamfer, 1 mm bottom chamfer | 2.5 mm top chamfer, 0.8 mm bottom chamfer. No fillets on the Z profile |
| Walls | 3 mm side, 2.4 mm top skin | Same; 1.8 mm beside the base, 1.15 mm skin in front of the Feather's board end |

Why this size: width is the light ring (85.4 mm) and the Feather's USB-C end on the right, with the slot kept centred. Depth is the battery pocket at the back and, at the front, room for the battery's JST plug and its wires to bend (5.3 mm to the wall). The front-left corner inside is empty; that is the price of a centred slot.

## Parts list

| Part | Pick | Buy | Key numbers used, with source |
|---|---|---|---|
| Card switch | **Omron SS-5GL** (hinge lever, SPDT, solder tabs). SS-5GL-F (0.16 N) has the same body and lever and also fits | [DigiKey SS-5GL](https://www.digikey.com/en/products/detail/aratas-formerly-omron-components/SS-5GL/272367) | **Measured body (Charlie, 2026-12-12): 20 x 10.5 x 6.44 mm, body alone, without the terminals; plunger boss on top of that.** Datasheet: body 9.5 + 0.7 boss = 10.2, x 19.8 x 6.4, holes 2.35 at 9.5 pitch, 2.9 from the terminal face, OF max 0.49 N, OT min 1.2 mm, MD max 0.8 mm, FP max 13.6, OP 8.8 ± 0.8 mm from the hole centerline ([Omron SS datasheet](https://omronfs.omron.com/en_US/ecb/products/pdf/en-ss.pdf), pages 4 and 5) |
| Controller | Adafruit ESP32 Feather V2 | [Adafruit 5400](https://www.adafruit.com/product/5400) | 52.3 x 22.8 x 7.2 mm (product page); holes 2.5 mm at (2.54, 2.54), (2.54, 20.32), (48.26, 2.54), (48.26, 20.32). USB-C receptacle 8.94 x 3.21 mm, corner radius about 1.26 mm, front face 1.1 mm past the board edge, sitting on the board top; JST battery header side-entry, mouth on the long edge. All measured on [Adafruit's own CAD model](https://github.com/adafruit/Adafruit_CAD_Parts/tree/main/5400%20ESP32%20Feather%20V2) |
| Battery plug | JST PH 2-pin (on the battery lead; plug type on Charlie's cell not confirmed) | | Mated length 9.6 mm from the header back, PHR-2 housing 5.8 x 4.5 mm ([JST PH catalog, ePH.pdf](https://www.jst-mfg.com/product/pdf/eng/ePH.pdf)). That puts the plug end 2 mm past the Feather's edge |
| Battery extension | **JST-PH 2-pin extension, 500 mm, 26 AWG** (socket one end, plug the other). Needed: the battery lead is about 60 mm stretched and the shortest route is about 55 mm | [Adafruit 1131](https://www.adafruit.com/products/1131) | Length and connectors from the product page. Coils in the empty front-left corner |
| NFC reader | Red "PN532 NFC RFID Module V3" (Elechouse design) | [Amazon search](https://www.amazon.com/s?k=PN532+NFC+RFID+Module+V3) (no single listing checked) | 42.7 x 40.4 mm, antenna loop around the board edge ([Elechouse V3 manual](https://components101.com/sites/default/files/component_datasheet/PN532%20NFC%20RFID%20Module%20Datasheet.pdf)). PCB thickness 1.6 mm assumed |
| Battery | Charlie's LiPo, measured 54 x 34.34 x 10.38 mm, lead from one corner | Already owned | Measured by Charlie 2026-12-12. Stands in the pocket 54 along X, 34.34 tall. Lead length not measured |
| Tags | 25 mm round NTAG215 stickers, Tvnbyrds 30-pack (confirmed by Charlie) | Already bought | Pocket allows up to 0.6 mm thick. Reference sticker: GoToTags 25 mm, 0.35 mm ([GoToTags](https://store.gototags.com/nfc-sticker-ntag215-25-mm-circle/)) |
| Base screws | **Two** M3 x 8 to M3 x 10 pan or button head, self-tap into PLA | Any | |
| Switch pin | 13 mm piece of 1.75 mm filament | Your spool | |
| Feet | Four 1/2 in (12.7 mm) round rubber bumpers | Any | Recesses are 13.5 mm across, 1.0 mm deep |

No power switch (Charlie, 2026-12-04). Hookup wire, solder, heat-shrink.

## How it fits together

| Interface | Function | Design | Checked |
|---|---|---|---|
| Card in slot | Slides, then seats without rattle | Slot 3.8 x 57.4 mm for a 3.0 x 56 mm card (0.4 mm per side across, 0.7 mm per side along). 2 mm 45° lead-in at the mouth. The card's 3 mm 45° bottom corners sit on matching 45° slopes at both slot ends, so it centers itself and stops at a fixed depth | No overlap at any depth from seated to 40 mm up; 0.3 mm lower it overlaps the slopes, so it really bottoms on them. Card stands 24 mm proud |
| Crumbs | Fall through | Below the seat the slot is open, 48 mm long, and a 54 x 5.2 mm slot in the base lines up with it. The lever window drains through the same base slot | Base slot position checked against the reference geometry |
| Card switch | Closes when a card is in | SS-5GL stands vertically beside the +X slot end, lever pivot up. The card corner rides the lever down its length, then the card's straight edge holds the lever flat. Seated: lever 1.2 mm above the body's top face (7.8 mm from the hole centerline on a datasheet switch). **Pocket (2026-12-12): 10.7 x 6.7 x 27.9 mm for the measured 10.5 x 6.44 x 20 body.** The body top sits on the same shoulder as before, so the lever geometry is unchanged; the extra 1.0 mm went to the terminal side, and the switch housing grew 1.0 mm toward the right wall (1.4 mm wall behind the pocket). The pin hole is now a slot, so the pin fits whether the mounting hole is 6.6 mm (datasheet) or up to 7.6 mm below the body top. Two crush ribs on the terminal face, 0.1 mm into the body; 0.13 mm per side across the thickness; 0.4 mm free at the top end | Measured switch: 2.4 mm³ rib contact only, and only the ribs touch while it slides up into place. Pin clear at 6.6, 7.1 and 7.6 mm. See "Switch travel" below. Solder tabs are 4.55 mm from the right wall: bend the wires down |
| Tag to antenna | Reads every time | Tag center lines up with the PN532 board center (both at z 24.2 mm). Reader wall 1.2 mm | 4.2 mm card centered, 3.8 to 4.6 mm card pushed to either wall. Card in backwards: 5.2 mm |
| **USB-C** | **A normal cable plugs fully in** | **Flat right wall. Receptacle face 0.25 mm behind the outer face. Opening 9.54 x 3.86 mm with 1.56 mm corners: the receptacle outline offset 0.30 mm all round. 0.6 mm 45° bevel outside, so the opening is 10.74 x 5.06 mm at the face, smaller than any overmold** | **0.30 mm gap all round (by section, against Adafruit's model; 0.025 mm less top and bottom with a 3.26 mm spec part). The overmold (12.4 x 6.5) stops on the face; the plug shell (8.25 x 2.4) passes with no clash** |
| Feather | Held so the receptacle stays centered in that tight opening | USB end: the board end sits in a pocket in the wall (0.2 mm to its edge) with the receptacle through the 1.15 mm skin. Far end: two printed pins through the board holes, heat staked, and a stop rib 0.15 mm behind the board end that takes the push of a cable going in | Board and every Adafruit component clear the shell. Fitting path (tilted 4.5°, slid in, swung up onto the pins) clears at every step |
| Light | Shows a read | Feather NeoPixel faces up into a 4.6 mm light tube under a translucent stadium ring that frames the slot | Unchanged from V1 |
| Battery | Stands still, room to swell | **Pocket 55.0 x 11.4 mm (2026-12-12) for the measured 54 x 10.38 mm cell: 0.5 mm per side and per end.** Full-height long walls, low end walls (to z 20) so the lead can leave either upper corner. 6.6 mm from the battery top to the skin | Battery clear. Lead, extension, mated plug pair and coil zone all clear (2.5 mm tube model). See Assembly step 5 |
| Base | Toddler can't open it | 4 mm plate set into a rebate, flush with the bottom. It stops on a 1.2 mm ledge and two screw bosses, and two M3 screws on a diagonal hold it | No clash in place; pushed 0.2 mm further up it overlaps the ledge, so the ledge stops it. Goes straight in |

### Switch travel

- **Rechecked 2026-12-12 with the measured 10.5 mm body:** the switch is located by its top face on the same shoulder (x 29.2), so the seated lever is still 1.2 mm above the body top, the same position relative to the plunger and pivot as designed. The pin slot (hole centers 6.6 to 7.6 mm from the top face) means the pin no longer sets the switch's X position; the crush ribs hold the top face on the shoulder. The numbers below assume Omron's OP is fixed relative to the top face, which holds if the extra body height is below the holes. **Measure the hole center to the body top edge (lever side): 6.6 mm means it matches the datasheet.**
- **Seated card:** the lever is pressed to 7.8 mm above the hole centerline. Omron gives OP 8.8 ± 0.8 mm, so the switch is 0.2 to 1.8 mm past its operating point (1.0 mm nominal).
- **Within spec for most switches:** Omron guarantees 1.2 mm of overtravel. A switch whose OP sits above 9.0 mm runs up to 0.6 mm past that guarantee, on a spring-steel lever that still has about 0.9 mm before it touches the body.
- **When it closes:** about 5 to 12 mm before the card bottoms out, depending on the switch, and it opens again once the card is lifted that far. The firmware should retry the tag read for about 3 seconds after waking.
- **Force:** under 0.5 N on the card edge.

## Print settings (Bambu X2D, 0.4 mm nozzle)

| Part | Orientation | Filament | Settings |
|---|---|---|---|
| Shell plus light ring | **Top face on the bed** (as in the 3MF) | Shell: any PLA on filament 1 (left nozzle). Ring: translucent PLA on filament 2 (right nozzle) | 0.2 mm layers, 3 walls, 15% infill, no supports. The ring is the first 12 layers only (0 to 2.4 mm). Prime tower at (110, 200) |
| Base | Bottom on the bed | Filament 1 | 0.2 mm layers, 3 walls, 15% infill, no supports |
| Card | **Back face on the bed** (art recess on top) | Any PLA, one color | **0.2 mm layers, 0.2 mm first layer, 100% infill.** Pause, see below |

- **Nozzle map in the box 3MF:** filament 1 on the left nozzle, filament 2 on the right (`filament_map` 1/2, `physical_extruder_map` 1/0, Manual). Supports are set off (`enable_support` 0; V1 had inherited "on" from the Mist reference file).
- **Overhangs (measured on the print STLs):** no supports needed. What remains: 45° chamfers, the USB opening's roof (a 6.4 mm bridge, 1.15 mm deep), the board pocket's 45° floor, the battery pocket's end walls (11.4 mm bridges), and the base's foot and screw recesses (bridges at 1.0 and 2.2 mm).

### Card pause height

> [!important]
> Pause at the layer whose top is **1.60 mm** (layer 8). It prints after the 1.40 mm layer, which finishes the tag pocket.

1. In BambuStudio's preview, drag the layer slider to **1.60 mm** and use "Add pause" there. Check that 1.40 mm still shows the round 26 mm pocket open and 1.60 mm covers it.
2. When it pauses, peel a tag and stick it flat in the center of the pocket, adhesive side down. It must sit flat and below the pocket top (tag 0.6 mm thick at most).
3. Resume. The tag is now sealed under 1.6 mm of plastic, with no opening.

- **Not in the 3MF:** the pause itself. You add it in the slicer.
- **Cover art sticker:** 50 x 56 mm with 3.5 mm corner radius. The recess is 50.6 x 56.6 x 0.4 mm. The bottom 40 mm goes into the slot, so the top 20 mm of the art shows when the card is in.

## Assembly order

Changed in V2: steps 4 and 7. The Feather goes in at a tilt instead of straight up, and the base drops straight in and takes two screws instead of a twist and one screw.

1. **PN532:** set the DIP switch to I2C (channel 1 ON, channel 2 OFF, per the Elechouse manual). Solder 4 wires straight to the I2C pads (GND, VCC, SDA, SCL), with no header. **Trim every lead flush on the back:** the back sits flat against the slot wall.
2. **Card switch:** solder wires to COM and NO and bend them down (the tabs are 4.55 mm from the wall). Slide the switch up into its pocket from the open bottom of the shell, lever first toward the slot and terminals out through the slit. Push the 13 mm filament pin in from the back (+Y) side through the lower mounting hole (the shell hole is a short slot, so the pin finds the hole wherever it sits).
3. **PN532 into the shell:** slide it up the two rails, back side against the slot wall and I2C pads toward the left (seen from the front). It rests on the base once the base is in.
4. **Feather:** solder the PN532 and switch wires to it first. Then, component side up, hold it with the far end about 4 mm low, slide the USB-C end into the pocket in the right wall until the receptacle sits in the opening, and swing the far end up onto the 2 pins. Melt the pin tips over with a soldering iron (heat staking).
5. **Battery:** stand it in its pocket at the back, **lead corner up, at the -X end (the left, away from the USB-C)**. Either face can face the front. Run the lead down the left side (about 35 mm) and plug it into the extension (Adafruit 1131). Lay the mated plug pair along the left wall in front of the screw boss, coil the spare extension in the empty front-left corner (room for a 26 x 24 x 15 mm coil), and run the extension's plug end along the front wall under the Feather to its JST (about 92 mm). Tape or tie the coil so it can't reach the slot.
6. **Battery plug, last:** push the extension's JST plug into the Feather's header from the front. There is a 7 mm gap between the board edge and the front wall; use needle-nose pliers on the plug body. If that is too tight, plug it in before step 4.
7. **Base:** push it straight up into the rebate until it stops, drive the two M3 screws, stick on the 4 feet.

Teardown is the reverse: two screws, the base drops out, cut or melt the two stakes, swing the far end of the Feather down and draw it out of the wall pocket.

## Risks to test

1. **Card fit in the slot** (0.4 mm per side, no coupon printed): print the shell and one card first.
2. **USB-C:** a real cable must seat fully with the receptacle 0.25 mm in. The opening is 0.30 mm round the receptacle; if the printer runs holes small, the receptacle may touch the opening. Check that a cable plugs in and that the board does not have to bend to get the receptacle through.
3. **Feather fitting path:** checked on Adafruit's model only. The 2 heat-staked pins plus the stop rib take the plug force; there are no pins at the USB end any more.
4. **Battery plug:** the 5.3 mm from the plug end to the front wall is from JST's drawing, not a measurement. Plugging it last with pliers is untested.
5. **Switch actuation and fit:** measure the switch's hole center to its body top edge (lever side); 6.6 mm matches the datasheet. Slide it into the reprinted pocket (by hand, ribs biting lightly), fit the pin, then check with a meter that it closes with a card seated.
6. **Lever width:** the datasheet side view shows 3.6 mm (not labeled as the lever). The window is 5.2 mm wide.
7. **Read range through the wall,** both card directions. The read happens while the card may still be moving.
8. **Base screws** self-tapping into the printed bosses.
9. **Battery extension:** the coil and the mated plug pair in the front-left corner are planned by zone, not by a real coil. Check that nothing presses on the base or reaches the slot.
10. **Battery pocket:** 0.5 mm per side for a pouch cell. If the cell is tight, do not force it.
11. **Light ring brightness** through 2.4 mm of translucent PLA, lit by the NeoPixel from 6 mm away.
12. **Sleep current without a power switch,** including PN532 power-down.
13. **Crumbs:** what gets into the lever window and switch pocket over weeks of use.
14. **BambuStudio keeps the nozzle map and prime tower on open:** checked by structure only.
