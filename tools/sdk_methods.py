# List declared methods (with proto) of selected android.hardware.bydauto classes from boot-framework.vdex
import struct, sys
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
        self._s = {}; self._t = {}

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

    def method(self, i):
        o = self.p + self.methods_off + 8 * i
        cls = u16(o); proto = u16(o + 2); name = u32(o + 4)
        return cls, proto, self.string(name)

    def proto_str(self, pi):
        o = self.p + self.protos_off + 12 * pi
        ret = self.type(u32(o + 4))
        poff = u32(o + 8)
        params = []
        if poff:
            q = DATA_BASE + poff
            n = u32(q)
            for j in range(n):
                params.append(self.type(u16(q + 4 + 2 * j)))
        return "(%s)%s" % (",".join(params), ret)

    def class_def(self, i):
        return struct.unpack_from("<8I", d, self.p + self.classes_off + 32 * i)

targets = sys.argv[1:] or ["AbsBYDAutoDevice", "statistic/BYDAutoStatisticDevice", "BYDAutoDeviceManager"]
dexs = []
i = 0
while True:
    i = d.find(b"cdex001\x00", i)
    if i < 0: break
    dexs.append(i); i += 1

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
        if "bydauto" not in tname: continue
        if not any(("Landroid/hardware/bydauto/" + t) in tname for t in targets): continue
        print("\n=== %s (cdex%d access=0x%x super=%s)" % (tname, k, cd[1], cx.type(cd[2]) if cd[2] < cx.types_size else cd[2]))
        cdo = cd[6]
        if cdo == 0: continue
        try:
            o = DATA_BASE + cdo
            sf, o = uleb(o); inf, o = uleb(o); dm, o = uleb(o); vm, o = uleb(o)
            idx = 0
            for _ in range(sf):
                diff, o = uleb(o); idx += diff; acc, o = uleb(o)
            idx = 0
            for _ in range(inf):
                diff, o = uleb(o); idx += diff; acc, o = uleb(o)
            idx = 0
            for _ in range(dm):
                diff, o = uleb(o); idx += diff; acc, o = uleb(o); code, o = uleb(o)
                cls, proto, name = cx.method(idx)
                print("  D acc=0x%04x %s %s" % (acc, name, cx.proto_str(proto)))
            idx = 0
            for _ in range(vm):
                diff, o = uleb(o); idx += diff; acc, o = uleb(o); code, o = uleb(o)
                cls, proto, name = cx.method(idx)
                print("  V acc=0x%04x %s %s" % (acc, name, cx.proto_str(proto)))
        except Exception as e:
            print("  ERR", e)
