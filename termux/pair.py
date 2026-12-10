# Uso: python pair.py CODICE
# Collega la TV e scrive ~/isbtv/config.json. Non stampa lo screen_id: e' riservato.
import asyncio, json, os, sys
import aiohttp
from iSponsorBlockTV import api_helpers, helpers

DATA = os.path.expanduser("~/isbtv")
PATH = os.path.join(DATA, "config.json")
os.makedirs(DATA, exist_ok=True)


async def pair(code):
    async with aiohttp.ClientSession() as ws:
        return await api_helpers.ApiHelper(helpers.Config(DATA), ws).pair_with_code(code)


dev = asyncio.run(pair(sys.argv[1]))
if not dev:
    print("COLLEGA_FALLITO: codice sbagliato o scaduto")
    sys.exit(1)
conf = {
    "devices": [{"screen_id": dev["screen_id"], "name": dev.get("name", "TV"), "offset": 0}],
    "apikey": "",
    "skip_categories": ["sponsor", "selfpromo", "intro", "outro", "interaction"],
    "channel_whitelist": [],
    "skip_count_tracking": True,
    "mute_ads": True,
    "skip_ads": True,
    "minimum_skip_length": 1,
    "auto_play": True,
    "join_name": "Salta pubblicita",
    "use_proxy": False,
}
with open(os.open(PATH, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600), "w") as f:
    json.dump(conf, f, indent=2)
print("COLLEGA_OK:", conf["devices"][0]["name"])
