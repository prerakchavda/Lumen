# Lumen — Customizable Google TV Client for Jellyfin + Seerr v3+

A native **Google TV / Android TV** app built with **Kotlin**, **Jetpack Compose for TV**, and **Jetpack Media3** that unifies your **Jellyfin** library and **Seerr v3+** (or Jellyseerr) into a living room streaming experience with **per-user UI Presets** (Netflix, Apple TV+, and Disney+ / Max) — with no extra middleware server required.

## Screenshots

### Per-User UI Presets

#### Netflix Preset (Default) — Top Tab Bar, Top 10 Ranking & Tall Billboard
![Home Screen (Netflix Preset)](screenshots/home.png)

#### Apple TV+ Preset — Floating Glass Pill Bar & 16:9 Widescreen Cards
![Apple TV+ Preset](screenshots/home-apple-tv.png)

#### Disney+ / Max Preset — Top Header Bar & Midnight Navy Gradient
![Disney+ / Max Preset](screenshots/home-disney-plus.png)

#### Appearance & UI Preset Picker (Per Profile)
![Appearance Picker](screenshots/appearance-picker.png)

### Top 10 Movies Row, Genre Filters & Live Availability Badges
![Top 10 Row](screenshots/home-top10.png)

### Collections Hub & Saga Completion
![Collections Hub](screenshots/collections.png)

### Title Details, Versions/Editions, TV Seasons, Extras & Live 4K Download ETA
![Details Screen](screenshots/details.png)

### Live TV Guide — Programme Details, Now-Line, Category Colours & Prime-Time Jumps
![Live TV Guide](screenshots/live-tv.png)

### Live TV "On Now" Hub (Recently Watched, Favorites, Sports / Movies / News On Now)
![Live TV On Now](screenshots/live-tv-on-now.png)

### Live TV Programme Details & In-Player Channel Banner
![Live TV Programme Details](screenshots/live-tv-program-details.png)
![Live TV Channel Banner](screenshots/live-tv-player-banner.png)

### Live TV Multiview (Up to 4 Channels, Sound Follows Focus)
![Live TV Multiview](screenshots/live-tv-multiview.png)

### Live Sports Scores in the Guide (Plus Reminder Bells)
![Live TV Scores](screenshots/live-tv-scores.png)

### Live TV Guide Search & Programme Reminders
![Live TV Search](screenshots/live-tv-search.png)
![Live TV Remind Me & Hide Channel](screenshots/live-tv-reminder-details.png)
![Live TV Reminder](screenshots/live-tv-reminder.png)

### Search, People & Genre Discovery
![Search Screen](screenshots/search.png)

### Recent Searches (Per Profile)
![Recent Searches](screenshots/search-recent.png)

### Media3 Player Overlays (Episodes Drawer, Chapters, ASS/SSA & Stream Info)
![Player Overlays](screenshots/player-overlays.png)

### Skip Ad Break, Segment Bands on the Seek Bar & Chapter Thumbnails
![Segments and Chapters](screenshots/player-segments-chapters.png)

### "You're Watching" Pause Screen
![Pause Screen](screenshots/player-pause-screen.png)

### "More Like This" After a Movie
![More Like This](screenshots/player-more-like-this.png)

### Requests & Downloads Hub (HD & 4K Queue, Live Progress & Admin Approvals)
![Requests Screen](screenshots/requests.png)

### "Who's Watching?" Profile Picker, PIN Lock, Kids Mode & Manage Profiles
![Profile Picker](screenshots/profiles.png)
![Profile PIN Lock](screenshots/profile-pin-card.png)
![Manage Profiles](screenshots/profiles-manage.png)

### Watch Time Limits & Bedtime (Time Left Per Profile, Parent PIN for More Time)
![Watch Time on Who's Watching](screenshots/profiles-watch-time.png)
![Time's Up Screen](screenshots/watch-time-blocked.png)

### Zero-Friction Setup (LAN Auto-Discovery, QR Companion, Dual Failover & Jellyfin-Only Mode)
![Server Setup](screenshots/setup.png)

> *Note: UI screenshots above are rendered from the real Jetpack Compose TV layouts via CashApp Paparazzi (`./gradlew testDebugUnitTest`) using synthetic poster/backdrop preview artwork.*

## Key Features
- **Playback speed remembered per series (new)** — pick 1.25x on a show and its next episodes start at 1.25x, saved per profile alongside the series audio/subtitle choice.
- **Sleep timer: end of programme on Live TV (new)** — on a Live TV channel the "End of video" sleep option becomes **End of programme** and pauses when the show on now ends, using the guide.
- **Watch time limits & bedtime (new)** — profile settings → Kids tab → Watch Time:
  - **Daily limit**: 30 min, 1 h, 1.5 h, 2 h or 3 h of playback per day. Only time actually playing counts. When it runs out the player stops with "Today's watch time … is used up" and only a Back button. It resets at midnight, or a parent can **Reset today's time** in the same place. Starting something shows how much is left ("45 min left today").
  - **Bedtime**: 7, 8, 9 or 10 PM. Nothing plays from then until 6 AM.
  - Five minutes before either one stops playback, the player shows "Watch time ends in 5 min".
  - "Who's Watching?" shows what's left under each limited profile ("45 min left today", "Bedtime", "Time's up today").
  - Applies everywhere Lumen plays video: movies, shows, Live TV, Multiview and IPTV.
  - **More time with a parent's PIN**: the time's-up screen offers **+15 min** and **+30 min**. A parent profile's PIN unlocks either one, and playback picks up where it stopped (main player and IPTV). Wrong PINs are throttled like the profile lock.
  - A profile with a limit or bedtime can't change its own settings while a parent profile has a PIN (the parent's PIN unlocks them, like Kids Mode).
- **Shuffle a whole show (new)**: a TV show's **More** menu has **Shuffle All Episodes**, which plays every episode of every season in random order. Specials are left out, and a show split across servers is merged. The per-season Play All / Shuffle buttons are still there.
- **Surprise Me (new)**: a button in the All Movies / All TV Shows grids that opens a random title. It follows the genre, decade and watched filters you've set, and picks unwatched titles first when the filter is All.
- **"Ends at" and a clock (new)**: the player's controls show when the title will finish ("Ends at 10:42 PM", adjusted for playback speed) and the time of day in the top corner. A movie's details page shows when it would end if you started or resumed it now. Both follow the TV's 12 / 24-hour setting.
- **Night Mode at night (new)**: Settings → Playback → Night Mode at night turns Night Mode (even volume, clearer dialogue) on by itself from 10 PM to 7 AM, per profile. Switching it off in the player's Audio panel lasts for that session only.
- **Rewind when resuming (new)**: Continue Watching picks up 5 seconds before where you stopped, so you don't land mid-sentence. Settings → Playback → Rewind when resuming: Off, 5, 10 or 30 seconds, per profile.
- **Audio & subtitles remembered per series (new)**: switch a show to Japanese audio, English subtitles or subtitles off, and the next episodes of that show start the same way. Other shows keep following the profile's language settings.
- **IPTV (Xtream Codes) built in (new)**: sign in with your provider's server, username and password (or paste the `get.php?username=…&password=…` link) from the profile menu → **IPTV**. Once signed in, **IPTV** appears in the top bar. No Jellyfin tuner needed.
  - **Live TV**: the provider's categories plus Favorites, Recently watched and All channels; now / next with progress for the highlighted channel. In the player, **Up / Down** (or CH+ / CH−) change channel, **OK / Left** opens the channel list, **Right** shows the info banner. A channel that won't play in TS is retried in HLS automatically.
  - **Movies & Series**: poster grids by category, Recently added, Favorites and **Continue watching**; details with plot, cast, rating and backdrop; seasons and episodes; resume points; the next episode plays on its own. **Left / Right** seek (hold to go faster), **Down** or **Menu** for audio & subtitle tracks.
  - **Missing details filled from TMDB** (needs Seerr): when the provider leaves out a plot, poster, backdrop, cast, genres, rating, runtime or episode names / thumbnails, Lumen fills them in through your Seerr server. It uses the TMDB id the provider sends when there is one; otherwise it searches by title and year and only accepts a certain match (same title, year within one; with no year, only when one title has that name). What the provider does send is kept. Posters that are missing or broken in the grids are filled the same way.
  - **On IPTV from any details page**: a movie or show that isn't in your Jellyfin library but is on your IPTV provider gets a **Play on IPTV** / **Resume on IPTV** button (movies) or **Episodes on IPTV** (shows, opening that show's seasons and episodes). When Jellyfin has it too, the IPTV copy is under **More**. Matched by the provider's TMDB id, else by title and year (movies need a year; a show without one can match by title). The first time, this loads the provider's movie / show list once; it's saved after that. Not shown on restricted / kids profiles.
  - Search per section, long-press OK to favourite, adult categories hidden by default (Account → Hide adult categories). The password is stored encrypted with the Android Keystore. Hidden for restricted / kids profiles.
- **Live TV extras (new)**:
  - **Multiview**: watch up to four channels at once in a 2×2 grid. The sound follows the highlighted tile; OK on a tile goes full screen, changes its channel or removes it; the last tile adds a channel. Start it from the guide's **Multiview** button or the player's Multiview control on a channel (that channel becomes the first tile). Each tile is its own stream on the server, closed when the tile goes, so tuners are freed. How many play smoothly depends on the TV's video decoders.
  - **Guide search**: the guide's **Search** button finds shows, films, teams or channels across the whole 36-hour guide (accents and case ignored). Something on now tunes straight to it; something later opens its details.
  - **Reminders**: **Remind Me** on any upcoming programme (press OK on a later programme in the guide, or pick it from search). About a minute before it starts a small card appears in the corner, over whatever is on, with **Watch live** / **Dismiss**. A bell marks reminded programmes in the guide and search. Reminders are per profile and only pop up while Lumen is open.
  - **Live sports scores**: games on now show their score and clock ("● BOS 85 – LAL 88 · 5:12 - 3rd", or Final) in the guide, its details panel, On Now, the channel banner and Multiview tiles. Lumen matches the guide's title ("NBA: Celtics at Lakers", "College Football: Michigan at Ohio State", "BOS @ LAL") to games from free public feeds: NHL and MLB scores come from the leagues' own feeds (the ones NHL.com and MLB.com use), falling back to ESPN's scoreboard; everything else comes from ESPN (NFL, college football, NBA, WNBA, men's college basketball, Premier League, MLS, Champions League). Only the leagues of sports on now are checked, every 45 s while a game is on. No account or key; none of these feeds are documented, so a change on their side can stop scores until Lumen is updated. Turn off per profile in Settings → **Live sports scores**.
  - **Hide channels**: **Hide Channel** in a channel's menu takes it out of the guide, On Now, channel surfing and the in-player channel list for that profile. **Hidden channels** in the guide's filter list shows them again so you can bring one back.
- **Live TV, rebuilt**, modelled on dedicated IPTV players (TiviMate, YouTube TV, Channels DVR, Plex Live TV):
  - **Direct streaming**: channels play straight from your IPTV provider or tuner (the URL Jellyfin has for the channel, with the provider's required headers) instead of through Jellyfin's relay or a transcode. Faster channel changes, fewer drops, and no extra provider connection held by the server. If a channel's direct stream won't play, Lumen switches that channel to Jellyfin's stream automatically.
  - **Stays on air like an IPTV player**: a stream that drops or stalls is reopened at the live edge quietly (up to 5 times in a row) instead of showing an error.
  - **DVR removed**: recording, the Recordings page and REC badges are gone. Use Jellyfin's own web UI if you still need recordings.
  - **Guide / On Now** pages instead of one long list.
  - **Programme details above the guide** follow focus: artwork, LIVE / NEW / category badges, season & episode, rating, genres, time left with progress, and the synopsis.
  - **Better time grid**: a red **now-line**, category colour stripes (sports, movies, news, kids), "‹" on programmes that started earlier, a progress line on what's on now, ended shows dimmed, smooth 90-minute scrolling at the edges, and **Now / Tonight / Tomorrow** jumps. OK on what's on now watches it; OK on a later show opens its details.
  - **Filters in one place**: All, Favorites, **Recent**, Movies, Sports, News, Kids, plus your **provider's channel groups** (e.g. M3U `group-title`) when the server exposes them.
  - **On Now hub**: rows of live tiles — Recently Watched, Favorite Channels, Sports / Movies / News / Kids on now, All Channels — with time left and what's next.
  - **Channel number entry** previews the channel while you type ("CH 20 → 201 ESPN") and says when there is no such channel.
  - **In the player**: a channel **info banner** (logo, number, what's on, progress, time left, next, previous channel, clock) on every tune; **Right** opens a channel list with logos, progress and All / Favorites / Recent; **Left** shows the banner; **Previous Channel** button and the remote's **Last** key.
  - Recently watched channels are remembered per profile.
- **0.9.11 fix**: on the Netflix and Apple TV looks, pressing Down from the top tabs moves into the page again (it did nothing after picking Movies or TV Shows in 0.9.10).
- **Modern Netflix Look (new in 0.9.10)**: the Netflix preset now has a text tab bar across the top (it fades away once you scroll into the rows), a taller banner with a **"#1 in Movies Today"** line for Top 10 titles, Netflix-style rectangular buttons, and poster cards that **widen to the title's backdrop, name and details** when you rest on them. "4K" / "In Library" stickers and the play icon on Continue Watching cards are gone.
- **Playback Polish (new in 0.9.10)**:
  - **Every media segment, not just intros**: Jellyfin 10.10 *Commercial* and *Preview* segments get their own **Skip Ad Break** / **Skip Preview** buttons, with their own auto-skip switch (Settings and the player's Playback panel) and the same Undo pill. Movies get a **Skip Credits** button (episodes keep Up Next), which lands on a post-credits scene when there is one. Intro, recap, credits and ad breaks are drawn as bands on the seek bar so you can see them before you get there.
  - **Night Mode · Dialogue Boost**: one switch in the player's Audio panel evens out loud action and quiet dialogue for late-night viewing, and lifts the centre (dialogue) channel on 5.1 / 7.1. It runs on the box itself, so it works on every TV and fades in and out without a click. Saved per profile. Dolby / DTS bitstreamed to a receiver by passthrough is left untouched.
  - **"You're watching" pause screen**: a few seconds into a pause the controls give way to the title, episode and synopsis over a dimmed frame, like the big streaming apps. Any key brings the controls back; Back never leaves the player from it.
  - **Next / Previous everywhere**: the remote's ⏭ / ⏮ keys, Bluetooth headsets, HDMI-CEC, the system "Now playing" card and Google Assistant go to the next episode or queue item; Previous restarts the title after the first few seconds.
  - **Chapter thumbnails**: the chapter list shows each chapter's image (or its trickplay frame when the server didn't extract chapter images).
  - **Faster speeds**: 1.75× and 2× join the playback speed choices.
  - **Recent searches**: Search remembers the last 8 searches you opened a result from, per profile, with one-press re-run and Clear.
  - **"More Like This" after a movie**: from the credits (or the end, when the server has no credits markers) a row of similar titles you own takes over, unwatched first, instead of dropping you back on the last frame. Pick one to keep watching, or Watch Credits / Close.
  - **System screen saver**: Lumen can be the TV's screen saver (backdrops from your library with the drifting clock), following the active profile's parental controls, and showing only the clock while a PIN-locked profile is active. Pick it under Settings → System → Ambient mode / Screen saver on TVs that allow third-party screen savers, or with `adb shell settings put secure screensaver_components com.seerflix.tv/.core.tv.LumenDreamService`.
- **Accessibility (new in 0.9.10)** — Settings → Accessibility, per profile:
  - **Prefer audio description**: plays the described-video audio track in your language when a title has one (on direct play and transcodes); a track you pick yourself always wins.
  - **Text size**: Medium / Large / Extra large for the whole app, on top of the TV's own font size. The Home banner trims its synopsis so buttons never get squeezed.
  - **Reduce motion**: no zoom on focused cards and buttons, and no moving trailer previews on Home.
  - **High-contrast focus**: a thicker, bright yellow outline around whatever has focus.
  - **Screen readers**: cards announce time left, watched and My List along with the title (TalkBack).
- **Release Hardening (0.9.9)**:
  - **Household safety**: with a Seerr API key set, each profile now requests as its own Seerr user (linked automatically by its Jellyfin account), so requests are attributed to the right person and follow their Seerr permissions and quotas. Kids and rating-limited profiles can never request, approve or decline as the Seerr admin; the household's Jellyfin admin still approves and declines from the TV. Titles with an unrecognised rating are hidden from rating-limited profiles instead of passing as PG. Server settings in Settings now ask for a parent PIN, just like the profile picker. The PIN lockout survives restarting the app. The launcher's search no longer shows a PIN-locked profile's library.
  - **Setup & servers**: the phone setup page never sends your Seerr API key back over the network, turns away floods of connections and stops when you leave the screen. The API key is masked on the TV. Testing a server address no longer sends your sign-in to it, and a failed first-time setup no longer leaves the broken address saved. A request that times out is no longer sent a second time to your other server address.
  - **Remote & focus**: Back no longer closes the app when the row you were on disappears. Library and Details put you back on the title or episode you opened. The player's episode, channel and chapter lists open on the current item. With the controls hidden, OK presses Skip Intro / Recap, Up Next "Play now" or Undo. The first key on the paused screensaver only wakes it.
  - **Playback**: coming back to a player you left (for example after a "show details" from your phone) keeps saving your progress. Changing settings during a cinema intro no longer skips the movie. A trailer no longer rolls into an old Play All queue. Quality, burn-in and downmix streams only ask for codecs the box can play.
  - **Launcher & background**: the Watch Next row updates right after you finish watching, keeps titles in the order you really watched them, no longer piles up duplicates, and is cleared while a PIN-locked profile is active. "Ready to watch" alerts also fire for requests that download between two checks. "Show details" sent from another Jellyfin app can no longer crash Lumen, and picking a Watch Next title while something is playing no longer leaves the old player behind it. Creating a Watch Together room no longer joins someone else's room with the same name. The Requests screen makes one call per refresh instead of about fifty.
  - **Details & Home**: requests default to the quality profile and folder your Seerr admin chose. Episodes TMDB doesn't list (TVDB or absolute order) now appear. Resume and watched state are fresh right after playback. Customize Home keeps the order of rows it didn't show. My List, collections, playlists and recordings are no longer cut off at 100 (40 for recordings). The Live TV list follows the clock.
- **Recommendations Built Around Each Profile (0.9.8)**:
  - **Top Picks for <profile>**: recommendations now come from everything the profile watched, is watching, favorited or rated, not just the last title. A title that several of your shows and movies point to ranks first, and your favourite genres break ties. Watched titles are never recommended back.
  - **Up to three "Because you watched / liked <title>" rows**, each from a different title.
  - **Rate titles**: a thumbs button on Details (Not for me, I like this, Love this!) and the same options in the poster menu (hold OK on a card), plus **Not interested**. Ratings steer Top Picks and the "Because you" rows; "Not for me" and "Not interested" titles disappear from discovery rows. For titles in your library, thumbs up/down are also saved to Jellyfin, so Lumen on another TV sees them.
  - **New rows from your own library** (work in Jellyfin-only mode too): **Unwatched in Your Library**, **Hidden Gems on Your Server** (well rated, older, never played), **Added a While Ago, Never Started** and **Short on Time? Movies Under 100 Minutes**, each sorted by what the profile likes.
  - **Directed by / Starring <person>**: the director or actor behind several of your titles.
  - **Popular in Your Household**: what other people watched lately. Administrators see every user on the server; other profiles see the other profiles on this TV (profiles with a PIN are left out). Rating limits still apply.
  - **Rows you use move up**: rows you open titles from drift higher on the page. Turn off in Settings → Recommendations; a hand-made order in Customize Home always wins.
  - **No repeats**: a title shown in one discovery row isn't repeated in the next ones (Top 10 charts and your own rows are left alone).
  - **Jellyfin-only Home**: your favourite library genres get their own rows.
  - **Connect Trakt (optional)**: sign in with a code at trakt.tv/activate and your personal Trakt recommendations become a Home row. Needs a Trakt client secret in the build (see below).
  - Settings → Recommendations also has **Reset recommendations**. Everything is translated in `en`, `es`, `fr`, `de` and `ja`.
- **Safer & More Correct (0.9.7)**:
  - **Profiles & parental controls**: signing in as a user whose profile is PIN-locked (Add Profile) now asks for that profile's PIN instead of opening it. Restricted profiles no longer see "Ready" titles that were promoted under an adult profile in the launcher's Watch Next row.
  - **Remote control off means off**: with "Allow remote control" turned off, Play, pause/seek and navigation commands from other Jellyfin apps are ignored and the TV no longer offers itself as a "Play on" target. Admin messages still show.
  - **Credentials stay with Seerr**: the Seerr API key and session cookie are only sent to your Seerr server, never to a host a redirect points at. The phone setup page no longer shows the saved API key and stops listening after 10 minutes without use.
  - **Live TV**: changing channel now closes the previous live stream on the server, so tuners are freed (including direct-streamed channels and fast surfing). The guide loads the full 36 hours on large lineups, and every programme time follows the TV's 12/24-hour setting.
  - **Playback**: dismissing "Still watching?" keeps your queue and keeps saving your position. Switching versions keeps your audio and subtitle by language instead of by track number. The sleep timer keeps the next item paused. A Direct Play audio pick is applied even when the track lists differ. Resume points are taken from external players that report them (such as MX Player and VLC).
  - **Home & Library**: deleting a series also removes its episodes from Continue Watching and Next Up, and the library grid no longer skips a title after a delete. Error messages are translated.
- **Faster & Sturdier (0.9.6)**:
  - **Faster Home**: Seerr and Jellyfin calls now run up to 16 at a time instead of 5, the same title's details are fetched once even when several rows ask for it, and a slow or failing extra server no longer makes every screen wait on a full library reload. Trailers are only looked up while the banner is on screen.
  - **Smoother player**: playback starts without blocking on device detection, the player is built once (not twice) when passthrough is off, and the seek bar, chapters, stats and Up Next countdown no longer redraw the whole screen several times a second. Chapters no longer pull focus back while you scroll them.
  - **Playback reporting**: progress, start and stop reach the server in order, so a stopped episode no longer pops back into "Now Playing" or Continue Watching. SyncPlay drops stale commands when a newer one arrives. Switching to another server's version keeps your queue.
  - **Trailer previews work**: the Home banner's trailer now actually appears (it was downloaded but never shown) and the preview player is reused between titles.
  - **Live TV**: "On now", progress and "Up next" follow the clock while the guide stays open, Record never targets a programme that already ended, the time grid stays smooth when moving between programmes, and Back after watching a channel no longer closes the app.
  - **Profiles & parental controls**: PIN guesses are limited app-wide with escalating lockouts that survive restarts. Rating-limit, Kids-mode and layout changes apply to Home right away. Episodes use their series' rating, so Kids / PG profiles see their Continue Watching and Next Up again. Global search shows nothing for PIN-locked profiles.
  - **Data you don't lose**: My List titles are kept until Jellyfin confirms the favourite, settings saves no longer undo other recent changes or sign-ins, backing out of a server test restores your previous servers, and requests sent after a timeout are never sent twice.
  - **Remote & focus**: Search and Library bring you back to the card you opened, quick A→B→A moves no longer leave the wrong title in the banner, seasons that share a number (unnumbered Specials) can be opened, and dialogs take focus reliably on slow sticks.
  - **Background work**: the "request is ready" check uses one Seerr call unless something actually became available, and the launcher channel is only rewritten when it changed.
- **Release Polish (0.9.4)**:
  - **Live TV**: the guide now covers the full 36 hours on large lineups, keeps "now" current while open, refreshes after you return from a channel, lines up on local half-hours in every time zone and follows the TV's 12/24-hour clock. Changing channel releases the previous tuner. Recordings use the server's DVR padding and series defaults unless you change them. Recordings, Kids profiles and the launcher's Watch Next row respect rating limits.
  - **Playback**: Up Next follows shuffle and playlist queues. An audio track picked before playback now plays on Direct Play, and "Off" in the track picker really turns subtitles off. Subtitle choices survive quality, audio and version switches. A failed cinema intro is skipped instead of ending playback. The sleep timer no longer lets the next episode autoplay. Passthrough off now decodes Dolby audio on the box, so audio sync works.
  - **Screensaver & Home**: waking the screensaver keeps your place (Back no longer exits the app). The screensaver also no longer starts while a dialog is open or after you come back from the background, and trailers and theme songs pause under it. Switching tabs no longer flashes the previous tab's rows, and deleted titles disappear from Home and library grids right away.
  - **Fully localized**: every screen, message, row title and badge is now translated in `en`, `es`, `fr`, `de` and `ja`.
- **Jellyfin Video Parity & Living-Room Polish (new in 0.9.3)**:
  - **HLS Audio Switching, PGS/VobSub Burn-In & Bundled FFmpeg Audio**: Switch any server audio track cleanly during HLS/transcoded streams, burn in image subtitles (`PGS` / `VobSub` / `DVBSub`) on demand or in HLS mode, and decode AC3/E-AC3/DTS/TrueHD/Vorbis/FLAC/Opus locally in PCM via Jellyfin's `media3-ffmpeg-decoder` (with a Settings toggle).
  - **Smart & Forced-Only Subtitles + Server Preference Sync**: Supports Jellyfin's `Default`, `Smart`, `Only Forced`, `Always`, and `None` subtitle modes and pulls user audio/subtitle defaults from `/Users/{userId}`.
  - **Pro Player Controls & Live Stats for Nerds**: Aspect ratio/zoom cycling (`Fit`, `Fill / Crop`, `Stretch`), audio sync offset (`±1000ms`), Sleep Timer + optional **"Still Watching?"** binge limit, lower remote bitrate presets (`1080p 8 Mbps`, `720p 4 Mbps`, `480p 1.5 Mbps`) + Home server bitrate cap, complete Jellyfin Active Devices session reporting, and live **Stats for Nerds** (actual Play Method, transcode reasons, decoders, buffer, dropped frames).
  - **True "Next Up", Per-Library Grids, Folder View & Playlists**: Integrates `/Shows/NextUp` across connected servers (merged into Continue Watching or as a dedicated row), opens any individual video library (*Anime*, *4K Movies*, *Home Videos*, *Music Videos*, etc.) as a full paged grid with optional **Folder View**, adds Jellyfin **Playlists** + **Play All / Shuffle** playback queues (including multi-item remote Play/PlayNext/NextTrack), and brings Jellyfin-native People Search & Filmography, Play from Beginning, Per-Season/Episode Mark Watched, Media Info, Pre-Playback Track Picker, and `CanDelete` two-step deletion.
  - **2D Time-Grid EPG, Channel Surfing & DVR Options**: Switch Live TV between List and a 36-hour **2D Time-Grid EPG** with category/favorites filters (`All`, `Favorites`, `Movies`, `Sports`, `News`, `Kids`), favorite channel starring, in-player **Channel Switcher** + `CH+`/`CH-` surfing, and DVR pre/post padding + series options (`New episodes only`, `Record on any channel`).
  - **Living-Room Polish**: Configurable **OLED Backdrop & Drifting Clock Screensaver** (on idle browse/details and paused playback, respecting Kids Mode ratings), optional **Cinema Intros** pre-rolls, and optional ambient **Theme Songs** on Details pages — all localized across `en`, `es`, `fr`, `de`, and `ja`.
- **Easier to Navigate (new in 0.9)**:
  - **Shorter nav**: just the places you go — Search, Home, New & Popular, TV Shows, Movies, Live TV, My List and Requests. Watch Together, Customize Home, Appearance, Refresh, App Update and Settings moved into the **profile menu** behind the profile avatar in the top bar. Collections lives inside Movies.
  - **Home shows more**: a shorter banner, so the whole first row is on screen at launch with focus already on its first card. Once you scroll into the rows, a compact header keeps the focused title's name, rating, details and synopsis on screen.
  - **Predictable remote**: Left (or Up) into the nav lands on the tab you are on; coming back lands on the row and card you left; each row remembers its position; each tab remembers how far down you were. Back goes to the top of the page, then the nav, then exits.
  - **Cards you can scan**: titles under every poster, no more PLAY badge on every card, Continue Watching shows "S2 E4 · 32m left".
  - **Rebuilt Top 10 numbers**: thicker condensed numerals that sit on the poster's baseline, tuck under it by the same amount for every rank, and light up when focused.
  - **Real ratings**: "84% Match" (which was just the TMDB score × 10) is replaced by the actual ★ rating, and every number uses fixed-width digits and one separator style.
  - **Library grid**: one **Sort & Filter** button opens a side panel (sort, watched filter, genre); a thin **A–Z strip** down the right side replaces the row of 28 letter chips. You land in the grid right away.
  - **Details**: three main buttons (Play/Resume, Request, My List) plus a **More** menu (trailer, external player, mark watched, remind me, report issue, remove progress, cancel request); download status appears once; Episodes, Versions, Extras, Trailers, Cast, Collection and More Like This are tabs instead of one long page.
- **Per-User UI Presets & Customizable Home**: Each profile independently chooses and persists its own streaming UI layout (`Netflix`, `Apple TV+`, or `Disney+ / Max`), default startup tab, pinned Jellyfin library rows, and hidden/reordered Home rows.
- **Zero-Friction Onboarding & Smart Networking**:
  - **Jellyfin-Only Mode**: Skip Seerr/Jellyseerr entirely and browse/stream your Jellyfin libraries directly.
  - **LAN Auto-Discovery + QR Phone Companion**: Discovers Jellyfin servers via UDP `7359` broadcast and hosts a temporary local HTTP form reachable by scanning an on-screen QR code from your phone — no typing URLs with a TV remote.
  - **Dual Local/Remote Failover & Self-Signed SSL**: Configure separate LAN and remote URLs per server with automatic failover when roaming, plus an optional self-signed certificate toggle for homelab setups.
- **Plays Right on Every TV (new in 0.7)**:
  - **Device-Aware Playback**: Lumen reads the box's decoders (H.264 / HEVC 8- & 10-bit / VP9 / AV1, max resolution per codec), the screen's HDR support (HDR10, HDR10+, HLG, Dolby Vision) and what the TV or receiver accepts over HDMI (AC3, E-AC3, DTS, TrueHD), and sends Jellyfin a matching device profile. HDR on an SDR screen is tone-mapped by the server, Dolby Vision profile 5/7 only direct-plays on Dolby Vision hardware, DTS/TrueHD is converted when nothing downstream can play it, and missing codecs are transcoded instead of failing. For HDR content on SDR TVs, turn on tone mapping in Jellyfin (Dashboard → Playback → Transcoding), otherwise converted HDR looks washed out. A **Match this TV's capabilities** switch in Settings falls back to the old "allow everything" profile if detection is ever wrong.
  - **Media Session**: "Hey Google, pause", HDMI-CEC / Bluetooth remote media keys and the system playback controls work in the player.
- **Remote Control, SyncPlay & Live Updates (new in 0.7)**:
  - **"Play on" this TV**: Lumen keeps a live WebSocket connection to Jellyfin while it is on screen, so the TV shows up as a cast target in Jellyfin for web, iOS, Android and desktop — start playback, pause, seek, skip, stop or send an on-screen message from your phone. Can be switched off in Settings.
  - **Real Jellyfin SyncPlay**: Watch Together now follows the server's timed group commands (clock-synced to the server), reports buffering/ready like the official clients, and loads whatever the group switches to.
  - **Live Library Updates**: Home refreshes in place when titles are added or removed on the server and when watch progress changes on another device.
- **Home Theater & Codec Compatibility**:
  - **ASS / SSA Anime Subtitles**: Renders styled ASS/SSA dialogue overlays natively via Media3, or switches cleanly between Server Burn-In and Plain Text fallback.
  - **Audio Passthrough & Stereo Downmix**: Toggle optical/HDMI bitstream passthrough or 2.0 stereo downmix in-player.
  - **Multi-Version & Edition Picker**: Switch between 4K Remux, 1080p Web-DL, Director's Cut, or Extended editions right on Details or inside the player.
  - **Chapters, External Player & Auto-Skip**: Visual chapter tick marks on the seekbar with chapter jump list, `ACTION_VIEW` external player fallback (Kodi / Nova / MX / VLC), **24fps frame-rate matching**, **Auto-Skip Intro/Recap** (with Undo pill), **Subtitle Sync Offset (±ms)**, and **On-Demand Jellyfin Remote Subtitle Search/Download**.
- **Complete Seerr v3+ Loop**:
  - Request **HD (1080p)**, **4K (2160p)**, or **Both**, choose **Radarr / Sonarr Server, Quality Profile & Root Folder**, and select individual TV seasons.
  - **Admin Queue & Issue Reporting**: Seerr admins can **Approve** or **Decline** pending requests straight from the TV UI, and any user can **Report an Issue** (Video, Audio, Subtitle, Other) from Details.
  - **Live ETA & Background Ready Alerts**: Polls `downloadStatus` / `downloadStatus4k` every 15s, plus a **WorkManager** background check that promotes newly fulfilled requests into **"Ready to Watch"** and syncs to the Android TV Home **Watch Next** channel.
- **Household, Kids Mode & Social**:
  - **Kids Mode & Parental Filtering**: Restricts Home, Search, People, Genres, Live TV, and Requests by MPAA/TV maturity rating (`G`, `PG`, `TV-Y`, `TV-G`, `TV-PG`) with optional **4-digit Profile PIN lock** on adult profiles.
  - **Jellyfin SyncPlay**: Create, join, and sync **Watch Together** rooms directly from the top bar or player.
  - **Mark Watched / Unwatched** and Quick Connect 6-digit TV login.
- **Library Browsing (new in 0.7)**: **All Movies / All TV Shows** grids paged from the server with sort (A-Z, date added, release date, rating, random), Unwatched / Watched / Favorites filters and genre filter in a Sort & Filter panel, and an A-Z strip down the right side (0.9).
- **Settings, Subtitles & Diagnostics (new in 0.7)**:
  - A dedicated **Settings** screen for playback (capability matching, passthrough, downmix, frame-rate matching, autoplay, auto-skip), remote control and server connection.
  - **Subtitle Styling**: text size, color (white / yellow / cyan / green / grey), background opacity, edge style (outline, drop shadow, raised, none) and position, with a live preview.
  - **Crash Reports & Log Upload**: after a crash Lumen offers to store a report on *your own* Jellyfin server (Dashboard → Logs); **Send logs** in Settings uploads device info, detected playback support and the recent app log with sign-in tokens removed. Nothing is sent anywhere else.
- **Live TV, Collections, Coming Soon & Extras**:
  - Dedicated **Live TV** tab with EPG Now/Next timeline bars and live channel tuning. (DVR scheduling from 0.7 was removed in 0.9.20.)
  - **Collections & Saga Completion** (`Part of Saga` + 1-click `Request Missing`), **Coming Soon** countdown reminders, **Extras & Special Features** row on Details, **On-Device YouTube Trailers** (`NewPipeExtractor`), **In-App GitHub Release Updater**, and localized UI (`English`, `Español`, `Français`, `Deutsch`, `日本語`) + metadata language support.

> Lumen is video-focused: music, photo and audiobook libraries are not shown.

## Build & Sideload to Google TV
The easiest option is the APK attached to the latest [GitHub release](../../releases/latest). To build it yourself:

1. Build the optimized release APK (R8-shrunk, with a baseline profile so ART precompiles the app at install time):
   ```bash
   ./gradlew assembleRelease
   ```
   Output: `app/build/outputs/apk/release/app-release.apk`

   > Use the release build on your TV. Debug builds (`assembleDebug`) run unoptimized Compose code and feel noticeably laggy on low-end sticks like the onn. 4K.
2. Enable **Developer Options → USB/Network Debugging** on your Google TV and install via ADB:
   ```bash
   adb connect <GOOGLE_TV_IP>:5555
   adb install -r app/build/outputs/apk/release/app-release.apk
   ```

### Top 10 charts (optional Trakt key)
"Top 10 Movies Out Right Now" and "Top 10 TV Shows Airing Now" rank what Trakt members watched this week. Create a free API app at [trakt.tv/oauth/applications](https://trakt.tv/oauth/applications/new) (any redirect URI, e.g. `urn:ietf:wg:oauth:2.0:oob`) and put its **Client ID** in `local.properties`:
```properties
trakt.clientId=YOUR_CLIENT_ID
```
For GitHub release builds, add it as the `TRAKT_CLIENT_ID` repository secret.

To offer **Connect Trakt** (personal recommendations), also add the app's **Client Secret** as `trakt.clientSecret=...` in `local.properties`, or as the `TRAKT_CLIENT_SECRET` repository secret. Without it the option is hidden. Like any TV app using Trakt's device sign-in, the secret ships inside the APK. Without a key those two rows fall back to TMDB popularity through Seerr. Either way, titles that aren't released yet never appear in a Top 10 row; they're in the Coming Soon rows instead.

## Tests & Screenshot Verification
```bash
./gradlew testDebugUnitTest
```
