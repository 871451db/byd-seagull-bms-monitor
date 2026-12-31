# Parse compact-dex (cdex001) embedded in boot-framework.vdex (Android 9)
# to dump BYDAutoFeatureIds / BYDAutoConstants static int fields -> values.
import struct, sys
import os as _os
_HERE = _os.path.dirname(_os.path.abspath(__file__))

VDEX = _os.path.join(_HERE, "..", "firmware", "boot-framework.vdex")
d = open(VDEX, "rb").read()

def u32(o): return struct.unpack_from("<I", d, o)[0]
def u16(o): return struct.unpack_from("<H", d, o)[0]

def uleb(o):
    r = 0; s = 0
    while True:
        x = d[o]; o += 1
        r |= (x & 0x7f) << s
        if not x & 0x80: break
        s += 7
    return r, o

def mutf8(o):
    n, o = uleb(o)
    e = d.index(b"\x00", o)
    return d[o:e].decode("utf-8", "replace"), e + 1

class Cdex:
    def __init__(self, p):
        self.p = p
        h = p + 0x20
        (self.file_size, self.header_size, self.endian, self.link_size, self.link_off,
         self.map_off, self.strings_size, self.strings_off, self.types_size, self.types_off,
         self.protos_size, self.protos_off, self.fields_size, self.fields_off,
         self.methods_size, self.methods_off, self.classes_size, self.classes_off,
         self.data_size, self.data_off, self.feature_flags) = struct.unpack_from("<21I", d, h)
        self.data_base = 0x3bd760
        self.str_cache = {}
        self.type_cache = {}

    def string(self, i):
        if i in self.str_cache: return self.str_cache[i]
        off = u32(self.p + self.strings_off + 4 * i)
        s, _ = mutf8(self.data_base + off)
        self.str_cache[i] = s
        return s

    def type(self, i):
        if i in self.type_cache: return self.type_cache[i]
        t = self.string(u32(self.p + self.types_off + 4 * i))
        self.type_cache[i] = t
        return t

    def field(self, i):
        o = self.p + self.fields_off + 8 * i
        c, t, n = u16(o), u16(o + 2), u32(o + 4)
        return self.type(c), self.type(t), self.string(n)

    def class_def(self, i):
        o = self.p + self.classes_off + 32 * i
        v = struct.unpack_from("<8I", d, o)
        return v  # class_idx, access, superclass_idx, interfaces_off, source_file_idx, annotations_off, class_data_off, static_values_off

def parse_encoded_value(o):
    hdr = d[o]; o += 1
    vt = hdr & 0x1f; arg = hdr >> 5
    if vt in (0x00, 0x02, 0x04, 0x06):
        n = arg + 1
        v = int.from_bytes(d[o:o + n], "little", signed=True); return v, o + n
    if vt == 0x03:
        n = arg + 1
        return int.from_bytes(d[o:o + n], "little", signed=False), o + n
    if vt == 0x10:
        return struct.unpack_from("<f", d, o)[0], o + 4
    if vt == 0x11:
        return struct.unpack_from("<d", d, o)[0], o + 8
    if vt in (0x17, 0x18, 0x19, 0x1a, 0x1b):
        idx, o = uleb(o); return ("ref", vt, idx), o
    if vt == 0x1e: return None, o
    if vt == 0x1f: return bool(arg), o
    if vt == 0x1c:
        n, o = uleb(o); arr = []
        for _ in range(n):
            v, o = parse_encoded_value(o); arr.append(v)
        return arr, o
    if vt == 0x1d:
        n, o = uleb(o); arr = []
        for _ in range(n):
            idx, o = uleb(o); v, o = parse_encoded_value(o); arr.append((idx, v))
        return arr, o
    raise ValueError("vt 0x%x at 0x%x" % (vt, o))

offs = []
i = 0
while True:
    i = d.find(b"cdex001\x00", i)
    if i < 0: break
    offs.append(i); i += 1

out = []
for k, p in enumerate(offs):
    cx = Cdex(p)
    out.append("=== cdex[%d] at 0x%x size=%d strings=%d@0x%x types=%d@0x%x fields=%d@0x%x classes=%d@0x%x data=%d@0x%x" % (
        k, p, cx.file_size, cx.strings_size, cx.strings_off, cx.types_size, cx.types_off,
        cx.fields_size, cx.fields_off, cx.classes_size, cx.classes_off, cx.data_size, cx.data_off))
    # sanity: dump first strings for cdex0
    try:
        sample = [cx.string(x) for x in range(min(5, cx.strings_size))]
        out.append("   sample strings: %r" % (sample,))
    except Exception as e:
        out.append("   string parse error: %r" % (e,))
        continue

    # find target classes
    targets = {}
    for ci in range(cx.classes_size):
        try:
            cd = cx.class_def(ci)
        except Exception:
            break
        tname = cx.type(cd[0])
        if "bydauto/BYDAutoFeatureIds" in tname or "bydauto/BYDAutoConstants" in tname:
            targets[tname] = (ci, cd)
    out.append("   targets: %s" % (list(targets.keys()),))

    for tname, (ci, cd) in targets.items():
        out.append("---- class %s class_def=%r" % (tname, cd))
        cdo = p + cd[6]
        if cd[6] == 0:
            out.append("   no class_data"); continue
        try:
            o = cdo
            sf, o = uleb(o); inf, o = uleb(o); dm, o = uleb(o); vm, o = uleb(o)
            out.append("   sf=%d inf=%d dm=%d vm=%d" % (sf, inf, dm, vm))
            static = []
            idx = 0
            for _ in range(sf):
                diff, o = uleb(o); idx += diff
                acc, o = uleb(o); static.append((idx, acc))
            idx = 0
            for _ in range(inf):
                diff, o = uleb(o); idx += diff
                acc, o = uleb(o)
            svals = []
            if cd[7]:
                o2 = p + cd[7]
                n, o2 = uleb(o2)
                for _ in range(n):
                    v, o2 = parse_encoded_value(o2); svals.append(v)
            out.append("   static_values_off=0x%x n=%d" % (cd[7], len(svals)))
            off = sf - len(svals)
            for j, (fidx, acc) in enumerate(static):
                f = cx.field(fidx)
                v = svals[j - off] if j >= off else "<default>"
                out.append("   %-45s = %s" % (f[2], v))
        except Exception as e:
            out.append("   ERROR parsing class_data: %r" % (e,))

txt = "\n".join(out)
open(_os.path.join(_HERE, "..", "out", "cdex_scan.out"), "w", encoding="utf-8").write(txt)
print(txt[:6000])
print("... total lines", len(out))
