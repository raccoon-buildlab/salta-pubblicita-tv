#!/data/data/com.termux/files/usr/bin/bash
# Avvia iSponsorBlockTV solo quando YouTube e' in primo piano sulla TV.
YT=com.google.android.youtube.tv
DEV=127.0.0.1:5555
DATA=$HOME/isbtv
LOG=$HOME/isbtv/watch.log
GRACE=60          # secondi fuori da YouTube prima di fermarlo
PID=""
away=0

log() { echo "$(date '+%m-%d %H:%M:%S') $*" >> "$LOG"; }
# tieni il log corto
[ -f "$LOG" ] && tail -n 200 "$LOG" > "$LOG.tmp" && mv "$LOG.tmp" "$LOG"

pgrep -f yt-watch.sh | grep -v $$ | grep -q . && { echo "gia' attivo"; exit 0; }
log "watcher avviato"

running() { [ -n "$PID" ] && kill -0 "$PID" 2>/dev/null; }

while true; do
  adb connect $DEV >/dev/null 2>&1
  focus=$(adb -s $DEV shell "dumpsys window | grep -m1 mCurrentFocus" 2>/dev/null)
  if echo "$focus" | grep -q "$YT"; then
    away=0
    if ! running; then
      iSponsorBlockTV -d "$DATA" start >> "$DATA/isbtv.log" 2>&1 &
      PID=$!
      log "YouTube aperto -> avviato (pid $PID)"
    fi
  else
    if running; then
      away=$((away+4))
      if [ $away -ge $GRACE ]; then
        kill "$PID" 2>/dev/null; sleep 2; kill -9 "$PID" 2>/dev/null
        log "YouTube chiuso da ${GRACE}s -> fermato"
        PID=""; away=0
        [ -f "$DATA/isbtv.log" ] && tail -n 300 "$DATA/isbtv.log" > "$DATA/i.tmp" && mv "$DATA/i.tmp" "$DATA/isbtv.log"
      fi
    fi
  fi
  sleep 4
done
