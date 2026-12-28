#!/usr/bin/env python3
"""Write the README's status block from docs/status.json.

    python3 ci/report/readme_status.py            # render docs/status.json into README.md
    python3 ci/report/readme_status.py --survey   # first refresh the Android numbers from the newest
                                                  # r-droid-wide round (needs git and network access)
    python3 ci/report/readme_status.py --check    # exit 1 if README.md is out of date

Only the lines between <!-- status:start --> and <!-- status:end --> in README.md are changed.
"""
import datetime
import json
import pathlib
import re
import subprocess
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
STATUS = ROOT / "docs" / "status.json"
README = ROOT / "README.md"
START, END = "<!-- status:start -->", "<!-- status:end -->"


def pct(a, b):
    return round(100 * a / b) if b else 0


def survey_numbers():
    """Read the headline numbers from the r-droid-wide branch's README."""
    subprocess.run(["git", "-C", str(ROOT), "fetch", "-q", "--depth=1", "origin",
                    "+refs/heads/r-droid-wide:refs/remotes/origin/r-droid-wide"], check=True)
    text = subprocess.run(["git", "-C", str(ROOT), "show", "origin/r-droid-wide:README.md"],
                          check=True, capture_output=True, text=True).stdout
    subject = subprocess.run(["git", "-C", str(ROOT), "log", "-1", "--format=%s", "origin/r-droid-wide"],
                             check=True, capture_output=True, text=True).stdout.strip()

    def num(pattern):
        m = re.search(pattern, text)
        if not m:
            raise SystemExit(f"r-droid-wide README no longer matches: {pattern}")
        return m.group(1)

    return {
        "round": subject,
        "apps_tried": int(num(r"# Wide survey: (\d+) apps")),
        "java_kotlin": int(num(r"Of the (\d+) apps built with Android's own Java/Kotlin")),
        "show_screen": int(num(r"\*\*(\d+)\*\* show a screen")),
        "clean": int(num(r"\*\*(\d+)\*\* run with no error logged")),
        "tap_median_ms": int(num(r"median tap response \*\*(\d+) ms")),
        "fps_median": float(num(r"frame rate after taps \*\*([\d.]+) fps")),
    }


def render(s):
    a = s["android"]
    lines = [
        START,
        f"_Last updated {s['as_of']}. {s['real_iphone']}_",
        "",
        f"- **Android apps (Java/Kotlin):** of {a['java_kotlin']} open-source apps tried on the Linux test bench, "
        f"{a['show_screen']} show their first screen ({pct(a['show_screen'], a['java_kotlin'])}%) and "
        f"{a['clean']} run with no error logged ({pct(a['clean'], a['java_kotlin'])}%). "
        f"Median tap response {a['tap_median_ms']} ms, {a['fps_median']:g} fps (the bench's own timing, not an iPhone's).",
    ]
    lines += [f"- {g}" for g in s["games"]]
    lines += ["", f"The full app-by-app results are on the `r-droid-wide` branch ({a['round']}).", END]
    return "\n".join(lines)


def main():
    args = set(sys.argv[1:])
    s = json.loads(STATUS.read_text())
    if "--survey" in args:
        s["android"] = survey_numbers()
        s["as_of"] = datetime.date.today().isoformat()
        STATUS.write_text(json.dumps(s, indent=2, ensure_ascii=False) + "\n")
    readme = README.read_text()
    if START not in readme or END not in readme:
        raise SystemExit("README.md has no status block markers")
    before, rest = readme.split(START, 1)
    _, after = rest.split(END, 1)
    new = before + render(s) + after
    if "--check" in args:
        sys.exit(0 if new == readme else 1)
    README.write_text(new)
    print("README status block updated")


if __name__ == "__main__":
    main()
