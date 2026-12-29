#!/usr/bin/env python3
"""Count how many of the scanned apps use each feature: rank.py <dir of *.json lines> > features.md"""
import json, sys, glob, collections
apps = [json.loads(l) for f in glob.glob(sys.argv[1] + "/**/*.json", recursive=True) for l in open(f) if l.strip()]
c = collections.Counter(x for a in apps for x in a["features"])
who = collections.defaultdict(list)
for a in apps:
    for x in a["features"]: who[x].append(a["name"])
print(f"# Android features in {len(apps)} apps of the wide survey\n\n| feature | apps | % | some apps |\n|---|---|---|---|")
for k, n in c.most_common():
    print(f"| {k} | {n} | {100*n//max(1,len(apps))}% | {', '.join(sorted(who[k])[:8])} |")
