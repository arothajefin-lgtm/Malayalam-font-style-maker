#!/usr/bin/env python3
"""Legacy (ASCII) Malayalam font -> Unicode font.   pip install fonttools"""
import json, os, sys
from fontTools.ttLib import TTFont, newTable
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.pens.cu2quPen import Cu2QuPen
from fontTools.feaLib.builder import addOpenTypeFeaturesFromString

def default_map():
    """legacy character -> Unicode text (ML-TT style layout, tested with Urundalipi)"""
    m = dict(zip("ABCDEFGH", "അആഇഉഋഎഏഒ"))
    m.update(zip("IJKLMNOPQRSTUVWXYZ[\\]^_`abcdefghijkl", "കഖഗഘങചഛജഝഞടഠഡഢണതഥദധനപഫബഭമയരറലളഴവശഷസഹ"))
    m.update(zip("mnopqrstuvwx", map(chr, [0xD3E,0xD3F,0xD40,0xD41,0xD42,0xD43,0xD46,0xD47,0xD57,0xD4D,0xD02,0xD03])))
    m.update({"y": "്യ", "z": "്വ", "{": "്ര", "¬": "ൺ", "³": "ൻ", "À": "ർ", "Â": "ൽ", "Ä": "ൾ"})
    codes = [*range(0xA1,0xAC), *range(0xAE,0xB3), *range(0xB4,0xC0), 0xC1, 0xC3, *range(0xC5,0xE4), 0xEF]
    words = ("ക്ക ക്ല ക്ഷ ഗ്ഗ ഗ്ല ങ്ക ങ്ങ ച്ച ഞ്ച ഞ്ഞ ട്ട ണ്ണ ത്ത ത്ഥ ദ്ദ ദ്ധ ന്ത ന്ദ ന്ന ന്മ പ്പ പ്ല ബ്ബ ബ്ല മ്പ മ്മ മ്ല യ്യ റ്റ ല്ല "
             "ള്ള വ്വ ശ്ല ശ്ശ സ്ല സ്സ ഹ്ല സ്റ്റ ഡ്ഡ ക്ട ബ്ധ ബ്ദ ച്ഛ ഹ്മ ഹ്ന ന്ധ ത്സ ജ്ജ ണ്മ സ്ഥ ന്ഥ ജ്ഞ ത്ഭ ഗ്മ ശ്ച ണ്ഡ ത്മ ക്ത ഗ്ന ന്റ ഷ്ട ണ്ട").split()
    m.update(zip(map(chr, codes), words))
    return m

def map_for(path):
    """pick the preset from the font file name; FML differs from ML-TT in a few keys"""
    m = default_map()
    if "fml" in path.replace("\\", "/").split("/")[-1].lower():
        del m["\u00db"]                     # this key holds ത്മ in FML-TT Kaumudi
        m.update({"\u00ad": "ണ്ട", "\u00e5": "നു"})
    return m

MAPS = os.path.join(os.path.dirname(__file__), "maps")

def clean(raw):
    """text-conversion JSON -> glyph mapping"""
    out = {}
    for k, v in raw.items():
        v = v.replace("\u200c", "")
        for c, ch in zip("ണനരലളക", "ൺൻർൽൾൿ"):
            v = v.replace(c + "്\u200d", ch)
        if len(k) == 1 and v and v != k: out[k] = v
    return out

def choose_map(names):
    """return (mapping, label) using maps/index.json; names = file name and font names"""
    norm = lambda s: "".join(c for c in s.lower() if c.isalnum())
    if any("fml" in norm(n) for n in names): return map_for("fml"), "FML (built-in)"
    try:
        with open(os.path.join(MAPS, "index.json"), encoding="utf-8") as h: index = json.load(h)
    except OSError:
        index = {}
    hits = [(len(norm(k)), k) for k in index for n in names if norm(n).startswith(norm(k))]
    if hits:
        key = max(hits)[1]; path = os.path.join(MAPS, index[key])
        if os.path.exists(path):
            with open(path, encoding="utf-8") as h: return clean(json.load(h)), f"{key} ({index[key]})"
        return default_map(), f"{index[key]} ഇല്ല, ML-TT default (പരിശോധിക്കുക)"
    return default_map(), "പേര് തിരിച്ചറിഞ്ഞില്ല, ML-TT default (പരിശോധിക്കുക)"

def font_names(path, filename):
    f = TTFont(path)
    names = [os.path.splitext(filename)[0]]
    if "name" in f:
        names += [r.toUnicode() for r in f["name"].names if r.nameID in (1, 4, 6)]
    return names

# signs/vowels the old font builds from two pieces
COMPOSE = {"ഈ":"ഇൗ", "ഊ":"ഉൗ", "ഐ":"െഎ", "ഓ":"ഒാ", "ഔ":"ഒൗ",
           "ൈ":"െെ", "ൊ":"ൊ", "ോ":"ോ", "ൌ":"ൌ"}

def to_truetype(f):
    if "glyf" in f: return
    gs, order, glyphs = f.getGlyphSet(), f.getGlyphOrder(), {}
    for n in order:
        p = TTGlyphPen(None); gs[n].draw(Cu2QuPen(p, 1.0, reverse_direction=True)); glyphs[n] = p.glyph()
    f["loca"] = newTable("loca"); t = f["glyf"] = newTable("glyf"); t.glyphs, t.glyphOrder = glyphs, order
    for n in order:
        glyphs[n].recalcBounds(t); f["hmtx"][n] = (f["hmtx"][n][0], getattr(glyphs[n], "xMin", 0))
    for x in ("CFF ", "VORG"):
        if x in f: del f[x]
    mx = f["maxp"]; mx.tableVersion = 0x10000
    for a in ("TwilightPoints Storage FunctionDefs InstructionDefs StackElements SizeOfInstructions ComponentElements "
              "Points Contours CompositePoints CompositeContours ComponentDepth").split():
        setattr(mx, "max" + a, 0)
    mx.maxZones = 1; p = f["post"]; p.formatType, p.extraNames, p.mapping = 2.0, [], {}
    f["head"].glyphDataFormat = 0; f.sfntVersion = "\x00\x01\x00\x00"

def add_glyph(f, name, parts):
    pen, x = TTGlyphPen(f.getGlyphSet()), 0
    for q in parts:
        pen.addComponent(q, (1,0,0,1,x,0)); x += f["hmtx"][q][0]
    g = pen.glyph(); order = f.getGlyphOrder() + [name]
    f["glyf"][name] = g; f.setGlyphOrder(order); f["glyf"].glyphOrder = order
    g.recalcBounds(f["glyf"]); f["hmtx"][name] = (x, getattr(g, "xMin", 0))

def convert(src, dst, mapping, family):
    f = TTFont(src); to_truetype(f)
    old = {}
    for t in f["cmap"].tables:
        for cp, n in t.cmap.items():
            old.setdefault(cp - 0xF000 if 0xF000 <= cp <= 0xF0FF else cp, n)
    uni, missing = {}, []
    for key, text in mapping.items():
        codes = [ord(key)]
        try: codes += [key.encode("cp1252")[0]]
        except UnicodeEncodeError: pass
        cp = next((c for c in codes if c in old), None)
        if cp is None: missing.append(text)
        else: uni.setdefault(text, old[cp])
    for text, parts in COMPOSE.items():
        if text not in uni and all(p in uni for p in parts):
            n = "uni%04X" % ord(text); add_glyph(f, n, [uni[p] for p in parts]); uni[text] = n
    cmap = {ord(t): n for t, n in uni.items() if len(t) == 1}
    # keep digits and punctuation, unless the old font used that key for a letter
    for cp, n in old.items():
        if cp < 0x7F and chr(cp) not in mapping: cmap[cp] = n
    for cp in (0x200C, 0x200D):
        add_glyph(f, "uni%04X" % cp, []); cmap[cp] = "uni%04X" % cp
    for c, ch in zip("ണനരലള", "ൺൻർൽൾ"):       # chillu typed as consonant + virama + ZWJ
        if ch in uni: uni[c + "്\u200d"] = uni[ch]
    sub = f["cmap"].tables
    table = newTable("cmap"); from fontTools.ttLib.tables._c_m_a_p import CmapSubtable
    st = CmapSubtable.newSubtable(4); st.platformID, st.platEncID, st.language, st.cmap = 3, 1, 0, cmap
    table.tableVersion, table.tables = 0, [st]; f["cmap"] = table

    have = lambda s: all(ord(c) in cmap for c in s)
    g = lambda s: " ".join("\\" + cmap[ord(c)] for c in s)
    fea = "languagesystem DFLT dflt;\nlanguagesystem mlm2 dflt;\n"
    ligs = [(t, n) for t, n in uni.items() if len(t) > 1 and not t.startswith("്") and have(t)]
    if ligs:
        fea += "feature akhn {\n" + "".join(f"sub {g(t)} by \\{n};\n" for t, n in sorted(ligs, key=lambda x: -len(x[0]))) + "} akhn;\n"
    for sign, tag, orders in (("്ര", "pref", ("്ര", "ര്")), ("്യ", "pstf", ("്യ",)), ("്വ", "pstf", ("്വ",))):
        if sign in uni:
            rules = "".join(f"sub {g(o)} by \\{uni[sign]};\n" for o in orders if have(o))
            if rules: fea += f"feature {tag} {{\n{rules}}} {tag};\n"
    below = [(t, n) for t, n in uni.items() if len(t) == 2 and t[0] == "്" and t[1] not in "യരവ" and have(t)]
    if below:
        fea += "feature blwf {\n" + "".join(f"sub {g(t)} by \\{n};\n" for t, n in below) + "} blwf;\n"
    addOpenTypeFeaturesFromString(f, fea)
    for r in f["name"].names:
        if r.nameID in (1, 4, 16): r.string = family
        if r.nameID in (3, 6): r.string = "".join(c for c in family if c.isascii() and c.isalnum()) or "UnicodeFont"
    f.save(dst)
    return missing

def gui():
    import tkinter as tk
    from tkinter import filedialog as fd, messagebox as mb
    from pathlib import Path
    root = tk.Tk(); root.title("Malayalam ASCII → Unicode Font"); mapping = {}          # empty = choose preset automatically
    def load():
        p = fd.askopenfilename(filetypes=[("Mapping", "*.json")])
        if p: mapping.clear(); mapping.update(clean(json.loads(Path(p).read_text("utf-8"))))
    def export():
        p = fd.asksaveasfilename(defaultextension=".json", initialfile="mapping.json")
        if p: Path(p).write_text(json.dumps(mapping or default_map(), ensure_ascii=False, indent=1), "utf-8")
    def run():
        src = fd.askopenfilename(filetypes=[("Font", "*.ttf *.otf")])
        if not src: return
        name = Path(src).stem + "-Unicode"
        dst = fd.asksaveasfilename(defaultextension=".ttf", initialfile=name + ".ttf")
        if not dst: return
        try:
            miss = convert(src, dst, mapping or choose_map(font_names(src, Path(src).name))[0], name)
            mb.showinfo("Done", "Saved: " + dst + (f"\nMissing in font: {' '.join(miss)}" if miss else ""))
        except Exception as e:
            mb.showerror("Error", str(e))
    for text, cmd in (("Convert font", run), ("Load mapping", load), ("Export mapping", export)):
        tk.Button(root, text=text, command=cmd, width=28).pack(padx=30, pady=8)
    root.mainloop()

if __name__ == "__main__":
    if len(sys.argv) == 3:
        print("missing:", convert(sys.argv[1], sys.argv[2], choose_map(font_names(sys.argv[1], os.path.basename(sys.argv[1])))[0], "Converted Unicode"))
    else:
        gui()
