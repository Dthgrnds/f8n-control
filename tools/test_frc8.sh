#!/bin/sh
# Tries tools/frc8.swift against a made-up recorder. Takes about 20 seconds. Do not have a real recorder connected.
set -e
cd "$(dirname "$0")/.."
d=$(mktemp -d); trap 'rm -rf "$d"' EXIT
swiftc -suppress-warnings -o "$d/frc8" tools/frc8.swift & a=$!; swiftc -suppress-warnings -o "$d/fake" tools/test_frc8.swift & wait $a; wait $!
if "$d/frc8" --list | grep -q "The recorder is there"; then echo "A real recorder seems to be connected. Stopping."; exit 1; fi
ok() { if grep -q -- "$2" "$1"; then echo "ok    $3"; else echo "WRONG $3"; bad=1; fi; }
no() { if grep -q -- "$2" "$1"; then echo "WRONG $3"; bad=1; else echo "ok    $3"; fi; }
run() { "$d/fake" $1 > "$d/got" & f=$!; sleep 1; (sleep 5; for c in "$4" "$5"; do echo "$c"; sleep 1.5; done; echo quit) | "$d/frc8" --log "$d/log$2" $3 > "$d/screen"; kill $f 2>/dev/null || true; wait $f 2>/dev/null || true; cat "$d/log$2"/*.log > "$d/log"; }

run f8 1 "" rec "arm 1"
ok "$d/log" "greeting 2$" "greets again when there is no answer"; no "$d/log" "greeting 3$" "and not once more after an answer"
ok "$d/log" "90 01 7F   lamp arm 2 on" "reads a message without its first byte"; ok "$d/log" "63 13 3C F7" "reads a split message"; ok "$d/log" "highest on meter 8: 12" "reads meters"
no "$d/got" "GOT [^F]" "changes nothing without --commands"; no "$d/got" "B7 02" "no more greeting without 80 00 00"; ok "$d/got" "ALIVE" "keeps the link alive"; ok "$d/log" "80 00 00: NO, fader values (92): NO" "tells what never came"
run f4 2 --commands rec "fader 2 200"
ok "$d/got" "GOT CA 00" "finishes the greeting after 80 00 00"; ok "$d/log" "fader 3 = 64" "reads a fader"; ok "$d/got" "GOT 90 24 7F" "REC down"; ok "$d/got" "GOT 90 24 00" "REC up"; ok "$d/log" "lamp REC on" "reads the REC lamp"; ok "$d/got" "GOT E1 09 48" "fader 2 to 200"
run f8 3 "--greeting 2" "fader 1 9" "note hello"
ok "$d/got" "63 03 01 01" "second greeting"; no "$d/got" "GOT [^F]" "and still no commands"; ok "$d/log" "USER: hello" "a note in the log"; ok "$d/log" "PORT IS GONE\|The end" "ends well"
[ -z "$bad" ] && echo "All well."
