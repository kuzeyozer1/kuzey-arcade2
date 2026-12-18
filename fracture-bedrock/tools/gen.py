#!/usr/bin/env python3
"""Generates the Fracture SMP Bedrock add-on's data files:
item JSONs, recipes, pixel-art textures, item_texture.json, en_US.lang,
manifests and the player.json that lets Lifesteal change max hearts.

Run from anywhere:  python3 fracture-bedrock/tools/gen.py
The scripts (packs/Fracture_BP/scripts) are written by hand, not here."""
import json, os, colorsys
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
BP = os.path.join(ROOT, "packs", "Fracture_BP")
RP = os.path.join(ROOT, "packs", "Fracture_RP")
NS = "fracture"
VERSION = [1, 0, 0]
MIN_ENGINE = [1, 21, 100]
UUID = {
    "bp": "d46ae3eb-9079-477d-8b51-7bfbc1aa1a18",
    "bp_data": "986d63c1-c4e1-4a3a-95b4-a60b586ba930",
    "bp_script": "83080916-843a-4c28-a6b7-0e565e67101a",
    "rp": "3858b865-784c-40c5-ac60-c0bb3e95582c",
    "rp_res": "8a8e22e3-2667-4ffc-8351-eceb9ea9d389",
}
MAX_HEARTS = 40


def dump(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(obj, f, indent=2, ensure_ascii=False)
        f.write("\n")


# ---------------------------------------------------------------- sprites
# '.' empty, 'o' outline, 'd' dark, 'm' mid, 'l' light, 'w' highlight,
# 'h' handle, 'H' handle light, 'g' gold, 'G' gold light, 's' steel, 'S' steel light
SPRITES = {
    "gem": """
................
................
.....oooooo.....
....owwllmmo....
...owllmmmmdo...
..owlmmmmmmmdo..
..oommmmmmmmdo..
...olmmmmmmdo...
....olmmmmdo....
.....olmmdo.....
......olmdo.....
.......omo......
........o.......
................
................
................""",
    "shard": """
................
..........oo....
.........owlo...
........owlmo...
.......owlmdo...
......owlmmo....
.....owlmmdo....
....owlmmdo.....
...owlmmdo......
...olmmdo.......
..olmmdo........
..odmdo.........
..oddo..........
...oo...........
................
................""",
    "orb": """
................
................
.....oooooo.....
....ommmmmmo....
...omwwlmmmdo...
..omwwllmmmmdo..
..omwllmmmmmdo..
..omllmmmmmmdo..
..ommmmmmmmmdo..
..ommmmmmmmddo..
...odmmmmmddo...
....oddddddo....
.....oooooo.....
................
................
................""",
    "heart": """
................
................
...ooo....ooo...
..owwlo..ollmo..
.owwllmooommmdo.
.owllmmmmmmmmdo.
.olllmmmmmmmmdo.
.ollmmmmmmmmmdo.
..olmmmmmmmmdo..
...ommmmmmmdo...
....ommmmmdo....
.....ommmdo.....
......omdo......
.......oo.......
................
................""",
    "beacon": """
................
.....oooooo.....
....owwwlllo....
....owllmmmo....
....olmmmmmo....
.....olmmdo.....
.....oSSSSo.....
....oSsssSSo....
...oSssssssSo...
...osssssssso...
..oGggggggggGo..
..ogggggggggdo..
..oddddddddddo..
..oooooooooooo..
................
................""",
    "core": """
................
....oooooooo....
...osssssssso...
..osSlllllldso..
..osllwwlmmdso..
..oslwwlmmmdso..
..oslllmmmmdso..
..oslmmmmmddso..
..oslmmmmmddso..
..osmmmmmdddso..
..osdddddddsso..
...osssssssso...
....oooooooo....
................
................
................""",
    "token": """
................
................
.....oooooo.....
....oGGGGGgo....
...oGGmmmmGgo...
..oGGmwwlmmGgo..
..oGmwlmmmmdgo..
..oGmllmlmmdgo..
..oGmlmlmmmdgo..
..oGmmmmmmddgo..
..ogGmmmmddggo..
...oggddddggo...
....oggggggo....
.....oooooo.....
................
................""",
    "book": """
................
...oooooooooo...
..ommmmmmmmmlo..
..omwllllllmlo..
..omlggggglmlo..
..omlgwlmglmlo..
..omlglmdglmlo..
..omlggggglmlo..
..omllllllldlo..
..ommmmmmmmmlo..
..omddddddddlo..
..oSSSSSSSSSSo..
..osssssssssso..
...ooooooooooo..
................
................""",
    "key": """
................
................
..oooo..........
.oGGGgo.........
.oGllGgo........
.oGlogGo........
.ogGGgGooooooo..
..ogggGGGGGGGgo.
...ooooGgoGgoGo.
.......oo.oo.oo.
................
................
................
................
................
................""",
    "sword": """
..............oo
.............owo
............owlo
...........owlmo
..........owlmo.
.........owlmo..
........owlmo...
..oo...owlmo....
..ogo.owlmo.....
...ogGolmo......
....ogGmo.......
.....ohgGo......
....ohHo.ogo....
...ohHo...oo....
..ohHo..........
..ooo...........""",
    "hammer": """
................
.....oooooooo...
....oswwllllmo..
....oslmmmmmdo..
....oslmmmmmdo..
....osddddddoo..
.....oooohoo....
........ohHo....
.......ohHo.....
......ohHo......
.....ohHo.......
....ohHo........
...ohHo.........
..ogGo..........
..ooo...........
................""",
    "trident": """
.........o..o..o
........owoowoow
........oloolool
.........olmmmlo
..........ommmo.
.........olmmo..
........olmdo...
.......ohHdo....
......ohHo......
.....ohHo.......
....ohHo........
...ohHo.........
..ohHo..........
..ohHo..........
..ooo...........
................""",
    "dagger": """
................
................
............oo..
...........owo..
..........owlo..
.........owlmo..
........owlmo...
.......owlmo....
..oo..owlmo.....
..ogoowlmo......
...ogGlmo.......
....oGgo........
...ohoogo.......
..ohHo.oo.......
..ooo...........
................""",
}

SHADE = {"o": 0.18, "d": 0.42, "m": 0.62, "l": 0.8, "w": 0.95}
FIXED = {
    "h": (110, 70, 38), "H": (150, 100, 55),
    "g": (200, 150, 30), "G": (255, 215, 80),
    "s": (120, 128, 140), "S": (190, 198, 210),
}


def shade(rgb, v):
    r, g, b = [c / 255 for c in rgb]
    h, l, s = colorsys.rgb_to_hls(r, g, b)
    r, g, b = colorsys.hls_to_rgb(h, v, min(1, s * 1.1))
    return tuple(int(c * 255) for c in (r, g, b))


def sprite(kind, color, path, size=16):
    rows = [r for r in SPRITES[kind].strip("\n").split("\n")]
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows[:16]):
        for x, ch in enumerate(row[:16]):
            if ch == ".":
                continue
            if ch in FIXED:
                c = FIXED[ch]
            elif ch == "o":
                c = shade(color, 0.12)
            else:
                c = shade(color, SHADE[ch])
            img.putpixel((x, y), c + (255,))
    if size != 16:
        img = img.resize((size, size), Image.NEAREST)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


# ---------------------------------------------------------------- items
# id, display name, sprite, colour, extra components
def tool(damage, durability=None):
    c = {
        "minecraft:max_stack_size": 1,
        "minecraft:hand_equipped": True,
        "minecraft:damage": damage,
        "minecraft:enchantable": {"slot": "sword", "value": 15},
        "minecraft:can_destroy_in_creative": False,
        "minecraft:tags": {"tags": ["minecraft:is_sword", "minecraft:is_tool", "fracture:legendary"]},
    }
    if durability:
        c["minecraft:durability"] = {"max_durability": durability}
    return c


SINGLE = {"minecraft:max_stack_size": 1}
GLINT = {"minecraft:glint": True}

ITEMS = [
    ("menu", "§dFracture Menu", "book", (176, 76, 255), {**SINGLE, **GLINT}),
    ("gem_ember", "§cEmber Gem", "gem", (255, 90, 40), {**SINGLE, **GLINT}),
    ("gem_gale", "§fGale Gem", "gem", (170, 240, 230), {**SINGLE, **GLINT}),
    ("gem_vital", "§aVital Gem", "gem", (80, 230, 90), {**SINGLE, **GLINT}),
    ("gem_stone", "§7Stone Gem", "gem", (150, 140, 125), {**SINGLE, **GLINT}),
    ("gem_tide", "§9Tide Gem", "gem", (50, 110, 255), {**SINGLE, **GLINT}),
    ("gem_fortune", "§6Fortune Gem", "gem", (255, 200, 40), {**SINGLE, **GLINT}),
    ("gem_shadow", "§5Shadow Gem", "gem", (120, 50, 170), {**SINGLE, **GLINT}),
    ("glitch_shard", "§dGlitch Shard", "shard", (255, 60, 200), {**SINGLE, **GLINT}),
    ("element_orb", "§bElement Orb", "orb", (80, 220, 255), {**SINGLE, **GLINT}),
    ("heart_crystal", "§cHeart Crystal", "heart", (240, 40, 70), {"minecraft:max_stack_size": 16, **GLINT}),
    ("revive_beacon", "§bRevive Beacon", "beacon", (90, 230, 255), {**SINGLE, **GLINT}),
    ("energy_shard", "§dEnergy Shard", "shard", (190, 110, 255), {"minecraft:max_stack_size": 16, **GLINT}),
    ("reroll_token", "§eReroll Token", "token", (255, 120, 220), {"minecraft:max_stack_size": 16, **GLINT}),
    ("orbital_core", "§6Orbital Core", "core", (255, 140, 40), {"minecraft:max_stack_size": 16, **GLINT}),
    ("crate_key", "§eCrate Key", "key", (255, 210, 60), {"minecraft:max_stack_size": 64}),
    ("stormcaller", "§eStormcaller", "sword", (255, 240, 80), tool(10)),
    ("frostbite", "§bFrostbite", "sword", (150, 230, 255), tool(10)),
    ("voidreaver", "§5Voidreaver", "dagger", (176, 76, 255), tool(9)),
    ("sunforge", "§6Sunforge", "hammer", (255, 170, 40), tool(11)),
    ("tidecaller", "§3Tidecaller", "trident", (40, 200, 200), tool(10)),
    ("shadowfang", "§8Shadowfang", "dagger", (70, 60, 90), tool(9)),
]

RECIPES = [
    ("heart_crystal", ["DGD", "GNG", "DGD"], {"D": "minecraft:diamond_block", "G": "minecraft:golden_apple", "N": "minecraft:netherite_ingot"}, 1),
    ("revive_beacon", ["HTH", "TBT", "HTH"], {"H": "fracture:heart_crystal", "T": "minecraft:totem_of_undying", "B": "minecraft:beacon"}, 1),
    ("energy_shard", [" A ", "AEA", " A "], {"A": "minecraft:amethyst_shard", "E": "minecraft:echo_shard"}, 1),
    ("reroll_token", ["SES", "EGE", "SES"], {"S": "fracture:energy_shard", "E": "minecraft:emerald_block", "G": "minecraft:gold_block"}, 1),
    ("orbital_core", ["TNT", "NHN", "TNT"], {"T": "minecraft:tnt", "N": "minecraft:nether_star", "H": "minecraft:heavy_core"}, 1),
    ("menu", ["AB"], {"A": "minecraft:amethyst_shard", "B": "minecraft:book"}, 1),
]


def manifests():
    dump(os.path.join(BP, "manifest.json"), {
        "format_version": 2,
        "header": {
            "name": "Fracture SMP",
            "description": "Fracture SMP for Bedrock: 12 SMP modes, gem powers, lifesteal, kits, coins, claims, clans, crates, legendary weapons and orbital strikes. By Kuzey Arcade.",
            "uuid": UUID["bp"], "version": VERSION, "min_engine_version": MIN_ENGINE,
        },
        "modules": [
            {"type": "data", "uuid": UUID["bp_data"], "version": VERSION},
            {"type": "script", "language": "javascript", "uuid": UUID["bp_script"], "entry": "scripts/main.js", "version": VERSION},
        ],
        "dependencies": [
            {"module_name": "@minecraft/server", "version": "2.10.0"},
            {"module_name": "@minecraft/server-ui", "version": "2.0.0"},
            {"uuid": UUID["rp"], "version": VERSION},
        ],
        "metadata": {"authors": ["Kuzey Arcade"], "url": "https://kuzeyarcade.fun/fracture/"},
    })
    dump(os.path.join(RP, "manifest.json"), {
        "format_version": 2,
        "header": {
            "name": "Fracture SMP Resources",
            "description": "Textures and names for Fracture SMP.",
            "uuid": UUID["rp"], "version": VERSION, "min_engine_version": MIN_ENGINE,
        },
        "modules": [{"type": "resources", "uuid": UUID["rp_res"], "version": VERSION}],
        "dependencies": [{"uuid": UUID["bp"], "version": VERSION}],
    })


def items():
    textures = {}
    lang = ["## Fracture SMP"]
    for iid, name, kind, color, comps in ITEMS:
        full = f"{NS}:{iid}"
        cat = "equipment" if "minecraft:damage" in comps else "items"
        dump(os.path.join(BP, "items", f"{iid}.json"), {
            "format_version": "1.21.100",
            "minecraft:item": {
                "description": {"identifier": full, "menu_category": {"category": cat}},
                "components": {
                    "minecraft:icon": f"{NS}_{iid}",
                    "minecraft:display_name": {"value": f"item.{full}.name"},
                    **comps,
                },
            },
        })
        textures[f"{NS}_{iid}"] = {"textures": f"textures/fracture/{iid}"}
        sprite(kind, color, os.path.join(RP, "textures", "fracture", f"{iid}.png"))
        # a big copy for menu buttons
        sprite(kind, color, os.path.join(RP, "textures", "fracture", "ui", f"{iid}.png"), 64)
        lang.append(f"item.{full}.name={name}")
    dump(os.path.join(RP, "textures", "item_texture.json"), {
        "resource_pack_name": "fracture", "texture_name": "atlas.items", "texture_data": textures})
    lang += ["pack.name=Fracture SMP", "pack.description=Fracture SMP for Bedrock"]
    os.makedirs(os.path.join(RP, "texts"), exist_ok=True)
    with open(os.path.join(RP, "texts", "en_US.lang"), "w", encoding="utf-8") as f:
        f.write("\n".join(lang) + "\n")
    dump(os.path.join(RP, "texts", "languages.json"), ["en_US"])
    for pack, kind, color in ((BP, "gem", (176, 76, 255)), (RP, "core", (255, 140, 40))):
        sprite(kind, color, os.path.join(pack, "pack_icon.png"), 128)


def recipes():
    for iid, pattern, keys, count in RECIPES:
        dump(os.path.join(BP, "recipes", f"{iid}.json"), {
            "format_version": "1.21.100",
            "minecraft:recipe_shaped": {
                "description": {"identifier": f"{NS}:{iid}_recipe"},
                "tags": ["crafting_table"],
                "pattern": pattern,
                "key": {k: {"item": v} for k, v in keys.items()},
                "unlock": [{"item": next(iter(keys.values()))}],
                "result": {"item": f"{NS}:{iid}", "count": count},
            },
        })


def player():
    """Vanilla player + one component group per max-heart value (1..MAX_HEARTS).
    The script triggers fracture:hearts_N to set a player's max hearts."""
    with open(os.path.join(HERE, "vanilla_player.json"), encoding="utf-8") as f:
        d = json.load(f)
    e = d["minecraft:entity"]
    groups = [f"{NS}:hearts_{n}" for n in range(1, MAX_HEARTS + 1)]
    for n in range(1, MAX_HEARTS + 1):
        g = f"{NS}:hearts_{n}"
        e["component_groups"][g] = {"minecraft:health": {"value": n * 2, "max": n * 2}}
        e["events"][g] = {"add": {"component_groups": [g]}, "remove": {"component_groups": [x for x in groups if x != g]}}
    e["events"][f"{NS}:hearts_reset"] = {"remove": {"component_groups": groups}}
    dump(os.path.join(BP, "entities", "player.json"), d)


if __name__ == "__main__":
    manifests()
    items()
    recipes()
    player()
    print("generated", len(ITEMS), "items,", len(RECIPES), "recipes")
