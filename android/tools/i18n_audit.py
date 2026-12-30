#!/usr/bin/env python3
"""Lists UI strings that have no Bangla translation in L.java.
Checks every L.t("...") / L.f("...") literal plus literals in label arrays that are translated through L.t(array[i])."""
import re, glob, sys, os
src = os.path.join(os.path.dirname(__file__), "..", "src/main/java/com/sojib/sinduk")
lit = r'"((?:[^"\\]|\\.)*)"'
Ljava = open(os.path.join(src, "L.java"), encoding="utf-8").read()
have = set(m.group(1) for m in re.finditer(r'b\(' + lit + r'\s*,', Ljava))
need = {}
for f in glob.glob(src + "/*.java"):
    if f.endswith("/L.java") or f.endswith("/IcData.java"): continue
    s = open(f, encoding="utf-8").read()
    for m in re.finditer(r'L\.[tf]\(\s*' + lit, s): need.setdefault(m.group(1), os.path.basename(f))
    # L.f("%d to move" ...) inside ternaries: L.f(cond ? "a" : "b", ...)
    for m in re.finditer(r'L\.[tf]\([^;"]*\?\s*' + lit + r'\s*:\s*' + lit, s):
        need.setdefault(m.group(1), os.path.basename(f)); need.setdefault(m.group(2), os.path.basename(f))
    for m in re.finditer(r'L\.t\([^)"]*\?\s*' + lit + r'\s*:\s*' + lit, s):
        need.setdefault(m.group(1), os.path.basename(f)); need.setdefault(m.group(2), os.path.basename(f))
    for arr in ["NAV_LABELS", "TYPES", "SIZE_LABEL", "LEVEL_SHORT", "LEVEL_LONG", "SPLIT_LABEL"]:
        m = re.search(arr + r'\s*=\s*\{([^}]*)\}', s)
        if m:
            for x in re.finditer(lit, m.group(1)): need.setdefault(x.group(1), os.path.basename(f) + ":" + arr)
    for m in re.finditer(r'\{(A_\w+|"\w+"), "[\w-]+", "\w+", ' + lit + r'\}', s): need.setdefault(m.group(2), os.path.basename(f))
    for m in re.finditer(r'\{"\w+", A_\w+, "[\w-]+", "\w+", ' + lit + r'\}', s): need.setdefault(m.group(1), os.path.basename(f))
    for m in re.finditer(r'\{"[\w-]+", ' + lit + r', "\w+"\}', s): need.setdefault(m.group(1), os.path.basename(f))
    for m in re.finditer(r'\{"Name", "Size", "Type", "Date"\}', s): [need.setdefault(k, "sort") for k in ["Name", "Size", "Type", "Date"]]
skip = {"", "OK"}
missing = sorted(k for k in need if k not in have and not re.fullmatch(r'[\W\d]*|[A-Z0-9.\- >]+', k) and k not in skip)
for k in missing: print("%-40s %s" % (need[k], k))
print(len(need), "strings,", len(missing), "missing", file=sys.stderr)
