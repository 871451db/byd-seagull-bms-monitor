# Disassemble selected methods from boot-framework.vdex compact dex blocks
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

W = [1] * 256
for op_, w_ in {0x02: 2, 0x03: 3, 0x05: 2, 0x06: 3, 0x08: 2, 0x09: 3, 0x13: 2, 0x14: 3, 0x15: 2, 0x16: 2, 0x17: 3,
                0x18: 5, 0x19: 2, 0x1a: 2, 0x1b: 3, 0x1c: 2, 0x1f: 2, 0x20: 2, 0x22: 2, 0x23: 2, 0x24: 3, 0x25: 3,
                0x26: 3, 0x29: 2, 0x2a: 3, 0x2b: 3, 0x2c: 3, 0x2d: 2, 0x2e: 2, 0x2f: 2, 0x30: 2, 0x31: 2, 0x32: 2,
                0x33: 2, 0x34: 2, 0x35: 2, 0x36: 2, 0x37: 2, 0x38: 2, 0x39: 2, 0x3a: 2, 0x3b: 2, 0x3c: 2, 0x3d: 2,
                0x6e: 3, 0x6f: 3, 0x70: 3, 0x71: 3, 0x72: 3, 0x74: 3, 0x75: 3, 0x76: 3, 0x77: 3, 0x78: 3,
                0xfa: 4, 0xfb: 4, 0xfc: 3, 0xfd: 3, 0xfe: 2, 0xff: 2}.items():
    W[op_] = w_
for a, b in [(0x44, 0x51), (0x52, 0x5f), (0x60, 0x6d), (0xd0, 0xd7), (0xd8, 0xe2)]:
    for op_ in range(a, b + 1): W[op_] = 2

class Cdex:
    def __init__(self, p):
        self.p = p
        v = struct.unpack_from("<21I", d, p + 0x20)
        (self.strings_size, self.strings_off, self.types_size, self.types_off, self.protos_size, self.protos_off,
         self.fields_size, self.fields_off, self.methods_size, self.methods_off, self.classes_size,
         self.classes_off) = v[6:18]
        self._s = {}; self._t = {}
    def string(self, i):
        if i not in self._s:
            try:
                self._s[i] = mutf8(DATA_BASE + u32(self.p + self.strings_off + 4 * i))
            except Exception:
                self._s[i] = "<bad>"
        return self._s[i]
    def type(self, i):
        if i not in self._t:
            try:
                self._t[i] = self.string(u32(self.p + self.types_off + 4 * i))
            except Exception:
                self._t[i] = "<badtype>"
        return self._t[i]
    def field(self, i):
        o = self.p + self.fields_off + 8 * i
        return self.type(u16(o)), self.type(u16(o + 2)), self.string(u32(o + 4))
    def method(self, i):
        o = self.p + self.methods_off + 8 * i
        return self.type(u16(o)), u16(o + 2), self.string(u32(o + 4))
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

def code_offset(cx, cd, want):
    o = DATA_BASE + cd[6]
    sf, o = uleb(o); inf, o = uleb(o); dm, o = uleb(o); vm, o = uleb(o)
    for _ in range(sf + inf):
        _, o = uleb(o); _, o = uleb(o)
    midx = 0
    for _ in range(dm):
        diff, o = uleb(o); midx += diff
        _, o = uleb(o); code, o = uleb(o)
        _, _, name = cx.method(midx)
        if name == want: return code, cx.method(midx)[1]
    midx = 0
    for _ in range(vm):
        diff, o = uleb(o); midx += diff
        _, o = uleb(o); code, o = uleb(o)
        _, _, name = cx.method(midx)
        if name == want: return code, cx.method(midx)[1]
    return None

targets = [("Landroid/hardware/bydauto/ac/BYDAutoAcDevice;", m) for m in [
    "getAcCompressorMode", "getAcCompressorManualSign", "getAcStartState", "getAcControlMode",
    "getAcWindLevel", "getAcWindMode", "getAcCycleMode", "getAcTemperatureControlMode",
    "getTemprature", "getAcSubBatteryTemperature", "getAcPtcPreheatSignal", "getAcMaxCoolingState",
    "getAcWarmState", "getAcVentilationState", "getAcOnlineState", "getAcType", "getAcWindModeNum"]]

p = 0
i = 0
while True:
    i = d.find(b"cdex001\x00", i)
    if i < 0: break
    cx = Cdex(i)
    for ci in range(cx.classes_size):
        try:
            cd = struct.unpack_from("<8I", d, i + cx.classes_off + 32 * ci)
        except Exception:
            break
        if cd[0] >= cx.types_size: continue
        tname = cx.type(cd[0])
        for tt, mn in targets:
            if tname != tt: continue
            res = code_offset(cx, cd, mn)
            if not res or res[0] == 0: continue
            code, pi = res
            print("\n### %s.%s %s" % (tname, mn, cx.proto_str(pi)))
            q = DATA_BASE + code
            cnt_flags = u16(q + 2); count = cnt_flags >> 5
            insns = struct.unpack_from("<%dH" % count, d, q + 4)
            k = 0
            while k < count:
                u = insns[k]; op = u & 0xff; w = W[op]
                desc = ""
                if op in (0x12, 0x13, 0x14, 0x15):
                    desc = "const"
                    if op == 0x12:
                        b = (u >> 12) & 0xf
                        if b >= 8: b -= 16
                        desc = "const/4 v%d, %d" % ((u >> 8) & 0xf, b)
                    elif op == 0x13:
                        desc = "const/16 v%d, %d" % ((u >> 8) & 0xff, struct.unpack("<h", struct.pack("<H", insns[k + 1]))[0])
                    else:
                        desc = "const v%d, %d" % ((u >> 8) & 0xff, struct.unpack("<i", struct.pack("<HH", insns[k + 1], insns[k + 2] if op == 0x14 else 0))[0])
                elif 0x60 <= op <= 0x6d:
                    fi = insns[k + 1]; desc = "%s %s" % ("sget" if op <= 0x66 else "sput", cx.field(fi))
                elif op in (0x52, 0x53, 0x54, 0x55, 0x56, 0x57, 0x58, 0x59, 0x5a, 0x5b, 0x5c, 0x5d, 0x5e, 0x5f):
                    fi = insns[k + 1]; desc = "iget/iput %s" % (cx.field(fi),)
                elif 0x6e <= op <= 0x78:
                    mi = insns[k + 1]; c, pr, nm = cx.method(mi); desc = "invoke %s->%s %s" % (c, nm, cx.proto_str(pr))
                elif op in (0x28, 0x29, 0x2a, 0x2b, 0x2c, 0x2d, 0x2e, 0x2f, 0x30, 0x31):
                    desc = "goto/if"
                elif op == 0x0e: desc = "return-void"
                elif op == 0x0f: desc = "return v%d" % ((u >> 8) & 0xff)
                elif op == 0x10: desc = "return-wide v%d" % ((u >> 8) & 0xff)
                elif op == 0x11: desc = "return-object v%d" % ((u >> 8) & 0xff)
                elif op == 0x1a: desc = "monitor"
                elif op == 0x1f: desc = "check-cast"
                elif op == 0x20: desc = "instance-of"
                elif op == 0x22: desc = "new-instance"
                elif op == 0x24: desc = "new-array"
                elif op == 0x27: desc = "throw"
                elif op == 0x31: desc = "cmp"
                print("  %04x: %02x %s" % (k, op, desc))
                k += w
    i += 1
