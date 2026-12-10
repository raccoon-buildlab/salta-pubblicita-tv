. /data/data/com.termux/files/home/tx_env.sh
timeout 90 python pair.py $1 2>&1 | tail -n 15
