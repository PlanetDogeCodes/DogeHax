#!/usr/bin/env python3
"""Pack an Eaglercraft WASM-GC client into an EPW file and a single-file HTML.

Usage: build_epw.py <componentsDir> <outHtml> --wasm <classes.wasm> --teadbg <classes.wasm.teadbg>
                    --template <template.html> [--eagruntime <eagruntime.js>] [--deobfuscator <deobf.wasm>]
                    [--version v3] [--fork-name DogeHax] [--fork-vendor DogeHax]

componentsDir holds the parts extracted from a reference EPW (loader.js, loader.wasm,
images, epk files, epw.json) plus whatever is overridden on the command line.
The template needs one line starting with
    window.eaglercraftXOpts.assetsURI = "data:application/octet-stream;base64,
and may use @DATE@ and @VERSION@.
"""
import argparse
import base64
import json
import lzma
import os
import struct
import sys
import time
import zlib

MAGIC = b"EAG$WASM"
HEADER_MIN = 384
XZ_FILTERS = [{"id": lzma.FILTER_LZMA2, "dict_size": 1 << 25, "preset": 9 | lzma.PRESET_EXTREME}]


def xz(data):
    return lzma.compress(data, format=lzma.FORMAT_XZ, check=lzma.CHECK_CRC32, filters=XZ_FILTERS)


class Builder:
    def __init__(self):
        self.chunks = []
        self.length = 0
        self.strings = {}

    def add(self, blob):
        off = self.length
        self.chunks.append(blob)
        self.length += len(blob)
        return off

    def intern(self, s):
        b = s.encode("utf-8")
        if b not in self.strings:
            self.strings[b] = self.add(b)
        return self.strings[b]

    def slice(self, s):
        off = self.intern(s)
        return (off, len(s.encode("utf-8")))

    def blob(self, data):
        return (self.add(data), len(data))

    def compressed(self, path):
        c = xz_reuse(path)
        return (self.add(c), len(c), unpacked_size(path), 0)


def read(path):
    with open(path, "rb") as f:
        return f.read()


def xz_reuse(path):
    """Reuse <path>.xz when it matches the file, else compress fresh.

    Big parts (the asset pack) ship as the .xz only; its own CRC32 keeps it honest.
    """
    side = path + ".xz"
    if not os.path.exists(path):
        if os.path.exists(side):
            return read(side)
        raise SystemExit("missing " + path)
    if os.path.exists(side):
        blob = read(side)
        try:
            if lzma.decompress(blob, format=lzma.FORMAT_XZ) == read(path):
                return blob
        except Exception:
            pass
    return xz(read(path))


def unpacked_size(path):
    if os.path.exists(path):
        return os.path.getsize(path)
    return len(lzma.decompress(read(path + ".xz"), format=lzma.FORMAT_XZ))


def build(comp, out_html, wasm, teadbg, eagruntime, deobfuscator, version, template, fork_name, fork_vendor):
    meta = json.load(open(os.path.join(comp, "epw.json")))
    b = Builder()
    header = bytearray(HEADER_MIN)
    b.chunks.append(header)
    b.length = HEADER_MIN

    def f(name):
        return os.path.join(comp, name)

    strings = {
        "clientPackageName": meta["clientPackageName"],
        "clientOriginName": meta["clientOriginName"],
        "clientOriginVersion": meta["clientOriginVersion"],
        "clientOriginVendor": meta["clientOriginVendor"],
        "clientForkName": fork_name,
        "clientForkVersion": version,
        "clientForkVendor": fork_vendor,
        "metadataSegment": "",
    }
    for k, v in strings.items():
        header[24 + 8 * list(strings).index(k): 32 + 8 * list(strings).index(k)] = struct.pack("<II", *b.slice(v))

    struct.pack_into("<Q", header, 88, int(time.time() * 1000))
    n = len(meta["epks"])
    struct.pack_into("<I", header, 96, n)

    images = [
        ("splashImageData", "splash.png", "splashImageMIME", "splash.mime"),
        ("pressAnyKeyImageData", "pressAnyKey.png", "pressAnyKeyImageMIME", "pressAnyKey.mime"),
        ("crashImageData", "crashImage.png", "crashImageMIME", "crashImage.mime"),
        ("faviconImageData", "favicon.png", "faviconImageMIME", "favicon.mime"),
    ]
    off = 100
    for data_key, data_file, mime_key, mime_file in images:
        struct.pack_into("<II", header, off, *b.blob(read(f(data_file))))
        struct.pack_into("<II", header, off + 8, *b.slice(read(f(mime_file)).decode().strip()))
        off += 16

    struct.pack_into("<II", header, 164, *b.blob(read(f("loader.js"))))
    struct.pack_into("<II", header, 180, *b.blob(read(f("loader.wasm"))))
    struct.pack_into("<IIII", header, 196, *b.compressed(f("enableJSPIScreen.html")))
    struct.pack_into("<IIII", header, 212, *b.compressed(eagruntime or f("eagruntime.js")))
    struct.pack_into("<IIII", header, 228, *b.compressed(wasm))
    struct.pack_into("<IIII", header, 244, *b.compressed(teadbg))
    struct.pack_into("<IIII", header, 260, *b.compressed(deobfuscator or f("classes.wasm-deobfuscator.wasm")))

    off = 276
    for i, epk in enumerate(meta["epks"]):
        path = os.path.join(comp, "epk_%d_%s" % (i, os.path.basename(epk["filePath"])))
        struct.pack_into("<II", header, off, *b.slice(epk["filePath"]))
        struct.pack_into("<II", header, off + 8, *b.slice(epk["loadPath"]))
        struct.pack_into("<IIII", header, off + 16, *b.compressed(path))
        off += 32

    header[0:8] = MAGIC
    struct.pack_into("<I", header, 8, b.length)
    struct.pack_into("<HH", header, 16, meta.get("versionMajor", 1), meta.get("versionMinor", 1))
    struct.pack_into("<I", header, 20, meta.get("clientVersionInt", 0))
    data = b"".join(b.chunks)
    crc = zlib.crc32(data[16:]) & 0xFFFFFFFF
    struct.pack_into("<I", header, 12, crc)
    data = b"".join(b.chunks)

    # sanity: parse it back the same way the loader does
    assert len(data) == struct.unpack_from("<I", data, 8)[0]
    assert zlib.crc32(data[16:]) & 0xFFFFFFFF == struct.unpack_from("<I", data, 12)[0]

    html = open(template, encoding="utf-8").read()
    today = time.strftime("%m/%d/%Y")
    html = html.replace("@DATE@", today).replace("@VERSION@", version)
    if "@DATE@" in html or "@VERSION@" in html:
        raise SystemExit("template placeholder left unfilled")
    lines = html.split("\n")
    payload_prefix = "\twindow.eaglercraftXOpts.assetsURI = \"data:application/octet-stream;base64,"
    replaced = 0
    for i, line in enumerate(lines):
        if line.startswith(payload_prefix):
            lines[i] = payload_prefix + base64.b64encode(data).decode() + "\";"
            replaced += 1
    if replaced != 1:
        raise SystemExit("template payload line not found (%d)" % replaced)
    html = "\n".join(lines)
    with open(out_html, "w", encoding="utf-8") as f_out:
        f_out.write(html)
    print("EPW %d bytes, HTML %d bytes -> %s" % (len(data), len(html), out_html))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("components")
    ap.add_argument("out_html")
    ap.add_argument("--wasm", required=True)
    ap.add_argument("--teadbg", required=True)
    ap.add_argument("--eagruntime")
    ap.add_argument("--deobfuscator")
    ap.add_argument("--version", default="v3")
    ap.add_argument("--template", required=True)
    ap.add_argument("--fork-name", default="DogeHax")
    ap.add_argument("--fork-vendor", default="DogeHax")
    a = ap.parse_args()
    build(a.components, a.out_html, a.wasm, a.teadbg, a.eagruntime, a.deobfuscator, a.version, a.template, a.fork_name, a.fork_vendor)


if __name__ == "__main__":
    main()
