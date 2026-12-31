#!/bin/sh
# Saves demo/liuku.html as a fixed copy with the app's version number. A saved version is never changed.
# Give a version, such as 0.1.2b, when only the demo has changed and not the app.
# Then add the version to the list in site/demo/index.html.
set -e
cd "$(dirname "$0")/.."
v=${1:-$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' liuku/build.gradle.kts)}
out="site/demo/liuku-$v.html"
[ ! -e "$out" ] || { echo "$out exists. Raise versionName first."; exit 1; }
# One file with everything in it: the slate's clock is put inside.
awk -v v="$v" '/<script src="clock.js"><\/script>/ { print "<script>"; while ((getline line < "demo/clock.js") > 0) print line; print "</script>"; next } { gsub(/@VERSION@/, v); print }' demo/liuku.html > "$out"
grep -q "liuku-$v" site/demo/index.html || echo "Add liuku-$v to site/demo/index.html"
echo "$out"
