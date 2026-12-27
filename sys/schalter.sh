#!/bin/bash
# Setzt den Schalter (schalter/) ins eigene Systemabbild: Flugzeugmodus sofort, wie bei Punkts Startbildschirm, ohne Umweg ueber den Helfer.
# Es flasht nichts; danach: sys/system_flash.sh, dann start.apk einmal neu aufspielen (damit es das Recht zum Rufen bekommt).
# Braucht: e2fsprogs (debugfs, e2fsck).   Aufruf: schalter.sh <abbild.img> [schalter.apk]
set -euo pipefail
export PATH=/opt/homebrew/opt/e2fsprogs/sbin:/opt/homebrew/bin:$PATH
IMG=${1:?Aufruf: schalter.sh <abbild.img> [schalter.apk]}
APK=${2:-$(cd "$(dirname "$0")/.." && pwd)/schalter/build/schalter.apk}
for f in "$IMG" "$APK"; do [ -f "$f" ] || { echo "FEHLER: $f fehlt" >&2; exit 1; }; done
W=$(mktemp -d); trap 'rm -rf "$W"' EXIT
P=
for p in "" /system; do debugfs -R "stat $p/priv-app" "$IMG" 2>/dev/null | grep -q 'Type: directory' && { P=$p; break; } || P=-; done
[ "$P" != - ] || { echo "FEHLER: kein priv-app im Abbild" >&2; exit 1; }
D=$P/priv-app/KuckuckSchalter; X=$P/etc/permissions/privapp-permissions-kuckuck.xml
debugfs -R "stat $D" "$IMG" 2>/dev/null | grep -q 'Type: directory' && { echo "FEHLER: $D gibt es schon; vom Abbild ohne Schalter ausgehen" >&2; exit 1; }
cat > "$W/recht.xml" <<'X'
<?xml version="1.0" encoding="utf-8"?>
<permissions>
    <privapp-permissions package="de.schlenstedt.mp02.schalter">
        <permission name="android.permission.CONNECTIVITY_INTERNAL"/>
    </privapp-permissions>
</permissions>
X
printf 'u:object_r:system_file:s0\0' > "$W/sel.bin"
{ echo "mkdir $D"; echo "write $APK $D/KuckuckSchalter.apk"; echo "write $W/recht.xml $X"
  echo "sif $D mode 040755"
  for f in "$D/KuckuckSchalter.apk" "$X"; do echo "sif $f mode 0100644"; done
  for f in "$D" "$D/KuckuckSchalter.apk" "$X"; do echo "sif $f uid 0"; echo "sif $f gid 0"; echo "ea_set -f $W/sel.bin $f security.selinux"; done
} > "$W/cmd"
debugfs -w -f "$W/cmd" "$IMG" > "$W/log" 2>&1 || true
debugfs -R "dump $D/KuckuckSchalter.apk $W/z.apk" "$IMG" >/dev/null 2>&1 || true
debugfs -R "dump $X $W/z.xml" "$IMG" >/dev/null 2>&1 || true
cmp -s "$APK" "$W/z.apk" && cmp -s "$W/recht.xml" "$W/z.xml" || { echo "FEHLER: Dateien im Abbild stimmen nicht, NICHT flashen" >&2; cat "$W/log" >&2; exit 1; }
for f in "$D" "$D/KuckuckSchalter.apk" "$X"; do
  debugfs -R "ea_list $f" "$IMG" 2>/dev/null | grep -q system_file || { echo "FEHLER: SELinux-Etikett fehlt an $f, NICHT flashen" >&2; exit 1; }
done
e2fsck -fn "$IMG" > "$W/log" 2>&1 || { echo "FEHLER: Dateisystem fehlerhaft, NICHT flashen" >&2; cat "$W/log" >&2; exit 1; }
echo "Fertig: $IMG enthaelt den Schalter, aber nicht geflasht."
