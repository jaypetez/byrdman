"""Diff the PARITY| outputs of several platforms against a reference.

usage: python diff.py REF_NAME=ref.txt OTHER=other.txt ...
Prints a per-set verdict and, for sets that differ, the first differing samples with both values.
"""
import struct
import sys
from collections import OrderedDict


def parse(path):
    h, c, s, extra = OrderedDict(), {}, {}, []
    with open(path, encoding="utf-8", errors="replace") as f:
        for line in f:
            line = line.rstrip("\n")
            i = line.find("PARITY|")
            if i < 0:
                continue
            parts = line[i:].split("|")
            kind = parts[1]
            if kind == "h":
                kv = dict(p.split("=", 1) for p in parts[3:])
                h[parts[2]] = kv
            elif kind == "c":
                c[parts[2]] = parts[3].split(",")
            elif kind == "s":
                s.setdefault(parts[2], OrderedDict())[int(parts[3])] = (parts[4], "|".join(parts[5:]))
            elif kind not in ("begin", "end"):
                extra.append("|".join(parts[1:]))
    return h, c, s, extra


def show(hexstr):
    try:
        if len(hexstr) == 16:
            return "%s (%r)" % (hexstr, struct.unpack(">d", bytes.fromhex(hexstr))[0])
        if len(hexstr) == 8:
            return "%s (%r)" % (hexstr, struct.unpack(">f", bytes.fromhex(hexstr))[0])
    except ValueError:
        pass
    return repr(hexstr)


def show_in(inp):
    return ", ".join(show(p) for p in inp.split(",")) if inp else "-"


def main():
    runs = []
    for a in sys.argv[1:]:
        name, path = a.split("=", 1)
        runs.append((name, parse(path)))
    ref_name, (rh, rc, rs, rextra) = runs[0]
    print("# Kotlin/Native vs JVM math parity\n")
    print("Reference: **%s** (%d sets)\n" % (ref_name, len(rh)))
    for name, (h, _, _, extra) in runs:
        print("- %s: %d sets%s" % (name, len(h), "" if "end" else ""))
        for e in extra:
            print("  - `%s`" % e[:400])
    print()
    summary = OrderedDict()
    details = []
    for set_name, rkv in rh.items():
        row = []
        for name, (h, c, s, _) in runs[1:]:
            kv = h.get(set_name)
            if kv is None:
                row.append("missing")
                continue
            if kv["canon"] == rkv["canon"]:
                row.append("same" if kv["raw"] == rkv["raw"] else "same (NaN payloads differ)")
                continue
            chunks = sum(1 for a, b in zip(rc.get(set_name, []), c.get(set_name, [])) if a != b)
            diffs = [
                (i, rs[set_name][i], s[set_name].get(i))
                for i in rs.get(set_name, {})
                if s.get(set_name, {}).get(i) != rs[set_name][i]
            ]
            nsamp = len(rs.get(set_name, {}))
            row.append("DIFFERS (%d/64 chunks, %d/%d samples)" % (chunks, len(diffs), nsamp))
            lines = ["### %s: %s vs %s (n=%s)" % (set_name, name, ref_name, rkv["n"])]
            for i, (rin, rout), other in diffs[:6]:
                oout = other[1] if other else "?"
                lines.append("- i=%d in=%s\n  - %s: %s\n  - %s: %s" % (i, show_in(rin), ref_name, show(rout), name, show(oout)))
            details.append("\n".join(lines))
        summary[set_name] = row
    print("| set | " + " | ".join(n for n, _ in runs[1:]) + " |")
    print("|---|" + "---|" * (len(runs) - 1))
    for k, row in summary.items():
        print("| %s | %s |" % (k, " | ".join(row)))
    print("\n## Differences\n")
    print("\n\n".join(details) if details else "none")
    # functions (set prefix before the last dot) that differ anywhere
    bad = OrderedDict()
    for k, row in summary.items():
        if any(r.startswith("DIFFERS") or r == "missing" for r in row):
            bad.setdefault(k.rsplit(".", 1)[0], []).append(k)
    print("\n## Verdict\n")
    print("Differ: " + (", ".join(bad) if bad else "nothing"))
    good = sorted({k.rsplit(".", 1)[0] for k in summary} - set(bad))
    print("\nBit-identical everywhere: " + ", ".join(good))


if __name__ == "__main__":
    main()
