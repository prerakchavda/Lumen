# Architecture modernization — v0.9.31

Baseline: main at `069c94ec08c598af7628b5d4bdfd64a6488cfed7`.

The existing `UnifiedCatalogRepository.kt` contained 5,907 lines and `HomeViewModel.kt` 2,063 lines. They coordinate many independent concerns. Extract focused, testable collaborators incrementally while preserving old entry points and profile/storage semantics. Never treat a reduced line count as proof of functionality.

## Dependencies

- `core/model` must not import feature/UI or network/player/data implementation classes.
- `core/network` owns provider transport details, while `core/data` owns composition of provider results.
- `core/iptv` and `core/player` retain their provider-specific responsibilities.
- `feature` translates state and actions for the UI rather than implementing provider transport.

## Gates

`python3 scripts/check_architecture.py` rejects growth in the two largest legacy classes and new oversized Kotlin files; it enforces model package boundaries. Existing CI also executes unit/Paparazzi screenshot tests, Android lint and an R8-minified debug-signed smoke release. Device playback, update compatibility and signing-key continuity require separate verification before a production tag.

## Extracted boundaries

- `JellyfinLibraryIndexRepository` owns library index synchronization and persistence; `LibraryIndex` is its immutable lookup snapshot.
- `JellyfinLiveTvRepository` owns guide retrieval; `SeerrRequestRepository` owns requests, issues and ARR configuration.
- `HomeHeroPreviewCoordinator` and `HomeUpdateCoordinator` own Home's scoped preview and update work.
- `PlayerReportingCoordinator`, `PlayerEpisodeDrawerCoordinator`, and `PlayerRemoteSubtitleCoordinator` manage independent playback concerns; `DetailsScreen` delegates its header, media sections and dialogs to focused files.
- Date formatting and release type reside in the model package, with source-compatible data-layer aliases.

## Static analysis

Run `./gradlew detekt`. The dedicated CI job scans production, JVM test and Android test sources with Detekt 1.23.8 and its ktlint-based formatting rules, without custom path exclusions, baseline suppression, or auto-correction. The analysis must pass before release; reports are retained even on failure. The complexity budgets in `config/detekt.yml` are explicit and existing violations remain visible.

## Remaining debt

Complete catalog search, recommendation and discovery decomposition; split the remaining large playback composable and ViewModel paths; resolve the outstanding architecture and static-analysis findings; validate full CI and physical-device regressions before releasing.
