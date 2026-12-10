#!/data/data/com.termux/files/usr/bin/sh
# Lanciato ogni 15 min da Android: riavvia il controllo YouTube se non gira.
# Se il lock e' libero nessuna copia e' attiva (pgrep qui non basta).
if flock -n $HOME/isbtv/watch.lock true; then
  echo "$(date '+%m-%d %H:%M:%S') keepalive: riavvio watcher" >> $HOME/isbtv/watch.log
  setsid nohup $HOME/yt-watch.sh > /dev/null 2>&1 < /dev/null &
fi
