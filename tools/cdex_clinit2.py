# Full constant resolution across CanFeatureIds -> CanFDFeatureIds -> DaeaFeatureIds -> BYDAutoFeatureIds,
# propagating values through sget/sput in each class's <clinit>.
import struct, re
import os as _os
_HERE = _os.path.dirname(_os.path.abspath(__file__))

VDEX = _os.path.join(_HERE, "..", "firmware", "boot-framework.vdex")
DATA_BASE = 0x3bd760
d = open(VDEX, "rb").read()
p = 0x30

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

v = struct.unpack_from("<21I", d, p + 0x20)
strings_size, strings_off, types_size, types_off, protos_size, protos_off, fields_size, fields_off, methods_size, methods_off, classes_size, classes_off = v[6:18]

_s = {}
def string(i):
    if i not in _s:
        e = DATA_BASE + u32(p + strings_off + 4 * i)
        n, o = uleb(e)
        _s[i] = d[o:d.index(b"\x00", o)].decode("utf-8", "replace")
    return _s[i]

_t = {}
def typ(i):
    if i not in _t: _t[i] = string(u32(p + types_off + 4 * i))
    return _t[i]

def field(i):
    o = p + fields_off + 8 * i
    return typ(u16(o)), typ(u16(o + 2)), string(u32(o + 4))

def method(i):
    o = p + methods_off + 8 * i
    return typ(u16(o)), typ(u16(o + 2)), string(u32(o + 4))

def class_def_by_name(name):
    for ci in range(classes_size):
        cd = struct.unpack_from("<8I", d, p + classes_off + 32 * ci)
        if typ(cd[0]) == name: return cd
    return None

def enc_val(o):
    hdr = d[o]; o += 1
    vt = hdr & 0x1f; arg = hdr >> 5
    if vt in (0x00, 0x02, 0x04, 0x06):
        n = arg + 1; return int.from_bytes(d[o:o + n], "little", signed=True), o + n
    if vt == 0x03: return int.from_bytes(d[o:o + arg + 1], "little", signed=False), o + arg + 1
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

global_vals = {}   # field name -> int

def load_static_values(tname):
    cd = class_def_by_name(tname)
    o = DATA_BASE + cd[6]
    sf, o = uleb(o); inf, o = uleb(o); dm, o = uleb(o); vm, o = uleb(o)
    statics = []; idx = 0
    for _ in range(sf):
        diff, o = uleb(o); idx += diff
        _, o = uleb(o); statics.append(field(idx)[2])
    for _ in range(inf):
        _, o = uleb(o); _, o = uleb(o)
    svals = []
    if cd[7]:
        o2 = DATA_BASE + cd[7]; n, o2 = uleb(o2)
        for _ in range(n):
            x, o2 = enc_val(o2); svals.append(x)
    off = len(statics) - len(svals)
    for j in range(off, len(statics)):
        global_vals[statics[j]] = svals[j - off]

def run_clinit(tname, verbose=False):
    cd = class_def_by_name(tname)
    o = DATA_BASE + cd[6]
    sf, o = uleb(o); inf, o = uleb(o); dm, o = uleb(o); vm, o = uleb(o)
    for _ in range(sf + inf):
        _, o = uleb(o); _, o = uleb(o)
    midx = 0; assigned = {}
    for _ in range(dm):
        diff, o = uleb(o); midx += diff
        _, o = uleb(o); code_off, o = uleb(o)
        cls, proto, mname = method(midx)
        if mname != "<clinit>": continue
        q = DATA_BASE + code_off
        cnt_flags = u16(q + 2); count = cnt_flags >> 5; flags = cnt_flags & 0x1f
        if flags & 0x10:
            count += u16(q - 2) + (u16(q - 4) << 16)
        insns = struct.unpack_from("<%dH" % count, d, q + 4)
        regs = {}
        i = 0
        while i < count:
            u = insns[i]; op = u & 0xff; w = W[op]
            if op == 0x12:
                a = (u >> 8) & 0xf; b = (u >> 12) & 0xf
                if b >= 8: b -= 16
                regs[a] = b
            elif op == 0x13:
                regs[(u >> 8) & 0xff] = struct.unpack("<h", struct.pack("<H", insns[i + 1]))[0]
            elif op == 0x14:
                regs[(u >> 8) & 0xff] = struct.unpack("<i", struct.pack("<HH", insns[i + 1], insns[i + 2]))[0]
            elif op == 0x15:
                regs[(u >> 8) & 0xff] = struct.unpack("<i", struct.pack("<HH", insns[i + 1], 0))[0]
            elif 0x60 <= op <= 0x66:  # sget
                a = (u >> 8) & 0xff if op in (0x60, 0x61) else (u >> 8) & 0xff
                fn = field(insns[i + 1])[2]
                if op in (0x60, 0x65, 0x66, 0x64, 0x63) and fn in global_vals:
                    regs[a] = global_vals[fn]
                else:
                    regs.pop(a, None); regs.pop(a + 1, None)
            elif 0x67 <= op <= 0x6d:  # sput
                a = (u >> 8) & 0xff
                fn = field(insns[i + 1])[2]
                if a in regs:
                    assigned[fn] = regs[a]
                    global_vals[fn] = regs[a]
            elif op in (0x1a, 0x1b, 0x1c, 0x22, 0x23, 0x1f, 0x20, 0x24, 0x25, 0x26):
                a = (u >> 8) & 0xff if op != 0x24 and op != 0x25 else (u & 0x0f)
                regs.pop(a, None)
            elif op == 0x01 or op == 0x04 or op == 0x07:  # move
                dst = (u >> 8) & 0xf; src = (u >> 12) & 0xf
                if src in regs: regs[dst] = regs[src]
                else: regs.pop(dst, None)
            i += w
        if verbose:
            print(tname, "clinit insns", count, "assigned", len(assigned), "of sf", sf)
    return assigned

order = ["Landroid/hardware/bydauto/CanFeatureIds;",
         "Landroid/hardware/bydauto/CanFDFeatureIds;",
         "Landroid/hardware/bydauto/DaeaFeatureIds;",
         "Landroid/hardware/bydauto/BYDAutoFeatureIds;"]
load_static_values(order[0])
print("CanFeatureIds loaded", len(global_vals))
for t in order[1:]:
    a = run_clinit(t, verbose=True)

for k in ["STATISTIC_ELEC_PERCENTAGE", "CHARGING_CHARGE_BATTERY_VOLT", "CHARGING_CHARGE_CURRENT",
          "CHARGING_BATTERRY_DEVICE_STATE", "CHARGING_GUN_CONNECT_STATE", "CHARGING_DRIVER_MOTOR_CURRENT",
          "GB_MAXIMUM_SINGLE_BATTERY_VOL", "GB_MINIMUM_SINGLE_BATTERY_VOL", "GB_MAXIMUM_SINGLE_BATTERY_TEMP",
          "GB_MINIMUM_SINGLE_BATTERY_TEMP", "GB_BATTERY_HEALTH_INDEX", "GB_BATTERY_AVERAGE_TEMP",
          "GB_BATTERY_AVAILABLE_CAPACITY", "GB_MAXIMUM_DISCHARGE_POWER", "GB_BMC_INSULATION_VALUE",
          "GB_FRONT_MOTOR_TEMP", "GB_FRONT_MOTOR_IPM_TEMP", "ENGINE_FRONT_MOTOR_SPEED",
          "STATISTIC_TOTAL_ELEC_CONSUMPTION", "STATISTIC_TOTAL_MILEAGE", "STATISTIC_REMAINING_BATTERY_POWER",
          "POWER_BATTERY_REMAIN_ELECTRICITY", "CHARGING_SINGLE_BATTERY_MAX_VOLTAGE", "GB_BATTERY_PROBE_NUM",
          "BODYWORK_BATTERY_SINGLE_NUM", "STATISTIC_BATTERY_HEALTHY_INDEX", "STATISTIC_MAX_CHARGE_POWER_ALLOW",
          "STATISTIC_MAX_DISCHARGE_POWER_ALLOW", "STATISTIC_BATTERY_AVAILABLE_POWER"]:
    print("%-42s %s" % (k, global_vals.get(k)))

with open(_os.path.join(_HERE, "..", "out", "final_feature_ids.txt"), "w", encoding="utf-8") as f:
    for k in sorted(global_vals):
        f.write("%s = %s\n" % (k, global_vals[k]))
print("total resolved", len(global_vals))
