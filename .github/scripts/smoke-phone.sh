#!/usr/bin/env bash
# Test de fumée de Clairine sur téléphone : installe l'APK sur un émulateur de téléphone et
# l'utilise au doigt (appuis et glissés sur l'écran) : accueil, TV en direct, lecture et zapping,
# Films, Applis (épingler), Réglages, listes M3U, Claire, puis le mode lanceur (touche Accueil).
# Cherche enfin les plantages dans logcat.
set -u

APK=phone/build/outputs/apk/debug/phone-debug.apk
PKG=com.lionne.clairine.phone
OUT=smoke-phone-output
mkdir -p "$OUT"
fail=0

ok()   { echo "✅ $*"; }
ko()   { echo "❌ $*"; fail=1; }
info() { echo "ℹ️  $*"; }

key()  { adb shell input keyevent "$1"; sleep "${2:-1}"; }

dump_ui() { # $1 = nom du fichier
  adb shell rm -f /sdcard/ui.xml
  for _ in 1 2 3; do
    if adb shell uiautomator dump /sdcard/ui.xml 2>&1 | grep -q "dumped to"; then
      adb shell cat /sdcard/ui.xml > "$OUT/$1"
      echo "   [$1]"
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
    grep -o '\(text\|content-desc\)="[^"]\+"' "$OUT/$1" | sort -u | head -40 | sed 's/^/      /'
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

center() { # $1 = fichier, $2 = texte ou description (exacte d'abord, puis partielle) → « x y »
  python3 - "$OUT/$1" "$2" <<'PY'
import re, sys, xml.etree.ElementTree as ET
path, wanted = sys.argv[1], sys.argv[2]
try:
    nodes = list(ET.parse(path).iter("node"))
except Exception:
    nodes = []
for exact in (True, False):
    for node in nodes:
        for attr in ("text", "content-desc"):
            value = node.get(attr) or ""
            if value and ((value == wanted) if exact else (wanted in value)):
                box = [int(v) for v in re.findall(r"-?\d+", node.get("bounds", ""))]
                if len(box) == 4:
                    print((box[0] + box[2]) // 2, (box[1] + box[3]) // 2)
                    sys.exit(0)
sys.exit(1)
PY
}

tap() { # $1 = fichier (capture de l'écran courant), $2 = texte à toucher, $3 = pause
  local xy
  if xy=$(center "$1" "$2"); then
    adb shell input tap $xy
    sleep "${3:-2}"
  else
    ko "« $2 » introuvable à l'écran ($1)"
  fi
}

long_press() { # $1 = fichier, $2 = texte
  local xy
  if xy=$(center "$1" "$2"); then
    set -- $xy
    adb shell input swipe "$1" "$2" "$1" "$2" 900
    sleep 2
  else
    ko "« $2 » introuvable pour l'appui long"
  fi
}

screen_size() { adb shell wm size | grep -o '[0-9]\+x[0-9]\+' | tail -1; }

adb install -r "$APK" || { ko "installation de l'APK"; exit 1; }
adb logcat -c

# 1. Démarrage : accueil (lanceur) avec l'heure, Claire et les raccourcis
adb shell am start -W -n "$PKG/.PhoneActivity"
sleep 12
dump_ui home.xml
expect home.xml "CLAIRINE" "Accueil"
expect home.xml "Demande à Claire…" "Accueil (barre de Claire)"
expect home.xml "Raccourcis" "Accueil (dock)"
expect home.xml "Clairine comme écran d'accueil" "Accueil (proposition du mode lanceur)"
shot 01-accueil

# 2. Onglet TV : les chaînes du catalogue de démonstration
tap home.xml "TV"
dump_ui tv.xml
expect tv.xml "En direct · Tests" "TV en direct (catégorie)"
expect tv.xml "Direct de test HLS" "TV en direct (chaîne)"
shot 02-tv

# 3. Lecture d'une chaîne, puis zapping en glissant vers le haut
tap tv.xml "Direct de test HLS" 4
played "demo:test-live-akamai" "Lecteur (direct)"
size=$(screen_size)
w=${size%x*}; h=${size#*x}
# Les commandes se masquent seules pendant la lecture : un appui au centre les rappelle.
show_controls() { # $1 = fichier ; rappelle les commandes si elles sont masquées
  dump_ui "$1"
  if ! grep -qF 'content-desc="Retour"' "$OUT/$1"; then
    adb shell input tap $((h / 2)) $((w / 2))
    sleep 1
    dump_ui "$1"
  fi
}
show_controls player.xml
expect player.xml "Direct de test HLS" "Lecteur (titre)"
expect player.xml "Chaîne suivante" "Lecteur (commandes du direct)"
shot 03-lecteur
# Le lecteur passe en paysage : on glisse au milieu de l'écran, dans le sens de la hauteur actuelle.
adb shell input swipe $((w / 2)) $((h * 3 / 4)) $((w / 2)) $((h / 4)) 250
adb shell input swipe $((h / 2)) $((w * 3 / 4)) $((h / 2)) $((w / 4)) 250
sleep 3
played "demo:test-live-unified-hls" "Zapping (glisser vers le haut)"
sleep 10
dump_ui playing.xml
shot 04-zapping
if grep -qF "Lecture impossible" "$OUT/playing.xml"; then
  info "Lecture : erreur affichée (flux de test externe injoignable depuis la CI ?)"
else
  ok "Lecture : aucune erreur affichée"
fi

# 4. Retour : on revient à la TV en direct
key KEYCODE_BACK 3
dump_ui back.xml
expect back.xml "En direct · Tests" "Retour du lecteur"

# 5. Films : lecture de Tears of Steel
tap back.xml "Films"
dump_ui vod.xml
expect vod.xml "Tears of Steel" "Films"
shot 05-films
tap vod.xml "Tears of Steel" 4
played "demo:tears-of-steel" "Lecteur (film)"
sleep 6
show_controls vod-playing.xml
expect vod-playing.xml "Avancer de 10 secondes" "Lecteur (commandes du film)"
shot 06-film
key KEYCODE_BACK 3

# 6. Applis : le tiroir du lanceur, et épingler une application à l'accueil (appui long)
dump_ui before-apps.xml
tap before-apps.xml "Applis"
dump_ui apps.xml
expect apps.xml "Rechercher une application" "Applis (recherche)"
expect apps.xml "appui long pour épingler" "Applis (tiroir)"
shot 07-applis
pinned=""
for candidate in "Chrome" "Settings" "Paramètres" "Camera" "Contacts"; do
  if center apps.xml "$candidate" >/dev/null; then pinned="$candidate"; break; fi
done
if [ -n "$pinned" ]; then
  long_press apps.xml "$pinned"
  dump_ui pinned.xml
  # Le message ne reste que 3 s : la présence dans le dock est vérifiée plus loin (lanceur).
  if grep -qF "épinglé à l'accueil" "$OUT/pinned.xml"; then ok "Applis : $pinned épinglé"; else info "Message d'épinglage déjà disparu"; fi
else
  info "Aucune application connue dans le tiroir : épinglage non testé"
fi

# 7. Réglages : réglages du téléphone et réglages partagés avec la TV, puis les listes M3U
dump_ui before-settings.xml
tap before-settings.xml "Réglages"
dump_ui settings.xml
expect settings.xml "Voix de Claire" "Réglages (téléphone)"
expect settings.xml "Listes M3U" "Réglages (listes)"
expect settings.xml "Lanceur par défaut" "Réglages (lanceur)"
shot 08-reglages
tap settings.xml "Listes M3U"
dump_ui playlists.xml
expect playlists.xml "Ajouter une liste" "Listes M3U"
shot 09-listes
key KEYCODE_BACK 2

# 8. Claire : la sphère de l'en-tête ouvre la conversation ; « mets tears » lance le film
adb logcat -d > "$OUT/logcat.txt"
adb logcat -c
dump_ui before-claire.xml
tap before-claire.xml "Claire"
dump_ui claire.xml
expect claire.xml "Bonjour, je suis Claire" "Claire"
expect claire.xml "Écris à Claire…" "Claire (saisie)"
shot 10-claire
tap claire.xml "Écris à Claire…" 2
adb shell input text "mets%stears"
sleep 2
dump_ui claire-typed.xml
tap claire-typed.xml "Envoyer à Claire" 5
played "demo:tears-of-steel" "Claire (« mets tears » lance le film)"
shot 11-claire-lecture
key KEYCODE_BACK 3

# 9. Mode lanceur : Réglages → Lanceur par défaut (active l'alias HOME), puis Clairine devient
#    l'écran d'accueil (choisi ici par adb, comme le ferait l'utilisateur dans l'écran système).
dump_ui before-launcher.xml
tap before-launcher.xml "Réglages"
dump_ui settings-launcher.xml
tap settings-launcher.xml "Lanceur par défaut" 4
shot 12-choix-accueil
if adb shell pm dump "$PKG" | grep -A 3 "enabledComponents" | grep -q "ClairineHome"; then
  ok "Lanceur : alias ClairineHome activé par les Réglages"
else
  ko "Lanceur : alias ClairineHome non activé"
fi
adb shell cmd package set-home-activity "$PKG/$PKG.ClairineHome" \
  || adb shell cmd role add-role-holder android.app.role.HOME "$PKG" \
  || info "Impossible de choisir l'écran d'accueil par adb"
key KEYCODE_HOME 5
dump_ui launcher.xml
expect launcher.xml "Demande à Claire…" "Lanceur (touche Accueil)"
if adb shell dumpsys activity activities | grep -E "ResumedActivity" | grep -q "$PKG"; then
  ok "Lanceur : Clairine est l'écran affiché après Accueil"
else
  ko "Lanceur : Clairine n'est pas au premier plan après Accueil"
fi
if [ -n "$pinned" ]; then expect launcher.xml "$pinned" "Lanceur (application épinglée dans le dock)"; fi
shot 13-lanceur
key KEYCODE_BACK 2
dump_ui launcher-back.xml
expect launcher-back.xml "Demande à Claire…" "Lanceur (Retour ne quitte pas l'accueil)"
tap launcher-back.xml "TV"
key KEYCODE_HOME 4
dump_ui launcher-home.xml
expect launcher-home.xml "Demande à Claire…" "Lanceur (Accueil depuis un onglet)"

# 10. Plantages (journal complet : avant et après l'étape Claire)
adb logcat -d >> "$OUT/logcat.txt"
if grep -E "FATAL EXCEPTION|ANR in $PKG" "$OUT/logcat.txt" | grep -q .; then
  ko "Plantage détecté dans logcat"
  grep -A 30 "FATAL EXCEPTION" "$OUT/logcat.txt" | head -60
else
  ok "Aucun plantage dans logcat"
fi
echo "--- Journal Clairine ---"
grep -E " Clairine *:" "$OUT/logcat.txt" | sed 's/^/   /' | head -40

exit $fail
