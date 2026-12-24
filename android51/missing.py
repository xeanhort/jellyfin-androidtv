"""Android methods, fields and classes that an APK uses and that a given Android version doesn't have.

  python3 missing.py app.apk $ANDROID_HOME/platforms/android-37.0/data/api-versions.xml 22 23

22 is the Android to support and 23 the versions to list: the rest are behind a check of the version in the code.
"""
import struct, sys, zipfile, collections
import xml.etree.ElementTree as ET
apk, versions, level = sys.argv[1], sys.argv[2], int(sys.argv[3])
api = {}
for c in ET.parse(versions).getroot().iter("class"):
    s = int(float(c.get("since", "1").split(":")[-1].split(",")[0])) if c.get("since") else 1
    api[c.get("name")] = {"since": s, "removed": c.get("removed"), "up": [(e.get("name"), int(float(e.get("since", s)))) for e in c if e.tag in ("extends", "implements")],
        "m": {e.get("name"): int(float(e.get("since", s))) for e in c if e.tag == "method"}, "f": {e.get("name"): int(float(e.get("since", s))) for e in c if e.tag == "field"}}
def since(cls, kind, name, seen=()):
    c = api.get(cls)
    if not c or cls in seen: return None
    best = [max(c[kind][name], c["since"])] if name in c[kind] else []
    for up, s in c["up"]:
        r = since(up, kind, name, (*seen, cls))
        if r is not None: best.append(max(r, s, c["since"]))
    return min(best) if best else None
def leb(b, o):
    r = s = 0
    while True:
        x = b[o]; o += 1; r |= (x & 127) << s; s += 7
        if x < 128: return r, o
out = collections.defaultdict(set)
with zipfile.ZipFile(apk) as z:
    for n in z.namelist():
        if not (n.startswith("classes") and n.endswith(".dex")): continue
        b = z.read(n); h = struct.unpack_from("<20I", b, 32)
        ss, so, ts, to, ps, po, fs, fo, ms, mo = h[6:16]
        st = []
        for i in range(ss):
            o = struct.unpack_from("<I", b, so + 4 * i)[0]; _, o = leb(b, o); e = b.index(0, o); st.append(b[o:e].decode("utf-8", "replace"))
        ty = [st[struct.unpack_from("<I", b, to + 4 * i)[0]] for i in range(ts)]
        pr = []
        for i in range(ps):
            _, r, a = struct.unpack_from("<III", b, po + 12 * i)
            args = [ty[x] for x in struct.unpack_from(f"<{struct.unpack_from('<I', b, a)[0]}H", b, a + 4)] if a else []
            pr.append("(" + "".join(args) + ")" + ty[r])
        for t in ty:
            t = t.lstrip("[")
            if t.startswith("L") and (c := api.get(t[1:-1])) and c["since"] > level: out[c["since"], t[1:-1]].add("(classe)")
        for i in range(ms):
            c, p, nm = struct.unpack_from("<HHI", b, mo + 8 * i); c = ty[c].lstrip("[")[1:-1]
            s = since(c, "m", st[nm] + pr[p])
            if s and s > level: out[max(s, api[c]["since"]), c].add(st[nm] + pr[p].split(")")[0] + ")")
        for i in range(fs):
            c, _, nm = struct.unpack_from("<HHI", b, fo + 8 * i); c = ty[c].lstrip("[")[1:-1]
            s = since(c, "f", st[nm])
            if s and s > level: out[max(s, api[c]["since"]), c].add("." + st[nm])
want = {int(x) for x in sys.argv[4].split(",")} if len(sys.argv) > 4 else None
print("per version:", {k: sum(len(v) for (s, _), v in out.items() if s == k) for k in sorted({s for s, _ in out})})
for (s, c), v in sorted(out.items()):
    if not want or s in want: print(s, c, " ".join(sorted(v))[:400])
