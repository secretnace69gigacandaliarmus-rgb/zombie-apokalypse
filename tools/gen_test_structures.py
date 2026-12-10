#!/usr/bin/env python3
"""Erzeugt die kleinen Testwelten (Strukturdateien) fuer die automatischen Zombie-Tests.

Ausgabe: src/main/resources/data/zombieapokalypse/structures/*.nbt
"""
import gzip
import io
import os
import struct

DATA_VERSION = 3465  # Minecraft 1.20.1

TAG_END, TAG_INT, TAG_STRING, TAG_LIST, TAG_COMPOUND = 0, 3, 8, 9, 10


def w_str(buf, s):
    b = s.encode("utf-8")
    buf.write(struct.pack(">H", len(b)))
    buf.write(b)


def w_payload(buf, tag, value):
    if tag == TAG_INT:
        buf.write(struct.pack(">i", value))
    elif tag == TAG_STRING:
        w_str(buf, value)
    elif tag == TAG_LIST:
        elem_tag, items = value
        buf.write(struct.pack(">b", elem_tag if items else TAG_END))
        buf.write(struct.pack(">i", len(items)))
        for it in items:
            w_payload(buf, elem_tag, it)
    elif tag == TAG_COMPOUND:
        for name, (t, v) in value.items():
            buf.write(struct.pack(">b", t))
            w_str(buf, name)
            w_payload(buf, t, v)
        buf.write(struct.pack(">b", TAG_END))
    else:
        raise ValueError(tag)


def write_structure(path, size, blocks):
    """blocks: dict (x,y,z) -> block name"""
    palette = []
    index = {}
    entries = []
    for (x, y, z), name in sorted(blocks.items()):
        if name not in index:
            index[name] = len(palette)
            entry = {"Name": (TAG_STRING, name.split("[")[0])}
            if "[" in name:
                props = name[name.index("[") + 1:name.rindex("]")]
                entry["Properties"] = (TAG_COMPOUND, {k: (TAG_STRING, v) for k, v in (kv.split("=") for kv in props.split(","))})
            palette.append(entry)
        entries.append({
            "pos": (TAG_LIST, (TAG_INT, [x, y, z])),
            "state": (TAG_INT, index[name]),
        })
    root = {
        "DataVersion": (TAG_INT, DATA_VERSION),
        "size": (TAG_LIST, (TAG_INT, list(size))),
        "palette": (TAG_LIST, (TAG_COMPOUND, palette)),
        "blocks": (TAG_LIST, (TAG_COMPOUND, entries)),
        "entities": (TAG_LIST, (TAG_COMPOUND, [])),
    }
    buf = io.BytesIO()
    buf.write(struct.pack(">b", TAG_COMPOUND))
    w_str(buf, "")
    w_payload(buf, TAG_COMPOUND, root)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with gzip.open(path, "wb") as f:
        f.write(buf.getvalue())
    print(f"{path}: {len(entries)} Bloecke, Groesse {size}")


STONE = "minecraft:stone"


def floor(blocks, sx, sz, y=0):
    for x in range(sx):
        for z in range(sz):
            blocks[(x, y, z)] = STONE


def main():
    root = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "data", "zombieapokalypse", "structures")

    # flat: zwei Lagen Stein, Zombie steht auf y=2
    b = {}
    floor(b, 9, 9, 0)
    floor(b, 9, 9, 1)
    write_structure(os.path.join(root, "flat.nbt"), (9, 5, 9), b)

    # dig: Steinblock, Hoehle unten (x/z 2..4, y 2..3), Zombie oben auf y=11
    b = {}
    floor(b, 7, 7, 0)
    for x in range(7):
        for z in range(7):
            for y in range(1, 11):
                if 2 <= x <= 4 and 2 <= z <= 4 and 2 <= y <= 3:
                    continue
                b[(x, y, z)] = STONE
    write_structure(os.path.join(root, "dig.nbt"), (7, 14, 7), b)

    # pillar: Steinsaeule 3x3, 7 hoch, oben ein 2 tiefes Loch fuer den Dorfbewohner
    b = {}
    floor(b, 11, 11, 0)
    for x in range(4, 7):
        for z in range(4, 7):
            for y in range(1, 8):
                if x == 5 and z == 5 and y >= 6:
                    continue
                b[(x, y, z)] = STONE
    write_structure(os.path.join(root, "pillar.nbt"), (11, 12, 11), b)

    # dig2: Ziel schraeg unten (graben + Tunnel/Treppe)
    b = {}
    floor(b, 12, 7, 0)
    for x in range(12):
        for z in range(7):
            for y in range(1, 11):
                if 8 <= x <= 10 and 2 <= z <= 4 and 2 <= y <= 3:
                    continue
                b[(x, y, z)] = STONE
    write_structure(os.path.join(root, "dig2.nbt"), (12, 14, 7), b)

    # gap: zwei 6 hohe Plattformen mit 4 Bloecken Abgrund dazwischen
    b = {}
    for x in list(range(0, 4)) + list(range(8, 12)):
        for z in range(5):
            for y in range(0, 6):
                if x == 10 and z == 2 and y >= 4:
                    continue
                b[(x, y, z)] = STONE
    write_structure(os.path.join(root, "gap.nbt"), (12, 9, 5), b)

    # box: geschlossener Steinbunker, innen 3x2x3
    b = {}
    floor(b, 11, 9, 0)
    for x in range(4, 9):
        for z in range(2, 7):
            for y in range(1, 4):
                inside = 5 <= x <= 7 and 3 <= z <= 5 and 1 <= y <= 2
                if not inside:
                    b[(x, y, z)] = STONE
    write_structure(os.path.join(root, "box.nbt"), (11, 6, 9), b)

    # irondoor: wie box, aber mit Eisentuer in der Westwand und Steinknopf aussen daneben
    b = {}
    floor(b, 11, 9, 0)
    for x in range(4, 9):
        for z in range(2, 7):
            for y in range(1, 4):
                inside = 5 <= x <= 7 and 3 <= z <= 5 and 1 <= y <= 2
                if not inside:
                    b[(x, y, z)] = STONE
    b[(4, 1, 4)] = "minecraft:iron_door[facing=east,half=lower,hinge=left,open=false,powered=false]"
    b[(4, 2, 4)] = "minecraft:iron_door[facing=east,half=upper,hinge=left,open=false,powered=false]"
    b[(3, 2, 3)] = "minecraft:stone_button[face=wall,facing=west,powered=false]"
    write_structure(os.path.join(root, "irondoor.nbt"), (11, 6, 9), b)

    # tower: 1x1 Erdsaeule (3 hoch), oben ein Glaskaefig fuer den Dorfbewohner
    b = {}
    floor(b, 9, 9, 0)
    for y in range(1, 4):
        b[(4, y, 4)] = "minecraft:dirt"
    for y in (4, 5):
        for (x, z) in ((3, 4), (5, 4), (4, 3), (4, 5)):
            b[(x, y, z)] = "minecraft:glass"
    b[(4, 6, 4)] = "minecraft:glass"
    write_structure(os.path.join(root, "tower.nbt"), (9, 8, 9), b)


if __name__ == "__main__":
    main()
