// Toddler Pod NFC card box: Adafruit ESP32 Feather V2 + PN532 (I2C) + Omron SS-5GL card switch.
//
// The box sleeps until the card switch changes. Card in: read the tag's UID, connect to the Y2 over
// Bluetooth serial, send "CARD <uid>", show the answer on the light ring, sleep. Card out: send
// "REMOVED" (Toddler Pod pauses), sleep. Protocol: app/src/app/toddlerpod/BoxLink.java.
//
// Board: "Adafruit Feather ESP32 V2" (esp32 core 3.x). Libraries: Adafruit PN532, Adafruit NeoPixel.
// Wiring and setup: README.md in this folder.

#include <Wire.h>
#include <Adafruit_PN532.h>
#include <Adafruit_NeoPixel.h>
#include <BluetoothSerial.h>
#include "driver/rtc_io.h"

// ---- Settings ---------------------------------------------------------------------------------
// Your Y2's Bluetooth address (adb shell settings get secure bluetooth_address), in y2_address.h next
// to this file (not committed). Template: y2_address.example.h
#if __has_include("y2_address.h")
#include "y2_address.h"
#else
#warning "No y2_address.h: copy y2_address.example.h to y2_address.h and put your Y2's address in it"
static uint8_t Y2_ADDRESS[6] = {0, 0, 0, 0, 0, 0};
#endif
static const char *BOX_NAME = "ToddlerPod Box";

static const gpio_num_t CARD_PIN = GPIO_NUM_33; // switch COM to GND, NO to "33". LOW = card in
static const int PIXEL_PIN = 0;                 // Feather V2 onboard NeoPixel (PIN_NEOPIXEL)
static const int PIXEL_POWER_PIN = 2;           // NEOPIXEL_I2C_POWER: powers the pixel and STEMMA port
static const uint8_t BRIGHTNESS = 60;           // through 2.4 mm of translucent PLA; tune on the real ring

static const uint32_t READ_TIMEOUT_MS = 1500;   // looking for the tag after the card seats
static const int CONNECT_TRIES = 3;
static const uint32_t REPLY_TIMEOUT_MS = 3000;
// -----------------------------------------------------------------------------------------------

Adafruit_PN532 nfc(-1, -1, &Wire); // I2C, no IRQ/reset pins wired
Adafruit_NeoPixel pixel(1, PIXEL_PIN, NEO_GRB + NEO_KHZ800);
BluetoothSerial bt;

static bool cardIn() { return digitalRead(CARD_PIN) == LOW; }

static void light(uint8_t r, uint8_t g, uint8_t b) {
  pixel.setPixelColor(0, pixel.Color(r, g, b));
  pixel.show();
}

static void blink(uint8_t r, uint8_t g, uint8_t b, int times) {
  for (int i = 0; i < times; i++) {
    light(r, g, b);
    delay(180);
    light(0, 0, 0);
    delay(140);
  }
}

// Hex UID, upper case, no separators: matches ToddlerPod/cards.txt.
static String readCard() {
  if (!nfc.getFirmwareVersion()) {
    Serial.println("PN532 not found: check wiring and the I2C DIP switch");
    return "";
  }
  nfc.SAMConfig();
  uint8_t uid[10];
  uint8_t len = 0;
  uint32_t until = millis() + READ_TIMEOUT_MS;
  while (millis() < until) {
    if (nfc.readPassiveTargetID(PN532_MIFARE_ISO14443A, uid, &len, 200)) {
      String s;
      for (uint8_t i = 0; i < len; i++) {
        if (uid[i] < 0x10) s += '0';
        s += String(uid[i], HEX);
      }
      s.toUpperCase();
      return s;
    }
  }
  return "";
}

// PN532 PowerDown (command 0x16): drops it to a few microamps until the next wake. Wake-up source:
// I2C (0x80), so the next begin() brings it back.
static void sleepReader() {
  uint8_t cmd[] = {0x16, 0x80};
  nfc.sendCommandCheckAck(cmd, sizeof(cmd), 100);
}

// Sends one line and returns the Y2's reply line, or "" if it couldn't be reached.
static String tellY2(const String &line) {
  if (!bt.begin(BOX_NAME, true)) { // true = this side connects (master)
    Serial.println("Bluetooth start failed");
    return "";
  }
  String reply;
  for (int i = 0; i < CONNECT_TRIES && reply.isEmpty(); i++) {
    Serial.printf("Connecting to the Y2 (try %d)\n", i + 1);
    if (!bt.connect(Y2_ADDRESS)) continue;
    bt.print(line + "\n");
    uint32_t until = millis() + REPLY_TIMEOUT_MS;
    while (millis() < until) {
      if (bt.available()) {
        reply = bt.readStringUntil('\n');
        reply.trim();
        break;
      }
      delay(10);
    }
    bt.disconnect();
  }
  bt.end();
  Serial.println("Y2 replied: " + (reply.isEmpty() ? String("(nothing)") : reply));
  return reply;
}

static void handleInsert() {
  light(BRIGHTNESS / 3, BRIGHTNESS / 3, BRIGHTNESS / 3); // dim white: reading
  String uid = readCard();
  if (uid.isEmpty()) {
    Serial.println("No tag found");
    blink(BRIGHTNESS, 0, 0, 3); // red: card without a working tag, or reader trouble
    return;
  }
  Serial.println("Card " + uid);
  String reply = tellY2("CARD " + uid);
  if (reply.startsWith("OK")) {
    light(0, BRIGHTNESS, BRIGHTNESS / 2); // teal: playing
    delay(1500);
    light(0, 0, 0);
  } else if (reply.startsWith("UNKNOWN")) {
    blink(BRIGHTNESS, BRIGHTNESS / 2, 0, 3); // amber: card not paired in cards.txt
  } else {
    blink(0, 0, BRIGHTNESS, 4); // blue: Y2 off, out of range, or Toddler Pod not running
  }
}

static void handleRemove() {
  tellY2("REMOVED");
}

static void goToSleep() {
  sleepReader();
  light(0, 0, 0);
  digitalWrite(PIXEL_POWER_PIN, LOW);
  // Wake on the opposite of the switch's state now, so both putting a card in and pulling it out wake us.
  int level = cardIn() ? 1 : 0;
  rtc_gpio_pullup_en(CARD_PIN);
  rtc_gpio_pulldown_dis(CARD_PIN);
  esp_sleep_enable_ext0_wakeup(CARD_PIN, level);
  Serial.printf("Sleeping until the card switch reads %s\n", level ? "open" : "closed");
  Serial.flush();
  esp_deep_sleep_start();
}

void setup() {
  Serial.begin(115200);
  rtc_gpio_deinit(CARD_PIN); // back to a normal input after deep sleep
  pinMode(CARD_PIN, INPUT_PULLUP);
  pinMode(PIXEL_POWER_PIN, OUTPUT);
  digitalWrite(PIXEL_POWER_PIN, HIGH);
  pixel.begin();
  pixel.clear();
  pixel.show();
  Wire.begin();
  nfc.begin(); // wakes the PN532 from PowerDown (I2C wake-up)

  bool firstBoot = esp_sleep_get_wakeup_cause() != ESP_SLEEP_WAKEUP_EXT0;
  delay(40); // let the switch settle
  bool in = cardIn();
  Serial.printf("Woke (%s), card %s\n", firstBoot ? "power on" : "switch", in ? "in" : "out");

  if (in) handleInsert();
  else if (!firstBoot) handleRemove();

  // A card pulled (or pushed) while we were busy: deal with that too before sleeping.
  delay(40);
  if (cardIn() != in) {
    if (cardIn()) handleInsert();
    else handleRemove();
  }
  goToSleep();
}

void loop() {}
