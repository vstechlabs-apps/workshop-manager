"""Prints how much of the app's code the tests run, and fails when it drops below the agreed floor.

usage: coverage.py report.xml   (JaCoCo, from createDebugUnitTestCoverageReport)
"""
import os
import sys
import xml.etree.ElementTree as ET

# Percent of lines. Raise these when coverage grows; never lower them to get a build through.
FLOOR = {"app": 95, "logic": 99, "data": 97, "ui": 97, "total": 97}


def main(path):
    lines = {}
    for p in ET.parse(path).getroot().iter("package"):
        name = p.get("name").replace("com/vstechlabs/crewroof", "").strip("/") or "app"
        for f in p.iter("sourcefile"):
            c = next((c for c in f.findall("counter") if c.get("type") == "LINE"), None)
            if c is not None:
                lines[(name, f.get("name"))] = (int(c.get("covered")), int(c.get("missed")), [l.get("nr") for l in f.iter("line") if l.get("ci") == "0"])
    out, bad = ["### Code run by the tests", "", "| Part | Lines | Floor |", "|---|---|---|"], []
    for part in sorted({p for p, _ in lines}) + ["total"]:
        rows = [v for (p, _), v in lines.items() if part in (p, "total")]
        hit = sum(r[0] for r in rows); all_ = hit + sum(r[1] for r in rows); share = 100 * hit / max(1, all_)
        floor = FLOOR.get(part)
        out.append(f"| {part} | {share:.1f}% ({hit} of {all_}) | {floor or '–'} |")
        if floor and share < floor:
            bad.append(f"{part}: {share:.1f}% is below {floor}%")
    out += ["", "Not run:", ""] + [f"- {p}/{f}: {', '.join(v[2][:40])}" for (p, f), v in sorted(lines.items()) if v[2]]
    text = "\n".join(out) + "\n"
    print(text)
    if s := os.environ.get("GITHUB_STEP_SUMMARY"):
        open(s, "a").write(text)
    for b in bad:
        print("::error::Too little code is tested. " + b)
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1]))
