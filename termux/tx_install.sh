set -x
APT="apt-get -y -o Dpkg::Options::=--force-confnew -o Dpkg::Options::=--force-confdef"
dpkg --configure -a --force-confnew 2>&1 | tail -3
$APT update 2>&1 | tail -2
$APT full-upgrade 2>&1 | tail -3
$APT install python android-tools clang make binutils libffi openssl 2>&1 | tail -3
python --version
pip install --upgrade pip wheel 2>&1 | tail -2
pip install iSponsorBlockTV 2>&1 | tail -25
iSponsorBlockTV --help 2>&1 | head -20
echo INSTALL_DONE
