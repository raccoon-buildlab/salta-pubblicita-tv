. /data/local/tmp/tx_env.sh 2>/dev/null
cd $HOME
python -c "import ast,sys;ast.parse(open(sys.argv[1]).read())" /data/local/tmp/isbtv-lite.py || { echo SYNTAX ERR; exit 1; }
cp /data/local/tmp/isbtv-lite.py $HOME/isbtv-lite.py
rm -f $HOME/adlab.py $HOME/adlab.log
pkill -f yt-watch.sh; pkill -f isbtv-lite.py; sleep 2
setsid nohup $HOME/yt-watch.sh > /dev/null 2>&1 < /dev/null &
sleep 15
tail -n 2 $HOME/isbtv/watch.log
tail -n 5 $HOME/isbtv/isbtv.log | cut -c1-23,108-200
