# NFC card box firmware

The box sleeps until the card switch changes, so it uses almost no power between cards.

| Event | What the box does | What the Y2 does |
|---|---|---|
| Card in | Reads the tag's UID, connects over Bluetooth, sends `CARD <uid>` | Plays the item paired with that card in `ToddlerPod/cards.txt` |
| Card out | Connects, sends `REMOVED` | Pauses. The same card resumes where it left off |

- **Status:** written 2026-12-10 and compiles for the Feather V2. **Not run on hardware yet.**
- **The Y2 side** is tested with a Mac standing in for the box (`tools/fakebox/box.sh`).

## Light ring

| Color | Meaning |
|---|---|
| Dim white | Reading the card |
| Teal for 1.5 s | Playing |
| Amber, 3 blinks | Card not paired yet: add its UID to `cards.txt` (the UID is in the serial log, and in the Y2's log as `card <uid> -> null`) |
| Blue, 4 blinks | Couldn't reach the Y2: it's off, out of range, or Toddler Pod isn't running |
| Red, 3 blinks | No tag found, or the reader isn't answering |

## Wiring

| From | To (Feather V2 pin) |
|---|---|
| PN532 VCC | 3V |
| PN532 GND | GND |
| PN532 SDA | SDA |
| PN532 SCL | SCL |
| Card switch COM | GND |
| Card switch NO | 33 |

Set the PN532's DIP switch to I2C (channel 1 ON, channel 2 OFF). The light is the Feather's own NeoPixel, so it needs no wiring.

## Set up and flash

1. **Arduino IDE:** add the board manager URL `https://espressif.github.io/arduino-esp32/package_esp32_index.json`, install **esp32 by Espressif** (3.x), and pick the board **Adafruit Feather ESP32 V2**.
2. **Libraries:** install **Adafruit PN532** and **Adafruit NeoPixel** from the Library Manager.
3. **Your Y2's Bluetooth address:** on the Y2, open parent mode (hold both volume buttons for 3 seconds) and read **Card box address**. Copy `y2_address.example.h` to `y2_address.h` and put the address in it.
4. **Flash it,** open the Serial Monitor at 115200, and put a card in.

Or from Terminal:

```bash
arduino-cli compile --upload -p /dev/cu.usbserial-* --fqbn esp32:esp32:adafruit_feather_esp32_v2 firmware/toddlerpod-box
```

## Testing before the box is printed

- **No switch yet:** a jumper wire from pin 33 to GND is "card in", and pulling it is "card out".
- **No reader yet:** the box blinks red and sends nothing. To test the Bluetooth side alone, temporarily make `readCard()` return a test card such as `"TEST0003"`.

## To check on the real hardware

1. **Sleep current** with the PN532 powered down. The PN532 stays on the 3V rail, so its PowerDown command matters. Measure before trusting a battery.
2. **Time from card in to music.** Expect 1 to 3 seconds, most of it the Bluetooth connection.
3. **Light ring brightness** (`BRIGHTNESS`), through the translucent ring.
