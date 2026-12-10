import asyncio, json, logging, sys, types
import iSponsorBlockTV
for _m in ("chromecast_client", "dial_client"):
    sys.modules["iSponsorBlockTV." + _m] = types.ModuleType(_m)
from iSponsorBlockTV import ytlounge
import aiohttp

class Cfg: join_name = "Salta pubblicita"; mute_ads = False; skip_ads = False; auto_play = True
class Api:
    async def get_segments(self, v): return []
vol = {}
class L(ytlounge.YtLoungeApi):
    async def _process_event(self, t, a):
        if t == "onVolumeChanged": vol.update(a[0]); print("volume:", a[0])
        await super()._process_event(t, a)

async def main():
    sid = json.load(open(sys.argv[1]))["devices"][0]["screen_id"]
    async with aiohttp.ClientSession() as ws:
        api = L(sid, Cfg, Api(), logging.getLogger("x"))
        await api.change_web_session(ws); await api.refresh_auth(); await api.connect()
        sub = asyncio.create_task(api.subscribe()); await asyncio.sleep(3)
        if vol.get("muted") == "true":
            v = max(int(vol.get("volume", 100)), 30)
            print("era muto -> tolgo muto, volume", v, await api._command("setVolume", {"volume": v, "muted": "false"}))
            await asyncio.sleep(2)
        sub.cancel()
asyncio.run(main())
