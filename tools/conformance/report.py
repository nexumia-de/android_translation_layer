#!/usr/bin/env python3
"""Judge a run of the conformance tests from the instrumentation output.

Usage: python3 -I tools/conformance/report.py LOG KNOWN_FAILURES

Reads the "INSTRUMENTATION_STATUS" blocks of android.test.InstrumentationTestRunner
(the format of "am instrument -r"), prints every test that did not pass with
its message, and compares with KNOWN_FAILURES (lines of Class#method and the reason;
lines starting with # are comments). Exit status 1 if the run did not finish, a test fails that is not
listed, or a listed test passes (then remove it from the list).
"""
import sys


def main():
    known = set()
    with open(sys.argv[2]) as f:
        for line in f:
            if line.strip() and not line.startswith("#"):
                known.add(line.split()[0])
    results = {}
    stacks = {}
    block = {}
    finished = False
    key = None
    with open(sys.argv[1], errors="replace") as f:
        for line in f:
            line = line.rstrip("\n").replace("\0", "")  # ATL writes stray NUL bytes
            if line.startswith("INSTRUMENTATION_STATUS: "):
                key, _, text = line[len("INSTRUMENTATION_STATUS: "):].partition("=")
                block[key] = text
            elif line.startswith("INSTRUMENTATION_STATUS_CODE: "):
                code = int(line.split(": ")[1])
                if "class" in block and "test" in block and code != 1:  # 1 announces the start
                    name = block["class"].rsplit(".", 1)[-1] + "#" + block["test"]
                    results[name] = code
                    stacks[name] = block.get("stack", "")
                block = {}
                key = None
            elif line.startswith("INSTRUMENTATION_CODE: "):
                finished = True
            elif key == "stack" and not line.startswith(("INSTRUMENTATION_", "I/", "W/", "E/", "D/")):
                block["stack"] += "\n" + line  # the stack trace continues on the next lines

    failed = {name for name, code in results.items() if code != 0}
    bad = False
    for name in sorted(failed):
        print("%s %s\n    %s" % ("known failure:" if name in known else "FAIL:", name,
                                 "\n    ".join(stacks[name].split("\n")[:4])))
    for name in sorted(failed - known):
        bad = True
    for name in sorted(known - failed):
        if name in results:
            print("PASSES NOW, remove from the known failures: " + name)
        else:
            print("NOT RUN, remove from the known failures: " + name)
        bad = True
    if not finished or not results:
        print("the run did not finish (%d tests reported)" % len(results))
        bad = True
    print("%d tests, %d passed, %d known failures, %d new failures" %
          (len(results), len(results) - len(failed), len(failed & known), len(failed - known)))
    sys.exit(1 if bad else 0)


if __name__ == "__main__":
    main()
