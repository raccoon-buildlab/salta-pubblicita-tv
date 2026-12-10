# Sola lettura: dice se questa TV e' adatta. Esce con 0 se fattibile, 1 se no.
. /data/local/tmp/salta/setup/comune.sh
no=0
blocco() { echo "BLOCCO: $*"; no=1; }
avviso() { echo "ATTENZIONE: $*"; }

sdk=$(getprop ro.build.version.sdk); abi=$(getprop ro.product.cpu.abi)
ram=$(($(grep MemTotal /proc/meminfo | tr -dc 0-9) / 1024))
libero=$(($(df -k /data | tail -1 | awk '{print $4}') / 1024))
echo "Modello: $(getprop ro.product.manufacturer) $(getprop ro.product.model)"
echo "Android: $(getprop ro.build.version.release) (SDK $sdk)"
echo "Processore: $abi"
echo "RAM: $ram MB, spazio libero: $libero MB"

pm list features | grep -q android.software.leanback || blocco "non risulta una Android TV o Google TV"
[ "$sdk" -ge 24 ] || blocco "serve Android 7 o superiore"
[ "$sdk" -eq 34 ] || avviso "provato solo con SDK 34 (Android 14)"
case "$abi" in armeabi-v7a|arm64-v8a|x86|x86_64) ;; *) blocco "processore non supportato da Termux";; esac
[ "$ram" -ge 1400 ] || avviso "poca RAM: Android potrebbe chiudere il programma"

pm path $YT >/dev/null 2>&1 || blocco "manca l'app YouTube ufficiale per Android TV ($YT)"

if pm path com.termux >/dev/null 2>&1; then
  if ha_run_as; then echo "Termux: gia' presente e utilizzabile"
  else blocco "Termux e' presente ma non e' la versione GitHub debug: NON rimuoverlo senza chiedere, si perdono i suoi dati"; fi
else
  echo "Termux: da installare"
  [ "$libero" -ge 1500 ] || blocco "servono almeno 1500 MB liberi"
fi

if netstat -ltn 2>/dev/null | grep -q ':5555 '; then echo "ADB di rete: attivo sulla porta 5555"
else blocco "ADB non e' in ascolto sulla porta 5555, che il programma usa dall'interno della TV"; fi

if [ $no = 0 ]; then echo "ESITO: FATTIBILE"; else echo "ESITO: NON FATTIBILE"; fi
exit $no
