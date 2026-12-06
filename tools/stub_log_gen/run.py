#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Build and run StubLogInstrumenter on a jar.

Usage: run.py --outdir DIR --input IN.jar --output OUT.jar
              [--asm JAR] [--asm-tree JAR] [--vendored-deps DIR]

ASM comes from the given jars, else from DIR (the jars jni_upcall_gen
downloaded with -Ddownload_tool_deps=true), else from xmvn5-resolve.
"""
import argparse
import glob
import os
import subprocess
import sys


def asm_classpath(args):
    if args.asm and args.asm_tree:
        return [args.asm, args.asm_tree]
    if args.vendored_deps:
        jars = sorted(glob.glob(os.path.join(args.vendored_deps, "asm-*.jar")))
        if len(jars) >= 2:
            return jars
    p = subprocess.run(["xmvn5-resolve", "-rc", "org.ow2.asm:asm", "org.ow2.asm:asm-tree"],
                       capture_output=True, text=True)
    if p.returncode != 0 or not p.stdout.strip():
        sys.exit("stub_log_gen: ASM not found; pass --asm and --asm-tree\n" + p.stderr)
    return p.stdout.strip().split(":")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--outdir", required=True)
    parser.add_argument("--input", required=True)
    parser.add_argument("--output", required=True)
    parser.add_argument("--asm")
    parser.add_argument("--asm-tree")
    parser.add_argument("--vendored-deps")
    args = parser.parse_args()

    src = os.path.join(os.path.dirname(os.path.realpath(__file__)), "src", "StubLogInstrumenter.java")
    os.makedirs(args.outdir, exist_ok=True)
    classpath = ":".join(asm_classpath(args))
    subprocess.run(["javac", "-nowarn", "-d", args.outdir, "-cp", classpath, src], check=True)
    subprocess.run(["java", "-cp", classpath + ":" + args.outdir, "StubLogInstrumenter",
                    args.input, args.output], check=True)


if __name__ == "__main__":
    main()
