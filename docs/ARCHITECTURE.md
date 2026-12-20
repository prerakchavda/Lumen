# Lumen TV architecture and verification

## Home and catalog

- `core/model` holds immutable models and display helpers. Keep network, storage, player and UI implementation imports out of this package.
- `core/network` owns provider transport. `JellyfinLibraryIndexRepository` manages index synchronization and persistence. `LibraryIndex` is a lookup snapshot.
- `UnifiedCatalogRepository.loadHomeRows` starts independent network reads in a request-scoped `HomeRequests`, waits for the applicable library index policy and then assembles rows. Genre-specific loads keep a separate path. Canceling a load must cancel its children.
- `CatalogDiscoveryChartsRepository`, `CatalogHomeReleases`, and `CatalogSeasonalRepository` own charts, streaming rows, home release windows, and seasonal/holiday rows. `ProfileTasteRepository` handles ratings and taste persistence; `PersonalDiscoveryRepository` builds personal recommendations, library discovery rows, favorite-person rows, Trakt recommendations, and household rows.
- `EditorialRows` and `HomeRowLayout` hold editorial and ordering logic. Keep post-merge profile restrictions and user row choices intact when adding rows.
- Home delegates tab loading, previews, updates, live TV and group playback to focused collaborators. `HomeLiveTvSection` delegates the EPG grid, On Now hub, and dialogs to `LiveTvGuideGrid`, `LiveTvOnNowHub`, and `LiveTvDialogs`. `JellyfinLiveTvRepository` handles guide reads and `SeerrRequestRepository` manages requests and issues.

## Playback and account boundaries

- `PlayerLifecycleEffects` observes the active player, pauses on background and scopes periodic position updates to the foreground. `PlayerRemoteEffects` handles remote commands and SyncPlay. `PlayerKeyHandler` leaves D-pad input with focused overlays.
- `JellyfinDeviceProfileBuilder` builds Jellyfin device profiles, HLS codec lists, direct live source selection, and direct-play audio checks.
- `PlayerMediaSource.kt` binds media and track preferences. Check HLS, embedded subtitles, styled ASS and burn-in when changing it. `PostPlayCoordinator` manages post-play recommendations.
- Switching IPTV providers or signing out invalidates the previous writer. Capture the provider identity when work starts and validate it at write time. Discard stale progress and search replies. A late progress callback must never reopen a completed episode.
- Keep provider tokens and credentials out of logs, fixtures and reports.
- A PIN gate must not decide before the saved profiles are read: an empty list is not "no parent PIN". `ProfilePickerViewModel` and `SettingsViewModel` wait for the first read.
- `AppRelock` sends a PIN-protected profile back to the picker when the app returns after 30 seconds in the background, and when a back stack restored after process death would open past it. Call `AppRelock.expectReturn()` before starting another activity the viewer comes back from.
- A host trusted as self-signed is pinned to the certificate it showed when it was connected (`SessionPreferences.acceptsSelfSignedCertificate`). A different certificate is refused until the server is connected again; chains the platform already trusts are not pinned.
- Profile edits must decode with `decodeProfilesForEdit`: when the saved profiles cannot be decrypted the edit fails with `ProfilesUnreadableException` instead of writing an empty list over them.
- `PinAttemptThrottle` times lockouts on the time since boot, never on the date.

## Pull request checks

Run from the repository root with JDK 17 and the Android SDK.

```sh
python3 scripts/check_architecture.py
./gradlew detekt
./gradlew detektBaseline -PfullDetekt
python3 scripts/check_detekt_inventory.py
./gradlew testDebugUnitTest lintRelease assembleRelease -PallowDebugReleaseSigning=true
```

Architecture checks enforce model dependencies and file size limits for five large files and the rest of production Kotlin. Size limits help identify growth. Regression tests cover behavior.

Detekt 1.23.8 scans main, unit and Android test sources. Compose functions follow Compose naming conventions. The ordinary check fails on findings outside `config/detekt-baseline.xml`. Run `./gradlew detekt -PfullDetekt` to include inherited findings. Expect this command to fail while debt remains. A fingerprint can represent several occurrences. Weighted issue counts and unique fingerprints measure different things.

The inventory command writes a separate root-level XML file. Remove resolved IDs from the reviewed baseline. CI compares the inventory with the checked-in set and rejects new exceptions against the base revision when it has a baseline. Never copy a regenerated inventory over the reviewed file to silence a failure.

## TV verification

The Android TV workflow uses an API 36 emulator. Run the following on a dedicated test device. Connected tests can remove installed test builds and their app data.

```sh
./gradlew connectedDebugAndroidTest
./gradlew installDebug
bash scripts/tv_smoke.sh
```

The suite exercises D-pad movement, selection and focus after recomposition, plus local PCM playback through the shared IPTV engine. A Home test navigates past the first screen of a synthetic 100-title catalog, including a duplicate key, and verifies the selected title. It logs the 95th percentile frame duration from the debug window when the device supplies frame metrics. There is no provider artwork in this fixture. The smoke script restarts the debug app three times and samples memory and frame timing during navigation. Use the same device image and account state for comparisons. An empty setup screen does not measure scrolling a populated catalog.

On physical hardware, verify Home and search with large libraries, focus after Back, TalkBack labels and a profile switch while search is pending. Play live and on-demand streams, switch providers, seek, background and resume, change tracks, complete an episode and check Continue Watching after a restart. Check a real upgrade with saved settings and watch history.

## Release

Merge a green candidate before tagging it. The release workflow checks the tag, main ancestry, architecture, Detekt, tests, lint and signed build. It compares the previous and candidate checksums, package, signing certificate and increasing version fields. Use a dedicated test device for an actual upgrade. Debug-signed builds cannot update a production install.

Further work includes catalog discovery, player listeners and the remaining large ViewModels. Keep reducing the inherited findings as these paths change.
