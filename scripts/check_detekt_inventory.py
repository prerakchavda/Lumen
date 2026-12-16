"""Compare Detekt's full inventory with the reviewed set and its parent."""
import argparse
from pathlib import Path
import xml.etree.ElementTree as ET


def findings(path):
    root = ET.parse(path).getroot()
    if root.tag != "SmellBaseline" or root.find("CurrentIssues") is None:
        raise SystemExit(f"Unexpected baseline format in {path}")
    if root.findall("ManuallySuppressedIssues/ID"):
        raise SystemExit(f"Manual suppressions are not allowed in {path}")
    ids = [node.text for node in root.findall("CurrentIssues/ID")]
    if len(ids) != len(set(ids)) or not all(ids):
        raise SystemExit(f"Empty or repeated fingerprint in {path}")
    return set(ids)


def verify(actual, allowed, previous):
    problems = {
        "New finding": actual - allowed,
        "Remove obsolete baseline entry": allowed - actual,
        "New baseline exception": allowed - previous,
    }
    for label, entries in problems.items():
        for entry in sorted(entries):
            print(f"{label}: {entry}")
    if any(problems.values()):
        raise SystemExit(1)
    print(f"Remaining Detekt fingerprints: {len(actual)}. Removed: {len(previous - actual)}.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--inventory", type=Path, default=Path("detekt-baseline.xml"))
    parser.add_argument("--previous", type=Path)
    args = parser.parse_args()
    baseline = findings(Path("config/detekt-baseline.xml"))
    verify(findings(args.inventory), baseline, findings(args.previous) if args.previous else baseline)
