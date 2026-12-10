. /data/data/com.termux/files/home/tx_env.sh
grep -q yt-watch $HOME/.bashrc 2>/dev/null || cat >> $HOME/.bashrc <<'EOF'
# avvia il controllo YouTube (salta pubblicita') se non gia' attivo
pgrep -f yt-watch.sh >/dev/null 2>&1 || (setsid nohup $HOME/yt-watch.sh >/dev/null 2>&1 < /dev/null &)
EOF
cat $HOME/.bashrc
pkill -f yt-watch.sh; pkill -f iSponsorBlockTV
sleep 1
echo "running now:"; pgrep -af "yt-watch|iSponsorBlockTV"
