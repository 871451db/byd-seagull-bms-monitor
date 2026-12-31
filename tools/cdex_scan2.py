# Dump all android.hardware.bydauto.* classes from boot-framework.vdex (cdex001)
# with static field names and constant values.
import struct
import os as _os
_HERE = _os.path.dirname(_os.path.abspath(__file__))

VDEX = _os.path.join(_HERE, "..", "firmware", "boot-framework.vdex")
DATA_BASE = 0x3bd760
d = open(VDEX, "rb").read()

def u16(o): return struct.unpack_from("<H", d, o)[0]
def u32(o): return struct.unpack_from("<I", d, o)[0]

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
    return d[o:e].decode("utf-8", "replace")

class Cdex:
    def __init__(self, p):
        self.p = p
        v = struct.unpack_from("<21I", d, p + 0x20)
        (self.file_size, self.header_size, self.endian, self.link_size, self.link_off, self.map_off,
         self.strings_size, self.strings_off, self.types_size, self.types_off, self.protos_size, self.protos_off,
         self.fields_size, self.fields_off, self.methods_size, self.methods_off, self.classes_size,
         self.classes_off, self.data_size, self.data_off, self.feature_flags) = v
        self._s = {}; self._t = {}; self._f = {}

    def string(self, i):
        if i in self._s: return self._s[i]
        try:
            off = u32(self.p + self.strings_off + 4 * i)
            s = mutf8(DATA_BASE + off)
        except Exception:
            s = "<bad>"
        self._s[i] = s
        return s

    def type(self, i):
        if i in self._t: return self._t[i]
        try:
            t = self.string(u32(self.p + self.types_off + 4 * i))
        except Exception:
            t = "<badtype>"
        self._t[i] = t
        return t

    def field(self, i):
        if i in self._f: return self._f[i]
        o = self.p + self.fields_off + 8 * i
        f = (self.type(u16(o)), self.type(u16(o + 2)), self.string(u32(o + 4)))
        self._f[i] = f
        return f

    def class_def(self, i):
        return struct.unpack_from("<8I", d, self.p + self.classes_off + 32 * i)

def enc_val(o):
    hdr = d[o]; o += 1
    vt = hdr & 0x1f; arg = hdr >> 5
    if vt in (0x00, 0x02, 0x04, 0x06):
        n = arg + 1
        return int.from_bytes(d[o:o + n], "little", signed=True), o + n
    if vt == 0x03:
        return int.from_bytes(d[o:o + arg + 1], "little", signed=False), o + arg + 1
    if vt == 0x10: return struct.unpack_from("<f", d, o)[0], o + 4
    if vt == 0x11: return struct.unpack_from("<d", d, o)[0], o + 8
    if vt in (0x17, 0x18, 0x19, 0x1a, 0x1b):
        idx, o = uleb(o); return ("ref", vt, idx), o
    if vt == 0x1e: return None, o
    if vt == 0x1f: return bool(arg), o
    if vt == 0x1c:
        n, o = uleb(o); arr = []
        for _ in range(n):
            x, o = enc_val(o); arr.append(x)
        return arr, o
    if vt == 0x1d:
        n, o = uleb(o); arr = []
        for _ in range(n):
            idx, o = uleb(o); x, o = enc_val(o); arr.append((idx, x))
        return arr, o
    raise ValueError("vt 0x%x at 0x%x" % (vt, o))

lines = []
dexs = []
i = 0
while True:
    i = d.find(b"cdex001\x00", i)
    if i < 0: break
    dexs.append(i); i += 1

total_classes = 0
for k, p in enumerate(dexs):
    cx = Cdex(p)
    for ci in range(cx.classes_size):
        try:
            cd = cx.class_def(ci)
        except Exception:
            break
        cidx = cd[0]
        if cidx >= cx.types_size: continue
        tname = cx.type(cidx)
        if "bydauto" not in tname:
            continue
        total_classes += 1
        lines.append("\n=== %s (cdex%d class_idx=%d access=0x%x super=%s source=%s)" % (
            tname, k, cidx, cd[1], cx.type(cd[2]) if cd[2] < cx.types_size else cd[2], cx.string(cd[4]) if cd[4] != 0xffffffff else "?"))
        cdo = cd[6]; svo = cd[7]
        if cdo == 0:
            lines.append("  (no class_data)"); continue
        try:
            o = DATA_BASE + cdo
            sf, o = uleb(o); inf, o = uleb(o); dm, o = uleb(o); vm, o = uleb(o)
            static = []
            idx = 0
            for _ in range(sf):
                diff, o = uleb(o); idx += diff
                acc, o = uleb(o); static.append(idx)
            idx = 0
            for _ in range(inf):
                diff, o = uleb(o); idx += diff
                acc, o = uleb(o)
            svals = []
            if svo:
                o2 = DATA_BASE + svo
                # encoded_array starts with uleb size
                n, o2 = uleb(o2)
                for _ in range(n):
                    x, o2 = enc_val(o2); svals.append(x)
            off = len(static) - len(svals)
            if sf > 0 or svo:
                lines.append("  sf=%d inf=%d dm=%d vm=%d svals=%d" % (sf, inf, dm, vm, len(svals)))
                for j, fidx in enumerate(static):
                    f = cx.field(fidx)
                    val = svals[j - off] if j >= off else "<default>"
                    lines.append("  %-52s = %s" % (f[2], val))
        except Exception as e:
            lines.append("  ERROR class_data: %r" % (e,))

outp = _os.path.join(_HERE, "..", "out", "bydauto_constants.txt")
open(outp, "w", encoding="utf-8").write("\n".join(lines))
print("cdex count", len(dexs), "bydauto classes", total_classes, "lines", len(lines))
print("\n".join(lines[:60]))
