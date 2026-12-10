"""Builds androidApp/src/main/assets/licences.txt: the hand-written head, the open-source parts Google's
libraries say they include (from each AAR's third_party_licenses.json/.txt), and Apache-2.0 once.

An entry is only named (not reproduced) when its text is the Apache License 2.0 alone: the
standard text (about 9-11.4 KB, "TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION"),
at most a short copyright notice or title before it, and no other licence anywhere in it. Every other
entry (the Android SDK License, and notices such as Kotlin's or J2ObjC's that add other licences
to Apache's) is reproduced in full, each distinct text once. LicencesTest.apacheOnly is the same rule.

Run after the release build has resolved its dependencies (so the AARs are in the Gradle cache),
from the repo root: python -I scripts/licences/gen_licences.py androidApp/src/main/assets/licences.txt
Update the versions in `mods` to the ones the release build resolves first (research/LICENCES.md)."""
import json, os, re, zipfile, glob, sys

out = sys.argv[1]
cache = os.path.expanduser("~/.gradle/caches/modules-2/files-2.1")
mods = [
    ("Google Play Billing Library", "com.android.billingclient/billing/8.3.0"),
    ("Google Play services base", "com.google.android.gms/play-services-base/18.5.0"),
    ("Google Play services basement", "com.google.android.gms/play-services-basement/18.9.0"),
    ("Google Play services location", "com.google.android.gms/play-services-location/19.0.0"),
    ("Google Play services places placereport", "com.google.android.gms/play-services-places-placereport/17.0.0"),
    ("Google Play services tasks", "com.google.android.gms/play-services-tasks/18.2.0"),
]

APACHE_HEAD = "Apache License Version 2.0, January 2004"
APACHE_TERMS = "TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION"
APACHE_MAX = 11500
OTHER_LICENCES = [
    "Redistribution and use", "Permission is hereby granted", "GNU", "Mozilla", "Eclipse",
    "BSD", "MIT License", "provided 'as-is'", "Permission to use, copy, modify",
]


def norm(t):
    return re.sub(r"\s+", " ", t).strip()


def apache_only(t):
    n = norm(t)
    k = n.find(APACHE_HEAD)
    return (len(t) <= APACHE_MAX and 0 <= k <= 1000 and APACHE_TERMS in n
            and not any(m in n for m in OTHER_LICENCES))


def kind(t):
    if apache_only(t):
        return "Apache License 2.0"
    if "ANDROID SOFTWARE DEVELOPMENT KIT" in t[:200]:
        return "Android Software Development Kit License"
    if APACHE_HEAD in norm(t)[:300]:
        return "Apache License 2.0 and the other licences in its notice"
    if "Redistribution and use in source and binary forms" in t:
        return "BSD-style licence"
    if "Permission is hereby granted, free of charge" in t:
        return "MIT licence"
    if "This software is provided 'as-is'" in t:
        return "zlib licence"
    return "its own licence"


def clean(t):
    # Some notices hold Windows-1252 quotes that aren't UTF-8: plain quotes, which the page can draw.
    t = t.replace("�", '"')
    lines =[l.rstrip() for l in t.replace("\r\n", "\n").replace("\t", "    ").split("\n")]
    while lines and not lines[0].strip():
        lines.pop(0)
    while lines and not lines[-1].strip():
        lines.pop()
    return "\n".join(lines)


comps = {}  # name -> [(kind, text, label)]
apache = None
for label, m in mods:
    aar = glob.glob(os.path.join(cache, m, "*", "*.aar"))[0]
    z = zipfile.ZipFile(aar)
    idx = json.loads(z.read("third_party_licenses.json"))
    raw = z.read("third_party_licenses.txt")
    for name, pos in idx.items():
        t = clean(raw[pos["start"]:pos["start"] + pos["length"]].decode("utf-8", "replace"))
        k = kind(t)
        if k == "Apache License 2.0" and t.lstrip().startswith("Apache License") and len(t) < 12000 and apache is None:
            apache = t
        comps.setdefault(name, []).append((k, t, label))

# The hand-written head (the libraries Byrdman ships, art and sound) is kept: edit it in the asset.
parts = [open(out, encoding="utf-8").read().split("\n== OPEN-SOURCE PARTS INSIDE")[0].rstrip()]
parts.append("")
parts.append("== OPEN-SOURCE PARTS INSIDE GOOGLE'S LIBRARIES ==")
parts.append("")
parts.append("The Google Play Billing Library and Google Play services say they include these open-source parts. "
             "A part whose notice is the Apache License 2.0 alone is only named here (that licence is given in full once, at the end). "
             "Every other notice follows in full, including the Android SDK License and notices that add other licences to Apache's. "
             # #270: what of Kotlin and J2ObjC ships (Kotlin's license/README.md; the release runtime classpath).
             "The Kotlin and J2ObjC notices are given in full as Google ships them. "
             "Of Kotlin, only the Kotlin standard library is in this game: it is under the Apache License 2.0, "
             "with some code under the 3-clause BSD licence (ThreeTen-BP, in kotlin.time) and the Boost Software License 1.0 (MathJVM.kt), "
             "whose notices are on this page (ThreeTen-BP's in the standard library's entry above, Boost's in Kotlin's notice below). "
             "No J2ObjC code is in this game.")
printed = {}  # text -> the first part it was printed under
for name in sorted(comps, key=str.lower):
    kinds = []
    for k, t, label in comps[name]:
        if k not in kinds:
            kinds.append(k)
    parts.append("")
    parts.append(f"{name}: {', '.join(kinds)}.")
    for k, t, label in comps[name]:
        if k == "Apache License 2.0":
            continue
        if t in printed:
            if printed[t] != name:
                parts.append(f"(The same notice as {printed[t]}'s, above.)")
            continue
        printed[t] = name
        parts.append(t)

parts.append("")
parts.append("== APACHE LICENSE 2.0 ==")
parts.append("")
parts.append(apache)
text = "\n".join(parts).rstrip() + "\n"
with open(out, "w", encoding="utf-8", newline="\n") as f:
    f.write(text)
print("chars", len(text), "lines", text.count("\n"), "components", len(comps), "printed", len(printed))
