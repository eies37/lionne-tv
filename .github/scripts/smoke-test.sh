#!/usr/bin/env bash
# Test de fumée : installe l'APK sur l'émulateur, vérifie l'accueil, lance une chaîne,
# zappe, revient à l'accueil et cherche les plantages dans logcat.
set -u

APK=app/build/outputs/apk/debug/app-debug.apk
OUT=smoke-output
mkdir -p "$OUT"
fail=0

ok()   { echo "✅ $*"; }
ko()   { echo "❌ $*"; fail=1; }
info() { echo "ℹ️  $*"; }

dump_ui() { # $1 = nom du fichier
  adb shell rm -f /sdcard/ui.xml
  for _ in 1 2 3; do
    if adb shell uiautomator dump /sdcard/ui.xml 2>&1 | tee -a "$OUT/uiautomator.log" | grep -q "dumped to"; then
      adb shell cat /sdcard/ui.xml > "$OUT/$1"
      return 0
    fi
    sleep 2
  done
  echo "" > "$OUT/$1"
  info "uiautomator dump impossible pour $1"
}

expect() { # $1 = fichier, $2 = texte attendu, $3 = étape
  if grep -qF "$2" "$OUT/$1"; then
    ok "$3 : « $2 » affiché"
  else
    ko "$3 : « $2 » absent. Textes à l'écran :"
    grep -o 'text="[^"]\+"' "$OUT/$1" | sort -u | head -20 | sed 's/^/      /'
    echo "      --- début du fichier $1 ---"
    head -c 4000 "$OUT/$1" | sed 's/></>\n</g' | grep -o '\(class\|text\|resource-id\|content-desc\)="[^"]*"' | head -40 | sed 's/^/      /'
  fi
}

# 0. Disponibilité des flux de démonstration (externes : simple avertissement)
echo "--- Flux de démonstration ---"
grep -o '"url": *"[^"]*"' app/src/main/assets/catalog-demo.json | sed 's/.*"\(http[^"]*\)"/\1/' | while read -r url; do
  code=$(curl -s -o /dev/null -w "%{http_code}" -L --max-time 15 "$url")
  if [ "$code" = "200" ]; then ok "HTTP $code $url"; else info "HTTP $code $url"; fi
done

adb install -r "$APK" || { ko "installation de l'APK"; exit 1; }
adb logcat -c
# TV reference viewport: 1920x1080 pixels at 240 dpi = 1280x720 dp.
adb shell wm size 1920x1080 || exit 1
adb shell wm density 240 || exit 1
adb shell wm size
adb shell wm density

# 1. Démarrage et accueil
adb shell am start -W -n com.lionne.tv/.MainActivity
sleep 15
dump_ui home.xml
expect home.xml "Clairine TV" "Accueil"
expect home.xml "En direct · Tests" "Accueil"
expect home.xml "Direct de test HLS" "Accueil"
adb shell screencap -p /sdcard/home.png && adb pull /sdcard/home.png "$OUT/home.png" >/dev/null

# 2. OK sur la première vignette (focus initial) : lecture du direct
adb shell input keyevent KEYCODE_DPAD_CENTER
sleep 2
dump_ui player.xml
expect player.xml "EN DIRECT" "Lecteur"
expect player.xml "Direct de test HLS" "Lecteur"

# 3. Zapping vers la chaîne suivante
adb shell input keyevent KEYCODE_DPAD_UP
sleep 2
dump_ui zap.xml
expect zap.xml "Direct de test DASH" "Zapping"

# 4. Laisser la lecture tourner, puis chercher une erreur de lecture
sleep 20
dump_ui playing.xml
adb shell screencap -p /sdcard/player.png && adb pull /sdcard/player.png "$OUT/player.png" >/dev/null
if grep -qF "Lecture impossible" "$OUT/playing.xml"; then
  info "Lecture : erreur affichée (flux de test externe injoignable depuis la CI ?)"
else
  ok "Lecture : aucune erreur affichée après 20 s"
fi

# 5. Retour à l'accueil
adb shell input keyevent KEYCODE_BACK
sleep 3
dump_ui back.xml
expect back.xml "Direct de test HLS" "Retour à l'accueil"

# 6. Rangée suivante (vidéo à la demande), puis lecture d'un film
adb shell input keyevent KEYCODE_DPAD_DOWN
sleep 2
dump_ui vod-row.xml
expect vod-row.xml "Big Buck Bunny" "Rangée VOD"
adb shell input keyevent KEYCODE_DPAD_CENTER
sleep 2
dump_ui vod.xml
expect vod.xml "Big Buck Bunny" "Lecture VOD"
expect vod.xml "Films libres" "Lecture VOD"
expect vod.xml " / " "Lecture VOD (position)"
sleep 15
dump_ui vod-playing.xml
adb shell screencap -p /sdcard/vod.png && adb pull /sdcard/vod.png "$OUT/vod.png" >/dev/null
if grep -qF "Lecture impossible" "$OUT/vod-playing.xml"; then
  info "Lecture VOD : erreur affichée (flux de test externe injoignable depuis la CI ?)"
else
  ok "Lecture VOD : aucune erreur affichée après 15 s"
fi
adb shell input keyevent KEYCODE_DPAD_CENTER
sleep 2
dump_ui vod-pause.xml
expect vod-pause.xml "En pause" "Pause VOD"
adb shell input keyevent KEYCODE_BACK
sleep 3

# 7. Paramètres : naviguer au D-pad et vérifier la destination réelle.
# Le menu horizontal a changé : ne plus supposer que deux pressions suffisent.
focused_button() {
  python3 - "$OUT/$1" "$2" <<'PYFOCUS'
import sys, xml.etree.ElementTree as ET
try:
    root = ET.parse(sys.argv[1]).getroot()
    label = sys.argv[2]
    found = any(n.get("focused") == "true" and any(
        x.get("text") == label or x.get("content-desc") == label
        for x in n.iter()) for n in root.iter("node"))
    sys.exit(0 if found else 1)
except (ET.ParseError, OSError):
    sys.exit(1)
PYFOCUS
}

focus_via_keys() {
  local label="$1"; shift
  dump_ui focus-search.xml
  if focused_button focus-search.xml "$label"; then return 0; fi
  for key in "$@"; do
    adb shell input keyevent "$key"
    sleep 0.4
    dump_ui focus-search.xml
    if focused_button focus-search.xml "$label"; then return 0; fi
  done
  return 1
}

if focus_via_keys "Paramètres" KEYCODE_DPAD_UP KEYCODE_DPAD_UP KEYCODE_DPAD_UP KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT KEYCODE_DPAD_RIGHT; then
  adb shell input keyevent KEYCODE_DPAD_CENTER
  sleep 2
  dump_ui settings.xml
  expect settings.xml "Listes M3U" "Paramètres"
  expect settings.xml "Ajouter une liste" "Paramètres"
  adb shell screencap -p /sdcard/settings.png && adb pull /sdcard/settings.png "$OUT/settings.png" >/dev/null
  if focus_via_keys "Ajouter une liste" KEYCODE_DPAD_RIGHT KEYCODE_DPAD_LEFT KEYCODE_DPAD_UP KEYCODE_DPAD_RIGHT KEYCODE_DPAD_DOWN KEYCODE_DPAD_RIGHT; then
    adb shell input keyevent KEYCODE_DPAD_CENTER
    sleep 2
    dump_ui settings-add.xml
    expect settings-add.xml "Adresse de la liste M3U" "Paramètres (ajout)"
    adb shell input keyevent KEYCODE_BACK
    sleep 1
    dump_ui settings-close.xml
    if grep -qF "Adresse de la liste M3U" "$OUT/settings-close.xml"; then
      adb shell input keyevent KEYCODE_BACK
      sleep 1
    fi
  else
    ko "Navigation D-pad : bouton Ajouter une liste inaccessible"
  fi
  adb shell input keyevent KEYCODE_BACK
  sleep 2
  dump_ui settings-close.xml
  if grep -qF "Listes M3U" "$OUT/settings-close.xml"; then
    adb shell input keyevent KEYCODE_BACK
    sleep 2
  fi
  dump_ui home-final.xml
  expect home-final.xml "Clairine TV" "Retour des Paramètres"
  expect home-final.xml "● Média" "Retour vers la médiathèque"
  if ! grep -qF "Direct de test HLS" "$OUT/home-final.xml" && ! grep -qF "Big Buck Bunny" "$OUT/home-final.xml"; then
    ko "Retour des Paramètres : aucune vignette média visible"
  else
    ok "Retour des Paramètres : contenu média visible"
  fi
else
  ko "Navigation D-pad : bouton Paramètres inaccessible"
  cp "$OUT/focus-search.xml" "$OUT/settings-focus-failed.xml"
fi

# 8. Plantages et erreurs du lecteur
adb logcat -d > "$OUT/logcat.txt"
if grep -E "FATAL EXCEPTION|has died|ANR in com.lionne.tv" "$OUT/logcat.txt"; then
  ko "Plantage détecté dans logcat"
else
  ok "Aucun plantage dans logcat"
fi
echo "--- Erreurs du lecteur (logcat) ---"
grep -E "ExoPlayerImplInternal|PlaybackException" "$OUT/logcat.txt" | head -20 || true
echo "--- Lecteur : formats décodés (logcat) ---"
grep -E "MediaCodec|codec" "$OUT/logcat.txt" | grep -i "com.lionne\|exo\|c2\." | head -5 || true

exit $fail
