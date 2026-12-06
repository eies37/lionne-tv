#!/usr/bin/env bash
# Test de fumée de Clairine TV V4 : installe l'APK sur l'émulateur et pilote l'interface
# à la télécommande (touches D-pad) : accueil, direct, zapping, orbite, VOD, Paramètres,
# Applications, Gaming Hub et Claire. Cherche enfin les plantages dans logcat.
set -u

APK=app/build/outputs/apk/debug/app-debug.apk
OUT=smoke-output
mkdir -p "$OUT"
fail=0

ok()   { echo "✅ $*"; }
ko()   { echo "❌ $*"; fail=1; }
info() { echo "ℹ️  $*"; }

key()  { adb shell input keyevent "$1"; sleep "${2:-1}"; }

dump_ui() { # $1 = nom du fichier
  adb shell rm -f /sdcard/ui.xml
  for _ in 1 2 3; do
    if adb shell uiautomator dump /sdcard/ui.xml 2>&1 | tee -a "$OUT/uiautomator.log" | grep -q "dumped to"; then
      adb shell cat /sdcard/ui.xml > "$OUT/$1"
      echo "   [$1]"; focused "$1"
      return 0
    fi
    sleep 2
  done
  echo "" > "$OUT/$1"
  info "uiautomator dump impossible pour $1"
}

focused() { # $1 = fichier : élément qui a le focus (texte ou description)
  python3 - "$OUT/$1" <<'PY2'
import sys, xml.etree.ElementTree as ET
try:
    nodes = [n for n in ET.parse(sys.argv[1]).iter("node") if n.get("focused") == "true"]
except Exception:
    nodes = []
print("      focus : " + (" | ".join((n.get("text") or n.get("content-desc") or n.get("class") or "?") for n in nodes) or "aucun"))
PY2
}

expect() { # $1 = fichier, $2 = texte attendu, $3 = étape
  if grep -qF "$2" "$OUT/$1"; then
    ok "$3 : « $2 » affiché"
  else
    ko "$3 : « $2 » absent. Textes à l'écran :"
    grep -o 'text="[^"]\+"' "$OUT/$1" | sort -u | head -30 | sed 's/^/      /'
  fi
}

played() { # $1 = identifiant du contenu, $2 = étape : lecture lancée d'après le journal Clairine
  if adb logcat -d -s Clairine | grep -q "lecture : $1"; then
    ok "$2 : lecture de $1 lancée"
  else
    ko "$2 : lecture de $1 non lancée"
  fi
}

shot() { # $1 = nom de la capture
  adb shell screencap -p "/sdcard/$1.png" && adb pull "/sdcard/$1.png" "$OUT/$1.png" >/dev/null
}

# 0. Disponibilité des flux de démonstration (externes : simple avertissement)
echo "--- Flux de démonstration ---"
grep -o '"url": *"[^"]*"' app/src/main/assets/catalog-demo.json | sed 's/.*"\(http[^"]*\)"/\1/' | while read -r url; do
  code=$(curl -s -o /dev/null -w "%{http_code}" -L --max-time 15 "$url")
  if [ "$code" = "200" ]; then ok "HTTP $code $url"; else info "HTTP $code $url"; fi
done

adb install -r "$APK" || { ko "installation de l'APK"; exit 1; }
adb logcat -c

# 1. Démarrage : accueil V4, orbite de la TV en direct
adb shell am start -W -n com.lionne.tv/.MainActivity
sleep 15
dump_ui home.xml
expect home.xml "Clairine TV" "Accueil"
expect home.xml "TV en direct" "Accueil (espace)"
expect home.xml "En direct · Tests" "Accueil (catégorie)"
expect home.xml "Direct de test HLS" "Accueil (orbite)"
shot 01-accueil

# 2. OK sur la carte de devant : lecture du direct
key KEYCODE_DPAD_CENTER 2
dump_ui player.xml
played "demo:test-live-akamai" "Lecteur (direct)"
expect player.xml "Direct de test HLS" "Lecteur"

# 3. Zapping vers la chaîne suivante
key KEYCODE_DPAD_UP 2
dump_ui zap.xml
expect zap.xml "changer de chaîne" "Zapping (toujours dans le lecteur)"
expect zap.xml "Direct de test Unified" "Zapping"

# 4. Laisser la lecture tourner, puis chercher une erreur de lecture
sleep 20
dump_ui playing.xml
shot 02-lecteur
if grep -qF "Lecture impossible" "$OUT/playing.xml"; then
  info "Lecture : erreur affichée (flux de test externe injoignable depuis la CI ?)"
else
  ok "Lecture : aucune erreur affichée après 20 s"
fi

# 5. Retour à l'accueil, puis rotation de l'orbite (▶) et lecture de la carte suivante
key KEYCODE_BACK 3
dump_ui back.xml
expect back.xml "Direct de test HLS" "Retour à l'accueil"
key KEYCODE_DPAD_RIGHT 2
shot 03-orbite
key KEYCODE_DPAD_CENTER 2
dump_ui orbit-play.xml
# Le bandeau du lecteur ne reste que 4 s : le journal fait foi.
played "demo:test-live-unified-hls" "Orbite (▶ puis OK)"
key KEYCODE_BACK 3

# 6. Menu (Retour) → Vidéo à la demande (▼) → orbite (▶) → lecture d'un film
key KEYCODE_BACK 1
key KEYCODE_DPAD_DOWN 2
key KEYCODE_DPAD_RIGHT 2
dump_ui vod-hub.xml
expect vod-hub.xml "Vidéo à la demande" "Espace VOD"
expect vod-hub.xml "À la demande · Films libres" "Espace VOD (catégorie)"
expect vod-hub.xml "Big Buck Bunny" "Espace VOD (orbite)"
shot 04-vod
key KEYCODE_DPAD_CENTER 2
dump_ui vod.xml
played "demo:big-buck-bunny" "Lecture VOD"
sleep 15
dump_ui vod-playing.xml
if grep -qF "Lecture impossible" "$OUT/vod-playing.xml"; then
  info "Lecture VOD : erreur affichée (flux de test externe injoignable depuis la CI ?)"
else
  ok "Lecture VOD : aucune erreur affichée après 15 s"
fi
key KEYCODE_DPAD_CENTER 2
dump_ui vod-pause.xml
expect vod-pause.xml "En pause" "Pause VOD"
expect vod-pause.xml "Big Buck Bunny" "Pause VOD (titre)"
expect vod-pause.xml "Films libres" "Pause VOD (catégorie)"
expect vod-pause.xml " / " "Pause VOD (position)"
key KEYCODE_BACK 3

# 7. Paramètres : menu → ▼ ▼ ▼ (Gaming, Applications, Paramètres) → orbite → Listes M3U
key KEYCODE_BACK 1
key KEYCODE_DPAD_DOWN 1
key KEYCODE_DPAD_DOWN 1
key KEYCODE_DPAD_DOWN 2
dump_ui settings-hub.xml
expect settings-hub.xml "Réglages" "Espace Paramètres"
expect settings-hub.xml "Listes M3U" "Espace Paramètres"
shot 05-parametres
key KEYCODE_DPAD_RIGHT 1
key KEYCODE_DPAD_CENTER 2
dump_ui settings.xml
expect settings.xml "Listes M3U" "Paramètres M3U"
expect settings.xml "Ajouter une liste" "Paramètres M3U"
key KEYCODE_DPAD_RIGHT 1
key KEYCODE_DPAD_CENTER 2
dump_ui settings-add.xml
expect settings-add.xml "Adresse de la liste M3U" "Paramètres M3U (ajout)"
key KEYCODE_BACK 1
key KEYCODE_BACK 2
dump_ui settings-close.xml
if grep -qF "Ajouter une liste" "$OUT/settings-close.xml"; then
  key KEYCODE_BACK 2
fi
dump_ui home-final.xml
expect home-final.xml "Clairine TV" "Retour des Paramètres"
expect home-final.xml "Réglages" "Retour des Paramètres"

# 7 bis. Affichage (▼) : profils de performances, choix d'un profil puis retour à « Intelligent »
key KEYCODE_DPAD_DOWN 2
dump_ui display.xml
expect display.xml "Affichage" "Profils d'affichage"
expect display.xml "Ultra léger" "Profils d'affichage"
expect display.xml "Intelligent" "Profils d'affichage"
shot 10-affichage
key KEYCODE_DPAD_CENTER 1
dump_ui display-set.xml
expect display-set.xml "affichage : Ultra léger" "Choix du profil"
key KEYCODE_DPAD_RIGHT 1
key KEYCODE_DPAD_RIGHT 1
key KEYCODE_DPAD_RIGHT 1
key KEYCODE_DPAD_CENTER 1
dump_ui display-smart.xml
expect display-smart.xml "affichage : Intelligent" "Retour au profil Intelligent"
key KEYCODE_DPAD_UP 1

# 8. Applications installées (menu → ▲)
key KEYCODE_BACK 1
key KEYCODE_DPAD_UP 3
dump_ui apps.xml
expect apps.xml "Applications" "Espace Applications"
if grep -qE "Applications TV|Autres applications" "$OUT/apps.xml"; then
  ok "Espace Applications : applications installées listées"
else
  ko "Espace Applications : aucune application listée"
fi
shot 06-applications

# 9. Gaming Hub (▲)
key KEYCODE_DPAD_UP 2
dump_ui gaming.xml
expect gaming.xml "Gaming Hub" "Gaming Hub"
expect gaming.xml "Cloud gaming" "Gaming Hub"
expect gaming.xml "GeForce NOW" "Gaming Hub"
expect gaming.xml "Steam Link" "Gaming Hub"
shot 07-gaming

# 9 bis. Cloud gaming dans le navigateur intégré (Xbox Cloud Gaming n'est pas installé sur l'émulateur)
key KEYCODE_DPAD_RIGHT 1
key KEYCODE_DPAD_CENTER 4
dump_ui browser.xml
expect browser.xml "Curseur" "Navigateur intégré"
expect browser.xml "Plein écran" "Navigateur intégré"
expect browser.xml "Xbox Cloud Gaming" "Navigateur intégré"
shot 11-navigateur
key KEYCODE_BACK 2
dump_ui browser-back.xml
expect browser-back.xml "Cloud gaming" "Retour au Gaming Hub"

# 10. Claire : touche Menu (≡) comme sur la télécommande Fire TV, demande écrite « mets tears »
key KEYCODE_MENU 3
dump_ui claire.xml
expect claire.xml "Bonjour, je suis Claire" "Claire"
expect claire.xml "Mets Big Buck Bunny" "Claire (suggestions)"
shot 08-claire
adb shell input text "mets%stears"
sleep 1
key KEYCODE_ENTER 1
dump_ui claire-play.xml
expect claire-play.xml "Tears of Steel" "Claire (« mets tears » lance le film)"
# Le bandeau du lecteur disparaît après quelques secondes : le journal fait foi.
if adb logcat -d -s Clairine | grep -q "lecture : .*tears-of-steel"; then
  ok "Claire : lecture de Tears of Steel lancée"
else
  ko "Claire : la lecture de Tears of Steel n'a pas été lancée"
fi
shot 09-claire-lecture
key KEYCODE_BACK 3
dump_ui claire-back.xml
expect claire-back.xml "Clairine TV" "Retour après Claire"

# 11. Plantages et erreurs du lecteur
adb logcat -d > "$OUT/logcat.txt"
if grep -E "FATAL EXCEPTION|has died|ANR in com.lionne.tv" "$OUT/logcat.txt"; then
  ko "Plantage détecté dans logcat"
  grep -A 30 "FATAL EXCEPTION" "$OUT/logcat.txt" | head -60
else
  ok "Aucun plantage dans logcat"
fi
echo "--- Journal Clairine (focus, touches) ---"
grep -E " Clairine *:" "$OUT/logcat.txt" | sed 's/^/   /' | head -80
echo "--- Erreurs du lecteur (logcat) ---"
grep -E "ExoPlayerImplInternal|PlaybackException" "$OUT/logcat.txt" | head -20 || true

exit $fail
