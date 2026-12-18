"""Draws every Fracture SMP texture (all original pixel art). Run: python3 tools/make_textures.py"""
import os, random, math
from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "fracture-smp", "textures")
def path(*p):
    f = os.path.join(ROOT, *p); os.makedirs(os.path.dirname(f), exist_ok=True); return f

def hexc(h, a=255):
    h = h.lstrip('#'); return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)

# ---------------------------------------------------------------- items (16x16)
def px(img, pts, col):
    for x, y in pts: img.putpixel((x, y), hexc(col))

def orbital_rod():
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    # rod: diagonal from bottom-left to top-right
    for i in range(12):
        x, y = 1 + i, 14 - i
        im.putpixel((x, y), hexc("3b2a4f" if i < 3 else "6b4f8f"))
        if i < 11: im.putpixel((x + 1, y), hexc("1e1530"))
    # handle wrap
    px(im, [(1, 14), (2, 13), (3, 12)], "b04cff")
    # line down from the tip
    for y in range(3, 14): im.putpixel((13, y), hexc("e8d9ff", 150))
    # satellite tip
    px(im, [(12, 1), (13, 1), (14, 1), (12, 2), (14, 2), (13, 3)], "c8c8d8")
    px(im, [(13, 2)], "ff3b6b")
    # glowing hook
    px(im, [(13, 14), (12, 14), (12, 13)], "ff3b6b")
    im.save(path("item", "orbital_rod.png"))

def stasis_hook():
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.arc((3, 4, 13, 14), 20, 300, fill=hexc("57e8ff"), width=2)
    for y in range(0, 6): im.putpixel((11, y), hexc("8a7fa6"))
    px(im, [(10, 0), (11, 0), (12, 0)], "b04cff")
    px(im, [(3, 7), (2, 6), (4, 6)], "e8fbff")
    px(im, [(7, 9), (8, 9), (7, 10)], "b04cff")
    im.save(path("item", "stasis_hook.png"))

def control_tablet():
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rounded_rectangle((2, 1, 13, 14), radius=2, fill=hexc("1a1626"), outline=hexc("4a3f63"))
    d.rectangle((4, 3, 11, 11), fill=hexc("2a0f45"))
    for x in range(4, 12, 2):
        for y in range(3, 12, 2): im.putpixel((x, y), hexc("5a2d8a"))
    px(im, [(7, 5), (8, 5), (6, 6), (9, 6), (6, 7), (9, 7), (7, 8), (8, 8)], "ff3b6b")
    px(im, [(7, 6), (8, 7)], "ffffff")
    px(im, [(7, 13), (8, 13)], "b04cff")
    im.save(path("item", "control_tablet.png"))

def orbital_core():
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, y - 7.5
            r = math.sqrt(dx * dx + dy * dy)
            if r < 5.2:
                t = r / 5.2
                c = (int(255 - 120 * t), int(120 - 90 * t), int(255 - 40 * t), 255)
                if dx < -1 and dy < -1 and r < 3: c = (255, 220, 255, 255)
                im.putpixel((x, y), c)
    # ring
    for i in range(40):
        a = i / 40 * math.tau
        x, y = 7.5 + math.cos(a) * 7.2, 7.5 + math.sin(a) * 2.6
        y = y + (x - 7.5) * -0.35
        xi, yi = int(round(x)), int(round(y))
        if 0 <= xi < 16 and 0 <= yi < 16 and (math.sin(a) > 0 or abs(xi - 7.5) > 4.5):
            im.putpixel((xi, yi), hexc("ff3b6b"))
    im.save(path("item", "orbital_core.png"))

def egg(name, base, spots, seed):
    rnd = random.Random(seed)
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            dx, dy = (x - 7.5) / 5.2, (y - 8.8) / 6.6
            if dy < 0: dx *= 1.25
            if dx * dx + dy * dy <= 1:
                im.putpixel((x, y), hexc(base))
    for _ in range(9):
        x, y = rnd.randint(4, 11), rnd.randint(4, 13)
        if im.getpixel((x, y))[3]:
            im.putpixel((x, y), hexc(spots))
            if im.getpixel((x + 1, y))[3]: im.putpixel((x + 1, y), hexc(spots))
    # outline
    out = im.copy()
    for y in range(16):
        for x in range(16):
            if im.getpixel((x, y))[3] == 0 and any(0 <= x + a < 16 and 0 <= y + b < 16 and im.getpixel((x + a, y + b))[3] for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                out.putpixel((x, y), (20, 16, 28, 255))
    out.save(path("item", name + ".png"))

# ---------------------------------------------------------------- skins (64x64 classic layout)
def box(d, x, y, w, h, col): d.rectangle((x, y, x + w - 1, y + h - 1), fill=col)

def noise(im, region, amt, seed):
    rnd = random.Random(seed)
    x0, y0, x1, y1 = region
    for y in range(y0, y1):
        for x in range(x0, x1):
            r, g, b, a = im.getpixel((x, y))
            if a == 0: continue
            k = rnd.randint(-amt, amt)
            im.putpixel((x, y), (max(0, min(255, r + k)), max(0, min(255, g + k)), max(0, min(255, b + k)), a))

def skin(name, skinc, shirt, pants, shoes, face, trim=None, hood=None, seed=1):
    im = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    # head
    box(d, 8, 0, 16, 8, hexc(hood or skinc)); box(d, 0, 8, 32, 8, hexc(skinc))
    if hood:
        box(d, 0, 8, 8, 8, hexc(hood)); box(d, 16, 8, 16, 8, hexc(hood)); box(d, 8, 8, 8, 2, hexc(hood))
        box(d, 8, 8, 1, 8, hexc(hood)); box(d, 15, 8, 1, 8, hexc(hood))
    face(d)
    # body
    box(d, 20, 16, 16, 4, hexc(shirt)); box(d, 16, 20, 24, 12, hexc(shirt))
    # right arm / left arm
    box(d, 44, 16, 8, 4, hexc(shirt)); box(d, 40, 20, 16, 12, hexc(shirt))
    box(d, 40, 29, 16, 3, hexc(skinc))
    box(d, 36, 48, 8, 4, hexc(shirt)); box(d, 32, 52, 16, 12, hexc(shirt))
    box(d, 32, 61, 16, 3, hexc(skinc))
    # legs
    box(d, 4, 16, 8, 4, hexc(pants)); box(d, 0, 20, 16, 12, hexc(pants)); box(d, 0, 29, 16, 3, hexc(shoes))
    box(d, 20, 48, 8, 4, hexc(pants)); box(d, 16, 52, 16, 12, hexc(pants)); box(d, 16, 61, 16, 3, hexc(shoes))
    if trim:
        box(d, 16, 29, 24, 1, hexc(trim))          # belt
        box(d, 23, 20, 2, 9, hexc(trim))           # zip/stripe
        box(d, 40, 20, 16, 1, hexc(trim)); box(d, 32, 52, 16, 1, hexc(trim))
    for region in ((0, 0, 32, 16), (16, 16, 56, 32), (0, 16, 16, 32), (16, 48, 48, 64)):
        noise(im, region, 10, seed)
    face(ImageDraw.Draw(im))  # crisp face again after noise
    im.save(path("entity", "bot", name + ".png"))

def face_visor(col):
    def f(d):
        box(d, 9, 11, 6, 2, hexc(col)); box(d, 9, 11, 6, 1, hexc("ffffff", 200))
        box(d, 10, 14, 4, 1, hexc("3a2020"))
    return f

def face_eyes(col, mouth="3a2a2a"):
    def f(d):
        box(d, 9, 12, 2, 1, hexc("ffffff")); box(d, 13, 12, 2, 1, hexc("ffffff"))
        box(d, 10, 12, 1, 1, hexc(col)); box(d, 13, 12, 1, 1, hexc(col))
        box(d, 10, 14, 4, 1, hexc(mouth))
    return f

def face_helmet(d):
    box(d, 8, 8, 8, 8, hexc("9aa3ad")); box(d, 9, 11, 6, 1, hexc("1c1f24")); box(d, 11, 12, 2, 3, hexc("1c1f24"))
    box(d, 8, 8, 8, 1, hexc("e8c25a"))

def void_stalker():
    im = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    dark, mid = hexc("0d0a14"), hexc("1d1230")
    for rect in ((8, 0, 16, 8), (0, 8, 32, 8), (20, 16, 16, 4), (16, 20, 24, 12), (44, 16, 8, 4), (40, 20, 16, 12),
                 (36, 48, 8, 4), (32, 52, 16, 12), (4, 16, 8, 4), (0, 20, 16, 12), (20, 48, 8, 4), (16, 52, 16, 12)):
        box(d, *rect, dark)
    rnd = random.Random(7)
    for _ in range(420):
        x, y = rnd.randint(0, 63), rnd.randint(0, 63)
        if im.getpixel((x, y))[3]: im.putpixel((x, y), mid if rnd.random() < 0.8 else hexc("3a1f5c"))
    # cracks of purple energy on the body
    for x, y in ((22, 22), (23, 23), (24, 24), (24, 25), (25, 26), (26, 27), (21, 25), (20, 26)):
        im.putpixel((x, y), hexc("b04cff"))
    eyes = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    ed = ImageDraw.Draw(eyes)
    for dd in (d, ed):
        box(dd, 9, 12, 2, 1, hexc("d58bff")); box(dd, 13, 12, 2, 1, hexc("d58bff"))
        box(dd, 10, 12, 1, 1, hexc("ffffff")); box(dd, 13, 12, 1, 1, hexc("ffffff"))
    im.save(path("entity", "void_stalker.png"))
    eyes.save(path("entity", "void_stalker_eyes.png"))

def icon():
    im = Image.new("RGBA", (128, 128), hexc("120d1c"))
    d = ImageDraw.Draw(im)
    for r in range(64, 0, -2):
        t = r / 64
        d.ellipse((64 - r, 64 - r, 64 + r, 64 + r), fill=(int(40 + 60 * (1 - t)), int(14 + 10 * (1 - t)), int(70 + 90 * (1 - t)), 255))
    # orbital beam
    d.rectangle((60, 0, 67, 128), fill=hexc("ff3b6b", 220))
    d.rectangle((62, 0, 65, 128), fill=hexc("ffe6ee"))
    # crack
    pts = [(14, 40), (40, 56), (34, 70), (64, 84), (58, 98), (96, 110)]
    d.line(pts, fill=hexc("d58bff"), width=6)
    d.line(pts, fill=hexc("ffffff"), width=2)
    d.ellipse((44, 100, 84, 120), outline=hexc("ff3b6b"), width=3)
    im.save(path("..", "icon.png"))

def heart_crystal():
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    rows = ["..XXX...XXX..", ".XRRRX.XRRRX.", "XRWRRRXRRRRRX", "XRRRRRRRRRRRX", "XRRRRRRRRRRDX",
            ".XRRRRRRRRDX.", "..XRRRRRRDX..", "...XRRRRDX...", "....XRRDX....", ".....XDX.....", "......X......"]
    col = {"X": "3a0614", "R": "ff3b6b", "W": "ffd6e0", "D": "a3162f"}
    for y, r in enumerate(rows):
        for x, ch in enumerate(r):
            if ch in col: im.putpixel((x + 1, y + 3), hexc(col[ch]))
    px(im, [(3, 1), (13, 2), (14, 13)], "ffd6e0")
    im.save(path("item", "heart_crystal.png"))

def revive_beacon():
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    box(d, 3, 11, 10, 4, hexc("3a2d55")); box(d, 4, 11, 8, 1, hexc("6b4f8f"))
    box(d, 5, 5, 6, 6, hexc("57e8ff", 160)); d.rectangle((5, 5, 10, 10), outline=hexc("e8fbff"))
    box(d, 7, 7, 2, 2, hexc("ff3b6b"))
    for y in range(0, 5): im.putpixel((7, y), hexc("e8fbff", 120 + y * 25)); im.putpixel((8, y), hexc("57e8ff", 120 + y * 25))
    px(im, [(2, 3), (13, 2), (12, 6)], "ffd23f")
    im.save(path("item", "revive_beacon.png"))

def energy_shard():
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.polygon([(8, 1), (12, 7), (9, 15), (5, 9)], fill=hexc("2fa8c8"), outline=hexc("0f3d4a"))
    d.line([(8, 2), (7, 9), (9, 14)], fill=hexc("bff6ff"))
    px(im, [(3, 3), (13, 11), (2, 12)], "e8fbff")
    im.save(path("item", "energy_shard.png"))

def gem_tex(name, light, mid, dark):
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.polygon([(4, 3), (11, 3), (14, 6), (8, 14), (1, 6)], fill=hexc(mid), outline=hexc(dark))
    d.polygon([(4, 3), (11, 3), (9, 6), (6, 6)], fill=hexc(light))
    d.line([(1, 6), (14, 6)], fill=hexc(dark))
    d.line([(6, 6), (8, 13)], fill=hexc(light, 160))
    px(im, [(5, 4), (13, 1), (2, 12)], "ffffff")
    im.save(path("item", name + "_gem.png"))

orbital_rod(); stasis_hook(); control_tablet(); orbital_core()
egg("bot_spawn_egg", "8f98a6", "57e8ff", 3)
egg("void_stalker_spawn_egg", "17111f", "b04cff", 9)
skin("fracture_crimson", "c99a7c", "a3162f", "2b2230", "151018", face_visor("ff3b6b"), trim="ff5c7a", hood="7a0f22", seed=11)
skin("fracture_void", "b58f7a", "1c1428", "120d1c", "0a0710", face_eyes("b04cff"), trim="b04cff", hood="261a38", seed=12)
skin("fracture_neon", "e0b796", "0f3d4a", "1b2733", "0d1418", face_visor("57e8ff"), trim="57e8ff", seed=13)
skin("fracture_knight", "c59a7a", "8f98a6", "5e6670", "3a3f46", face_helmet, trim="e8c25a", hood="9aa3ad", seed=14)
void_stalker(); icon()
heart_crystal(); revive_beacon(); energy_shard()
for n, l, m, dk in [("ember", "ffb08a", "ff6a2b", "8a2a08"), ("gale", "e8fbff", "a8e8f0", "4a8a96"), ("vital", "c8ffd8", "5cf2b4", "1f6a4a"),
                    ("stone", "c8c0b8", "8a8078", "3e3832"), ("tide", "a8d8ff", "2b7bff", "0c2e6a"), ("fortune", "fff0a0", "ffd23f", "8a6a08"),
                    ("shadow", "c8a0ff", "5a2a8f", "1e0f30")]:
    gem_tex(n, l, m, dk)
print("textures written to", os.path.abspath(ROOT))

# ---------------------------------------------------------------- v2.1: legendary weapons, journal, reroll token
def sword(name, edge, blade, dark, guard, grip, gem, extra=None):
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    # blade: diagonal from (4,11) up to (14,1)
    for i in range(11):
        x, y = 4 + i, 11 - i
        im.putpixel((x, y), hexc(blade))
        if x + 1 < 16: im.putpixel((x + 1, y), hexc(edge))
        if y + 1 < 16 and i > 0: im.putpixel((x, y + 1), hexc(dark))
    px(im, [(14, 0), (15, 0), (15, 1)], edge)
    # guard
    px(im, [(2, 10), (3, 10), (3, 11), (5, 13), (6, 13), (5, 12)], guard)
    px(im, [(4, 12)], gem)
    # grip + pommel
    px(im, [(3, 13), (2, 14)], grip)
    px(im, [(1, 15), (0, 15), (1, 14)], guard)
    if extra: extra(im)
    im.save(path("item", name + ".png"))

def hammer():
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    for i in range(10): im.putpixel((2 + i, 14 - i), hexc("5a3a1e" if i % 3 else "8a5a2e"))
    d.polygon([(8, 1), (14, 7), (11, 10), (5, 4)], fill=hexc("c25a12"))
    d.line([(8, 1), (14, 7)], fill=hexc("ffd75e"))
    d.line([(5, 4), (11, 10)], fill=hexc("6e2a08"))
    px(im, [(9, 5), (10, 6)], "fff3b0")
    px(im, [(8, 6), (10, 4)], "ff8a1e")
    im.save(path("item", "sunforge_hammer.png"))

def tidecaller():
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for i in range(11): im.putpixel((1 + i, 14 - i), hexc("2a8a8a" if i % 2 else "3cc8c8"))
    # three prongs
    px(im, [(12, 3), (13, 2), (14, 1), (15, 0)], "d8fff8")
    px(im, [(11, 1), (11, 2), (10, 0)], "9ef0e6")
    px(im, [(13, 4), (14, 4), (15, 5)], "9ef0e6")
    px(im, [(11, 4), (12, 5)], "1e6a7a")
    px(im, [(5, 10), (6, 9)], "ffd75e")
    im.save(path("item", "tidecaller.png"))

def journal():
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rectangle((2, 1, 13, 14), fill=hexc("5a2d8a"), outline=hexc("2a0f45"))
    d.rectangle((3, 2, 4, 13), fill=hexc("3a1a5a"))
    d.rectangle((13, 2, 14, 14), fill=hexc("f0e6d0"))
    for y in (5, 8, 11): d.line([(6, y), (11, y)], fill=hexc("b98cff"))
    px(im, [(8, 3), (9, 3), (8, 4), (9, 4)], "ffd75e")
    px(im, [(7, 13), (8, 13), (9, 13)], "ffd75e")
    im.save(path("item", "recipe_journal.png"))

def reroll_token():
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.ellipse((1, 1, 14, 14), fill=hexc("b04cff"), outline=hexc("4a1a7a"))
    d.ellipse((3, 3, 12, 12), fill=hexc("d7a6ff"))
    d.rectangle((5, 5, 10, 10), fill=hexc("ffffff"), outline=hexc("4a1a7a"))
    px(im, [(6, 6), (9, 9), (7, 8), (8, 7)], "4a1a7a")
    px(im, [(3, 4), (4, 3)], "ffffff")
    im.save(path("item", "reroll_token.png"))

def storm_extra(im): px(im, [(10, 4), (9, 5), (10, 6), (9, 7)], "ffff7a")
def frost_extra(im): px(im, [(12, 1), (13, 3), (8, 4), (6, 7)], "ffffff")
def void_extra(im): px(im, [(9, 4), (11, 3), (7, 7)], "1a0030")
def shadow_extra(im): px(im, [(10, 3), (8, 5), (6, 7)], "1a1020")
sword("stormcaller", "e8fbff", "7fd8ff", "2a6a9a", "c87533", "4a2a1a", "ffff7a", storm_extra)
sword("frostbite_edge", "ffffff", "b8f0ff", "5aa8c8", "8ad8ff", "2a4a6a", "3ca8ff", frost_extra)
sword("voidreaver", "e0b8ff", "8a3cff", "3a0a6a", "2a1a3a", "1a0a2a", "ff3bff", void_extra)
sword("shadowfang", "9a8aaa", "4a3a5a", "1a1020", "6a4c8c", "1a1020", "b04cff", shadow_extra)
hammer(); tidecaller(); journal(); reroll_token()
