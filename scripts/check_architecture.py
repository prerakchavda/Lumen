#!/usr/bin/env python3
"""Small, explicit architecture contract; fail CI when debt grows."""
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[1]
SOURCE_ROOT = ROOT / "app/src/main/java"
LEGACY_BUDGETS = {
    "com/seerflix/tv/core/data/UnifiedCatalogRepository.kt": 3228,
    "com/seerflix/tv/feature/home/HomeViewModel.kt": 1516,
    "com/seerflix/tv/feature/player/PlayerViewModel.kt": 1718,
    "com/seerflix/tv/feature/player/PlayerScreen.kt": 1601,
    "com/seerflix/tv/core/player/JellyfinPlaybackManager.kt": 1659,
}
DEFAULT_FILE_BUDGET = 1800

def audit():
    errors = []
    for path in sorted(SOURCE_ROOT.rglob("*.kt")):
        relative = path.relative_to(SOURCE_ROOT).as_posix()
        lines = path.read_text(encoding="utf-8").splitlines()
        limit = LEGACY_BUDGETS.get(relative, DEFAULT_FILE_BUDGET)
        if len(lines) > limit:
            errors.append(f"{relative}: {len(lines)} lines exceeds budget {limit}")
        if "/core/model/" in f"/{relative}":
            code = "\n".join(line for line in lines if not line.lstrip().startswith("//"))
            forbidden = r"^import\s+com\.seerflix\.tv\.(?:feature|ui|core\.(?:network|player|iptv|data))\."
            if re.search(forbidden, code, re.MULTILINE):
                errors.append(f"{relative}: model layer depends on UI or implementation")
    return errors

if __name__ == "__main__":
    failures = audit()
    for failure in failures:
        print(f"ERROR: {failure}")
    if failures:
        sys.exit(1)
    print("Architecture checks passed")
