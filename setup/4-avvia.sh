# Autorizza l'ADB interno, programma il controllo ogni 15 minuti e (ri)avvia. Si puo' ripetere.
. /data/local/tmp/salta/setup/comune.sh
tx <<'EOF'
D=127.0.0.1:5555
[ -s isbtv/config.json ] || { echo "ERRORE: manca config.json, eseguire prima 3-collega.sh"; exit 1; }
ok() { adb connect $D >/dev/null 2>&1 </dev/null; [ "$(adb -s $D get-state 2>/dev/null </dev/null)" = device ]; }
if ! ok; then
  echo "SULLA TV: accettare la richiesta di debug spuntando 'Consenti sempre' (3 minuti)"
  adb kill-server >/dev/null 2>&1 </dev/null
  for i in $(seq 1 36); do ok && break; sleep 5; done
  ok || { echo "ERRORE: ADB interno non autorizzato"; exit 1; }
fi

# ferma eventuali copie precedenti
pkill -f yt-watch.sh; pkill -f isbtv-lite.py; pkill -f bin/iSponsorBlockTV; sleep 2
pkill -9 -f yt-watch.sh; pkill -9 -f isbtv-lite.py; pkill -9 -f bin/iSponsorBlockTV

sed -i '/yt-watch\.sh/d;/avvia il controllo YouTube/d' .bashrc 2>/dev/null
echo '(setsid nohup $HOME/yt-watch.sh >/dev/null 2>&1 </dev/null &) # salta pubblicita' >> .bashrc

timeout 60 termux-job-scheduler --job-id 7 -s $HOME/keepalive.sh --period-ms 900000 --persisted true 2>&1 </dev/null
setsid nohup $HOME/yt-watch.sh >/dev/null 2>&1 </dev/null &
sleep 6
if flock -n isbtv/watch.lock true; then echo "AVVIA_FALLITO"; exit 1; else echo "AVVIA_OK"; fi
EOF
