#!/bin/bash
# Prueft die Regeln fuer Alben und Interpreten (Musik.java) am Rechner, ohne Telefon.
set -euo pipefail
cd "$(dirname "$0")/.."
if [ -z "${JAVA_HOME:-}" ] && [ -d /opt/homebrew/opt/openjdk@17 ]; then export JAVA_HOME=/opt/homebrew/opt/openjdk@17; fi
[ -z "${JAVA_HOME:-}" ] || export PATH="$JAVA_HOME/bin:$PATH"
T="$(mktemp -d)"; trap 'rm -rf "$T"' EXIT
javac -encoding UTF-8 -d "$T" src/de/schlenstedt/mp02/hoeren/Musik.java pruefung/MusikTest.java
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "$T" de.schlenstedt.mp02.hoeren.MusikTest
