import struct
import os as _os
_HERE = _os.path.dirname(_os.path.abspath(__file__))
VDEX = _os.path.join(_HERE, "..", "firmware", "boot-framework.vdex")
DATA_BASE = 0x3bd760
d = open(VDEX, 'rb').read()

def u16(o): return struct.unpack_from('<H', d, o)[0]
def u32(o): return struct.unpack_from('<I', d, o)[0]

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
    e = d.index(b'\x00', o)
    return d[o:e].decode('utf-8', 'replace')

class C:
    def __init__(self, p):
        v = struct.unpack_from('<21I', d, p + 0x20)
        (self.ss, self.so, self.ts, self.to, self.ps, self.po, self.fs, self.fo,
         self.ms, self.mo, self.cs, self.co) = v[6:18]
        self.p = p; self._s = {}; self._t = {}
    def s(self, i):
        if i not in self._s:
            self._s[i] = mutf8(DATA_BASE + u32(self.p + self.so + 4 * i))
        return self._s[i]
    def t(self, i):
        if i not in self._t:
            self._t[i] = self.s(u32(self.p + self.to + 4 * i))
        return self._t[i]
    def proto(self, pi):
        o = self.p + self.po + 12 * pi
        ret = self.t(u32(o + 4)); poff = u32(o + 8); ps = []
        if poff:
            q = DATA_BASE + poff; n = u32(q)
            ps = [self.t(u16(q + 4 + 2 * j)) for j in range(n)]
        return "(%s)%s" % (",".join(ps), ret)
    def method(self, i):
        o = self.p + self.mo + 8 * i
        return self.t(u16(o)), u16(o + 2), self.s(u32(o + 4))

i = 0; k = 0
while True:
    i = d.find(b'cdex001\x00', i)
    if i < 0: break
    c = C(i)
    for ci in range(c.cs):
        try:
            cd = struct.unpack_from('<8I', d, i + c.co + 32 * ci)
        except Exception:
            break
        if cd[0] >= c.ts: continue
        tn = c.t(cd[0])
        if 'AirConditioning' in tn or 'ElectricAir' in tn:
            print('\n===', tn, 'cdex', k)
            if cd[6]:
                try:
                    o = DATA_BASE + cd[6]
                    sf, o = uleb(o); inf, o = uleb(o); dm, o = uleb(o); vm, o = uleb(o)
                    for _ in range(sf + inf):
                        _, o = uleb(o); _, o = uleb(o)
                    for kind, cnt in (('D', dm), ('V', vm)):
                        mid = 0
                        for _ in range(cnt):
                            diff, o = uleb(o); mid += diff; acc, o = uleb(o); code, o = uleb(o)
                            cl, pidx, nm = c.method(mid)
                            print('  %s %s %s' % (kind, nm, c.proto(pidx)))
                except Exception as e:
                    print('  ERR', e)
    i += 1; k += 1
