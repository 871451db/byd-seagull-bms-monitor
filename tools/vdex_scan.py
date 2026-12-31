# Scan an Android boot vdex for BYD BYDAutoFeatureIds / BYDAutoConstants classes
# and dump their static int fields with values (read-only analysis).
import struct, sys, io
import os as _os
_HERE = _os.path.dirname(_os.path.abspath(__file__))

VDEX = _os.path.join(_HERE, "..", "firmware", "boot-framework.vdex")
data = open(VDEX, "rb").read()
print("vdex size", len(data), "magic", data[:8])

def uleb(b, o):
    r = 0; s = 0
    while True:
        x = b[o]; o += 1
        r |= (x & 0x7f) << s
        if not x & 0x80: break
        s += 7
    return r, o

def read_mutf8(b, o):
    n, o = uleb(b, o)
    e = b.index(b"\x00", o)
    raw = b[o:e]
    # decode MUTF-8 loosely as utf-8
    try:
        s = raw.decode("utf-8", "replace")
    except Exception:
        s = raw.decode("latin-1", "replace")
    return s, e + 1

class Dex:
    def __init__(self, buf, off):
        self.b = buf; self.base = off
        self.strings_size, self.strings_off = struct.unpack_from("<II", buf, off + 0x38)
        self.types_size, self.types_off = struct.unpack_from("<II", buf, off + 0x40)
        self.fields_size, self.fields_off = struct.unpack_from("<II", buf, off + 0x50)
        self.methods_size, self.methods_off = struct.unpack_from("<II", buf, off + 0x58)
        self.classes_size, self.classes_off = struct.unpack_from("<II", buf, off + 0x60)
        self._strings = {}
        self._types = {}
        self._fields = {}

    def string(self, idx):
        if idx in self._strings: return self._strings[idx]
        p = struct.unpack_from("<I", self.b, self.base + self.strings_off + 4 * idx)[0]
        s, _ = read_mutf8(self.b, self.base + p)
        self._strings[idx] = s
        return s

    def type(self, idx):
        if idx in self._types: return self._types[idx]
        sid = struct.unpack_from("<I", self.b, self.base + self.types_off + 4 * idx)[0]
        t = self.string(sid); self._types[idx] = t
        return t

    def field(self, idx):
        if idx in self._fields: return self._fields[idx]
        c, t, n = struct.unpack_from("<HHI", self.b, self.base + self.fields_off + 8 * idx)
        f = (self.type(c), self.type(t), self.string(n)); self._fields[idx] = f
        return f

    def class_def(self, i):
        o = self.base + self.classes_off + 32 * i
        return struct.unpack_from("<IIIIIIII", self.b, o)

dex_offs = []
pos = 0
while True:
    pos = data.find(b"dex\n03", pos)
    if pos < 0: break
    dex_offs.append(pos); pos += 1
print("dex magic positions:", dex_offs[:10], "count", len(dex_offs))

def parse_encoded_value(b, o):
    hdr = b[o]; o += 1
    vtype = hdr & 0x1f; arg = hdr >> 5
    if vtype in (0x04, 0x02, 0x03, 0x00, 0x06):
        n = arg + 1
        raw = b[o:o+n]; o += n
        v = int.from_bytes(raw, "little", signed=(vtype != 0x03))
        if vtype == 0x03:  # char unsigned, sign bit handling
            v = int.from_bytes(raw, "little", signed=False)
        return v, o
    if vtype == 0x10:
        raw = b[o:o+4]; o += 4
        return struct.unpack("<f", raw)[0], o
    if vtype == 0x11:
        raw = b[o:o+8]; o += 8
        return struct.unpack("<d", raw)[0], o
    if vtype == 0x17:
        idx, o = uleb(b, o); return ("str", idx), o
    if vtype in (0x18,):
        idx, o = uleb(b, o); return ("type", idx), o
    if vtype == 0x19:
        idx, o = uleb(b, o); return ("field", idx), o
    if vtype == 0x1a:
        idx, o = uleb(b, o); return ("method", idx), o
    if vtype == 0x1b:
        idx, o = uleb(b, o); return ("enum", idx), o
    if vtype == 0x1e:
        return None, o
    if vtype == 0x1f:
        return bool(arg), o
    if vtype == 0x1c:
        n, o = uleb(b, o)
        arr = []
        for _ in range(n):
            v, o = parse_encoded_value(b, o); arr.append(v)
        return arr, o
    raise ValueError("unhandled encoded value type 0x%x at 0x%x" % (vtype, o))

def dump_class(dex, cidx, target_log):
    c = dex.class_def(cidx)
    cls_t = dex.type(c[0])
    if "bydauto" not in cls_t.lower():
        return False
    class_data_off = c[6]; static_values_off = c[7]
    if class_data_off == 0:
        return False
    o = dex.base + class_data_off
    sf, o = uleb(dex.b, o)
    inf, o = uleb(dex.b, o)
    dm, o = uleb(dex.b, o)
    vm, o = uleb(dex.b, o)
    static_fields = []
    idx = 0
    for _ in range(sf):
        d, o = uleb(dex.b, o)
        idx += d
        acc, o = uleb(dex.b, o)
        static_fields.append((idx, acc))
    # instance fields skip
    idx = 0
    for _ in range(inf):
        d, o = uleb(dex.b, o); idx += d
        _, o = uleb(dex.b, o)
    static_values = []
    if static_values_off:
        o2 = dex.base + static_values_off
        n, o2 = uleb(dex.b, o2)
        for _ in range(n):
            v, o2 = parse_encoded_value(dex.b, o2)
            static_values.append(v)
    target_log.write("=== CLASS %s  static_fields=%d static_values=%d\n" % (cls_t, sf, len(static_values)))
    # values align to the LAST len(static_values) static fields
    offset = sf - len(static_values)
    for i, (fidx, acc) in enumerate(static_fields):
        f = dex.field(fidx)
        val = static_values[i - offset] if i >= offset else "<default>"
        target_log.write("  %-16s %-28s = %s\n" % (f[1], f[2], val))
    return True

out = io.open(_os.path.join(_HERE, "..", "out", "bydauto_constants.txt"), "w", encoding="utf-8")
found = 0
for off in dex_offs:
    try:
        d = Dex(data, off)
        for i in range(d.classes_size):
            try:
                if dump_class(d, i, out):
                    found += 1
            except Exception as e:
                pass
    except Exception as e:
        print("dex at", off, "error", e)
out.close()
print("bydauto classes found:", found)
