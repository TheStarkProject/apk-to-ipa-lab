#!/usr/bin/env python3
"""Write the licence notices for the parts the converter puts into an app besides the app itself.

  python3 ci/notices/notices.py OUT_DIR PART[=PATH] ...

OUT_DIR gets THIRD-PARTY-NOTICES.txt (what is inside the app, under which licence, where its source is) and the
licence texts it points to. Parts:
  lab=LICENSE            the lab's own code compiled into the app (the Android-lite runtime, the engine glue): MIT
  roboto                 the Roboto fonts (Google): Apache 2.0
  mobivm=DIR             MobiVM's runtime library, VM, Cocoa Touch and Objective-C bindings: Apache 2.0, with their
                         NOTICE files (from the MobiVM distribution at DIR: modules/licenses/...)
  threetenbp             the ThreeTen backport of java.time: BSD 3-Clause
  gma=DIR                Google Mobile Ads SDK and User Messaging Platform for iOS: Google's terms; DIR holds the
                         licences of their open source parts (from Google's SDK download)
  moltenvk=FILE          MoltenVK (Vulkan on Metal): Apache 2.0, its licence file
  libgdx=EXT,EXT         libGDX's iOS backend and natives: Apache 2.0; EXT names the extensions put in too
                         (box2d: zlib, freetype: FreeType Licence, bullet: zlib)
  godot=3|4              the Godot engine (export template): MIT, with its COPYRIGHT list of bundled parts
  love                   LÖVE: zlib, with its list of bundled libraries (some LGPL 2.1, with where their source is)
  gamemaker=COMMIT       the Butterscotch GameMaker runner at that commit, with the lab's changes: AGPL-3.0, so the
                         notice says where the exact source is (the runner's commit and the lab's ci/gamemaker)
  renpy                  Ren'Py and its iOS libraries: MIT, some parts LGPL (its own licence page and source list)
  rn                     React Native: MIT
Apache 2.0 (section 4) and BSD (clause 2) ask that the licence and notices go with copies of the software, which is
what this is for. A part whose PATH is missing is still listed, with where its licence can be read.
"""
import os, shutil, sys

HERE = os.path.dirname(os.path.abspath(__file__))
LIC = os.path.join(HERE, "licenses")


def main():
    out = sys.argv[1]; parts = sys.argv[2:]
    os.makedirs(out, exist_ok=True)
    lines = ["Third-party notices", "", "This app was converted for iPhone by the APK to IPA lab",
             "(https://github.com/duckyisc00l/apk-to-ipa-lab). The app itself keeps its own licence and copyright.",
             "Besides the app, it contains the parts below, each under its own licence. The licence texts are in this folder.", ""]

    def copy(src, name):
        try:
            shutil.copyfile(src, os.path.join(out, name)); return name
        except OSError:
            return None

    def entry(title, licence, files, source, extra=""):
        lines.append("== " + title)
        lines.append("Licence: " + licence)
        if files: lines.append("Licence text: " + ", ".join(f for f in files if f))
        if source: lines.append("Source: " + source)
        if extra: lines.append(extra)
        lines.append("")

    def lic(src, name):
        return copy(os.path.join(LIC, "engines", src), name)

    apache = None
    def apache2():
        nonlocal apache
        if apache is None: apache = copy(os.path.join(LIC, "Apache-2.0.txt"), "Apache-2.0.txt")
        return apache

    for p in parts:
        name, _, path = p.partition("=")
        if name == "lab":
            entry("APK to IPA lab (the Android-lite runtime and other glue compiled into this app)", "MIT",
                  [copy(path, "MIT-apk-to-ipa-lab.txt") if path else None], "https://github.com/duckyisc00l/apk-to-ipa-lab")
        elif name == "roboto":
            entry("Roboto fonts, Copyright 2011 Google Inc.", "Apache License 2.0", [apache2()], "https://github.com/googlefonts/roboto")
        elif name == "mobivm":
            files = [apache2()]; extra = []
            for m in ("robovm-rt", "vm", "cocoatouch", "objc"):
                n = os.path.join(path, "modules", "licenses", m, "NOTICE.txt") if path else ""
                if n and os.path.isfile(n):
                    files.append(copy(n, f"MobiVM-{m}-NOTICE.txt"))
            if len(files) == 1:
                extra.append("Its NOTICE files: https://github.com/MobiVM/robovm/tree/master/licenses")
            entry("MobiVM (RoboVM) runtime library, VM, Cocoa Touch and Objective-C bindings. They include code from the "
                  "Android Open Source Project, Apache Harmony, ICU, the Boehm-Demers-Weiser garbage collector and others; "
                  "see the NOTICE files", "Apache License 2.0 (the parts it includes keep theirs, as its NOTICE files say)",
                  files, "https://github.com/MobiVM/robovm", "\n".join(extra))
        elif name == "threetenbp":
            entry("ThreeTen backport (java.time), Copyright (c) 2007-present, Stephen Colebourne & Michael Nascimento Santos",
                  "BSD 3-Clause", [copy(os.path.join(LIC, "ThreeTen-backport-BSD-3-Clause.txt"), "ThreeTen-backport-BSD-3-Clause.txt")],
                  "https://github.com/ThreeTen/threetenbp")
        elif name == "gma":
            files = []
            if path and os.path.isdir(path):
                d = os.path.join(out, "Google-Mobile-Ads-SDK"); shutil.rmtree(d, ignore_errors=True); shutil.copytree(path, d)
                files.append("Google-Mobile-Ads-SDK/ (its open source parts)")
            entry("Google Mobile Ads SDK and User Messaging Platform for iOS (Google)",
                  "Google's terms: https://developers.google.com/admob/terms (and the AdMob policies)", files,
                  "", "Its open source parts keep their own licences" + ("." if files else ": see Google's SDK download."))
        elif name == "moltenvk":
            entry("MoltenVK (Vulkan on Metal)", "Apache License 2.0",
                  [copy(path, "MoltenVK-LICENSE.txt") if path and os.path.isfile(path) else apache2()], "https://github.com/KhronosGroup/MoltenVK")
        elif name == "libgdx":
            ext = [e for e in path.split(",") if e]
            more = {"box2d": "Box2D (zlib licence, https://github.com/erincatto/box2d)",
                    "freetype": "FreeType (the FreeType Licence, https://freetype.org/license.html)",
                    "bullet": "Bullet Physics (zlib licence, https://github.com/bulletphysics/bullet3)"}
            entry("libGDX iOS backend and native libraries, Copyright the libGDX authors", "Apache License 2.0", [apache2()],
                  "https://github.com/libgdx/libgdx", "\n".join("Includes " + more[e] for e in ext if e in more))
        elif name == "godot":
            v = "3.6" if path.startswith("3") else "4.7"
            entry(f"Godot Engine {path or '4'}, Copyright (c) 2014-present Godot Engine contributors, (c) 2007-2014 "
                  "Juan Linietsky, Ariel Manzur", "MIT (the parts it bundles keep theirs: see its COPYRIGHT file)",
                  [lic(f"godot-{v}-LICENSE.txt", "Godot-LICENSE.txt"), lic(f"godot-{v}-COPYRIGHT.txt", "Godot-COPYRIGHT.txt")],
                  "https://github.com/godotengine/godot")
        elif name == "love":
            entry("LÖVE, Copyright (c) 2006-2023 LOVE Development Team", "zlib (the libraries it bundles keep theirs; "
                  "libmpg123 and OpenAL Soft are LGPL 2.1)", [lic("love-11.5-license.txt", "LOVE-license.txt")],
                  "https://github.com/love2d/love (its licence file names where each bundled library's source is)")
        elif name == "gamemaker":
            c = path or "see the lab's route-gamemaker-fast workflow"
            entry("Butterscotch (an open source GameMaker runner) with the lab's changes", "GNU Affero General Public "
                  "License 3.0", [lic("Butterscotch-AGPL-3.0.txt", "Butterscotch-AGPL-3.0.txt")],
                  f"https://github.com/ButterscotchRunner/Butterscotch (commit {c}); the lab's changes are in ci/gamemaker of "
                  "https://github.com/duckyisc00l/apk-to-ipa-lab",
                  "The game's own files keep their own licence; this one covers the runner that plays them. Under the AGPL you may "
                  "get, change and share the runner's full source from the links above.")
        elif name == "renpy":
            entry("Ren'Py and the libraries its iOS build uses", "MIT, with some parts under the GNU LGPL",
                  [lic("renpy-6.99.13-license.txt", "RenPy-license.txt")], "https://github.com/renpy/renpy, "
                  "https://github.com/renpy/pygame_sdl2, https://github.com/renpy/renios",
                  "This program contains free software licensed under a number of licenses, including the GNU Lesser "
                  "General Public License. A complete list of software is available at "
                  "https://www.renpy.org/doc/html/license.html.")
        elif name == "rn":
            entry("React Native, Copyright (c) Meta Platforms, Inc. and affiliates", "MIT",
                  [lic("react-native-0.64-LICENSE.txt", "ReactNative-LICENSE.txt")], "https://github.com/facebook/react-native")
        else:
            print(f"notices: unknown part {name}", file=sys.stderr)
    with open(os.path.join(out, "THIRD-PARTY-NOTICES.txt"), "w") as f:
        f.write("\n".join(lines))
    print(f"licences: notices for {len(parts)} parts in the app ({os.path.basename(out.rstrip('/'))}/THIRD-PARTY-NOTICES.txt)")


main()
