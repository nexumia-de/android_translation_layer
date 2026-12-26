#!/usr/bin/env python3
"""Compile a plain AndroidManifest.xml to Android's binary XML, without aapt.

Usage: python3 -I tools/conformance/axml.py IN.xml OUT.xml

Enough for a manifest without resource references: string, integer and
boolean attributes of the android: namespace listed in ATTRS, and
attributes without a namespace (package). Anything else is an error.
"""
import struct
import sys
import xml.etree.ElementTree as ET

ANDROID = "http://schemas.android.com/apk/res/android"
STRING, INT, BOOL = 0x03, 0x10, 0x12
# name: (resource id, type), from Android's public attrs
ATTRS = {
    "label": (0x01010001, STRING),
    "name": (0x01010003, STRING),
    "hasCode": (0x0101000c, BOOL),
    "debuggable": (0x0101000f, BOOL),
    "targetPackage": (0x01010021, STRING),
    "minSdkVersion": (0x0101020c, INT),
    "versionCode": (0x0101021b, INT),
    "versionName": (0x0101021c, STRING),
    "targetSdkVersion": (0x01010270, INT),
    "appComponentFactory": (0x0101057a, STRING),
}
NONE = 0xFFFFFFFF


class Pool:
    """String pool; the names of android: attributes come first, in the order of the resource map."""

    def __init__(self, attr_names):
        self.strings = list(attr_names)
        self.index = {s: i for i, s in enumerate(self.strings)}
        self.attr_count = len(self.strings)

    def add(self, s):
        # an attribute name and an equal other string must not share an entry
        key = ("s", s)
        if key not in self.index:
            self.index[key] = len(self.strings)
            self.strings.append(s)
        return self.index[key]

    def attr(self, name):
        return self.index[name]

    def chunk(self):
        data = b""
        offsets = []
        for s in self.strings:
            offsets.append(len(data))
            units = s.encode("utf-16-le")
            data += struct.pack("<H", len(units) // 2) + units + b"\0\0"
        data += b"\0" * (-len(data) % 4)
        header = 28
        start = header + 4 * len(offsets)
        return struct.pack("<HHIIIIII", 0x0001, header, start + len(data), len(offsets), 0, 0, start, 0) + \
            struct.pack("<%dI" % len(offsets), *offsets) + data


def node(kind, line, body):
    return struct.pack("<HHIII", kind, 16, 16 + len(body), line, NONE) + body


def value(kind, text, pool):
    if kind == STRING:
        index = pool.add(text)
        return index, index
    if kind == INT:
        return NONE, int(text)
    if text not in ("true", "false"):
        sys.exit("axml: not a boolean: " + text)
    return NONE, NONE if text == "true" else 0


def element(el, pool, out, line):
    attrs = []
    for key, text in el.attrib.items():
        if key.startswith("{" + ANDROID + "}"):
            name = key.split("}")[1]
            if name not in ATTRS:
                sys.exit("axml: unknown attribute android:" + name)
            res, kind = ATTRS[name]
            raw, data = value(kind, text, pool)
            attrs.append((0, res, pool.add(ANDROID), pool.attr(name), raw, kind, data))
        elif key.startswith("{"):
            sys.exit("axml: unknown namespace in " + key)
        else:
            raw, data = value(STRING, text, pool)
            attrs.append((1, 0, NONE, pool.add(key), raw, STRING, data))
    # android: attributes by resource id, then the others, as aapt writes them
    attrs.sort(key=lambda a: a[:2])
    name = pool.add(el.tag)
    body = struct.pack("<IIHHHHHH", NONE, name, 20, 20, len(attrs), 0, 0, 0)
    for _, _, ns, attr_name, raw, kind, data in attrs:
        body += struct.pack("<IIIHBBI", ns, attr_name, raw, 8, 0, kind, data)
    out.append(node(0x0102, line, body))
    for child in el:
        element(child, pool, out, line + 1)
    out.append(node(0x0103, line, struct.pack("<II", NONE, name)))


def main():
    root = ET.parse(sys.argv[1]).getroot()
    used = {k.split("}")[1] for el in root.iter() for k in el.attrib if k.startswith("{" + ANDROID + "}")}
    names = sorted(used & set(ATTRS), key=lambda n: ATTRS[n][0])
    pool = Pool(names)
    prefix, uri = pool.add("android"), pool.add(ANDROID)
    nodes = [node(0x0100, 1, struct.pack("<II", prefix, uri))]
    element(root, pool, nodes, 1)
    nodes.append(node(0x0101, 1, struct.pack("<II", prefix, uri)))
    resource_map = struct.pack("<HHI", 0x0180, 8, 8 + 4 * len(names)) + \
        struct.pack("<%dI" % len(names), *[ATTRS[n][0] for n in names])
    body = pool.chunk() + resource_map + b"".join(nodes)
    with open(sys.argv[2], "wb") as f:
        f.write(struct.pack("<HHI", 0x0003, 8, 8 + len(body)) + body)


if __name__ == "__main__":
    main()
