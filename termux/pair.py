import asyncio, json, os, sys
import aiohttp
from iSponsorBlockTV import api_helpers, helpers

DATA = os.path.expanduser("~/isbtv")
os.makedirs(DATA, exist_ok=True)
TV_IP = os.environ.get("TV_IP", "")

async def main():
    cfg = helpers.Config(DATA)
    async with aiohttp.ClientSession() as ws:
        api = api_helpers.ApiHelper(cfg, ws)
        code = sys.argv[1] if len(sys.argv) > 1 else None
        if code:
            dev = await api.pair_with_code(code)
            devs = [dev] if dev else []
        else:
            devs = []
            async def collect():
                async for d in api.discover_youtube_devices_dial():
                    print("seen:", d, flush=True)
                    devs.append(d)
            try:
                await asyncio.wait_for(collect(), 40)
            except asyncio.TimeoutError:
                pass
            devs = [d for d in devs if d and TV_IP in json.dumps(d, default=str)] or devs
        print("FOUND:", json.dumps(devs, default=str))
        return devs

devs = asyncio.run(main())
devs = [d for d in devs if d]
if not devs:
    print("NO_DEVICE"); sys.exit(1)
conf = {
    "devices": [{"screen_id": d["screen_id"], "name": d.get("name", "TV"), "offset": 0} for d in devs[:1]],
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
with open(DATA + "/config.json", "w") as f:
    json.dump(conf, f, indent=2)
print("CONFIG_WRITTEN", conf["devices"])
