# Funzioni condivise. Gira sulla TV come utente "shell" (adb shell sh ...).
S=/data/local/tmp/salta
T=/data/data/com.termux/files
YT=com.google.android.youtube.tv

# Esegue in Termux lo script passato su stdin. Nei comandi che leggono stdin usare </dev/null.
tx() { { cat "$S/termux/tx_env.sh"; cat; } | run-as com.termux $T/usr/bin/bash -s "$@"; }
ha_run_as() { run-as com.termux id >/dev/null 2>&1; }
ha_bash() { run-as com.termux ls $T/usr/bin/bash >/dev/null 2>&1; }
errore() { echo "ERRORE: $*"; exit 1; }
