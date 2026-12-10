# Sola lettura: stato del programma e ultime pubblicita' chiuse. Non mostra codici riservati.
. /data/local/tmp/salta/setup/comune.sh
tx <<'EOF'
flock -n isbtv/watch.lock true && echo "Controllo YouTube: FERMO" || echo "Controllo YouTube: attivo"
echo "Copie del controllo: $(pgrep -fc '^/.*bash .*/yt-watch.sh$')"
echo "Copie del programma: $(pgrep -fc 'python .*isbtv-lite.py')"
echo "--- ultimi avvii"; tail -n 5 isbtv/watch.log
echo "--- collegamento e pubblicita'"
grep -E 'INFO|WARN|ERROR' isbtv/isbtv.log 2>/dev/null | grep -E 'Connected|ricarico|chiusa|Posizione|ricomparsa|limite|Nessun evento|errore' \
  | sed -E 's/iSponsorBlockTV-[0-9a-f]+ - //' | tail -n 15
EOF
