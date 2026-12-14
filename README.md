<p align="center">
  <img src="screenshots/lumen-banner.png" alt="Lumen — Google TV Client for Jellyfin, Seerr, Live TV & IPTV" width="100%" />
</p>

<p align="center">
  <strong>A native Google TV / Android TV client for Jellyfin, Seerr v3+, Live TV, and built-in Xtream IPTV.</strong><br/>
  Built with Kotlin, Jetpack Compose for TV, and Jetpack Media3 — no extra middleware server required.
</p>

<p align="center">
  <a href="#screenshots">Screenshots</a> •
  <a href="#features">Features</a> •
  <a href="#install-on-google-tv">Install</a> •
  <a href="#optional-trakt-integration">Trakt Setup</a> •
  <a href="#development">Development</a>
</p>

---

## Why Lumen?

- **Three streaming UI presets, per profile** — Switch independently between **Netflix**, **Apple TV+**, and **Disney+ / Max** looks with customizable Home rows and startup tabs.
- **Home-theater Media3 playback** — Automatic device-capability matching (4K HDR/Dolby Vision, HDMI passthrough, bundled FFmpeg audio), ASS/SSA anime subtitles, Night Mode dialogue boost, and auto-skip for intros, recaps, credits, and ad breaks.
- **Live TV & built-in Xtream IPTV** — Direct-streamed Live TV with a 36-hour EPG, live sports scores, 4-channel Multiview, programme reminders, plus a built-in TiviMate-inspired Xtream Codes IPTV client with transparent in-player EPG overlay.
- **Complete Jellyfin + Seerr v3+ loop** — Browse, request HD/4K titles, pick Radarr/Sonarr profiles, track live download ETAs, and approve household requests right from your TV (or run in **Jellyfin-only mode**).
- **Family-ready profiles & watch limits** — Multi-profile switcher with 4-digit PIN locks, Kids Mode maturity filtering, daily watch time limits, and bedtime schedules with parent-PIN time extensions.
- **Zero-friction TV setup** — LAN auto-discovery, QR-code phone companion (no typing URLs with a TV remote), and automatic local/remote server failover.

> **Note:** Lumen is video-focused — music, photo, and audiobook libraries are not shown.

---

## Screenshots

### Per-User UI Presets

Every profile picks its own look — **Netflix**, **Apple TV+**, or **Disney+ / Max** — right from the profile menu.

![Per-User UI Presets — Netflix, Apple TV+, and Disney+ / Max](screenshots/presets-showcase.png)

### Highlights

<table>
  <tr>
    <td width="50%">
      <img src="screenshots/details.png" alt="Title Details, Versions & Live 4K Download ETA" width="100%" /><br/>
      <sub><strong>Title Details</strong> — Editions/versions, seasons, extras, cast & live 4K download ETA</sub>
    </td>
    <td width="50%">
      <img src="screenshots/iptv-epg-overlay.png" alt="Transparent In-Player IPTV EPG Overlay" width="100%" /><br/>
      <sub><strong>Built-in IPTV</strong> — Transparent in-player EPG overlay over uninterrupted live video</sub>
    </td>
  </tr>
  <tr>
    <td width="50%">
      <img src="screenshots/live-tv.png" alt="Live TV 36-Hour EPG Guide" width="100%" /><br/>
      <sub><strong>Live TV Guide</strong> — 36-hour time grid, category colours, now-line & prime-time jumps</sub>
    </td>
    <td width="50%">
      <img src="screenshots/live-tv-multiview.png" alt="Live TV 4-Channel Multiview" width="100%" /><br/>
      <sub><strong>Live TV Multiview</strong> — Watch up to 4 channels at once with audio following focus</sub>
    </td>
  </tr>
  <tr>
    <td width="50%">
      <img src="screenshots/player-segments-chapters.png" alt="Skip Segments & Chapter Thumbnails" width="100%" /><br/>
      <sub><strong>Smart Player</strong> — Seek-bar segment bands, Skip Intro/Ad/Credits & chapter thumbnails</sub>
    </td>
    <td width="50%">
      <img src="screenshots/requests.png" alt="Requests & Downloads Hub" width="100%" /><br/>
      <sub><strong>Requests & Downloads</strong> — HD/4K queue, live progress bars & admin approvals</sub>
    </td>
  </tr>
</table>

<details>
<summary><strong>More screenshots</strong> (Home, Live TV extras, Player overlays, Profiles & Setup)</summary>
<br/>

#### Home & Discovery
<table>
  <tr>
    <td width="50%">
      <img src="screenshots/home-expanded-card.png" alt="Expanded Hover Card" width="100%" /><br/>
      <sub><strong>Expanded Cards</strong> — Cards widen on focus to reveal backdrop & details</sub>
    </td>
    <td width="50%">
      <img src="screenshots/home-top10.png" alt="Top 10 Row" width="100%" /><br/>
      <sub><strong>Top 10 & Genres</strong> — Live charts, genre filters & library availability</sub>
    </td>
  </tr>
  <tr>
    <td width="50%">
      <img src="screenshots/collections.png" alt="Collections Hub" width="100%" /><br/>
      <sub><strong>Collections Hub</strong> — Saga completion with 1-click Request Missing</sub>
    </td>
    <td width="50%">
      <img src="screenshots/search.png" alt="Search & People Discovery" width="100%" /><br/>
      <sub><strong>Search</strong> — Movies, shows, people filmographies, genres & recent searches</sub>
    </td>
  </tr>
</table>

#### Live TV Extras
<table>
  <tr>
    <td width="50%">
      <img src="screenshots/live-tv-on-now.png" alt="Live TV On Now Hub" width="100%" /><br/>
      <sub><strong>On Now Hub</strong> — Recently watched, favorites & live category rows</sub>
    </td>
    <td width="50%">
      <img src="screenshots/live-tv-scores.png" alt="Live Sports Scores in Guide" width="100%" /><br/>
      <sub><strong>Live Sports Scores</strong> — Real-time scores & game clocks right in the guide</sub>
    </td>
  </tr>
  <tr>
    <td width="50%">
      <img src="screenshots/live-tv-player-banner.png" alt="In-Player Channel Banner" width="100%" /><br/>
      <sub><strong>Channel Info Banner</strong> — Now/next progress, time left & last-channel toggle</sub>
    </td>
    <td width="50%">
      <img src="screenshots/live-tv-reminder.png" alt="Programme Reminder Overlay" width="100%" /><br/>
      <sub><strong>Programme Reminders</strong> — One-press Watch Live alert before a show starts</sub>
    </td>
  </tr>
</table>

#### Player & Appearance
<table>
  <tr>
    <td width="50%">
      <img src="screenshots/player-overlays.png" alt="Player Overlays" width="100%" /><br/>
      <sub><strong>Player Overlays</strong> — Episodes drawer, chapters, ASS/SSA & Stats for Nerds</sub>
    </td>
    <td width="50%">
      <img src="screenshots/player-pause-screen.png" alt="Pause Screen" width="100%" /><br/>
      <sub><strong>Pause Screen</strong> — Ambient "You're Watching" info overlay after pausing</sub>
    </td>
  </tr>
  <tr>
    <td width="50%">
      <img src="screenshots/player-more-like-this.png" alt="Post-Play More Like This" width="100%" /><br/>
      <sub><strong>Post-Play Discovery</strong> — "More Like This" recommendations after a movie</sub>
    </td>
    <td width="50%">
      <img src="screenshots/appearance-picker.png" alt="Appearance Picker" width="100%" /><br/>
      <sub><strong>Appearance Picker</strong> — Switch UI presets per profile anytime</sub>
    </td>
  </tr>
</table>

#### Profiles, Watch Limits & Setup
<table>
  <tr>
    <td width="50%">
      <img src="screenshots/profiles-watch-time.png" alt="Who's Watching with Watch Time" width="100%" /><br/>
      <sub><strong>Who's Watching?</strong> — Profile picker with live remaining watch time</sub>
    </td>
    <td width="50%">
      <img src="screenshots/watch-time-blocked.png" alt="Time's Up Screen" width="100%" /><br/>
      <sub><strong>Watch Time & Bedtime</strong> — Parent PIN unlocks +15 or +30 min extensions</sub>
    </td>
  </tr>
  <tr>
    <td width="50%">
      <img src="screenshots/profile-pin-card.png" alt="Profile PIN Lock" width="100%" /><br/>
      <sub><strong>Profile PIN Lock</strong> — 4-digit PIN with escalating lockout protection</sub>
    </td>
    <td width="50%">
      <img src="screenshots/setup.png" alt="Zero-Friction Server Setup" width="100%" /><br/>
      <sub><strong>Zero-Friction Setup</strong> — LAN discovery, QR phone form & Jellyfin-only mode</sub>
    </td>
  </tr>
</table>

</details>

> *UI screenshots are rendered from the real Jetpack Compose TV layouts via CashApp Paparazzi (`./gradlew testDebugUnitTest`) using synthetic preview artwork, alongside a visual preview of the transparent IPTV EPG overlay.*

---

## Features

### UI & Personalization
- **Per-Profile UI Presets** — Choose **Netflix**, **Apple TV+**, or **Disney+ / Max**, plus customize Home row order, visibility, pinned Jellyfin libraries, and startup tab.
- **Fast, Predictable Remote Navigation** — Per-row and per-tab focus memory, A–Z jump strip in library grids, **Sort & Filter** side panel, **Surprise Me** random picker, and **Shuffle All Episodes** for any series.
- **Personalized Recommendations** — *Top Picks*, *Because You Watched/Liked*, *Popular in Your Household*, *Hidden Gems*, *Movies Under 100 Min*, thumbs up/down ratings (synced to Jellyfin), and optional Trakt recommendations.
- **Ambient Living-Room Touches** — Optional trailer previews, theme songs on Details, OLED drifting-clock screensaver, and Android TV System Screen Saver support (`LumenDreamService`).
- **Localized UI** — Full translations in English (`en`), Español (`es`), Français (`fr`), Deutsch (`de`), and 日本語 (`ja`).

### Playback & Home Theater
- **Device-Aware Direct Play & Transcoding** — Detects your TV's codecs (H.264, HEVC 8/10-bit, VP9, AV1), HDR capabilities (HDR10, HDR10+, HLG, Dolby Vision), and HDMI audio support (AC3, E-AC3, DTS, TrueHD) so Jellyfin streams optimally.
- **Audio & Subtitles** — Bundled FFmpeg PCM audio decoder, HDMI passthrough or 2.0 stereo downmix, **Night Mode** dialogue boost (with optional automatic 10 PM – 7 AM schedule), native **ASS/SSA** anime subtitles, PGS/VobSub burn-in, custom subtitle styling, audio/subtitle sync offset, and on-demand remote subtitle search.
- **Smart Per-Series Memory & Polish** — Remembers audio, subtitles, and playback speed (up to 2×) per series; rewinds 5–30s on resume; shows **"Ends at"** finish time and OSD clock; displays chapter thumbnails, **Stats for Nerds**, and **Skip Intro / Recap / Ad Break / Credits** with an Undo pill.
- **Connected Experience** — **24fps frame-rate matching**, **Sleep Timer** (including *End of programme* on Live TV), **SyncPlay** (Watch Together), **Play On** cast target via Jellyfin WebSocket, HDMI-CEC / Google Assistant media controls, and external player fallback (Kodi / Nova / MX / VLC).

### Live TV & Built-in IPTV
- **Jellyfin Live TV** — Direct-streams from your tuner/IPTV URL with automatic Jellyfin fallback and silent reconnects, 36-hour **2D Time-Grid EPG**, **On Now** hub, channel number preview, **Guide Search**, **Hide Channels**, and **Programme Reminders**.
- **4-Channel Multiview** — Watch up to four live channels simultaneously in a 2×2 grid where audio follows focus and unused tuners are freed automatically.
- **Live Sports Scores** — Real-time scores and game clocks (NBA, WNBA, NFL, College Football/Basketball, NHL, MLB, Premier League, MLS, Champions League) directly in the guide, On Now, channel banner, and Multiview.
- **Built-in Xtream Codes IPTV** — Sign in via profile menu → **IPTV** (encrypted with Android Keystore, hidden on kids profiles). Features a collapsible TiviMate-style navigation rail, split-top EPG hero with live preview, **transparent in-player EPG overlay** over uninterrupted playback, automatic TS → HLS retry, VOD Movies & Series with resume/auto-next, and automatic TMDB metadata backfill via Seerr (including *Play on IPTV* buttons on regular Details pages).

### Discovery & Seerr v3+ Requests
- **Unified Catalog** — Browse Jellyfin libraries, Collections & Saga completion (*Request Missing*), Coming Soon countdowns, Extras, and on-device YouTube trailers (`NewPipeExtractor`).
- **Full Seerr Workflow** — Request **HD**, **4K**, or **Both** with Radarr/Sonarr server, quality profile, root folder, and per-season selection; per-profile Seerr user mapping; live 15s download ETAs; background **Ready to Watch** alerts synced to Android TV's **Watch Next** row; admin Approve/Decline; and issue reporting.

### Profiles, Family & Accessibility
- **Multi-User & Kids Mode** — Quick Connect 6-digit login, 4-digit **Profile PIN lock** (with persistent lockout throttling), and MPAA/TV maturity filtering (`G`, `PG`, `TV-Y`, `TV-G`, `TV-PG`) across Home, Search, Live TV, and Watch Next.
- **Watch Time Limits & Bedtime** — Daily playback limits (30 min – 3 h) and bedtime windows (7–10 PM until 6 AM) across Movies, Shows, Live TV, Multiview, and IPTV, with 5-minute warnings and parent-PIN `+15 min` / `+30 min` extensions.
- **Accessibility** — Per-profile Audio Description preference, app-wide text scaling (Medium / Large / Extra Large), Reduce Motion, High-Contrast Focus outlines, and TalkBack announcements.

### Setup & Networking
- **Effortless Onboarding** — UDP `7359` LAN auto-discovery, QR-code phone companion web form, **Jellyfin-only mode**, dual local/remote URL failover, optional self-signed SSL support, in-app GitHub updater, and opt-in crash/log uploads straight to your own Jellyfin server.

---

## Install on Google TV

### Option 1: Download Prebuilt APK (Recommended)
Grab the latest release APK from [**GitHub Releases**](../../releases/latest) and sideload it onto your Google TV (via Downloader, Send Files to TV, or ADB).

### Option 2: Build & Sideload from Source

1. Build the R8-optimized release APK (includes a baseline profile for smooth performance on entry-level TV sticks):
   ```bash
   ./gradlew assembleRelease
   ```
   Output: `app/build/outputs/apk/release/app-release.apk`
   > **Tip:** Always install the **release** build on your TV — debug builds run unoptimized Compose code and feel noticeably slower on low-end sticks like the onn. 4K.

2. Enable **Developer Options → USB / Network Debugging** on your Google TV and install via ADB:
   ```bash
   adb connect <GOOGLE_TV_IP>:5555
   adb install -r app/build/outputs/apk/release/app-release.apk
   ```

---

## Optional: Trakt Integration

*"Top 10 Movies Out Right Now"* and *"Top 10 TV Shows Airing Now"* rank what Trakt members watched this week (falling back to TMDB popularity via Seerr if no key is configured).

1. Create a free API app at [trakt.tv/oauth/applications](https://trakt.tv/oauth/applications/new) (use any redirect URI, e.g. `urn:ietf:wg:oauth:2.0:oob`).
2. Add your credentials to `local.properties` (or as GitHub Actions secrets `TRAKT_CLIENT_ID` and `TRAKT_CLIENT_SECRET`):
   ```properties
   trakt.clientId=YOUR_CLIENT_ID
   # Optional: enables "Connect Trakt" personal recommendations row
   trakt.clientSecret=YOUR_CLIENT_SECRET
   ```

---

## Development

Run the unit test suite and Paparazzi screenshot tests:

```bash
./gradlew testDebugUnitTest
```
