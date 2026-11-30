# Lumen TorBox proxy

Small server that resolves a TV episode to a cached TorBox stream so the Lumen app can play it.
`TORBOX_API_KEY` lives only here; the app talks to this proxy with a separate shared token and gets
back a TorBox CDN link (no key in it). Nothing is downloaded or stored on disk.

## Run

```sh
cp .env.example .env          # fill in TORBOX_API_KEY and LUMEN_PROXY_TOKEN
docker build -t lumen-torbox-proxy .
docker run -d --env-file .env -p 8787:8787 lumen-torbox-proxy
```

Without Docker (JDK 17+), from the repo root: `./gradlew -p server installDist`, then run
`server/build/install/lumen-torbox-proxy/bin/lumen-torbox-proxy` from `server/` (it reads `./.env`).

In Lumen: **Settings → TorBox streaming**, enter the proxy URL (e.g. `http://192.168.1.10:8787`) and
the same `LUMEN_PROXY_TOKEN`. Put the proxy behind HTTPS if it is reachable from outside your LAN.

## API

`GET /api/v1/torbox/episode-stream?imdbId=tt0944947&season=1&episode=2[&hevc=true]`
with `Authorization: Bearer <LUMEN_PROXY_TOKEN>`.

| HTTP | `status`         | Meaning |
|------|------------------|---------|
| 200  | `ok`             | `stream.url` is the direct CDN URL, plus file name, size, codec, container |
| 404  | `not_cached`     | Releases exist but none is a cached 1080p file (message: "No cached 1080p stream found") |
| 404  | `no_releases`    | The torrent sources returned nothing for the episode |
| 400  | `bad_request`    | Bad / missing parameters |
| 401  | `unauthorized`   | Missing or wrong proxy token |
| 502  | `upstream_error` | TorBox (or the network) failed |

`GET /health` answers `{"status":"ok"}`.

## How an episode is resolved

1. Releases for `imdbId:season:episode` come from the sources in `TORRENT_SOURCES`
   (Torrentio by IMDb id; Prowlarr with `{ImdbId}{Season}{Episode}` search; results without an info
   hash or magnet are skipped).
2. Names marked 2160p/4K/UHD, REMUX, disc images or cams are dropped before asking TorBox.
3. `POST torrents/checkcached?format=list&list_files=true` keeps only cached releases. The episode
   file is matched inside each (single episodes, season packs, `S01E01E02`, `1x02`,
   `Season 1/02 - Title.mkv`); files over `TORBOX_MAX_FILE_GB` (default 8) or not 1080p are dropped.
4. Ranking: H.264 first (HEVC/10-bit only when the app says the device decodes HEVC, or nothing else
   is cached), then `.mp4` over `.mkv`, then AAC/Dolby audio over DTS/TrueHD, then source order.
5. `GET torrents/mylist` is checked for the info hash; an existing `torrent_id` is reused. Otherwise
   `POST torrents/createtorrent` with `add_only_if_cached=true`, so nothing is ever queued and no
   download slot is used. A refused add falls through to the next candidate.
6. The episode file id comes from `torrents/mylist?id=…`; `torrents/requestdl?...&redirect=true` is
   called here with redirects off and the `Location` CDN URL is returned to the app.

## Tests

`./gradlew -p server test` (from the repo root) runs the parser, matcher, resolver (against a mock
TorBox API) and route tests.
