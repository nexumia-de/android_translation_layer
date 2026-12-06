#!/usr/bin/env python3
"""Build the conformance test APK without the Android SDK.

Usage: build-apk.py --src DIR --manifest XML --classpath CP --bootclasspath CP
                    --work DIR --output APK [--d8 D8]

Compiles the tests with javac against ATL's own framework classes, turns
them into classes.dex with dx, compiles the manifest with axml.py and packs
both. With --d8 and the Android SDK's android.jar as boot class path (CI,
tools/conformance/run-android.sh) it needs no ATL build. With jarsigner and keytool the APK is signed with a key made for this
build directory (JAR signature, enough for adb install up to targetSdk 29).
"""
import argparse
import glob
import os
import shutil
import subprocess
import sys
import zipfile


def main():
    parser = argparse.ArgumentParser()
    for name in ("src", "manifest", "classpath", "bootclasspath", "work", "output"):
        parser.add_argument("--" + name, required=True)
    parser.add_argument("--d8", help="the Android SDK's d8, used instead of dx")
    args = parser.parse_args()
    here = os.path.dirname(os.path.realpath(__file__))
    classes = os.path.join(args.work, "classes")
    shutil.rmtree(args.work, ignore_errors=True)
    os.makedirs(classes)

    sources = sorted(glob.glob(os.path.join(args.src, "**", "*.java"), recursive=True))
    subprocess.run(["javac", "-nowarn", "-source", "1.8", "-target", "1.8", "-encoding", "UTF-8",
                    "-bootclasspath", args.bootclasspath, "-classpath", args.classpath,
                    "-d", classes] + sources, check=True)
    dex = os.path.join(args.work, "classes.dex")
    if args.d8:
        class_files = sorted(glob.glob(os.path.join(classes, "**", "*.class"), recursive=True))
        subprocess.run([args.d8, "--lib", args.bootclasspath.split(":")[0], "--min-api", "21",
                        "--output", args.work] + class_files, check=True)
    else:
        subprocess.run(["dx", "--dex", "--output=" + dex, classes], check=True)
    manifest = os.path.join(args.work, "AndroidManifest.xml")
    subprocess.run([sys.executable, "-I", os.path.join(here, "axml.py"), args.manifest, manifest], check=True)

    with zipfile.ZipFile(args.output, "w", zipfile.ZIP_DEFLATED) as apk:
        apk.write(manifest, "AndroidManifest.xml")
        apk.write(dex, "classes.dex")

    if shutil.which("jarsigner") and shutil.which("keytool"):
        keystore = os.path.join(args.work, "test.keystore")
        subprocess.run(["keytool", "-genkeypair", "-keystore", keystore, "-storepass", "android",
                        "-keypass", "android", "-alias", "test", "-keyalg", "RSA", "-keysize", "2048",
                        "-validity", "10000", "-dname", "CN=ATL conformance tests"],
                       check=True, capture_output=True)
        subprocess.run(["jarsigner", "-keystore", keystore, "-storepass", "android", "-keypass", "android",
                        "-sigalg", "SHA256withRSA", "-digestalg", "SHA-256", args.output, "test"],
                       check=True, capture_output=True)


if __name__ == "__main__":
    main()
