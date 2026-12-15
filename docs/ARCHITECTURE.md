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

## Remaining debt

Move index synchronization, Seerr requests, Trakt recommendations and Live TV retrieval out of `UnifiedCatalogRepository`; separate Home catalog orchestration, preview coordination and update operations from `HomeViewModel`; add Detekt/ktlint with quality thresholds that do not hide legacy issues.
