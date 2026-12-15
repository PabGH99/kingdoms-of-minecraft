"""Writes models, world generation and loot JSON. Run from the project root: python tools/make_data.py"""
import json
import os

ROOT = "src/main/resources"


def write(path, data):
    full = f"{ROOT}/{path}"
    os.makedirs(os.path.dirname(full), exist_ok=True)
    with open(full, "w", encoding="utf8", newline="\n") as f:
        json.dump(data, f, indent=2, ensure_ascii=False)
        f.write("\n")


# --- world generation ---------------------------------------------------------------------------

def village(namespace, name, pool, culture):
    write(f"data/{namespace}/worldgen/structure/village_{name}.json", {
        "type": "kingdoms:village",
        "biomes": f"#{namespace}:has_structure/village_{name}",
        "culture": culture,
        "spawn_overrides": {},
        "start_pool": f"minecraft:village/{pool}/town_centers",
        "step": "surface_structures",
        "terrain_adaptation": "beard_thin",
    })
    return f"{namespace}:village_{name}"


VANILLA = [("plains", "royal"), ("desert", "desert"), ("savanna", "tribal"), ("snowy", "nordic"), ("taiga", "nordic")]
NEW = {
    "jungle": ("tropical", ["minecraft:jungle", "minecraft:sparse_jungle", "minecraft:bamboo_jungle"]),
    "swamp": ("swamp", ["minecraft:swamp"]),
    "badlands": ("mining", ["minecraft:badlands", "minecraft:wooded_badlands"]),
    "forest": ("sylvan", ["minecraft:forest", "minecraft:flower_forest", "minecraft:birch_forest", "minecraft:old_growth_birch_forest", "minecraft:dark_forest"]),
    "beach": ("maritime", ["minecraft:beach"]),
}

structures = [village("minecraft", name, name, culture) for name, culture in VANILLA]
added = []

for name, (culture, biomes) in NEW.items():
    added.append(village("kingdoms", name, "plains", culture))
    write(f"data/kingdoms/tags/worldgen/biome/has_structure/village_{name}.json", {"values": biomes})

write("data/minecraft/tags/worldgen/biome/has_structure/village_taiga.json", {"values": ["minecraft:snowy_taiga"]})
write("data/minecraft/tags/worldgen/structure/village.json", {"values": added})
write("data/minecraft/worldgen/structure_set/villages.json", {
    "placement": {"type": "minecraft:random_spread", "salt": 10387312, "separation": 8, "spacing": 34},
    "structures": [{"structure": structure, "weight": 1} for structure in structures + added],
})


# --- cultures -----------------------------------------------------------------------------------
# data/<namespace>/kingdoms/culture/<name>.json. Village structures name the culture that lives there.

def culture(name, sort, colors, faith, names, materials, **rules):
    start, middle, end, people, dynasties = (part.split("|") for part in names)
    write(f"data/kingdoms/kingdoms/culture/{name}.json", {
        "sort": sort, **rules, "colors": colors.split(), "faith": f"kingdoms:{faith}",
        "names": {"start": start, "middle": middle, "end": end, "people": people, "dynasties": dynasties}, "materials": materials})

culture("royal", 10, "blue red purple", "sun",
        ("Val|Mont|Cor|Al|Bel|Ser|Ar|Ros|Cast|Mar|Fior|Gran", "do|te|a|e|var|le|bo|ra", "ria|mara|lia|fort|bona|dor|monte|castro|chiara|regia", "Aldovino|Teodora|Guglielmo|Isabella|Ruggero|Matilde|Federico|Costanza|Lotario|Beatrice|Ottone|Eleonora", "di Valmora|Montefalco|della Rocca|Altavilla|Corvino|Belmonte|Serravalle"),
        {'plinth': ['polished_andesite', 'stone_bricks'], 'wall': ['stone_bricks', 'cracked_stone_bricks'], 'rampart': ['stone_bricks', 'cobblestone', 'cracked_stone_bricks', 'mossy_stone_bricks'], 'road': ['dirt_path', 'gravel', 'cobblestone'], 'trim': 'chiseled_stone_bricks', 'pillar': 'dark_oak_log', 'floor': 'spruce_planks', 'inlay': 'polished_andesite', 'roof_block': 'deepslate_tiles', 'roof_stairs': 'deepslate_tile_stairs', 'roof_slab': 'deepslate_tile_slab', 'stone': 'stone_brick', 'wood': 'dark_oak', 'glass': 'glass_pane', 'light': 'lantern', 'roof': 'gable'},
        castle='royal', trait={'patience': 0.4, 'majesty': 0.5}, yields={'food': 1.15})
culture("nordic", 20, "blue gray cyan black", "moon",
        ("Skol|Hjal|Varg|Thor|Eis|Frost|Bjor|Ulf|Grim|Sten|Hrafn", "a|en|e|in", "heim|gard|vik|stad|fjell|holm|borg|dal", "Sigurd|Astrid|Harald|Freydis|Ragnvald|Ingrid|Leif|Solveig|Torsten|Gunnhild", "Ulfsen|Járnhand|Stormborn|Hvitserk|Skjold|Vetrfolk"),
        {'plinth': ['cobbled_deepslate', 'cobblestone'], 'wall': ['spruce_planks', 'stripped_spruce_wood'], 'rampart': ['cobblestone', 'cobbled_deepslate', 'mossy_cobblestone', 'polished_andesite'], 'road': ['dirt_path', 'gravel', 'coarse_dirt'], 'trim': 'stripped_dark_oak_log', 'pillar': 'spruce_log', 'floor': 'dark_oak_planks', 'inlay': 'polished_deepslate', 'roof_block': 'dark_oak_planks', 'roof_stairs': 'dark_oak_stairs', 'roof_slab': 'dark_oak_slab', 'stone': 'cobblestone', 'wood': 'spruce', 'glass': 'glass_pane', 'light': 'lantern', 'roof': 'steep'},
        castle='nordic', trait={'infantry': 0.15}, yields={'wood': 1.3, 'iron': 1.15, 'food': 0.95})
culture("desert", 30, "cyan red brown", "sun",
        ("Qas|Zah|Al-|Sahr|Mir|Taz|Jeb|Ras|Nur", "ar|i|a|em|ou", "rah|zim|bad|dun|hara|met|sira|qand", "Samir|Zahra|Tariq|Layla|Idris|Amina|Khalid|Nadira|Yusuf|Soraya", "al-Zahir|al-Nasir|ibn Qasr|al-Rimal|al-Shams|ibn Mirza"),
        {'plinth': ['sandstone', 'cut_sandstone'], 'wall': ['smooth_sandstone', 'cut_sandstone'], 'rampart': ['sandstone', 'cut_sandstone', 'smooth_sandstone'], 'road': ['smooth_sandstone', 'sand', 'sandstone'], 'trim': 'chiseled_sandstone', 'pillar': 'cut_sandstone', 'floor': 'cut_sandstone', 'inlay': 'blue_glazed_terracotta', 'roof_block': 'waxed_oxidized_cut_copper', 'roof_stairs': 'smooth_sandstone_stairs', 'roof_slab': 'smooth_sandstone_slab', 'stone': 'sandstone', 'wood': 'acacia', 'glass': 'orange_stained_glass_pane', 'light': 'lantern', 'roof': 'flat'},
        castle='desert', trait={'thrift': 0.7, 'voyage': 1.15}, yields={'stone': 1.3, 'wood': 0.5, 'food': 0.9}, miners=True)
culture("tropical", 40, "green red cyan", "root",
        ("Ix|Chak|Tul|Pal|Co|Yax|Uax|Kal|Bal", "a|en|i|ac|u", "mul|tun|cab|huil|tan|pec|lum|kal", "Itzam|Ixchel|Balam|Nicté|Kinich|Sacnité|Pacal|Yatzil|Chaac|Itzel", "Balamté|Kukul|Ek'Chuah|Nohoch|Yaxkin"),
        {'plinth': ['mossy_cobblestone', 'cobblestone'], 'wall': ['bamboo_planks', 'jungle_planks', 'bamboo_mosaic'], 'rampart': ['mossy_stone_bricks', 'stone_bricks', 'mossy_cobblestone'], 'road': ['dirt_path', 'mossy_cobblestone', 'rooted_dirt'], 'trim': 'stripped_jungle_log', 'pillar': 'jungle_log', 'floor': 'jungle_planks', 'inlay': 'bamboo_mosaic', 'roof_block': 'jungle_planks', 'roof_stairs': 'jungle_stairs', 'roof_slab': 'jungle_slab', 'stone': 'mossy_cobblestone', 'wood': 'jungle', 'glass': 'green_stained_glass_pane', 'light': 'lantern', 'roof': 'hip'},
        castle='tropical', trait={'growth': 0.12, 'renewal': 1}, yields={'wood': 1.3, 'food': 1.1, 'stone': 0.9, 'iron': 0.9, 'tools': 0.9}, houses={'wood': 'jungle', 'stone': 'mossy_cobblestone', 'swaps': {'white_terracotta': 'bamboo_planks'}})
culture("tribal", 50, "red brown black", "ember",
        ("Za|Mbu|Ko|Tum|Ka|Nya|Sho|Lu|Ndo", "ra|ba|ma|ka|lu|n", "ngo|ri|ndu|wana|ko|mbe|sha|nda", "Jabari|Amara|Kwame|Zuri|Tendai|Nala|Sekou|Adia|Chike|Imani", "Simbara|wa Moto|Ndovu|Asante|Kifaru"),
        {'plinth': ['packed_mud', 'terracotta'], 'wall': ['terracotta', 'orange_terracotta', 'packed_mud'], 'rampart': ['mud_bricks', 'packed_mud', 'terracotta'], 'road': ['dirt_path', 'coarse_dirt', 'packed_mud'], 'trim': 'stripped_acacia_log', 'pillar': 'acacia_log', 'floor': 'acacia_planks', 'inlay': 'red_terracotta', 'roof_block': 'acacia_planks', 'roof_stairs': 'acacia_stairs', 'roof_slab': 'acacia_slab', 'stone': 'mud_brick', 'wood': 'acacia', 'glass': 'orange_stained_glass_pane', 'light': 'lantern', 'roof': 'hip'},
        castle='tribal', trait={'cavalry_cost': 0.6, 'cavalry_pace': 1.15, 'horses': 3}, yields={'food': 1.15, 'iron': 1.05})
culture("swamp", 60, "green purple brown", "moon",
        ("Mor|Bra|Fang|Lim|Tor|Mel|Nev|Cro|Slu", "a|o|gue|ma|bo", "morta|stagno|fen|marsh|nera|gora|mire|bruma", "Morwen|Bogdan|Nerissa|Oswin|Lilith|Garrick|Hesper|Dorran|Maeve|Corvin", "Acquanera|Vischio|Fosca|Torbiera|Ranocchi"),
        {'plinth': ['mossy_cobblestone', 'mud_bricks'], 'wall': ['mud_bricks', 'packed_mud'], 'rampart': ['mossy_cobblestone', 'mud_bricks', 'mossy_stone_bricks'], 'road': ['packed_mud', 'muddy_mangrove_roots', 'coarse_dirt'], 'trim': 'stripped_mangrove_log', 'pillar': 'mangrove_log', 'floor': 'mangrove_planks', 'inlay': 'polished_tuff', 'roof_block': 'mangrove_planks', 'roof_stairs': 'mangrove_stairs', 'roof_slab': 'mangrove_slab', 'stone': 'mud_brick', 'wood': 'mangrove', 'glass': 'brown_stained_glass_pane', 'light': 'soul_lantern', 'roof': 'steep'},
        castle='swamp', trait={'poison': 5}, yields={'wood': 1.2, 'food': 1.1, 'stone': 0.9, 'iron': 0.9}, houses={'wood': 'mangrove', 'stone': 'mud_bricks', 'stone_family': 'mud_brick', 'swaps': {'white_terracotta': 'packed_mud'}})
culture("mining", 70, "gray red black", "ember",
        ("Kar|Dun|Fer|Roc|Gol|Bar|Gran|Cu|Khaz", "ra|a|o|en|gr", "drum|rossa|grim|pietra|vena|kuldur|forgia|rupe", "Durin|Brunilde|Thrain|Helga|Orsk|Dagna|Balgrim|Frida|Gorm|Hilda", "Mazzaferro|Scavaroccia|Barbarame|Pietraviva|Forgiascura"),
        {'plinth': ['polished_deepslate', 'deepslate_tiles'], 'wall': ['deepslate_bricks', 'cracked_deepslate_bricks'], 'rampart': ['deepslate_bricks', 'cobbled_deepslate', 'cracked_deepslate_bricks', 'polished_tuff'], 'road': ['gravel', 'cobbled_deepslate', 'polished_tuff'], 'trim': 'chiseled_deepslate', 'pillar': 'polished_basalt', 'floor': 'polished_deepslate', 'inlay': 'waxed_cut_copper', 'roof_block': 'waxed_cut_copper', 'roof_stairs': 'waxed_cut_copper_stairs', 'roof_slab': 'waxed_cut_copper_slab', 'stone': 'deepslate_brick', 'wood': 'dark_oak', 'glass': 'gray_stained_glass_pane', 'light': 'lantern', 'roof': 'flat'},
        castle='mining', trait={'materials': 0.8, 'labour': 0.8}, yields={'iron': 1.6, 'stone': 1.4, 'food': 0.85, 'wood': 0.7, 'tools': 0.7}, houses={'wood': 'dark_oak', 'stone': 'red_sandstone', 'swaps': {'white_terracotta': 'orange_terracotta'}}, miners=True)
culture("sylvan", 80, "green brown lime", "root",
        ("Sil|Ael|Lor|Fae|Ny|Thal|Elan|Ver|Bos", "a|e|i|we|ri", "lien|dell|vara|mir|thil|fronda|selva|dris", "Faelar|Sylvara|Thalion|Elowen|Aerin|Lireth|Caladwen|Rowan|Ilaria|Oberon", "Fogliargento|Rovereto|Ombraverde|Alboreto|Biancospino"),
        {'plinth': ['mossy_stone_bricks', 'mossy_cobblestone'], 'wall': ['birch_planks', 'stripped_birch_wood'], 'rampart': ['mossy_stone_bricks', 'stone_bricks', 'mossy_cobblestone'], 'road': ['dirt_path', 'moss_block', 'podzol'], 'trim': 'stripped_birch_log', 'pillar': 'dark_oak_log', 'floor': 'birch_planks', 'inlay': 'moss_block', 'roof_block': 'dark_oak_planks', 'roof_stairs': 'dark_oak_stairs', 'roof_slab': 'dark_oak_slab', 'stone': 'mossy_stone_brick', 'wood': 'birch', 'glass': 'lime_stained_glass_pane', 'light': 'lantern', 'roof': 'gable'},
        castle='sylvan', trait={'learning': 0.5}, yields={'wood': 1.4, 'stone': 0.8}, houses={'wood': 'birch', 'stone': 'mossy_cobblestone', 'swaps': {'oak_stairs': 'dark_oak_stairs', 'oak_slab': 'dark_oak_slab'}})
culture("maritime", 90, "blue cyan light_blue", "tide",
        ("Por|Mar|Cal|Sal|Lib|Cor|On|Mir|Ven", "to|e|a|pi|du", "mare|lido|onda|faro|brezza|scoglio|nave|perla", "Marino|Nerea|Doria|Ondina|Andrea|Perla|Corrado|Serena|Nettuno|Galatea", "Dandolo|Altomare|Delfino|Tempesta|Corallo|Mezzavela"),
        {'plinth': ['prismarine_bricks', 'prismarine'], 'wall': ['calcite', 'polished_diorite'], 'rampart': ['polished_diorite', 'calcite'], 'road': ['gravel', 'sand', 'prismarine'], 'trim': 'dark_prismarine', 'pillar': 'stripped_oak_log', 'floor': 'oak_planks', 'inlay': 'prismarine_bricks', 'roof_block': 'dark_prismarine', 'roof_stairs': 'dark_prismarine_stairs', 'roof_slab': 'dark_prismarine_slab', 'stone': 'prismarine', 'wood': 'oak', 'glass': 'light_blue_stained_glass_pane', 'light': 'lantern', 'roof': 'hip'},
        castle='maritime', trait={'trade': 0.25, 'voyage': 1.15}, yields={'food': 1.2, 'stone': 0.9}, houses={'stone': 'diorite', 'swaps': {'white_terracotta': 'calcite', 'oak_stairs': 'dark_prismarine_stairs', 'oak_slab': 'dark_prismarine_slab'}})

# What people believe in: data/<namespace>/kingdoms/faith/<name>.json
for at, (name, color) in enumerate((("sun", "#E0A526"), ("moon", "#8FA3D9"), ("root", "#5F9149"), ("tide", "#3E8E9C"), ("ember", "#B5482A"))):
    write(f"data/kingdoms/kingdoms/faith/{name}.json", {"sort": (at + 1) * 10, "color": color})


# --- loot ---------------------------------------------------------------------------------------

def entry(item, low, high, weight):
    return {"type": "minecraft:item", "name": f"minecraft:{item}", "weight": weight,
            "functions": [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": low, "max": high}}]}


for level in range(5):
    entries = [entry("gold_ingot", 1, 2 + level, 10), entry("gold_nugget", 4, 12 + level * 4, 8), entry("iron_ingot", 1, 3 + level, 10),
               entry("bread", 2, 5, 6), entry("emerald", 1, 1 + level, 4), entry("arrow", 4, 16, 5)]
    if level >= 2:
        entries += [entry("diamond", 1, level - 1, 2), entry("golden_apple", 1, 1, 2), entry("experience_bottle", 1, 4, 4)]
    if level >= 3:
        entries += [entry("gold_block", 1, 1, 2), entry("saddle", 1, 1, 2), entry("enchanted_golden_apple", 1, 1, 1) if level == 4 else entry("name_tag", 1, 1, 2)]
    write(f"data/kingdoms/loot_table/chests/treasury_{level}.json", {
        "type": "minecraft:chest",
        "pools": [{"rolls": {"type": "minecraft:uniform", "min": 3 + level, "max": 5 + level}, "entries": entries}],
        "random_sequence": f"kingdoms:chests/treasury_{level}",
    })

write("data/kingdoms/loot_table/blocks/throne.json", {
    "type": "minecraft:block",
    "pools": [{"rolls": 1.0, "conditions": [{"condition": "minecraft:survives_explosion"}], "entries": [{"type": "minecraft:item", "name": "kingdoms:throne"}]}],
    "random_sequence": "kingdoms:blocks/throne",
})
write("data/minecraft/tags/block/mineable/axe.json", {"values": ["kingdoms:throne", "kingdoms:warehouse"]})
write("data/kingdoms/recipe/throne.json", {
    "type": "minecraft:crafting_shaped",
    "category": "building",
    "key": {"G": "minecraft:gold_ingot", "W": "minecraft:red_wool", "P": "#minecraft:planks"},
    "pattern": ["GWG", "PWP", "PPP"],
    "result": {"id": "kingdoms:throne"},
})


# --- professions --------------------------------------------------------------------------------
# The same files an add-on would write in its own namespace: data/<namespace>/kingdoms/profession/<name>.json

def specialty(id, **effects):
    return {"id": id, **effects}


def profession(name, sort, tool, outfit, activity, *, blocks=None, **trade):
    work = {"activity": activity}
    if blocks:
        work["blocks"] = f"#kingdoms:workplace/{blocks}"
    write(f"data/kingdoms/kingdoms/profession/{name}.json", {
        "sort": sort, "tool": f"minecraft:{tool}", "outfit": f"minecraft:textures/entity/villager/profession/{outfit}.png", "work": work, **trade,
    })


profession("farmer", 10, "iron_hoe", "farmer", "harvest", produces={"food": 7}, wage=0.08, share=1.0, places=5, places_per_level=3, suits=["agricultural"],
           specialties=[specialty("reaper", output=1.15), specialty("ploughman", output=1.1)])
profession("breeder", 20, "wheat", "shepherd", "tend", produces={"food": 6}, wage=0.08, share=0.45, places=2, places_per_level=2, suits=["agricultural"],
           specialties=[specialty("shepherd", output=1.15), specialty("butcher", output=1.12)])
profession("fisher", 30, "fishing_rod", "fisherman", "fish", produces={"food": 6}, wage=0.08, share=0.45, suits=["agricultural"],
           source={"biomes": "#kingdoms:rich_in/fish", "richness": 700, "everywhere": 0.06, "regrowth": 0.07},
           specialties=[specialty("netmaker", output=1.2), specialty("sailor", output=1.05, travel=0.6)])
profession("lumberjack", 40, "iron_axe", "fletcher", "fell", produces={"wood": 6}, wage=0.1, share=0.22,
           source={"biomes": "#kingdoms:rich_in/wood", "richness": 900, "everywhere": 0.12, "regrowth": 0.03},
           specialties=[specialty("feller", output=1.2), specialty("ranger", output=1.05, travel=0.6)])
profession("miner", 50, "iron_pickaxe", "toolsmith", "hew", blocks="miner", produces={"iron": 1.5, "stone": 2.5}, wage=0.14, share=0.2, suits=["mining"],
           source={"biomes": "#kingdoms:rich_in/ore", "richness": 900, "everywhere": 0.35},
           specialties=[specialty("ironfinder", output=1.2), specialty("caver", output=1.05, travel=0.6)])
profession("mason", 60, "stone_pickaxe", "mason", "hew", blocks="mason", produces={"stone": 7}, wage=0.1, share=0.16, suits=["mining"],
           source={"biomes": "#kingdoms:rich_in/stone", "richness": 4000, "everywhere": 0.4},
           specialties=[specialty("quarryman", output=1.2), specialty("stonecutter", output=1.12)])
profession("smith", 70, "iron_ingot", "weaponsmith", "craft", blocks="smith", produces={"tools": 1.2}, consumes={"iron": 1, "wood": 0.5}, wage=0.16, share=0.14,
           places=1, places_per_level=1, suits=["mining", "military"], specialties=[specialty("armourer", output=1.15), specialty("thrifty", consumption=0.7)])
profession("merchant", 80, "emerald", "librarian", "stroll", coins=1.4, wage=0.1, share=0.12, places=1, places_per_level=1, suits=["commercial"],
           specialties=[specialty("haggler", output=1.25), specialty("shopkeeper", output=1.15)])
profession("guard", 90, "iron_sword", "armorer", "patrol", order=14, wage=0.14, share=0.1, places=1, places_per_level=1, suits=["military"],
           specialties=[specialty("watchman", output=1.25), specialty("peacekeeper", output=1.15)])
profession("builder", 100, "bricks", "leatherworker", "build", building=1, wage=0.1, share=0, places=2, places_per_level=2,
           specialties=[specialty("carpenter", output=1.2), specialty("foreman", output=1.15)])


# --- buildings ----------------------------------------------------------------------------------
# Again the same files an add-on would write: data/<namespace>/kingdoms/building/<name>.json
# All numbers are provisional: the design document does not set any.

def stage(coins, labour, *, hands=3, upkeep=0, effects=None, **materials):
    data = {"materials": materials, "coins": coins, "labour": labour, "hands": hands, "effects": effects or {}}
    if upkeep:
        data["upkeep"] = round(upkeep * 2, 1)
    return data


def building(name, sort, icon, purpose, look, *stages, **rules):
    # Better buildings are for realms that have some money put aside.
    for i, each in enumerate(stages):
        each["coins"] *= i + 1
    write(f"data/kingdoms/kingdoms/building/{name}.json", {"sort": sort, "icon": f"minecraft:{icon}", "purpose": purpose, "look": look, **rules, "stages": list(stages)})


def hall(width, depth, *furnishing, storeys=1, banners=False):
    return {"shape": "hall", "width": width, "depth": depth, "storeys": storeys, "banners": banners,
            "furnishing": [piece if isinstance(piece, dict) else f"minecraft:{piece}" for piece in furnishing]}


def pile(kind):
    return {"Name": "kingdoms:goods", "Properties": {"kind": kind}}


def home(trade):
    return f"kingdoms:{trade}"


building("house", 10, "oak_door", "housing", hall(9, 9, "white_bed", "crafting_table", "red_bed", "chest", "furnace", "bookshelf", "loom"),
         stage(12, 4, wood=30, stone=20, effects={"housing": 6}),
         stage(15, 5, wood=40, stone=30, effects={"housing": 12}), limit=3, limit_per_level=1)
building("farm", 20, "wheat", "food", {"shape": "farm", "width": 15, "depth": 11},
         stage(10, 3, wood=25, stone=5, tools=2, effects={"places": {home("farmer"): 4, home("breeder"): 2}}),
         stage(15, 4, wood=30, stone=20, tools=4, effects={"places": {home("farmer"): 6, home("breeder"): 4}, "output": {home("farmer"): 0.1}}),
         suits=["agricultural"], limit=3)
building("granary", 30, "hay_block", "storage", hall(9, 11, pile("food"), pile("food"), "barrel", pile("food"), pile("food"), "composter", pile("food"), "barrel", pile("food")),
         stage(15, 4, wood=40, stone=15, effects={"storage": {"food": 400}}),
         stage(20, 5, wood=50, stone=30, effects={"storage": {"food": 900}}), suits=["agricultural"], limit=2)
building("ore_depot", 40, "raw_iron", "storage", hall(9, 11, pile("stone"), pile("stone"), "barrel", pile("stone"), pile("iron"), pile("stone"), pile("stone"), "barrel", pile("stone")),
         stage(15, 4, wood=30, stone=40, effects={"storage": {"stone": 300, "iron": 200}}),
         stage(20, 5, wood=40, stone=60, effects={"storage": {"stone": 700, "iron": 450}}), suits=["mining"], limit=2)
building("craft_depot", 50, "barrel", "storage", hall(9, 11, pile("wood"), pile("wood"), "crafting_table", pile("tools"), pile("wood"), "barrel", pile("wood"), pile("tools"), pile("wood")),
         stage(15, 4, wood=40, stone=25, effects={"storage": {"wood": 300, "tools": 100}}),
         stage(20, 5, wood=50, stone=40, effects={"storage": {"wood": 700, "tools": 250}}), limit=2)
building("forge", 60, "anvil", "craft", hall(9, 9, "blast_furnace", "anvil", "grindstone", "furnace", "smithing_table", "cauldron", "barrel"),
         stage(25, 6, wood=20, stone=50, iron=15, upkeep=0.4, effects={"places": {home("smith"): 2}, "output": {home("smith"): 0.15}}),
         stage(35, 8, wood=30, stone=70, iron=30, upkeep=0.8, effects={"places": {home("smith"): 4}, "output": {home("smith"): 0.3}}), suits=["mining", "military"])
building("mine", 70, "iron_pickaxe", "craft", {"shape": "mine", "width": 11, "depth": 13},
         stage(25, 6, wood=40, stone=20, iron=10, tools=4, upkeep=0.4,
               effects={"places": {home("miner"): 2, home("mason"): 2}, "output": {home("miner"): 0.25, home("mason"): 0.2}}),
         stage(40, 8, wood=60, stone=40, iron=20, tools=8, upkeep=0.8,
               effects={"places": {home("miner"): 4, home("mason"): 4}, "output": {home("miner"): 0.45, home("mason"): 0.35}}), suits=["mining"])
building("market", 80, "emerald", "trade", {"shape": "market", "width": 13, "depth": 13},
         stage(30, 5, wood=40, stone=30, upkeep=0.4, effects={"places": {home("merchant"): 3}, "output": {home("merchant"): 0.15}}),
         stage(45, 7, wood=60, stone=50, upkeep=0.8, effects={"places": {home("merchant"): 5}, "output": {home("merchant"): 0.3}}), suits=["commercial"])
# The only building that needs the sea. A merchant and a fisherman find work on the quay.
building("harbour", 85, "oak_chest_boat", "trade", {"shape": "harbour", "width": 11, "depth": 19},
         stage(35, 7, wood=90, stone=50, iron=5, upkeep=0.5, effects={"harbour": 1, "trade": 0.1, "places": {home("merchant"): 1, home("fisher"): 2}}),
         stage(50, 10, wood=130, stone=80, iron=12, upkeep=1.0, effects={"harbour": 2, "trade": 0.2, "places": {home("merchant"): 2, home("fisher"): 4}}),
         suits=["commercial"], coastal=True, limit=1)
building("barracks", 90, "iron_sword", "defence", hall(13, 11, "red_bed", "red_bed", "red_bed", "red_bed", "grindstone", "barrel", "target", "chest", banners=True),
         stage(35, 8, wood=40, stone=60, iron=15, upkeep=0.6, effects={"garrison": 4, "places": {home("guard"): 2}, "training": 0.5, "defence": 0.1}),
         stage(50, 10, wood=60, stone=80, iron=30, upkeep=1.2, effects={"garrison": 8, "places": {home("guard"): 4}, "training": 1.0, "defence": 0.15}),
         stage(60, 12, hands=4, wood=80, stone=110, iron=45, upkeep=1.6, effects={"garrison": 12, "places": {home("guard"): 5}, "training": 1.4, "defence": 0.2}), suits=["military"])
building("tower", 100, "bow", "defence", {"shape": "tower"},
         stage(30, 8, wood=20, stone=80, iron=5, upkeep=0.2, effects={"garrison": 2, "defence": 0.15}),
         stage(35, 8, wood=25, stone=90, iron=10, upkeep=0.3, effects={"garrison": 3, "defence": 0.25}), suits=["military"], limit=2, limit_per_level=1)
# Where the people take cover when there is an enemy at the gate.
building("keep", 101, "stone_bricks", "defence", hall(11, 11, "red_bed", "red_bed", pile("food"), "barrel", "grindstone", pile("iron"), "fletching_table", "chest", "target", storeys=2, banners=True),
         stage(60, 12, hands=4, wood=60, stone=160, iron=25, upkeep=0.8, effects={"garrison": 4, "defence": 0.4, "storage": {"food": 150}}),
         stage(80, 15, hands=4, wood=80, stone=220, iron=45, upkeep=1.4, effects={"garrison": 8, "defence": 0.8, "storage": {"food": 300}}), suits=["military"], limit=1, min_level=2)
building("training_ground", 102, "target", "defence", {"shape": "yard", "width": 13, "depth": 13},
         stage(20, 4, wood=35, stone=15, iron=4, upkeep=0.2, effects={"training": 0.5}),
         stage(30, 6, wood=50, stone=30, iron=10, upkeep=0.4, effects={"training": 1.0}), suits=["military"])
building("stables", 104, "saddle", "defence", {"shape": "stables", "width": 15, "depth": 13},
         stage(30, 6, wood=60, stone=20, iron=5, upkeep=0.4, effects={"stables": 3, "places": {home("breeder"): 1}}),
         stage(40, 8, wood=80, stone=40, iron=12, upkeep=0.8, effects={"stables": 6, "places": {home("breeder"): 2}}), suits=["military", "agricultural"], min_level=1)
building("armoury", 106, "shield", "defence", hall(9, 11, pile("iron"), "barrel", pile("food"), "grindstone", pile("tools"), "barrel", pile("iron"), "smithing_table", pile("food"), banners=True),
         stage(25, 5, wood=35, stone=45, iron=10, upkeep=0.3, effects={"rations": 3, "storage": {"iron": 100, "tools": 60}}),
         stage(35, 7, wood=50, stone=70, iron=20, upkeep=0.6, effects={"rations": 7, "storage": {"iron": 250, "tools": 150}}), suits=["military"])
building("library", 110, "bookshelf", "learning", hall(11, 11, "bookshelf", "bookshelf", "lectern", "bookshelf", "bookshelf", "bookshelf", "cartography_table", "bookshelf", "bookshelf", "bookshelf"),
         stage(30, 6, wood=60, stone=20, upkeep=0.4, effects={"learning": 0.5}),
         stage(45, 8, wood=90, stone=40, upkeep=0.8, effects={"learning": 1.0}), min_level=1)
building("hospital", 120, "brewing_stand", "welfare", hall(13, 11, "white_bed", "white_bed", "white_bed", "white_bed", "cauldron", "brewing_stand", "barrel", "bookshelf"),
         stage(35, 7, wood=40, stone=40, iron=5, upkeep=0.5, effects={"comfort": 3, "growth": 0.1}),
         stage(50, 9, wood=60, stone=60, iron=10, upkeep=1.0, effects={"comfort": 6, "growth": 0.2}))
building("town_hall", 130, "bell", "administration", hall(13, 13, "bookshelf", "lectern", "bookshelf", "bookshelf", "cartography_table", "bookshelf", "barrel", "bookshelf", "chest", storeys=2, banners=True),
         stage(60, 10, hands=4, wood=60, stone=80, iron=10, upkeep=0.6, effects={"sites": 1, "taxes": 0.08, "comfort": 2}),
         stage(80, 12, hands=4, wood=80, stone=120, iron=20, upkeep=1.2, effects={"sites": 2, "taxes": 0.15, "comfort": 3}), min_level=1)

# These have to be thought of first: see the technologies below.
building("bank", 82, "gold_ingot", "trade", hall(11, 11, "barrel", "chest", "lectern", "gold_block", "chest", "barrel", "cartography_table", "chest", storeys=2, banners=True),
         stage(60, 8, wood=40, stone=90, iron=20, upkeep=0.4, effects={"taxes": 0.1, "trade": 0.12}),
         stage(80, 10, wood=60, stone=130, iron=35, upkeep=0.8, effects={"taxes": 0.18, "trade": 0.2}), suits=["commercial"], min_level=1, technology="kingdoms:coinage")
building("university", 115, "enchanted_book", "learning", hall(15, 13, "bookshelf", "lectern", "bookshelf", "bookshelf", "brewing_stand", "bookshelf", "cartography_table", "bookshelf", storeys=2),
         stage(70, 12, hands=4, wood=110, stone=110, iron=10, upkeep=0.8, effects={"learning": 1.2}),
         stage(90, 14, hands=4, wood=150, stone=160, iron=20, upkeep=1.3, effects={"learning": 2.2, "comfort": 1}), min_level=2, technology="kingdoms:philosophy")
building("baths", 122, "water_bucket", "welfare", hall(13, 13, "cauldron", "cauldron", "barrel", "cauldron", "cauldron", "cauldron", "barrel", "cauldron"),
         stage(50, 9, wood=30, stone=130, iron=10, upkeep=0.5, effects={"comfort": 4, "growth": 0.08}),
         stage(65, 11, wood=40, stone=180, iron=20, upkeep=0.9, effects={"comfort": 7, "growth": 0.14}), min_level=1, technology="kingdoms:engineering")


# --- wonders ------------------------------------------------------------------------------------
# One of each in the whole world. Their effects reach every town of the realm that holds them.

def wonder(name, sort, icon, purpose, look, technology, effects, **rules):
    materials = {"wood": 250, "stone": 550, "iron": 70, "tools": 20, **rules.pop("materials", {})}
    rules.setdefault("min_level", 2)
    building(name, sort, icon, purpose, look, stage(rules.pop("coins", 450), rules.pop("labour", 70), hands=8, upkeep=1, effects=effects, **materials),
             technology=f"kingdoms:{technology}", wonder=True, **rules)


wonder("great_cathedral", 200, "bell", "welfare", {"shape": "cathedral", "width": 21, "depth": 31}, "philosophy", {"comfort": 7, "growth": 0.05})
wonder("colossus", 210, "golden_helmet", "administration", {"shape": "colossus", "width": 15, "depth": 15, "banners": True}, "engineering", {"taxes": 0.12, "comfort": 3},
       materials={"stone": 650, "iron": 130})
wonder("imperial_library", 220, "knowledge_book", "learning",
       hall(21, 21, "bookshelf", "bookshelf", "bookshelf", "lectern", "bookshelf", "bookshelf", "bookshelf", "cartography_table", storeys=4, banners=True), "philosophy", {"learning": 1.2},
       materials={"wood": 600, "stone": 350})
wonder("impregnable_fortress", 230, "netherite_chestplate", "defence", {"shape": "fortress", "width": 27, "depth": 27, "banners": True}, "siegecraft",
       {"defence": 0.6, "garrison": 5, "training": 0.3}, materials={"stone": 800, "iron": 110})
wonder("great_harbour", 240, "nautilus_shell", "trade", {"shape": "harbour", "width": 19, "depth": 29, "banners": True}, "navigation", {"trade": 0.35, "output": {home("fisher"): 0.3}},
       coastal=True, materials={"wood": 650, "stone": 350})
wonder("victory_monument", 250, "golden_sword", "defence", {"shape": "monument", "width": 17, "depth": 11, "banners": True}, "architecture", {"training": 0.6, "comfort": 4, "garrison": 2},
       triumph=True, coins=350, labour=50, materials={"stone": 450, "wood": 120})


# --- technologies -------------------------------------------------------------------------------
# data/<namespace>/kingdoms/technology/<name>.json. Buildings and units name the one they need.

def technology(name, sort, icon, branch, cost, *requires, common=5, coins=None, siege=0, **effects):
    data = {"sort": sort, "icon": f"minecraft:{icon}", "branch": branch, "cost": cost, "coins": round(cost * 0.4) if coins is None else coins}
    if requires:
        data["requires"] = [f"kingdoms:{each}" for each in requires]
    if common < 5:
        data["common"] = common
    if siege:
        data["siege"] = siege
    write(f"data/kingdoms/kingdoms/technology/{name}.json", {**data, "effects": effects})


technology("crop_rotation", 10, "wheat", "trades", 35, common=2, output={home("farmer"): 0.15})
technology("husbandry", 20, "wheat_seeds", "trades", 40, common=3, output={home("breeder"): 0.2}, growth=0.03)
technology("mining_techniques", 30, "iron_pickaxe", "trades", 45, common=3, output={home("miner"): 0.15, home("mason"): 0.15})
technology("irrigation", 40, "water_bucket", "trades", 110, "crop_rotation", output={home("farmer"): 0.15}, growth=0.03)
technology("metallurgy", 50, "blast_furnace", "trades", 130, "mining_techniques", output={home("smith"): 0.25, home("miner"): 0.1})
technology("masonry", 110, "stone_bricks", "building", 45, common=2, output={home("mason"): 0.1}, defence=0.05)
technology("architecture", 120, "scaffolding", "building", 130, "masonry", sites=1)
technology("engineering", 130, "piston", "building", 240, "architecture", "irrigation", output={home("builder"): 0.1}, comfort=1)
technology("writing", 210, "writable_book", "society", 40, common=3, learning=0.2)
technology("coinage", 220, "gold_nugget", "society", 100, "writing", common=4, taxes=0.06)
technology("medicine", 230, "glistering_melon_slice", "society", 110, "writing", common=4, growth=0.05, comfort=1)
technology("navigation", 240, "compass", "society", 130, "writing", trade=0.1, output={home("fisher"): 0.15})
technology("philosophy", 250, "soul_lantern", "society", 240, "medicine", "coinage", learning=0.3)
technology("drill", 310, "target", "war", 45, common=3, training=0.2)
technology("horsemanship", 320, "saddle", "war", 100, "drill", stables=2, output={home("breeder"): 0.1})
technology("logistics", 330, "chest_minecart", "war", 110, "drill", rations=3)
technology("siegecraft", 340, "tnt", "war", 240, "logistics", "masonry", siege=0.5, defence=0.15)


# --- events -------------------------------------------------------------------------------------
# data/<namespace>/kingdoms/event/<name>.json

TRADES = [home(each) for each in ("farmer", "breeder", "fisher", "lumberjack", "miner", "mason", "smith", "merchant", "builder")]


def event(name, sort, icon, weight, *, good=False, **rules):
    write(f"data/kingdoms/kingdoms/event/{name}.json", {"sort": sort, "icon": f"minecraft:{icon}", "good": good, "weight": weight, **rules})


def eased(*names):
    return [f"kingdoms:{each}" for each in names]


event("famine", 10, "dead_bush", 10, days=5, spread=4, mood=-5, stock={"food": -0.3}, effects={"output": {home("farmer"): -0.5, home("breeder"): -0.35, home("fisher"): -0.2}, "comfort": -4},
      eased_by=eased("crop_rotation", "irrigation", "granary"), remedy={"coins": 25})
event("epidemic", 20, "fermented_spider_eye", 8, days=5, spread=5, mood=-6, people=-0.08, when={"min_population": 16}, contagion=0.08,
      effects={"output": {each: -0.25 for each in TRADES}, "growth": -0.2, "comfort": -5}, eased_by=eased("medicine", "hospital", "baths"), remedy={"coins": 20, "materials": {"food": 25}})
event("fire", 30, "campfire", 9, days=3, mood=-5, stock={"wood": -0.35, "food": -0.15, "tools": -0.2}, effects={"comfort": -2}, eased_by=eased("masonry", "engineering"),
      remedy={"materials": {"wood": 15, "stone": 15}})
event("raiders", 40, "crossbow", 9, days=1, action="raid", when={"min_population": 14}, eased_by=eased("tower", "barracks"))
event("trade_crisis", 50, "barrier", 7, days=6, spread=4, mood=-2, when={"min_level": 1}, effects={"trade": -0.5, "taxes": -0.1, "output": {home("merchant"): -0.35}}, eased_by=eased("coinage", "bank"),
      remedy={"coins": 30})
event("incident", 60, "flint_and_steel", 5, action="incident")
event("prosperity", 110, "emerald", 9, good=True, days=6, spread=4, mood=5, when={"min_mood": 60}, effects={"output": {each: 0.15 for each in TRADES}, "trade": 0.2, "growth": 0.1, "comfort": 3})
event("bumper_harvest", 120, "hay_block", 9, good=True, days=4, spread=3, mood=3, stock={"food": 0.15}, effects={"output": {home("farmer"): 0.4, home("breeder"): 0.15}})
event("immigration", 130, "bundle", 9, good=True, people=0.15, when={"min_mood": 50, "room": True}, mood=1)
event("new_deposit", 140, "raw_gold", 6, good=True, mood=4, action="deposit")
event("travelling_scholar", 150, "book", 7, good=True, action="insight")
event("goodwill", 160, "poppy", 5, good=True, action="goodwill")

# --- units --------------------------------------------------------------------------------------
# Again the same files an add-on would write: data/<namespace>/kingdoms/unit/<name>.json

def unit(name, sort, icon, role, health, damage, gear, *, trained=(), **stats):
    if trained:
        stats["from"] = [f"kingdoms:{each}" for each in trained]
    write(f"data/kingdoms/kingdoms/unit/{name}.json", {"sort": sort, "icon": f"minecraft:{icon}", "texture": f"kingdoms:textures/entity/soldier/{name}.png", "role": role,
                                                       "health": health, "damage": damage, "gear": {slot: f"minecraft:{item}" for slot, item in gear.items()}, **stats})


unit("recruit", 10, "stone_sword", "infantry", 20, 1, {"mainhand": "stone_sword"}, wage=0.8, share=0)
unit("swordsman", 20, "iron_sword", "infantry", 26, 2, {"mainhand": "iron_sword"}, trained=["recruit"], coins=5, kit={"iron": 4, "tools": 1}, days=3, wage=1.0, share=3)
unit("archer", 30, "bow", "archer", 20, 2.4, {"mainhand": "bow"}, trained=["recruit"], coins=5, kit={"wood": 8}, days=3, wage=1.0, share=2)
unit("pikeman", 25, "iron_spear", "infantry", 28, 3, {"mainhand": "iron_spear"}, trained=["recruit"], coins=8, kit={"iron": 5, "wood": 4, "tools": 1}, days=4, wage=1.2, share=2.5,
     technology="kingdoms:drill")
unit("cavalry", 40, "iron_horse_armor", "cavalry", 28, 2.5, {"mainhand": "iron_spear", "body": "iron_horse_armor"}, trained=["swordsman"], mounted=True, pace=1.45, coins=20,
     kit={"food": 20, "iron": 8, "tools": 2}, days=5, drill=0.5, wage=1.7, share=1.2, min_level=1)
unit("knight", 45, "golden_horse_armor", "cavalry", 38, 4, {"mainhand": "iron_sword", "offhand": "shield", "body": "golden_horse_armor"}, trained=["cavalry"], mounted=True, pace=1.35, coins=40,
     kit={"food": 20, "iron": 16, "tools": 4}, days=6, drill=1.0, wage=2.4, limit=8, share=0.8, min_level=2, technology="kingdoms:horsemanship")
unit("royal_guard", 50, "golden_helmet", "guard", 36, 3.5, {"mainhand": "iron_axe", "offhand": "shield"}, trained=["swordsman"], coins=30, kit={"iron": 12, "tools": 4}, days=6,
     drill=1.0, wage=2.0, capital=True, limit=6, share=1.5, min_level=2)
unit("crossbowman", 110, "crossbow", "archer", 24, 2.8, {"mainhand": "crossbow"}, hired=True, livery=False, wage=2.0, min_level=1)
unit("marauder", 120, "iron_axe", "infantry", 32, 2.5, {"mainhand": "iron_axe"}, hired=True, livery=False, wage=2.0)

write("data/kingdoms/tags/worldgen/biome/rich_in/wood.json", {"values": ["#minecraft:is_forest", "#minecraft:is_taiga", "#minecraft:is_jungle", "minecraft:swamp",
                                                                         "minecraft:mangrove_swamp", "minecraft:wooded_badlands", "minecraft:grove"]})
write("data/kingdoms/tags/worldgen/biome/rich_in/fish.json", {"values": ["#minecraft:is_ocean", "#minecraft:is_river", "minecraft:mangrove_swamp"]})
write("data/kingdoms/tags/worldgen/biome/rich_in/ore.json", {"values": ["#minecraft:is_mountain", "#minecraft:is_hill", "#minecraft:is_badlands"]})
write("data/kingdoms/tags/worldgen/biome/rich_in/stone.json", {"values": ["#minecraft:is_mountain", "#minecraft:is_hill", "#minecraft:is_badlands", "minecraft:stony_shore",
                                                                          "minecraft:desert"]})
write("data/kingdoms/tags/block/workplace/miner.json", {"values": ["#minecraft:base_stone_overworld", "#minecraft:iron_ores", "#minecraft:coal_ores", "#minecraft:copper_ores"]})
write("data/kingdoms/tags/block/workplace/mason.json", {"values": ["#minecraft:base_stone_overworld", "minecraft:stonecutter", "minecraft:sandstone", "minecraft:terracotta"]})
write("data/kingdoms/tags/block/workplace/smith.json", {"values": ["#minecraft:anvil", "minecraft:smithing_table", "minecraft:blast_furnace", "minecraft:grindstone", "minecraft:furnace"]})
# What players can hand in at a warehouse, and what they get back.
write("data/kingdoms/tags/item/goods/wood.json", {"values": ["#minecraft:logs"]})
write("data/kingdoms/tags/item/goods/stone.json", {"values": ["#minecraft:stone_crafting_materials", "minecraft:stone", "minecraft:sandstone"]})
write("data/kingdoms/tags/item/goods/iron.json", {"values": ["minecraft:iron_ingot", "minecraft:raw_iron"]})


# --- models -------------------------------------------------------------------------------------

def cube(x0, y0, z0, x1, y1, z1, texture, uv=None, shade=True):
    faces = {}
    for face in ("north", "south", "east", "west", "up", "down"):
        faces[face] = {"texture": f"#{texture}"}
        if uv:
            faces[face]["uv"] = uv
    element = {"from": [x0, y0, z0], "to": [x1, y1, z1], "faces": faces}
    if not shade:
        element["shade"] = False
    return element


def box(x0, y0, z0, x1, y1, z1, texture):
    """A cube whose texture keeps one texel per unit even when it leaves the block."""
    def span(a, b):
        a, b = a % 16, a % 16 + (b - a)
        return (a, b) if b <= 16 else (0, min(16, b - a))

    (xa, xb), (za, zb) = span(x0, x1), span(z0, z1)
    ya, yb = span(16 - y1 if y1 <= 16 else 0, (16 - y1 if y1 <= 16 else 0) + (y1 - y0))
    side_x, side_z, flat = [xa, ya, xb, yb], [za, ya, zb, yb], [xa, za, xb, zb]
    faces = {"north": side_x, "south": side_x, "east": side_z, "west": side_z, "up": flat, "down": flat}
    return {"from": [x0, y0, z0], "to": [x1, y1, z1], "faces": {face: {"texture": f"#{texture}", "uv": uv} for face, uv in faces.items()}}


# The throne faces north: its back is on the south side.
throne = [
    box(1, 0, 1, 15, 2, 15, "wood"),
    box(2, 2, 2, 14, 7, 14, "wood"),
    box(1, 2, 1, 3, 9, 3, "gold"), box(13, 2, 1, 15, 9, 3, "gold"),
    box(3, 7, 1.5, 13, 9, 12, "velvet"),
    # arms
    box(1, 9, 1, 3, 13, 3, "wood"), box(13, 9, 1, 15, 13, 3, "wood"),
    box(1, 2, 3, 3, 9, 15, "wood"), box(13, 2, 3, 15, 9, 15, "wood"),
    box(0.5, 13, 0.5, 3.5, 14.5, 12, "gold"), box(12.5, 13, 0.5, 15.5, 14.5, 12, "gold"),
    # back
    box(1, 9, 12, 15, 26, 15, "wood"),
    box(3, 10, 11.5, 13, 24, 12, "velvet"),
    box(0.5, 9, 11.5, 2.5, 28, 15.5, "gold"), box(13.5, 9, 11.5, 15.5, 28, 15.5, "gold"),
    box(2.5, 25, 11.5, 13.5, 27, 15.5, "gold"),
    box(0, 28, 11, 3, 30, 16, "gold"), box(13, 28, 11, 16, 30, 16, "gold"),
    box(5, 27, 12, 11, 29, 15, "gold"), box(7, 29, 12.5, 9, 31, 14.5, "gold"),
    box(7, 27.3, 11.5, 9, 28.7, 12, "velvet"),
]
write("assets/kingdoms/models/block/throne.json", {
    "ambientocclusion": False,
    "textures": {"particle": "kingdoms:block/throne_wood", "wood": "kingdoms:block/throne_wood", "gold": "kingdoms:block/throne_gold", "velvet": "kingdoms:block/throne_velvet"},
    "elements": throne,
    "display": {
        "gui": {"rotation": [30, 225, 0], "translation": [0, -3, 0], "scale": [0.46, 0.46, 0.46]},
        "ground": {"translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25]},
        "fixed": {"translation": [0, -2, 0], "scale": [0.4, 0.4, 0.4]},
        "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.3, 0.3, 0.3]},
        "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.32, 0.32, 0.32]},
        "firstperson_lefthand": {"rotation": [0, 225, 0], "scale": [0.32, 0.32, 0.32]},
    },
})
write("assets/kingdoms/blockstates/throne.json", {"variants": {
    "facing=north": {"model": "kingdoms:block/throne"},
    "facing=east": {"model": "kingdoms:block/throne", "y": 90},
    "facing=south": {"model": "kingdoms:block/throne", "y": 180},
    "facing=west": {"model": "kingdoms:block/throne", "y": 270},
}})
write("assets/kingdoms/items/throne.json", {"model": {"type": "minecraft:model", "model": "kingdoms:block/throne"}})

# The storekeeper's desk, with an open ledger and an inkwell on it.
write("assets/kingdoms/models/block/warehouse.json", {
    "parent": "block/block",
    "textures": {"particle": "kingdoms:block/warehouse_side", "side": "kingdoms:block/warehouse_side", "top": "kingdoms:block/throne_wood", "book": "kingdoms:block/warehouse_book"},
    "elements": [
        box(1, 0, 1, 15, 12, 15, "side"), box(0, 12, 0, 16, 14, 16, "top"),
        {"from": [3, 14, 4], "to": [13, 14.75, 12], "faces": {
            "up": {"texture": "#book", "uv": [0, 0, 16, 12]}, "north": {"texture": "#book", "uv": [0, 14, 16, 16]}, "south": {"texture": "#book", "uv": [0, 14, 16, 16]},
            "east": {"texture": "#book", "uv": [0, 14, 12, 16]}, "west": {"texture": "#book", "uv": [0, 14, 12, 16]}}},
        cube(13.5, 14, 2, 15, 16, 3.5, "book", [0, 12.25, 2, 13.75]),
    ],
})
write("assets/kingdoms/blockstates/warehouse.json", {"variants": {"": {"model": "kingdoms:block/warehouse"}}})
write("assets/kingdoms/items/warehouse.json", {"model": {"type": "minecraft:model", "model": "kingdoms:block/warehouse"}})
write("assets/kingdoms/blockstates/goods.json", {"variants": {
    "kind=food": {"model": "minecraft:block/hay_block"}, "kind=wood": {"model": "minecraft:block/oak_log", "x": 90}, "kind=stone": {"model": "minecraft:block/cobblestone"},
    "kind=iron": {"model": "minecraft:block/raw_iron_block"}, "kind=tools": {"model": "minecraft:block/barrel"},
}})
write("data/kingdoms/loot_table/blocks/warehouse.json", {
    "type": "minecraft:block",
    "pools": [{"rolls": 1.0, "conditions": [{"condition": "minecraft:survives_explosion"}], "entries": [{"type": "minecraft:item", "name": "kingdoms:warehouse"}]}],
    "random_sequence": "kingdoms:blocks/warehouse",
})
# Any sort of iron gear counts as equipment, as long as it is not worn out.
write("data/kingdoms/tags/item/goods/tools.json", {"values": [f"minecraft:iron_{name}" for name in ("pickaxe", "axe", "shovel", "hoe", "sword", "helmet", "chestplate", "leggings", "boots")]})
write("data/kingdoms/tags/item/goods/food.json", {"values": ["minecraft:bread", "minecraft:wheat", "minecraft:carrot", "minecraft:potato", "minecraft:baked_potato", "minecraft:beetroot",
                                                              "minecraft:apple", "minecraft:pumpkin_pie", "minecraft:melon_slice", "minecraft:beef", "minecraft:cooked_beef",
                                                              "minecraft:porkchop", "minecraft:cooked_porkchop", "minecraft:mutton", "minecraft:cooked_mutton", "minecraft:chicken",
                                                              "minecraft:cooked_chicken", "minecraft:rabbit", "minecraft:cooked_rabbit", "minecraft:cod", "minecraft:cooked_cod",
                                                              "minecraft:salmon", "minecraft:cooked_salmon", "minecraft:sweet_berries"]})

# Crown: worn height is y = 8 + (pixels above the neck - 4) / 0.625, so the band sits at the brow.
GOLD, RIM, RED, BLUE, GREEN, WINE = [0, 1, 8, 7], [0, 0, 8, 1], [8, 0, 12, 4], [12, 0, 16, 4], [8, 4, 12, 8], [8, 8, 16, 16]
LOW, HIGH = 12, 15.5
crown = [
    cube(0.5, LOW, 0.5, 15.5, HIGH, 1.5, "crown", GOLD), cube(0.5, LOW, 14.5, 15.5, HIGH, 15.5, "crown", GOLD),
    cube(0.5, LOW, 1.5, 1.5, HIGH, 14.5, "crown", GOLD), cube(14.5, LOW, 1.5, 15.5, HIGH, 14.5, "crown", GOLD),
    cube(0.25, LOW - 0.25, 0.25, 15.75, LOW + 0.75, 1.25, "crown", RIM), cube(0.25, LOW - 0.25, 14.75, 15.75, LOW + 0.75, 15.75, "crown", RIM),
    cube(0.25, LOW - 0.25, 1.25, 1.25, LOW + 0.75, 14.75, "crown", RIM), cube(14.75, LOW - 0.25, 1.25, 15.75, LOW + 0.75, 14.75, "crown", RIM),
    cube(1.5, 13, 1.5, 14.5, 15, 14.5, "crown", WINE),
]


def point(x, z, tall, gem):
    """One tine: a tapering spike with a pearl on top; x and z are its centre."""
    across = z in (1, 15)
    wide, thin = (1.5, 0.5) if across else (0.5, 1.5)
    mid_w, mid_t = (0.75, 0.5) if across else (0.5, 0.75)
    crown.append(cube(x - wide, HIGH, z - thin, x + wide, HIGH + 1.5, z + thin, "crown", GOLD))
    crown.append(cube(x - mid_w, HIGH + 1.5, z - mid_t, x + mid_w, HIGH + tall, z + mid_t, "crown", GOLD))
    crown.append(cube(x - 0.75, HIGH + tall, z - 0.75, x + 0.75, HIGH + tall + 1.5, z + 0.75, "crown", gem, False))


for at in (2, 14):
    for side in (1, 15):
        point(at, side, 2.5, RED if side == at - 1 or side == at + 1 else BLUE)
for at in (8,):
    for side in (1, 15):
        point(at, side, 4, RED)
        point(side, at, 4, GREEN)
for at in (4.75, 11.25):
    for side in (1, 15):
        point(at, side, 2, GOLD)
        point(side, at, 2, GOLD)
for at, gem in ((8, BLUE), (4, RED), (12, RED)):
    size = 1.1 if at == 8 else 0.75
    middle = 14.1
    for z0, z1 in ((0.1, 0.5), (15.5, 15.9)):
        crown.append(cube(at - size, middle - size, z0, at + size, middle + size, z1, "crown", gem, False))
    for x0, x1 in ((0.1, 0.5), (15.5, 15.9)):
        crown.append(cube(x0, middle - size, at - size, x1, middle + size, at + size, "crown", gem, False))

write("assets/kingdoms/models/item/crown.json", {
    "textures": {"particle": "kingdoms:item/crown", "crown": "kingdoms:item/crown"},
    "elements": crown,
    "display": {
        "gui": {"rotation": [25, 215, 0], "translation": [0, -5.2, 0], "scale": [0.72, 0.72, 0.72]},
        "ground": {"translation": [0, -1, 0], "scale": [0.5, 0.5, 0.5]},
        "fixed": {"translation": [0, -7, 0], "scale": [0.9, 0.9, 0.9]},
        "thirdperson_righthand": {"rotation": [60, 0, 0], "translation": [0, -1.5, -1.5], "scale": [0.45, 0.45, 0.45]},
        "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, -2, 0], "scale": [0.5, 0.5, 0.5]},
        "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, -2, 0], "scale": [0.5, 0.5, 0.5]},
    },
})
write("assets/kingdoms/items/crown.json", {"model": {"type": "minecraft:model", "model": "kingdoms:item/crown"}})

print("data done")


# --- milestones ---------------------------------------------------------------------------------

def milestone(name, parent, icon, frame):
    """An advancement the code awards. Its words are in make_lang.py."""
    data = {
        "criteria": {"done": {"trigger": "minecraft:impossible"}},
        "display": {
            "icon": {"id": icon},
            "title": {"translate": f"advancement.kingdoms.{name}"},
            "description": {"translate": f"advancement.kingdoms.{name}.description"},
            "frame": frame,
        },
        "requirements": [["done"]],
    }

    if parent:
        data["parent"] = f"kingdoms:reign/{parent}"
    else:
        data["display"]["background"] = "minecraft:gui/advancements/backgrounds/stone"
        data["display"]["announce_to_chat"] = False

    write(f"data/kingdoms/advancement/reign/{name}.json", data)


for each in [
    ("arrival", None, "minecraft:filled_map", "task"),
    ("crown", "arrival", "kingdoms:crown", "task"),
    ("building", "crown", "minecraft:bricks", "task"),
    ("expedition", "building", "minecraft:bundle", "task"),
    ("discovery", "building", "minecraft:writable_book", "task"),
    ("wonder", "discovery", "minecraft:beacon", "challenge"),
    ("company", "crown", "minecraft:iron_sword", "task"),
    ("second_town", "company", "minecraft:bell", "goal"),
    ("victory", "second_town", "minecraft:goat_horn", "goal"),
    ("empire", "victory", "minecraft:golden_helmet", "challenge"),
    ("outpost", "crown", "minecraft:white_banner", "task"),
    ("treaty", "crown", "minecraft:paper", "task"),
    ("trade", "treaty", "minecraft:emerald", "task"),
    ("rich", "trade", "minecraft:emerald_block", "goal"),
    ("alliance", "treaty", "minecraft:shield", "goal"),
    ("heir", "crown", "minecraft:golden_apple", "task"),
    ("wedding", "heir", "minecraft:poppy", "task"),
    ("beloved", "heir", "minecraft:cake", "challenge"),
]:
    milestone(*each)
