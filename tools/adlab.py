# Laboratorio: registra tutti gli eventi lounge durante una pubblicita' e
# prova i comandi per accorciarla (skipAd subito, seekTo, velocita').
import asyncio, json, logging, sys, time, types
import iSponsorBlockTV
for _m in ("chromecast_client", "dial_client"):
    sys.modules["iSponsorBlockTV." + _m] = types.ModuleType(_m)
from iSponsorBlockTV import ytlounge
import aiohttp

VIDEOS = sys.argv[1].split(",")
T0 = time.monotonic()
def log(*a):
    print(f"[{time.monotonic()-T0:7.2f}]", *a, flush=True)

class Cfg: join_name = "Salta pubblicita"; mute_ads = False; skip_ads = False; auto_play = True
class Api:
    async def get_segments(self, v): return []

class Lab(ytlounge.YtLoungeApi):
    ad_seen = asyncio.Event()
    ad_end = asyncio.Event()
    ad_info = {}
    async def _process_event(self, t, args):
        if t not in ("noop",):
            s = json.dumps(args)[:600]
            log("EVENT", t, s)
        if t == "adPlaying":
            Lab.ad_info = args[0]; Lab.ad_end.clear(); Lab.ad_seen.set()
        if t in ("onAdStateChange",) and args and args[0].get("adState") == "0":
            Lab.ad_end.set()
        if t == "nowPlaying" and args and args[0].get("state") == "1":
            Lab.ad_end.set()
        await super()._process_event(t, args)

async def wait_end(sec):
    try:
        await asyncio.wait_for(Lab.ad_end.wait(), sec); return True
    except asyncio.TimeoutError:
        return False

async def main():
    sid = json.load(open(sys.argv[2]))["devices"][0]["screen_id"]
    async with aiohttp.ClientSession() as ws:
        lg = logging.getLogger("lab")
        api = Lab(sid, Cfg, Api(), lg)
        await api.change_web_session(ws)
        await api.refresh_auth()
        ok = await api.connect(); log("connected", ok)
        sub = asyncio.create_task(api.subscribe())
        await asyncio.sleep(2)
        for vid in VIDEOS:
            Lab.ad_seen.clear(); Lab.ad_end.clear()
            log("PLAY", vid); await api.play_video(vid)
            try:
                await asyncio.wait_for(Lab.ad_seen.wait(), 15)
            except asyncio.TimeoutError:
                log("nessuna pubblicita' su", vid); continue
            a = Lab.ad_info
            log("AD skippable=", a.get("isSkippable"), "skipEnabled=", a.get("isSkipEnabled"), "dur=", a.get("duration"))
            await asyncio.sleep(0.7)
            log("TRY skipAd immediato ->", await api.skip_ad())
            if await wait_end(2.5): log("RISULTATO: skipAd immediato FUNZIONA"); continue
            dur = float(a.get("duration") or 60)
            log("TRY seekTo", dur - 0.5, "->", await api.seek_to(dur - 0.5))
            if await wait_end(2.5): log("RISULTATO: seekTo FUNZIONA"); continue
            log("TRY setPlaybackSpeed 2 ->", await api.set_playback_speed(2.0))
            t = time.monotonic()
            for i in range(40):  # poi riprova skipAd ogni secondo
                if await wait_end(1.0): break
                r = await api.skip_ad(); log("skipAd retry", i, r)
            log("fine ad dopo", round(time.monotonic() - t, 1), "s da speed/retry")
            await api.set_playback_speed(1.0)
        await asyncio.sleep(3)
        await api.pause()
        sub.cancel()

asyncio.run(main())
