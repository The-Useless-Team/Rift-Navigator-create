#!/usr/bin/env python3
"""Ritual to force one's way into The Rift (dimension/ritual): models of blockbench/ritual/*.bbmodel, ruin of the End, loot, tags, texts.
Run from the root: python tools/make_ritual.py"""
import base64
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import make_invasion  # noqa: E402
from make_terrain import ASSETS, DATA, NS, RES, ids, merge_tag, write  # noqa: E402

SRC = Path(__file__).resolve().parent.parent / "blockbench/ritual"
ALTAR = "beckoning_altar"
# Ruins on the outer islands of the End: average distance between two attempts and minimum, in chunks; slopes and islets refuse many of them
SPACING, SEPARATION = 14, 5
# therift:title font of the plates: no comma, no parentheses, no circumflex on i, u, a
LANG = {
    f"block.{NS}.{ALTAR}": ("Beckoning Altar", "Beckoning Altar"),
    f"block.{NS}.{ALTAR}.hint": ("Une main ouverte. Elle attend.", "An open hand. It is waiting."),
    f"entity.{NS}.rift_host": ("La créature de la faille", "The Rift Creature"),
    f"entity.{NS}.ritual_rift": ("Faille", "Rift"),
    f"message.{NS}.ritual.asleep": ("La main dort encore", "The hand is still asleep"),
    f"message.{NS}.ritual.elsewhere": ("La main ne se tend pas ici", "The hand does not reach out here"),
    f"message.{NS}.ritual.covered": ("La main a besoin de place au-dessus d'elle", "The hand needs room above it"),
    f"message.{NS}.ritual.empty": ("La main attend un noyau de faille", "The hand is waiting for a rift core"),
    f"voice.{NS}.welcome_1": ("On tombe chez moi. On s'y échoue. Personne ne frappe à la porte.",
                              "They fall into my home. They wash up in it. No one ever knocks."),
    f"voice.{NS}.welcome_2": ("Toi, tu as frappé.", "You knocked."),
    f"voice.{NS}.welcome_3": ("C'est nouveau. Ça m'amuse déjà.", "That is new. I am amused already."),
    f"voice.{NS}.welcome_4": ("Entre, petite chose. Je te regarde.", "Come in, little thing. I am watching."),
}

# Book of the ruin's chest: the gestures of the ritual, never what it opens. Its author did not go through with it: no one had ever knocked before the player.
# 180 characters per page at most.
BOOK_TITLE = ("La main tendue", "The Outstretched Hand")
BOOK_AUTHOR = "?"
BOOK = [
    ("Elle n'est pas taillée dans la pierre. J'ai posé l'oreille contre la paume : quelque chose y bat, très lentement.",
     "It was not carved out of stone. I laid my ear against the palm: something beats in there, very slowly."),
    ("Tant que le dragon vole, elle dort. Les anciens l'ont gravé partout : la bête tombe d'abord, la main s'éveille ensuite.",
     "As long as the dragon flies, it sleeps. The old ones carved it everywhere: first the beast falls, then the hand wakes."),
    ("Quatre piliers la veillent, un à chaque coin, à trois pas en biais. Chacun est fait de deux pierres qui pleurent, l'une sur l'autre.",
     "Four pillars watch over it, one at each corner, three steps away on the slant. Each is made of two stones that weep, one upon the other."),
    ("Sur chaque pilier, une bougie. Une seule éteinte et rien ne bouge. Effleure la main : elle te montre ce qui lui manque.",
     "On each pillar, a candle. A single one unlit and nothing stirs. Touch the hand: it shows you what it lacks."),
    ("Alors seulement, donne-lui un noyau de faille, au creux de la paume. Elle se referme. Elle ne rend jamais ce qu'on lui donne.",
     "Only then, give it a rift core, in the hollow of its palm. It closes. It never gives back what it is given."),
    ("J'ai tout préparé. Les bougies brûlent, le noyau est dans ma poche. Et je n'ose pas. On ne tend pas la main sans rien attendre en retour.",
     "Everything is ready. The candles burn, the core is in my pocket. And I do not dare. No one holds out a hand without wanting something in return."),
]
LANG[f"book.{NS}.altar.title"] = BOOK_TITLE
LANG.update({f"book.{NS}.altar.page_{n}": page for n, page in enumerate(BOOK, 1)})


def book():
    """Written book whose pages are translatable: everyone reads it in their own language."""
    return {"type": "minecraft:item", "name": "minecraft:written_book", "functions": [{"function": "minecraft:set_components", "components": {
        "minecraft:written_book_content": {"title": BOOK_TITLE[1], "author": BOOK_AUTHOR, "generation": 3, "resolved": True,
                                           "pages": [json.dumps({"translate": f"book.{NS}.altar.page_{n}"}) for n in range(1, len(BOOK) + 1)]},
        "minecraft:custom_name": json.dumps({"translate": f"book.{NS}.altar.title", "italic": False})}}]}


def entry(item, low, high, weight=1):
    return {"type": "minecraft:item", "name": item, "weight": weight,
            "functions": [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": low, "max": high}}]}


def main():
    make_invasion.SRC = SRC
    for name in (ALTAR, "rift_host", "rift_grasp"):
        make_invasion.clip_mesh(name)
    for sheet in json.loads((SRC / "rift_abyss.bbmodel").read_text(encoding="utf-8"))["textures"]:
        (ASSETS / "textures/misc/rift" / sheet["name"]).write_bytes(base64.b64decode(sheet["source"].split(",")[1]))
    write(ASSETS / f"models/block/{ALTAR}.json", {"textures": {"particle": "minecraft:block/crying_obsidian"}})
    write(ASSETS / f"blockstates/{ALTAR}.json", {"variants": {"": {"model": f"{NS}:block/{ALTAR}"}}})
    both = {"rotation": [20, 45, 0], "translation": [0, 1, 0], "scale": [0.3, 0.3, 0.3]}
    write(ASSETS / f"models/item/{ALTAR}.json", {
        "parent": "builtin/entity", "gui_light": "side", "textures": {"particle": "minecraft:block/crying_obsidian"},
        "display": {"gui": {"rotation": [20, 210, 0], "translation": [0, -3.2, 0], "scale": [0.46, 0.46, 0.46]},
                    "ground": {"translation": [0, 2, 0], "scale": [0.3, 0.3, 0.3]}, "fixed": {"translation": [0, -4, 0], "scale": [0.5, 0.5, 0.5]},
                    "thirdperson_righthand": both, "thirdperson_lefthand": both,
                    "firstperson_righthand": {"rotation": [0, 215, 0], "scale": [0.32, 0.32, 0.32]}, "firstperson_lefthand": {"rotation": [0, 215, 0], "scale": [0.32, 0.32, 0.32]}}})
    # what the damaged pillars are missing is always there: three obsidians, two candles, something to light them
    write(DATA / "loot_table/chests/altar_ruin.json", {"type": "minecraft:chest", "pools": [
        {"rolls": 1, "entries": [book()]},
        {"rolls": 1, "entries": [entry("minecraft:crying_obsidian", 3, 4)]},
        {"rolls": 1, "entries": [entry("minecraft:purple_candle", 2, 4)]},
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": "minecraft:flint_and_steel"}]},
        {"rolls": 1, "entries": [entry(f"{NS}:raw_rift", 2, 4, 2), entry(f"{NS}:rift_dust", 2, 5, 2), entry(f"{NS}:rift_core", 1, 1, 1)]},
        {"rolls": {"type": "minecraft:uniform", "min": 1, "max": 3}, "entries": [
            entry("minecraft:ender_pearl", 1, 3, 3), entry("minecraft:chorus_fruit", 2, 6, 3), entry("minecraft:gold_ingot", 1, 4, 2), entry("minecraft:amethyst_shard", 2, 5, 2)]}]})
    write(DATA / "worldgen/structure/altar_ruin.json", {
        "type": f"{NS}:altar_ruin", "biomes": ["minecraft:end_highlands", "minecraft:end_midlands"], "step": "surface_structures", "spawn_overrides": {}, "terrain_adaptation": "none"})
    write(DATA / "worldgen/structure_set/altar_ruins.json", {
        "structures": [{"structure": f"{NS}:altar_ruin", "weight": 1}],
        # never in the chunk of an end city
        "placement": {"type": "minecraft:random_spread", "spacing": SPACING, "separation": SEPARATION, "salt": 70102027, "locate_offset": [8, 0, 8],
                      "exclusion_zone": {"chunk_count": 6, "other_set": "minecraft:end_cities"}}})
    for mod in ("create", "simulated"):
        merge_tag(RES / f"data/{mod}/tags/block/non_movable.json", ids([ALTAR]))
    merge_tag(DATA / "tags/block/left_click.json", ids([ALTAR]))
    for i, lang in enumerate(("fr_fr", "en_us")):
        path = ASSETS / f"lang/{lang}.json"
        known = json.loads(path.read_text(encoding="utf-8"))
        known.pop(f"jei.{NS}.info.{ALTAR}", None)
        known.update({key: texts[i] for key, texts in LANG.items()})
        write(path, known)


if __name__ == "__main__":
    main()
