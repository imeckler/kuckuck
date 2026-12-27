#!/bin/bash
# Ausschalten ohne minutenlange Speicherpruefung.
#
# Wer das MP02 ueber das Menue ausschaltet, gibt Android den Grund „userrequested“ mit. Nur bei genau diesem Wort laesst Androids
# init (8.1) nach dem Aushaengen den ganzen Datenspeicher pruefen (fsck.f2fs -f, ohne Zeitgrenze); solange steht das letzte Bild da.
# Gemessen auf einem MP02 mit 7 GB Daten: Android war nach 2,3 s fertig, aus war es erst nach rund 100 s.
# Aenderung: das Wort in Punkts services.jar heisst danach „userrequestNF“. Der Speicher wird weiter sauber ausgehaengt, und beim
# naechsten Einschalten prueft Android ihn wie immer (fsck.f2fs -a).
#
# Punkts Dateien liegen nicht im Repo: das Skript nimmt services.jar aus dem EIGENEN Abbild und aendert sie dort.
# Voraussetzung und Ablauf wie bei auflegen.sh. Es flasht nichts; danach: sys/system_flash.sh
# Braucht: e2fsprogs (debugfs, e2fsck), python3.   Aufruf: ausschalten.sh <abbild.img>
set -euo pipefail
export PATH=/opt/homebrew/opt/e2fsprogs/sbin:/opt/homebrew/bin:$PATH
IMG=${1:?Aufruf: ausschalten.sh <abbild.img>}
[ -f "$IMG" ] || { echo "FEHLER: $IMG fehlt" >&2; exit 1; }
for w in debugfs e2fsck python3; do command -v $w >/dev/null || { echo "FEHLER: $w fehlt" >&2; exit 1; }; done
W=$(mktemp -d); trap 'rm -rf "$W"' EXIT
P=
for p in /framework/services.jar /system/framework/services.jar; do
  debugfs -R "dump $p $W/alt.jar" "$IMG" >/dev/null 2>&1 || true
  [ -s "$W/alt.jar" ] && { P=$p; break; }
done
[ -n "$P" ] || { echo "FEHLER: keine services.jar im Abbild" >&2; exit 1; }
if debugfs -R "ls -l ${P%/*}/oat/arm" "$IMG" 2>/dev/null | grep -q 'services\.'; then
  echo "FEHLER: services.odex/vdex liegen noch im Abbild; zuerst die Installationssperre beheben (entsperren.sh)" >&2; exit 1
fi
ERG=0; python3 -I - "$W/alt.jar" "$W/neu.jar" <<'PY' || ERG=$?
import hashlib, struct, sys, zipfile, zlib
ALT, NEU = b'userrequested', b'userrequestNF'   # gleich lang
z = zipfile.ZipFile(sys.argv[1])
if 'classes.dex' not in z.namelist(): sys.exit('FEHLER: services.jar ohne classes.dex')
d = bytearray(z.read('classes.dex'))
if d[:8] != b'dex\n037\0': sys.exit('FEHLER: andere dex-Version als erwartet')
n, o = struct.unpack('<II', d[56:64])
def text(i):
    p = struct.unpack('<I', d[o + 4 * i:o + 4 * i + 4])[0]
    while d[p] & 0x80: p += 1
    return p + 1, bytes(d[p + 1:d.index(0, p + 1)])
alle = [text(i) for i in range(n)]
if any(t == NEU for _, t in alle): print('Schon geaendert, nichts zu tun.'); sys.exit(3)
da = [i for i, (_, t) in enumerate(alle) if t == ALT]
if len(da) != 1: sys.exit('FEHLER: „userrequested“ nicht eindeutig gefunden, andere Firmware?')
i = da[0]; p = alle[i][0]
if not alle[i - 1][1] < NEU < alle[i + 1][1]: sys.exit('FEHLER: Reihenfolge der Texte ginge verloren')   # dex verlangt sortierte Texte
d[p:p + len(ALT)] = NEU
d[12:32] = hashlib.sha1(d[32:]).digest()
d[8:12] = (zlib.adler32(d[12:]) & 0xffffffff).to_bytes(4, 'little')
with zipfile.ZipFile(sys.argv[2], 'w', zipfile.ZIP_DEFLATED) as neu:
    for e in z.infolist(): neu.writestr(e, bytes(d) if e.filename == 'classes.dex' else z.read(e.filename), zipfile.ZIP_DEFLATED)
print('geaendert: Text %d an Stelle 0x%x' % (i, p))
PY
[ $ERG = 3 ] && exit 0; [ $ERG = 0 ] || exit $ERG
printf 'u:object_r:system_file:s0\0' > "$W/sel.bin"
cat > "$W/cmd" <<EOF
rm $P
write $W/neu.jar $P
sif $P mode 0100644
sif $P uid 0
sif $P gid 0
ea_set -f $W/sel.bin $P security.selinux
EOF
debugfs -w -f "$W/cmd" "$IMG" >"$W/log" 2>&1 || true
# Pruefen statt hoffen: zuruecklesen, Dateisystem pruefen
debugfs -R "dump $P $W/zurueck.jar" "$IMG" >/dev/null 2>&1 || true
cmp -s "$W/neu.jar" "$W/zurueck.jar" || { echo "FEHLER: services.jar im Abbild stimmt nicht, Abbild NICHT flashen" >&2; cat "$W/log" >&2; exit 1; }
debugfs -R "ea_list $P" "$IMG" 2>/dev/null | grep -q 'system_file' || { echo "FEHLER: SELinux-Etikett fehlt, Abbild NICHT flashen" >&2; exit 1; }
e2fsck -fn "$IMG" >"$W/log" 2>&1 || { echo "FEHLER: Dateisystem fehlerhaft, Abbild NICHT flashen" >&2; cat "$W/log" >&2; exit 1; }
echo "Fertig: $IMG ist geaendert, aber nicht geflasht."
