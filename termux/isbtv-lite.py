# Avvio snello di iSponsorBlockTV + "chiusura rapida" delle pubblicita'.
# - carica solo il necessario (niente wizard, Chromecast, zeroconf, rich_click)
# - pubblicita': dopo DELAY secondi preme Salta se disponibile, altrimenti
#   ricarica il video e torna al punto in cui eri (funziona anche sulle non saltabili)
# - volume: toglie il muto solo se l'ha messo lui, mai a volume 0, e
#   ripara un muto rimasto appeso (file flag) all'avvio
import asyncio, json, logging, os, sys, threading, time, types

import iSponsorBlockTV
for _m in ("chromecast_client", "dial_client"):
    sys.modules["iSponsorBlockTV." + _m] = types.ModuleType(_m)

from iSponsorBlockTV import main as isb_main, ytlounge
from iSponsorBlockTV.constants import SponsorBlock_api

DATA = sys.argv[1] if len(sys.argv) > 1 else os.path.expanduser("~/isbtv")
MUTE_FLAG = os.path.join(DATA, "muted_by_us")


class Device:
    def __init__(self, d):
        self.screen_id = d["screen_id"]
        self.name = d.get("name", "TV")
        self.offset = d.get("offset", 0) / 1000


class Config:
    def __init__(self, data_dir):
        self.apikey = ""
        self.skip_categories = ["sponsor"]
        self.channel_whitelist = []
        self.skip_count_tracking = True
        self.mute_ads = False
        self.skip_ads = False
        self.minimum_skip_length = 1
        self.auto_play = True
        self.join_name = "iSponsorBlockTV"
        self.use_proxy = False
        self.fast_close_ads = True
        self.fast_close_delay = 3.0
        self.sponsorblock_api_url = SponsorBlock_api
        with open(os.path.join(data_dir, "config.json"), encoding="utf-8") as f:
            for k, v in json.load(f).items():
                setattr(self, k, v)
        self.devices = [Device(d) for d in self.devices]


CFG = Config(DATA)
Base = ytlounge.YtLoungeApi


class FastLounge(Base):
    def __init__(self, *a, **kw):
        super().__init__(*a, **kw)
        self._we_muted = os.path.exists(MUTE_FLAG)
        self._good_vol = 100
        self._vid = ""
        self._pos = 0.0
        self._in_ad = False
        self._ad_task = None
        self._delay = float(CFG.fast_close_delay)
        self._last_reload = 0.0
        self._reload_hist = []
        self._last_ad_evt = 0.0
        self._guard = None
        self._pos_t = 0.0
        self._dur = 0.0
        self._playing = False
        self._ad_pos = 0.0
        self._content_play = asyncio.Event()
        self._ad_dur = 0.0
        self._protect = False

    # ---------- eventi ----------
    async def _process_event(self, t, args):
        d = args[0] if args and isinstance(args[0], dict) else {}
        now = time.monotonic()
        if t == "nowPlaying" and d.get("videoId"):
            if d["videoId"] != self._vid:
                self._vid, self._pos, self._pos_t, self._dur = d["videoId"], 0.0, now, 0.0
            try:
                if float(d.get("duration") or 0) > 0:
                    self._dur = float(d["duration"])
            except ValueError:
                pass
        # posizione del VIDEO (non della pubblicita'): solo eventi con la durata del video
        if t in ("nowPlaying", "onStateChange") and d.get("currentTime") is not None:
            try:
                dur, ct = float(d.get("duration") or 0), float(d["currentTime"])
                if self._dur > 0 and abs(dur - self._dur) < 1.5:
                    self._pos, self._pos_t = ct, now
                    self._playing = d.get("state") == "1"
                    if self._playing:
                        self._content_play.set()
            except ValueError:
                pass
        if t == "onVolumeChanged":
            try:
                v = int(d.get("volume", 0))
                if d.get("muted") == "false" and v >= 10:
                    self._good_vol = v
            except ValueError:
                pass
            # muto rimasto appeso (es. processo fermato durante una pubblicita')
            if d.get("muted") == "true" and self._we_muted and not self._in_ad:
                asyncio.create_task(self._fix_stuck_mute())
        if t == "onAdStateChange" and d.get("adState") not in (None, "0"):
            self._last_ad_evt = time.monotonic()
        if t == "adPlaying":
            # inizio raffica: congela la posizione del video, ma NON dopo una nostra
            # ricarica recente (YouTube li' rimette una posizione salvata vecchia)
            if not self._in_ad and now - self._last_reload > 25:
                self._ad_pos = self._pos + ((now - self._pos_t) if self._playing else 0)
            self._in_ad = True
            self._last_ad_evt = time.monotonic()
            try:
                self._ad_dur = float(d.get("duration") or 0)
            except ValueError:
                self._ad_dur = 0.0
            if not self._guard or self._guard.done():
                self._guard = asyncio.create_task(self._mute_guard())
            cid = d.get("contentVideoId") or self._vid
            if time.monotonic() - self._last_reload < 12:  # ad ricomparsa subito dopo ricarica
                self._delay = min(self._delay + 1, 6)
                self.logger.info("Ad ricomparsa dopo ricarica: attesa portata a %.0fs", self._delay)
            if CFG.fast_close_ads:
                if self._ad_task:
                    self._ad_task.cancel()
                self._ad_task = asyncio.create_task(self._fast_close(cid))
        if t == "onAdStateChange" and d.get("adState") == "0":
            self._ad_end()
        await super()._process_event(t, args)

    async def _mute_guard(self):
        # YouTube a volte non manda "ad finita": dopo 15s senza eventi ad, chiudi tutto
        while True:
            await asyncio.sleep(3)
            if time.monotonic() - self._last_ad_evt > 15:
                if self._in_ad or self._we_muted:
                    self.logger.info("Nessun evento ad da 15s: considero finita")
                    self._ad_end()
                    await self.mute(False)
                return

    def _ad_end(self):
        self._in_ad = False
        if self._ad_task and not self._protect:
            self._ad_task.cancel()
            self._ad_task = None

    # ---------- chiusura rapida ----------
    async def _fast_close(self, cid):
        try:
            t0 = time.monotonic()
            target = self._ad_pos if cid == self._vid else 0.0
            # tentativo istantaneo: salta alla fine della pubblicita'
            # provato il 10/12: la TV ignora seekTo durante l'ad -> disattivato
            if getattr(CFG, "try_seek_ad", False) and self._ad_dur > 1:
                await asyncio.sleep(0.5)
                self._protect = True  # la fine dell'ad non deve cancellare questo task
                self._content_play.clear()
                await self.seek_to(round(self._ad_dur - 0.3, 1))
                for _ in range(15):
                    await asyncio.sleep(0.1)
                    if not self._in_ad:
                        self.logger.info("Ad chiusa con seek in %.1fs", time.monotonic() - t0)
                        await self._verify_pos(target)
                        await self.mute(False)
                        return
                self._protect = False
                self.logger.info("Seek sull'ad ignorato: passo alla ricarica")
            await asyncio.sleep(max(0.0, self._delay - (time.monotonic() - t0)))
            if not self._in_ad:
                return
            if self._delay >= 5:  # il pulsante Salta compare solo dopo 5s
                await self.skip_ad()
                await asyncio.sleep(0.8)
                if not self._in_ad:
                    self.logger.info("Ad chiusa con Salta dopo %.1fs", time.monotonic() - t0)
                    return
            now = time.monotonic()
            self._reload_hist = [x for x in self._reload_hist if now - x < 120]
            if len(self._reload_hist) >= 3 or not cid:
                self.logger.info("Ricarica non tentata (limite/ID mancante)")
                return
            self._reload_hist.append(now)
            pos = self._ad_pos if cid == self._vid else 0.0
            if self._dur and pos > self._dur - 3:  # ad di fine video: ricaricare non serve
                self.logger.info("Ad a fine video: nessuna ricarica")
                return
            self.logger.info("Ad non saltabile: ricarico %s e riprendo da %.0fs", cid, pos)
            self._last_reload = now
            self._content_play.clear()
            self._protect = True
            await self.play_video(cid)
            await self._verify_pos(pos)
            self._ad_end()
            await self.mute(False)
            self.logger.info("Ad chiusa con ricarica dopo %.1fs", time.monotonic() - t0)
        except asyncio.CancelledError:
            pass
        except Exception as e:
            self.logger.warning("fast_close errore: %s", e)
        finally:
            self._protect = False

    async def _verify_pos(self, pos):
        # aspetta che il video stia davvero andando, poi correggi la posizione
        try:
            await asyncio.wait_for(self._content_play.wait(), 8)
        except asyncio.TimeoutError:
            pass
        await asyncio.sleep(0.3)
        cur = self._pos + ((time.monotonic() - self._pos_t) if self._playing else 0)
        if pos > 3 and abs(cur - pos) > 1.5:
            self.logger.info("Posizione %.1fs invece di %.1fs: correggo", cur, pos)
            await self.seek_to(pos)

    # ---------- volume ----------
    async def _fix_stuck_mute(self):
        await asyncio.sleep(3)
        if self._in_ad or not self._we_muted:
            return
        self.logger.info("Muto rimasto appeso: lo tolgo")
        await self.mute(False)

    async def mute(self, mute: bool, override: bool = False) -> None:
        if mute:
            if self._we_muted and self.volume_state.get("muted") == "true":
                return
            self._we_muted = True
            open(MUTE_FLAG, "w").close()
            vol = self.volume_state.get("volume", self._good_vol)
        else:
            if not self._we_muted:
                return  # non l'abbiamo messo noi: non toccare (niente barra volume)
            self._we_muted = False
            try:
                os.remove(MUTE_FLAG)
            except FileNotFoundError:
                pass
            try:
                vol = int(self.volume_state.get("volume", self._good_vol))
            except ValueError:
                vol = self._good_vol
            if vol < 10:  # dissolvenza di YouTube prima dell'ad: non riattivare a 0
                vol = self._good_vol
        ms = "true" if mute else "false"
        self.volume_state["muted"] = ms
        await self._command("setVolume", {"volume": vol, "muted": ms})


ytlounge.YtLoungeApi = FastLounge


# Chiusura immediata: quella originale puo' restare appesa e lasciare copie attive.
# Un muto rimasto viene tolto al prossimo avvio grazie a MUTE_FLAG.
isb_main.handle_signal = lambda signum, frame: os._exit(0)


def _exit_with_parent(parent):
    while os.getppid() == parent:
        time.sleep(5)
    os._exit(0)


threading.Thread(target=_exit_with_parent, args=(os.getppid(),), daemon=True).start()

logging.basicConfig(
    level=logging.INFO, format="%(asctime)s - %(name)s - %(levelname)s - %(message)s"
)
isb_main.main(CFG, False, False)
