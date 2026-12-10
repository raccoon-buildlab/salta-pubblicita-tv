# Ferma tutto e toglie i file del progetto. Termux resta installato.
. /data/local/tmp/salta/setup/comune.sh
tx <<'EOF'
timeout 30 termux-job-scheduler --cancel --job-id 7 >/dev/null 2>&1 </dev/null
sed -i '/yt-watch\.sh/d;/avvia il controllo YouTube/d' .bashrc 2>/dev/null
pkill -f yt-watch.sh; pkill -f isbtv-lite.py; sleep 2; pkill -9 -f yt-watch.sh; pkill -9 -f isbtv-lite.py
rm -rf isbtv isbtv-lite.py yt-watch.sh keepalive.sh pair.py tx_env.sh tx_install.sh install.log .termux/boot/start-isbtv.sh
EOF
for p in com.termux com.termux.api; do
  dumpsys deviceidle whitelist -$p >/dev/null
  appops set $p SYSTEM_ALERT_WINDOW default
done
rm -rf $S
echo "DISINSTALLA_OK"
