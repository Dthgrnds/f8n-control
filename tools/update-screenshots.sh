#!/bin/sh
# Copies the newest test screenshots into docs/images, for the README. Run the screen tests first.
set -e
cd "$(dirname "$0")/.."
for n in row-black recording grid-white row-red; do sips -Z 1000 "liuku/build/screens/$n.png" --out "docs/images/liuku-$n.png" >/dev/null; done
