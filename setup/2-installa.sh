# Installa Python e iSponsorBlockTV. Esce con 0 = fatto, 2 = ancora in corso (rilanciare), 1 = errore.
. /data/local/tmp/salta/setup/comune.sh
tx <<'EOF'
VER=2.11.0
pronto() { command -v adb flock termux-job-scheduler >/dev/null && pip show iSponsorBlockTV 2>/dev/null </dev/null | grep -qx "Version: $VER"; }
if flock -n isbtv/install.lock true; then
  if pronto; then echo "INSTALLA_OK"; exit 0; fi
  rm -f install.log
  setsid nohup flock isbtv/install.lock bash tx_install.sh $VER > install.log 2>&1 </dev/null &
  sleep 3
fi
for i in $(seq 1 45); do
  flock -n isbtv/install.lock true && break
  sleep 2
done
tail -n 5 install.log
if ! flock -n isbtv/install.lock true; then echo "INSTALLA_IN_CORSO"; exit 2; fi
if pronto; then echo "INSTALLA_OK"; else echo "INSTALLA_FALLITA"; exit 1; fi
EOF
