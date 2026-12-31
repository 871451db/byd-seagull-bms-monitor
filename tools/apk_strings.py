import io, os, re, sys, zipfile, json

ROOT = os.path.dirname(os.path.abspath(__file__))
APKS = os.path.join(ROOT, "apks")
OUT = os.path.join(ROOT, "out")
os.makedirs(OUT, exist_ok=True)

ASCII_RE = re.compile(rb"[\x20-\x7e]{4,}")
UTF8_RE = re.compile(rb"(?:[\x20-\x7e]|[\xc2-\xdf][\x80-\xbf]|[\xe0-\xef][\x80-\xbf]{2}|[\xf0-\xf4][\x80-\xbf]{3}){2,}")
UTF16_RE = re.compile(rb"(?:[\x20-\x7e]\x00){4,}")
# UTF-16LE runs mixing ASCII and CJK
UTF16_CN_RE = re.compile(rb"(?:(?:[\x20-\x7e]\x00)|(?:[\x00-\xff][\x4e-\x9f])|(?:[\x0e\x20-\x7e][\x30\xff])){2,}")

def extract(data):
    out = set()
    for m in ASCII_RE.finditer(data):
        out.add(m.group().decode("ascii", "ignore"))
    for m in UTF8_RE.finditer(data):
        try:
            s = m.group().decode("utf-8")
        except Exception:
            continue
        if any(ord(c) > 127 for c in s):
            out.add(s)
    for m in UTF16_RE.finditer(data):
        out.add(m.group().decode("utf-16le", "ignore"))
    for m in UTF16_CN_RE.finditer(data):
        try:
            s = m.group().decode("utf-16le", "ignore")
        except Exception:
            continue
        if any("\u4e00" <= c <= "\u9fff" for c in s):
            out.add(s)
    return out

def is_texty(s):
    # keep strings that look like identifiers/uris/chinese labels
    if len(s) > 400:
        return False
    return True

def analyze(apk):
    name = os.path.basename(apk).replace(".apk", "")
    strings = set()
    with zipfile.ZipFile(apk) as z:
        for n in z.namelist():
            low = n.lower()
            if low.endswith(".dex") or low.endswith(".arsc") or low.endswith(".xml") or low.endswith(".so") or low.endswith(".json") or low.endswith(".txt"):
                try:
                    data = z.read(n)
                except Exception:
                    continue
                strings |= {s for s in extract(data) if is_texty(s)}
    with open(os.path.join(OUT, name + ".strings.txt"), "w", encoding="utf-8") as f:
        for s in sorted(strings):
            f.write(s + "\n")
    return name, strings

KW = ["content://", "carsettings", "carstatus", "authority", "provider", "/bms", "bms", "battery", "soc", "soh", "cell", "volt", "current", "charge", "charging", "gun", "range", "mileage", "odo", "motor", "torque", "gear", "speed", "energy", "power", "insul", "temp", "can", "did", "dtc", "0x", "read", "query", "vehicle", "电", "电池", "续航", "里程", "充电", "电机", "车况", "诊断", "采集"]

if __name__ == "__main__":
    summary = {}
    for fn in sorted(os.listdir(APKS)):
        if not fn.endswith(".apk"):
            continue
        name, strings = analyze(os.path.join(APKS, fn))
        summary[name] = {
            "total": len(strings),
            "content_uris": sorted({s for s in strings if "content://" in s.lower()})[:80],
            "byd_perm": sorted({s for s in strings if "com.byd.permission" in s})[:80],
        }
    print(json.dumps(summary, ensure_ascii=False, indent=1))
