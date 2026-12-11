#!/bin/zsh
# Test the card box flow from the Mac: it pretends to be the NFC box and talks to the Y2 over Bluetooth.
#
#   tools/fakebox/box.sh                 interactive: Enter = put the card in / pull it out, q = quit (CARD=15 picks the card)
#   tools/fakebox/box.sh insert [N]      card in: N is the item number (15 = TEST0015 = Gruffalo), default 1
#                                        Test cards TEST0001..TEST0019 match the folder numbers in ToddlerPod/cards.txt
#   tools/fakebox/box.sh remove          card out (pauses)
#   tools/fakebox/box.sh ping            link check
#
# Y2_BT overrides the Y2's Bluetooth address.

set -e
cd "${0:A:h}/../.."
Y2="${Y2_BT:-FE:9A:46:65:82:DA}"
BIN=build/fakebox

if [[ ! -x $BIN || tools/fakebox/fakebox.swift -nt $BIN ]]; then
  mkdir -p build
  swiftc -O tools/fakebox/fakebox.swift -o $BIN 2>&1 | grep -v warning || true
fi

card_id() { [[ $1 == <-> ]] && printf "TEST%04d" $1 || print -r -- $1; }
send() { $BIN "$Y2" "$@" 2>&1 | grep -E "replied|failed|Can't|No |closed" || true; }

case "${1:-}" in
  insert) send CARD "$(card_id ${2:-1})" ;;
  remove) send REMOVED ;;
  ping)   send PING ;;
  "")
    card="$(card_id ${CARD:-1})"; in=0
    echo "Card $card. Enter = in/out, q = quit."
    while true; do
      read -r key || break
      [[ $key == q ]] && break
      if (( in )); then echo "Pulling the card out..."; send REMOVED; in=0
      else echo "Putting the card in..."; send CARD "$card"; in=1; fi
    done ;;
  *) echo "usage: $0 [insert [CARD] | remove | ping]"; exit 1 ;;
esac
