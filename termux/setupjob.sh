. /data/data/com.termux/files/home/tx_env.sh
apt-get -y -o Dpkg::Options::=--force-confnew install termux-api 2>&1 | tail -n 2
chmod 700 $HOME/keepalive.sh
termux-job-scheduler --cancel-all 2>&1
timeout 60 termux-job-scheduler --job-id 7 -s $HOME/keepalive.sh --period-ms 900000 --persisted true 2>&1
echo "== pending"
timeout 30 termux-job-scheduler -p 2>&1
