#!/usr/bin/env python3
"""Read an EPW (Eaglercraft WASM package) file and list or extract its parts.

Usage:
  epw_tool.py info <file.epw or offline.html>
  epw_tool.py extract <file.epw or offline.html> <outDir>
"""
import base64
import json
import lzma
import os
import struct
import sys

MAGIC = b"EAG$WASM"
SLICE = struct.Struct("<II")
CSLICE = struct.Struct("<IIII")


class Reader:
    def __init__(self, data):
        self.d = data

    def u32(self, o):
        return struct.unpack_from("<I", self.d, o)[0]

    def slice(self, o):
        off, ln = SLICE.unpack_from(self.d, o)
        return off, ln

    def cslice(self, o):
        return CSLICE.unpack_from(self.d, o)


def parse(data):
    if data[:8] != MAGIC:
        raise ValueError("not an EPW file")
    r = Reader(data)
    h = {}
    h["fileLength"] = r.u32(8)
    h["fileCRC32"] = r.u32(12)
    h["versionMajor"] = struct.unpack_from("<H", data, 16)[0]
    h["versionMinor"] = struct.unpack_from("<H", data, 18)[0]
    h["clientVersionInt"] = r.u32(20)
    o = 24
    for name in ("clientPackageName", "clientOriginName", "clientOriginVersion",
                 "clientOriginVendor", "clientForkName", "clientForkVersion",
                 "clientForkVendor", "metadataSegment"):
        off, ln = r.slice(o)
        h[name] = data[off:off + ln].decode("utf-8", "replace")
        o += 8
    h["creationTime"] = struct.unpack_from("<Q", data, o)[0]
    o += 8
    h["numEPKs"] = r.u32(o)
    o += 4
    for name in ("splashImageData", "splashImageMIME", "pressAnyKeyImageData",
                 "pressAnyKeyImageMIME", "crashImageData", "crashImageMIME",
                 "faviconImageData", "faviconImageMIME"):
        off, ln = r.slice(o)
        h[name] = (off, ln)
        o += 8
    for name in ("loaderJSData",):
        off, ln = r.slice(o)
        h[name] = (off, ln)
        o += 8 + 8
    for name in ("loaderWASMData",):
        off, ln = r.slice(o)
        h[name] = (off, ln)
        o += 8 + 8
    for name in ("JSPIUnavailableData", "eagruntimeJSData", "classesWASMData",
                 "classesDeobfTEADBGData", "classesDeobfWASMData"):
        h[name] = r.cslice(o)
        o += 16
    epks = []
    for _ in range(h["numEPKs"]):
        fp = r.slice(o)
        lp = r.slice(o + 8)
        fd = r.cslice(o + 16)
        epks.append({"filePath": data[fp[0]:fp[0] + fp[1]].decode("utf-8", "replace"),
                     "loadPath": data[lp[0]:lp[0] + lp[1]].decode("utf-8", "replace"),
                     "data": fd})
        o += 32
    h["epks"] = epks
    h["headerEnd"] = o
    return h


def decompress(data):
    return lzma.decompress(data, format=lzma.FORMAT_XZ)


def payload_from_html(html):
    """Pull the EPW bytes out of an offline-download HTML file."""
    marker = b'assetsURI = "data:application/octet-stream;base64,'
    for line in html.split(b"\n"):
        if marker in line:
            b64 = line.split(marker, 1)[1].rstrip().rstrip(b'"').rstrip(b";")
            return base64.b64decode(b64)
    raise SystemExit("no EPW payload found in that HTML file")


def main():
    cmd = sys.argv[1]
    data = open(sys.argv[2], "rb").read()
    if data.lstrip()[:15].lower().startswith((b"<!doctype", b"<html")):
        data = payload_from_html(data)
    h = parse(data)
    if cmd == "info":
        out = {k: v for k, v in h.items() if k not in ("epks",)}
        print(json.dumps(out, indent=1, default=str))
        for e in h["epks"]:
            print("EPK", e["filePath"], "->", e["loadPath"], e["data"])
        return
    if cmd == "extract":
        out = sys.argv[3]
        os.makedirs(out, exist_ok=True)
        def w(name, off, ln):
            open(os.path.join(out, name), "wb").write(data[off:off + ln])
        def wc(name, c):
            off, clen, dlen, _ = c
            blob = data[off:off + clen]
            open(os.path.join(out, name + ".xz"), "wb").write(blob)
            raw = decompress(blob)
            assert len(raw) == dlen, (name, len(raw), dlen)
            open(os.path.join(out, name), "wb").write(raw)
            print(f"{name}: {dlen} bytes (xz {clen})")
        w("splash.png", *h["splashImageData"]); w("splash.mime", *h["splashImageMIME"])
        w("pressAnyKey.png", *h["pressAnyKeyImageData"]); w("pressAnyKey.mime", *h["pressAnyKeyImageMIME"])
        w("crashImage.png", *h["crashImageData"]); w("crashImage.mime", *h["crashImageMIME"])
        w("favicon.png", *h["faviconImageData"]); w("favicon.mime", *h["faviconImageMIME"])
        w("loader.js", *h["loaderJSData"]); w("loader.wasm", *h["loaderWASMData"])
        wc("enableJSPIScreen.html", h["JSPIUnavailableData"])
        wc("eagruntime.js", h["eagruntimeJSData"])
        wc("classes.wasm", h["classesWASMData"])
        wc("classes.wasm.teadbg", h["classesDeobfTEADBGData"])
        wc("classes.wasm-deobfuscator.wasm", h["classesDeobfWASMData"])
        for i, e in enumerate(h["epks"]):
            wc(f"epk_{i}_" + os.path.basename(e["filePath"]), e["data"])
        json.dump({k: v for k, v in h.items() if k != "epks"} | {"epks": [
            {"filePath": e["filePath"], "loadPath": e["loadPath"], "data": list(e["data"])} for e in h["epks"]]},
            open(os.path.join(out, "epw.json"), "w"), indent=1)
        return
    raise SystemExit("unknown command")


if __name__ == "__main__":
    main()
