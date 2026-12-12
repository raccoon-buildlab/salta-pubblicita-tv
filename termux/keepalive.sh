#!/data/data/com.termux/files/usr/bin/sh
# Lanciato ogni 15 min da Android tramite Termux:API: avvia il controllo YouTube se non gira.
# Se il lock e' libero nessuna copia e' attiva (pgrep qui non basta).
# Il controllo resta in primo piano (exec): finche' e' un lavoro attivo di Termux,
# Android tiene viva l'app. In sottofondo verrebbe chiuso dopo circa un minuto.
if flock -n $HOME/isbtv/watch.lock true; then
  echo "$(date '+%m-%d %H:%M:%S') keepalive: riavvio watcher" >> $HOME/isbtv/watch.log
  exec $HOME/yt-watch.sh > /dev/null 2>&1 < /dev/null
fi
