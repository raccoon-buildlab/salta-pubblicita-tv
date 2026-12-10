. /data/data/com.termux/files/home/tx_env.sh
cp /data/local/tmp/yt-watch.sh $HOME/yt-watch.sh 2>/dev/null
mkdir -p $HOME/.termux/boot
chmod 700 $HOME/yt-watch.sh $HOME/.termux/boot/start-isbtv.sh
ls -la $HOME/yt-watch.sh $HOME/.termux/boot/
adb start-server >/dev/null 2>&1
adb connect 127.0.0.1:5555
sleep 2
adb devices
