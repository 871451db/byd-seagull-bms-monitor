# Recover CanFDFeatureIds / DaeaFeatureIds / BYDAutoFeatureIds constants by
# parsing <clinit> bytecode of compact-dex code items (vdex019 / cdex001).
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

p = 0x30  # cdex0 holds bydauto classes
v = struct.unpack_from("<21I", d, p + 0x20)
strings_size, strings_off, types_size, types_off, protos_size, protos_off, fields_size, fields_off, methods_size, methods_off, classes_size, classes_off = v[6:18]

_sc = {}
def string(i):
    if i not in _sc:
        _sc[i] = mutf8(DATA_BASE + u32(p + strings_off + 4 * i))
    return _sc[i]

_tc = {}
def typ(i):
    if i not in _tc:
        _tc[i] = string(u32(p + types_off + 4 * i))
    return _tc[i]

def field(i):
    o = p + fields_off + 8 * i
    return typ(u16(o)), typ(u16(o + 2)), string(u32(o + 4))

def method(i):
    o = p + methods_off + 8 * i
    return typ(u16(o)), typ(u16(o + 2)), string(u32(o + 4))  # class_idx(2) proto_idx(2) name_idx(4)

def class_def(i):
    return struct.unpack_from("<8I", d, p + classes_off + 32 * i)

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

def read_class(tname):
    for ci in range(classes_size):
        cd = class_def(ci)
        if typ(cd[0]) == tname:
            return cd
    return None

def parse_clinit(tname):
    cd = read_class(tname)
    o = DATA_BASE + cd[6]
    sf, o = uleb(o); inf, o = uleb(o); dm, o = uleb(o); vm, o = uleb(o)
    for _ in range(sf):
        _, o = uleb(o); _, o = uleb(o)
    for _ in range(inf):
        _, o = uleb(o); _, o = uleb(o)
    out = {}
    midx = 0
    for _ in range(dm):
        diff, o = uleb(o); midx += diff
        acc, o = uleb(o)
        code_off, o = uleb(o)
        cls, proto, mname = method(midx)
        if mname != "<clinit>":
            continue
        print("clinit", tname, "code_off", hex(code_off), "abs", hex(DATA_BASE + code_off))
        q = DATA_BASE + code_off
        fields_w = u16(q); cnt_flags = u16(q + 2)
        count = cnt_flags >> 5
        flags = cnt_flags & 0x1f
        if flags & 0x10:
            count += u16(q - 2); count += u16(q - 4) << 16
        print("  fields=0x%04x flags=0x%x insns=%d" % (fields_w, flags, count))
        insns = struct.unpack_from("<%dH" % count, d, q + 4)
        W = [1]*256
        for op_,w_ in {0x02:2,0x03:3,0x05:2,0x06:3,0x08:2,0x09:3,0x13:2,0x14:3,0x15:2,0x16:2,0x17:3,0x18:5,0x19:2,
                       0x1a:2,0x1b:3,0x1c:2,0x1f:2,0x20:2,0x22:2,0x23:2,0x24:3,0x25:3,0x26:3,0x29:2,0x2a:3,
                       0x2b:3,0x2c:3,0x2d:2,0x2e:2,0x2f:2,0x30:2,0x31:2,0x32:2,0x33:2,0x34:2,0x35:2,0x36:2,0x37:2,
                       0x38:2,0x39:2,0x3a:2,0x3b:2,0x3c:2,0x3d:2,0x6e:3,0x6f:3,0x70:3,0x71:3,0x72:3,
                       0x74:3,0x75:3,0x76:3,0x77:3,0x78:3,0xfa:4,0xfb:4,0xfc:3,0xfd:3,0xfe:2,0xff:2}.items():
            W[op_]=w_
        for rng in [(0x44,0x51),(0x52,0x5f),(0x60,0x6d),(0xd0,0xd7),(0xd8,0xe2)]:
            for op_ in range(rng[0],rng[1]+1): W[op_]=2
        regs = {}
        i = 0
        bad = 0
        while i < count:
            u = insns[i]; op = u & 0xff
            w = W[op]
            if op == 0x12:
                a = (u >> 8) & 0xf; b = (u >> 12) & 0xf
                if b >= 8: b -= 16
                regs[a] = b
            elif op == 0x13:
                a = (u >> 8) & 0xff
                regs[a] = struct.unpack("<h", struct.pack("<H", insns[i + 1]))[0]
            elif op == 0x14:
                a = (u >> 8) & 0xff
                regs[a] = struct.unpack("<i", struct.pack("<HH", insns[i + 1], insns[i + 2]))[0]
            elif op == 0x15:
                a = (u >> 8) & 0xff
                regs[a] = struct.unpack("<i", struct.pack("<HH", insns[i + 1], 0))[0]
            elif 0x67 <= op <= 0x6d:  # sput family
                a = (u >> 8) & 0xf; fidx = insns[i + 1]
                fn = field(fidx)[2]
                if a in regs:
                    out[fn] = regs[a]
            elif 0x60 <= op <= 0x66:  # sget family
                a = (u >> 8) & 0xf; regs.pop(a, None)
            elif op in (0x1a,0x1b,0x1c,0x22,0x23,0x1f,0x20,0xd0,0xd1,0xd2,0xd3,0xd4,0xd5,0xd6,0xd7,0xd8,0xd9,0xda,0xdb,0xdc,0xdd,0xde,0xdf,0xe0,0xe1,0xe2):
                pass
            i += w
        print("  parsed assignments", len(out), "stopped_at", i, "bad", bad)
    return out

res = {}
for tname in ["Landroid/hardware/bydauto/CanFDFeatureIds;", "Landroid/hardware/bydauto/DaeaFeatureIds;", "Landroid/hardware/bydauto/BYDAutoFeatureIds;"]:
    res[tname] = parse_clinit(tname)

# verify against known CANFD SOC value
soc = res["Landroid/hardware/bydauto/CanFDFeatureIds;"].get("STATISTIC_ELEC_PERCENTAGE")
print("CHECK STATISTIC_ELEC_PERCENTAGE CANFD =", soc, "(expected 1246777400)")
soc_soh = res["Landroid/hardware/bydauto/CanFDFeatureIds;"].get("STATISTIC_BATTERY_HEALTHY_INDEX")
print("CHECK STATISTIC_BATTERY_HEALTHY_INDEX CANFD =", soc_soh, "(expected 1145045032)")

# merge (later classes override)
merged = {}
for t in ["Landroid/hardware/bydauto/CanFDFeatureIds;", "Landroid/hardware/bydauto/DaeaFeatureIds;", "Landroid/hardware/bydauto/BYDAutoFeatureIds;"]:
    merged.update(res[t])

outp = _os.path.join(_HERE, "..", "out", "canfd_feature_ids.txt")
with open(outp, "w", encoding="utf-8") as f:
    for k in sorted(merged):
        f.write("%s = %d\n" % (k, merged[k]))
print("merged entries", len(merged), "written", outp)
