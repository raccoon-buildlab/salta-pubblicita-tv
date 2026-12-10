import glob, sys
p = glob.glob(sys.prefix + "/lib/python3*/site-packages/iSponsorBlockTV/ytlounge.py")[0]
s = open(p, encoding="utf-8").read()
marker = "# PATCH: unmute solo se abbiamo silenziato noi"
if marker in s:
    print("gia' patchato")
    sys.exit(0)
old = '        if override or not self.volume_state.get("muted", "false") == mute_str:\n'
assert s.count(old) == 1, "punto non trovato"
new = (
    f"        {marker}\n"
    '        if not mute and not getattr(self, "_we_muted", False):\n'
    "            return\n"
    "        self._we_muted = mute\n" + old
)
s = s.replace(old, new)
open(p, "w", encoding="utf-8").write(s)
import py_compile; py_compile.compile(p, doraise=True)
print("patch applicata:", p)
