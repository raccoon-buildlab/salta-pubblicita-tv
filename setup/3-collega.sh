# Uso: sh 3-collega.sh CODICE   (YouTube sulla TV: Impostazioni > Collega con codice TV)
. /data/local/tmp/salta/setup/comune.sh
c=$(echo "$*" | tr -dc 0-9)
[ ${#c} -eq 12 ] || errore "il codice deve avere 12 cifre"
tx "$c" <<'EOF'
timeout 90 python pair.py "$1" 2>&1 </dev/null | tail -n 5
EOF
