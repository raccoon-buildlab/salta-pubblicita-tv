# Avvio snello di iSponsorBlockTV: carica solo il necessario per "start"
# (niente wizard grafico, Chromecast, zeroconf, rich_click).
import json, logging, os, sys, types

import iSponsorBlockTV  # pacchetto
for _m in ("chromecast_client", "dial_client"):  # servono solo alla ricerca dispositivi
    sys.modules["iSponsorBlockTV." + _m] = types.ModuleType(_m)

from iSponsorBlockTV import main as isb_main
from iSponsorBlockTV.constants import SponsorBlock_api

DATA = sys.argv[1] if len(sys.argv) > 1 else os.path.expanduser("~/isbtv")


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
        self.sponsorblock_api_url = SponsorBlock_api
        with open(os.path.join(data_dir, "config.json"), encoding="utf-8") as f:
            for k, v in json.load(f).items():
                setattr(self, k, v)
        self.devices = [Device(d) for d in self.devices]


logging.basicConfig(
    level=logging.INFO, format="%(asctime)s - %(name)s - %(levelname)s - %(message)s"
)
isb_main.main(Config(DATA), False, False)
