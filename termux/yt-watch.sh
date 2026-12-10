#!/data/data/com.termux/files/usr/bin/bash
# Avvia iSponsorBlockTV solo quando YouTube e' in primo piano.
# Una sola sessione adb persistente: sul TV un ciclo legge la priorita' del
# processo YouTube (oom_score_adj = 0 -> in primo piano) e stampa solo i cambi.
DEV=127.0.0.1:5555; DATA=$HOME/isbtv; LOG=$DATA/watch.log; GRACE=60; PID=""
mkdir -p "$DATA"
# Una sola copia: il lock vale anche tra processi avviati da ADB e da Android,
# che con pgrep non si vedono tra loro. I figli chiudono il descrittore 9.
exec 9> "$DATA/watch.lock"
flock -n 9 || { echo "gia' attivo"; exit 0; }
log() { echo "$(date '+%m-%d %H:%M:%S') $*" >> "$LOG"; }
[ -f "$LOG" ] && tail -n 200 "$LOG" > "$LOG.tmp" && mv "$LOG.tmp" "$LOG"
log "watcher avviato"

running() { [ -n "$PID" ] && kill -0 "$PID" 2>/dev/null; }
start_isb() {
  running && return
  nice -n 10 python "$HOME/isbtv-lite.py" "$DATA" >> "$DATA/isbtv.log" 2>&1 9>&- &
  PID=$!; log "YouTube in primo piano -> avviato (pid $PID)"
}
stop_isb() {
  running || return
  kill "$PID"; sleep 2; kill -9 "$PID" 2>/dev/null
  log "YouTube chiuso da ${GRACE}s -> fermato"; PID=""
  tail -n 300 "$DATA/isbtv.log" > "$DATA/isbtv.tmp" && mv "$DATA/isbtv.tmp" "$DATA/isbtv.log"
}

PROBE='o=x;p=;while :;do [ -n "$p" ]&&[ -d /proc/$p ]||p=$(pidof com.google.android.youtube.tv);a=999;[ -n "$p" ]&&a=$(cat /proc/$p/oom_score_adj 2>/dev/null);[ "${a:-999}" -le 0 ]&&s=1||s=0;[ "$s" != "$o" ]&&echo $s&&o=$s;sleep 2;done'

while true; do
  adb connect $DEV >/dev/null 2>&1 </dev/null 9>&-
  st=0
  while true; do
    if [ "$st" = 0 ] && running; then to=$GRACE; else to=86400; fi
    if read -r -t $to line; then
      st=$line; [ "$st" = 1 ] && start_isb
    elif [ $? -gt 128 ]; then
      [ "$st" = 0 ] && stop_isb
    else
      break   # sessione adb caduta: riconnetti
    fi
  done < <(adb -s $DEV shell "$PROBE" 2>/dev/null </dev/null 9>&-)
  sleep 5
done
