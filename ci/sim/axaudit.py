#!/usr/bin/env python3
"""What VoiceOver (the iPhone's screen reader) would find on a screen, from an AXe describe-ui tree (run.sh "ui" step).
  axaudit.py <ui.json> [--json out.json]
One line: elements, texts, controls, controls with no name (VoiceOver says only "button"), controls smaller than 24 points
(hard to find by touch), and things lying off the screen; then up to 12 unnamed or off-screen controls with where they are.
A tree with no text and no controls at all means VoiceOver finds nothing (a drawn game screen, or a screen the
translator didn't describe). Plain Python 3."""
import json, sys

CONTROLS = {"button", "link", "cell", "switch", "checkbox", "slider", "textfield", "securetextfield", "searchfield",
            "textview", "popupbutton", "tab", "stepper", "toggle", "menuitem", "radiobutton", "combobox", "segmentedcontrol",
            "incrementor", "disclosuretriangle", "keyboardkey", "pagecontrol", "picker", "pickerwheel"}

def walk(n):
    if isinstance(n, list):
        for x in n: yield from walk(x)
    elif isinstance(n, dict):
        yield n
        for k in ("children",):
            if isinstance(n.get(k), list): yield from walk(n[k])

def kind(e):
    t = str(e.get("type") or e.get("role") or "").lower()
    return t[2:] if t.startswith("ax") else t

def name(e):
    for k in ("AXLabel", "title", "label", "AXValue", "value"):
        v = e.get(k)
        if isinstance(v, str) and v.strip(): return v.strip()
    return ""

def frame(e):
    f = e.get("frame")
    if isinstance(f, dict) and "width" in f: return f["x"], f["y"], f["width"], f["height"]
    return None

def audit(tree):
    els = [e for e in walk(tree) if frame(e)]
    scr = max((frame(e) for e in els), key=lambda f: f[2] * f[3], default=(0, 0, 0, 0))
    W, H = scr[2], scr[3]
    texts = [e for e in els if kind(e) in ("statictext", "text", "heading") and name(e)]
    ctl = [e for e in els if kind(e) in CONTROLS]
    unnamed = [e for e in ctl if not name(e)]
    small = [e for e in ctl if frame(e)[2] < 24 or frame(e)[3] < 24]
    off = [e for e in els if kind(e) != "application" and W and (frame(e)[0] + frame(e)[2] > W + 2 or frame(e)[1] + frame(e)[3] > H + 2 or frame(e)[0] < -2 or frame(e)[1] < -2)]
    named_any = [e for e in els if name(e) and kind(e) != "application"]
    r = {"screen": [W, H], "elements": len(els), "texts": len(texts), "controls": len(ctl), "unnamed": len(unnamed),
         "small": len(small), "offscreen": len(off), "nothing": not named_any and not ctl,
         "unnamed_list": [[kind(e)] + [round(v) for v in frame(e)] for e in unnamed[:12]],
         "offscreen_list": [[kind(e), name(e)[:30]] + [round(v) for v in frame(e)] for e in off[:12]],
         "names": [name(e)[:40] for e in named_any][:60]}
    return r

if __name__ == "__main__":
    try: tree = json.load(open(sys.argv[1]))
    except Exception as x: print(f"ax: no tree ({x})"); sys.exit(0)
    r = audit(tree)
    if r["nothing"]: line = f"ax: VoiceOver finds NOTHING on this screen ({r['elements']} elements, no text, no controls)"
    else: line = (f"ax: {r['elements']} elements, {r['texts']} texts, {r['controls']} controls ({r['unnamed']} with no name, "
                  f"{r['small']} smaller than 24 pt), {r['offscreen']} off the {r['screen'][0]:.0f}x{r['screen'][1]:.0f} screen")
    print(line)
    for u in r["unnamed_list"]: print("  no name:", u[0], "at", u[1:])
    for u in r["offscreen_list"]: print("  off screen:", u[0], repr(u[1]), "at", u[2:])
    if "--json" in sys.argv: json.dump(r, open(sys.argv[sys.argv.index("--json") + 1], "w"))
