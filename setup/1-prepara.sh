# Permessi di Android e copia dei file in Termux. Si puo' ripetere.
. /data/local/tmp/salta/setup/comune.sh
for p in com.termux com.termux.api; do pm path $p >/dev/null 2>&1 || errore "manca l'app $p"; done
ha_run_as || errore "run-as non funziona: serve Termux GitHub debug"

if ! ha_bash; then
  echo "Primo avvio di Termux (fino a 3 minuti)..."
  am start -n com.termux/.app.TermuxActivity >/dev/null
  i=0; while ! ha_bash; do i=$((i+1)); [ $i -gt 36 ] && errore "Termux non ha completato il primo avvio"; sleep 5; done
  sleep 5; input keyevent KEYCODE_HOME
fi

for p in com.termux com.termux.api; do
  dumpsys deviceidle whitelist +$p >/dev/null
  appops set $p SYSTEM_ALERT_WINDOW allow
done

run-as com.termux mkdir -p $T/home/isbtv || errore "non riesco a scrivere in Termux"
for f in tx_env.sh tx_install.sh pair.py isbtv-lite.py yt-watch.sh keepalive.sh; do
  run-as com.termux sh -c "cat > $T/home/$f && chmod 700 $T/home/$f" < $S/termux/$f || errore "copia di $f"
done
echo "PREPARA_OK"
