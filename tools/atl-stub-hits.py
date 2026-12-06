#!/usr/bin/env python3
"""Print the stubs a run reached, from the log of an app run with ATL_STUB_LOG=1.

Usage: python3 -I tools/atl-stub-hits.py [--names] APP_LOG

One line per stub, sorted: the method, its number of calls so far ("?" if the run
ended before the first count, printed every ten seconds), and the first stack frame outside
the framework, or "-" if there is none in the six logged frames, so ATL
called it itself. --names prints the method names only, to compare two runs
with comm or diff. See docs/app-bring-up.md.
"""
import re
import sys

FRAMEWORK = re.compile(r"(android\.(?!support\.|arch\.)|java\.|javax\.|dalvik\.|sun\.|libcore\.|com\.android\.)")


def main():
    args = [a for a in sys.argv[1:] if a != "--names"]
    hits = {}
    counts = {}
    name = None
    with open(args[0], errors="replace") as f:
        for line in f:
            if line.startswith("ATL-STUB "):
                name = line.split()[1]
                hits.setdefault(name, "-")
            elif line.startswith("ATL-STUB-COUNT "):
                count, _, counted = line[len("ATL-STUB-COUNT "):].rstrip("\n").partition("\t")
                counts[counted] = count
                hits.setdefault(counted, "-")
                name = None
            elif line.startswith("    at ") and name:
                frame = line[7:].split("(")[0]
                if hits[name] == "-" and not FRAMEWORK.match(frame):
                    hits[name] = frame
            else:
                name = None
    for name in sorted(hits):
        if "--names" in sys.argv:
            print(name)
        else:
            print("%s\t%s\t%s" % (name, counts.get(name, "?"), hits[name]))


if __name__ == "__main__":
    main()
