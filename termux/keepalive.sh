#!/data/data/com.termux/files/usr/bin/sh
# Lanciato ogni 15 min da Android: riavvia il controllo YouTube se non gira.
if ! pgrep -f yt-watch.sh >/dev/null 2>&1; then
  echo "$(date '+%m-%d %H:%M:%S') keepalive: riavvio watcher" >> $HOME/isbtv/watch.log
  setsid nohup $HOME/yt-watch.sh > /dev/null 2>&1 < /dev/null &
fi
