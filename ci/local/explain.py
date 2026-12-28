#!/usr/bin/env python3
"""Turns a converter log into a plain-English problem and what to do about it, from ci/local/problems.json.

  explain.py <log file | -> [--kind convert|setup|online] [--reason "text"]
prints two lines:  PROBLEM <title>  and  FIX <what to do>   (the PC apps show them in the status card).
From Python:  from explain import explain;  title, fix, rule_id = explain(text, kind)
The Windows app reads the same problems.json (built into the exe), so both apps say the same thing.
"""
import json
import os
import re
import sys

RULES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "problems.json")
TAIL = 400   # only the end of a log counts: the cause is near where it stopped


def _load():
    with open(RULES, encoding="utf-8") as f:
        return json.load(f)


def _fix(rule, system):
    return rule.get("fix_" + system) or rule.get("fix") or rule.get("fix_linux") or ""


def explain(text, kind="convert", system=None):
    """(title, fix, id) for the first rule that matches the end of the text; the kind's fallback when none does."""
    system = system or ("windows" if os.name == "nt" or os.environ.get("WSL_DISTRO_NAME") else "linux")
    data = _load()
    lines = (text or "").splitlines()[-TAIL:]
    for rule in data["rules"]:
        if rule.get("only") and rule["only"] != kind:
            continue
        rx = re.compile(rule["match"], re.IGNORECASE)
        if any(rx.search(line) for line in lines[-rule.get("near", TAIL):]):
            return rule["title"], _fix(rule, system), rule["id"]
    fb = data["fallback"].get(kind) or data["fallback"]["convert"]
    return fb["title"], fb["fix"], "unknown"


def main(argv):
    if not argv:
        print(__doc__.strip())
        return 2
    kind = argv[argv.index("--kind") + 1] if "--kind" in argv else "convert"
    reason = argv[argv.index("--reason") + 1] if "--reason" in argv else ""
    src = argv[0]
    try:
        text = sys.stdin.read() if src == "-" else open(src, encoding="utf-8", errors="replace").read()
    except OSError:
        text = ""
    title, fix, _ = explain(text + "\n" + reason, kind)
    print("PROBLEM " + title)
    print("FIX " + fix)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
