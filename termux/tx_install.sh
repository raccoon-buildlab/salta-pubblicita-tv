# Uso: bash tx_install.sh VERSIONE   (lanciato da setup/2-installa.sh)
APT="apt-get -y -o Dpkg::Options::=--force-confnew -o Dpkg::Options::=--force-confdef"
set -x
dpkg --configure -a --force-confnew
$APT update && $APT full-upgrade || exit 1
$APT install python android-tools termux-api util-linux clang make binutils libffi openssl || exit 1
# isbtv-lite.py estende le classi interne: la versione va tenuta fissa
pip install wheel "iSponsorBlockTV==$1" "pyytlounge==3.3.0"
