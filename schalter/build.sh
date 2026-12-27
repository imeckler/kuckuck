#!/bin/bash
# Baut den Schalter fuer das Systemabbild; hinein kommt er mit sys/schalter.sh.
set -euo pipefail
K="$(cd "$(dirname "$0")" && pwd)"
. "$K/../common/bau.sh"
cd "$K"
rm -rf build && mkdir -p build/classes build/dex
$BT/aapt2 link -o build/base.apk -I "$JAR" --manifest AndroidManifest.xml
javac -source 8 -target 8 -Xlint:-options -encoding UTF-8 -bootclasspath "$LAMBDA:$JAR" -d build/classes $(find src -name "*.java")
$BT/d8 --min-api 26 --output build/dex $(find build/classes -name '*.class') --lib "$JAR"
cp build/base.apk build/unaligned.apk
(cd build/dex && touch -t 200801010000 classes.dex && zip -qX ../unaligned.apk classes.dex)
$BT/zipalign -f -p 4 build/unaligned.apk build/aligned.apk
$BT/apksigner sign --ks "$KS" --ks-key-alias "$KA" --ks-pass "pass:$KP" --key-pass "pass:$KP" --out build/schalter.apk build/aligned.apk
echo "OK build/schalter.apk"
