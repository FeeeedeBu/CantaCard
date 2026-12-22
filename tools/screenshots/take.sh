#!/usr/bin/env bash
# Screenshot per la scheda di Google Play (1080×1920, italiano e inglese), fatti con la variante play
# di debug e le tessere inventate di cards.py. Gira SOLO su un emulatore già acceso con lo schermo
# 1080×1920 e i permessi di root (immagine "default" o "google_apis", non Play Store):
#
#   emulator -avd <nome> -read-only -no-snapshot -no-window -no-audio -no-boot-anim \
#            -skin 1080x1920
#   ./gradlew assemblePlayDebug
#   bash tools/screenshots/take.sh emulator-5554        # immagini in play/screenshots/
#   bash tools/screenshots/take.sh emulator-5554 en-US  # solo una lingua
#
# Cambia data, lingua dell'app e posizione dell'emulatore e CANCELLA i dati di CantaCard che ci sono
# sopra: con -read-only alla chiusura non resta niente. Data del 20 novembre: fuori dalla grafica
# delle feste. Niente rete: nessun logo di negozi veri può comparire.
set -euo pipefail
SERIAL="${1:?uso: take.sh <seriale dell emulatore, es. emulator-5554>}"
# Un telefono vero può essere collegato ad adb nello stesso momento: mai toccarlo.
[[ "$SERIAL" == emulator-* ]] || { echo "Solo su un emulatore, non su $SERIAL" >&2; exit 1; }
adb() { command "${ADB:-adb}" -s "$SERIAL" "$@"; }
export MSYS_NO_PATHCONV=1   # Git Bash non deve tradurre i percorsi del telefono

PKG=io.github.loller111.cantacard
APK=app/build/outputs/apk/play/debug/app-play-debug.apk
OUT=play/screenshots
TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT
NOW="$(date -u -d '2026-11-20 08:30:00' +%s)"   # 09:30 in Italia
card() { printf '00000000-0000-4000-8000-%012d' "$1"; }

[[ "$(adb shell wm size | tr -d '\r' | tail -1)" == *1080x1920 ]] || { echo "Serve uno schermo 1080x1920" >&2; exit 1; }
native() { if command -v cygpath >/dev/null; then cygpath -m "$1"; else echo "$1"; fi; }
python "$(native tools/screenshots/cards.py)" "$(native "$TMP")" "$NOW"
mkdir -p "$OUT"

adb root >/dev/null; sleep 2; adb wait-for-device
adb shell cmd connectivity airplane-mode enable
adb shell settings put global auto_time 0
adb shell settings put global auto_time_zone 0
adb shell setprop persist.sys.timezone Europe/Rome
adb shell date -u "@$NOW" >/dev/null
adb shell 'for s in window_animation_scale transition_animation_scale animator_duration_scale; do settings put global $s 0; done'

adb shell wm density 420
adb shell cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.gestural

adb install -r "$(native "$APK")" >/dev/null
adb shell settings put secure location_mode 3
adb emu geo fix 12.5 41.9 >/dev/null

demo() {
  adb shell settings put global sysui_demo_allowed 1
  b() { adb shell am broadcast -a com.android.systemui.demo -e command "$@" >/dev/null; }
  b enter
  b clock -e hhmm 0930
  b battery -e level 100 -e plugged false
  b network -e airplane hide -e wifi show -e level 4 -e fully true
  b network -e mobile hide
  b notifications -e visible false
}
# Si riprova finché la schermata non è disegnata: un'immagine quasi vuota pesa meno di 30 KB.
shot() {
  for _ in $(seq 15); do
    sleep 2
    adb exec-out screencap -p > "$OUT/$1.png"
    [[ $(wc -c < "$OUT/$1.png") -gt 30000 ]] && { echo "$OUT/$1.png"; return 0; }
  done
  echo "$1: schermata vuota" >&2; return 1
}
start() {
  adb shell am force-stop "$PKG"
  adb shell am start -W -n "$PKG/dev.cantacard.$1" "${@:2}" >/dev/null
}
# Aspetta (al massimo un minuto) che la schermata $1 sia in primo piano.
await() {
  for _ in $(seq 60); do
    adb shell dumpsys activity activities | grep topResumedActivity | grep -q "$1" && return 0
    sleep 1
  done
  echo "$1 non si è aperta" >&2; return 1
}
put() { adb shell "run-as $PKG sh -c 'mkdir -p files shared_prefs && cat > $2'" < "$1"; }

# Punti vendita spenti (niente invito né download); luoghi imparati accesi solo per "Qui vicino".
nearby() {
  adb shell am force-stop "$PKG"
  printf '<?xml version="1.0" encoding="utf-8"?>\n<map><boolean name="stores" value="false" /><boolean name="learned" value="%s" /></map>\n' "$1" > "$TMP/nearby.xml"
  put "$TMP/nearby.xml" shared_prefs/nearby.xml
}

demo
for lang in ${2:-it-IT en-US}; do
  p="${lang%%-*}"
  adb shell pm clear "$PKG" >/dev/null
  adb shell cmd locale set-app-locales "$PKG" --locales "$lang"
  put "$TMP/cards-$p.json" files/cards.json
  # Novità già viste: niente pallino sul menu.
  printf '<?xml version="1.0" encoding="utf-8"?>\n<map><int name="seen" value="99999" /></map>\n' > "$TMP/news.xml"
  put "$TMP/news.xml" shared_prefs/news.xml
  nearby false
  start MainActivity;                                                                  shot "$p-1-lista"
  start ShowCardActivity --es dev.cantacard.extra.CARD_ID "$(card 1)";                 shot "$p-2-tessera"
  start ShowCardActivity --es dev.cantacard.extra.CARD_ID "$(card 2)";                 shot "$p-3-tessera-qr"
  adb push "$(native "$TMP/foto-$p.png")" /data/local/tmp/foto.png >/dev/null
  adb shell "run-as $PKG sh -c 'mkdir -p files && cat /data/local/tmp/foto.png > files/foto.png'"
  start ShareImageActivity -a android.intent.action.SEND -t image/png \
    --eu android.intent.extra.STREAM "file:///data/data/$PKG/files/foto.png"
  await EditCardActivity; sleep 6;   # il pezzo di foto arriva dopo il modulo
                                                                                       shot "$p-4-piu-tessere"
  start EditCardActivity --es dev.cantacard.extra.EDIT_CARD_ID "$(card 4)";            shot "$p-5-modulo"
  nearby true
  put "$TMP/cards-$p.json" files/cards.json   # l'apertura delle tessere ne ha cambiato l'ordine
  adb shell pm grant "$PKG" android.permission.ACCESS_FINE_LOCATION
  adb shell pm grant "$PKG" android.permission.ACCESS_COARSE_LOCATION
  start MainActivity
  for _ in 1 2 3; do adb emu geo fix 12.5 41.9 >/dev/null; sleep 1; done;              shot "$p-6-qui-vicino"
  start SettingsActivity;                                                              shot "$p-7-impostazioni"
done

# Il Play vuole PNG a 24 bit, senza trasparenza.
python - "$OUT" <<'PY'
import glob, sys
from PIL import Image
for f in glob.glob(sys.argv[1] + "/*.png"):
    Image.open(f).convert("RGB").save(f, optimize=True)
PY
