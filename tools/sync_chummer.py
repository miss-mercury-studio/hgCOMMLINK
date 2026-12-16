#!/usr/bin/env python3
"""Move the pinned Chummer commit forward, and say what that brings.

  python tools/sync_chummer.py status [--checkout ../chummer5a] [--ref REF]
      What changed in Chummer's data/ and lang/ between the pin (chummer-pin.txt) and REF (default: the checkout's HEAD),
      and a warning for anything newer than the engine is checked against: a Chummer version above the newest one in
      chummer-supported.txt, or test characters whose appversion is above it. Changes nothing.
  python tools/sync_chummer.py pin [--checkout ../chummer5a] [--ref REF]
      Writes REF's full commit id to chummer-pin.txt, then prints the next steps (the tests are not run here).

The engine's supported version is the highest "Chummer X.Y.Z" named in chummer-supported.txt. The Chummer version at a commit
is the AssemblyVersion in Chummer/Chummer.csproj. See docs/RELEASING.md, "Chummer's data".
"""
import argparse
import os
import re
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PIN = os.path.join(ROOT, "chummer-pin.txt")
SUPPORTED = os.path.join(ROOT, "chummer-supported.txt")
WATCHED = ("Chummer/data/", "Chummer/lang/")


def git(checkout, *args, binary=False):
    r = subprocess.run(["git", "-C", checkout, *args], capture_output=True, check=True)
    return r.stdout if binary else r.stdout.decode("utf-8", "replace")


def parse_version(text):
    m = re.search(r"(\d+)\.(\d+)\.(\d+)", text or "")
    return tuple(int(x) for x in m.groups()) if m else None


def supported_version(path=SUPPORTED):
    """The highest Chummer version named in chummer-supported.txt, as a tuple, or None."""
    best = None
    for line in open(path, encoding="utf-8"):
        line = line.strip()
        if line and not line.startswith("#"):
            v = parse_version(line.split("|")[1] if "|" in line else "")
            if v and (best is None or v > best):
                best = v
    return best


def chummer_version(checkout, ref):
    """AssemblyVersion of Chummer at a commit, as a tuple, or None."""
    try:
        csproj = git(checkout, "show", f"{ref}:Chummer/Chummer.csproj")
    except subprocess.CalledProcessError:
        return None
    m = re.search(r"<AssemblyVersion>([\d.]+)</AssemblyVersion>", csproj)
    return parse_version(m.group(1)) if m else None


def changed_files(checkout, old, new):
    """{path: status letter} for the watched folders between two commits."""
    out = git(checkout, "diff", "--name-status", old, new, "--", *WATCHED)
    return {line.split("\t")[-1]: line.split("\t")[0][0] for line in out.splitlines() if line.strip()}


def newer_characters(checkout, ref, limit):
    """Test characters at ref whose appversion is above limit: {path: version}."""
    found = {}
    names = git(checkout, "ls-tree", "-r", "--name-only", ref, "Chummer.Tests/TestFiles").splitlines()
    for n in names:
        if not n.endswith(".chum5"):
            continue
        head = git(checkout, "show", f"{ref}:{n}", binary=True)[:20000].decode("utf-8", "replace")
        m = re.search(r"<appversion>([^<]+)</appversion>", head)
        v = parse_version(m.group(1)) if m else None
        if v and v > limit:
            found[n] = m.group(1)
    return found


def fmt(v):
    return ".".join(map(str, v)) if v else "unknown"


def report(checkout, ref):
    """Returns (lines, warnings)."""
    pin = open(PIN).read().strip()
    new = git(checkout, "rev-parse", ref).strip()
    limit = supported_version()
    lines = [f"Pin:    {pin[:8]} (Chummer {fmt(chummer_version(checkout, pin))})",
             f"Target: {new[:8]} (Chummer {fmt(chummer_version(checkout, new))})",
             f"Engine is checked against Chummer up to {fmt(limit)} (chummer-supported.txt)"]
    warnings = []
    if pin == new:
        lines.append("The target is the pin; nothing to bring in.")
        return lines, warnings
    behind = git(checkout, "rev-list", "--count", f"{pin}..{new}").strip()
    if behind == "0":
        warnings.append("The target is older than the pin (it has no commits the pin lacks); the changes below run backwards.")
    else:
        lines.append(f"{behind} commits newer than the pin.")
    files = changed_files(checkout, pin, new)
    for status, label in (("A", "added"), ("D", "removed"), ("M", "changed")):
        names = sorted(p for p, s in files.items() if s == status)
        if names:
            lines.append(f"Data files {label} ({len(names)}): " + ", ".join(p.split("Chummer/", 1)[1] for p in names))
    if not files:
        lines.append("No data or lang files changed.")
    tv = chummer_version(checkout, new)
    if limit and tv and tv > limit:
        warnings.append(f"The target is Chummer {fmt(tv)}, newer than {fmt(limit)}, the newest the engine is checked against.")
    if limit:
        for path, v in sorted(newer_characters(checkout, new, limit).items()):
            warnings.append(f"Test character {os.path.basename(path)} is appversion {v}, newer than {fmt(limit)}.")
    return lines, warnings


def cmd_status(a):
    lines, warnings = report(os.path.abspath(a.checkout), a.ref)
    print("\n".join(lines))
    for w in warnings:
        print("WARNING: " + w)
    if not warnings:
        print("Nothing here is newer than the engine supports.")


def cmd_pin(a):
    checkout = os.path.abspath(a.checkout)
    lines, warnings = report(checkout, a.ref)
    new = git(checkout, "rev-parse", a.ref).strip()
    print("\n".join(lines))
    for w in warnings:
        print("WARNING: " + w)
    with open(PIN, "w", newline="\n") as f:
        f.write(new + "\n")
    print(f"\nchummer-pin.txt is now {new}. Next:\n"
          f"  1. git -C {checkout} checkout {new[:8]}\n"
          "  2. ./gradlew :core:test -Pchummer.src=<checkout>, and fix or explain any failure\n"
          "  3. python tools/data_sets.py fingerprint <checkout>/Chummer, then update the 'pin' line in chummer-supported.txt\n"
          "  4. python tools/data_sets.py gate")


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = p.add_subparsers(dest="cmd", required=True)
    for name, fn in (("status", cmd_status), ("pin", cmd_pin)):
        s = sub.add_parser(name)
        s.add_argument("--checkout", default=os.path.join(ROOT, "..", "chummer5a"))
        s.add_argument("--ref", default="HEAD")
        s.set_defaults(fn=fn)
    a = p.parse_args()
    try:
        a.fn(a)
    except subprocess.CalledProcessError as e:
        sys.exit(f"git failed: {e.stderr.decode('utf-8', 'replace').strip() if e.stderr else e}")


if __name__ == "__main__":
    main()
