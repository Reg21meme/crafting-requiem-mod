"""Generates GameTest structure templates (gzipped NBT), stdlib only.

Run from the repo root:  python tools/structures/make_structures.py
Output: src/main/resources/data/craftingrequiem/structure/empty_3x3x3.nbt, empty_9x3x12.nbt and empty_5x10x5.nbt
"""
import gzip
import os
import struct

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
DATA_VERSION = 3955  # Minecraft 1.21.1

TAG_END, TAG_INT, TAG_STRING, TAG_LIST, TAG_COMPOUND = 0, 3, 8, 9, 10


def _str(s):
    b = s.encode("utf-8")
    return struct.pack(">H", len(b)) + b


def _payload(tag, value):
    if tag == TAG_INT:
        return struct.pack(">i", value)
    if tag == TAG_STRING:
        return _str(value)
    if tag == TAG_LIST:
        elem_tag, items = value
        return struct.pack(">bi", elem_tag if items else TAG_END, len(items)) + b"".join(
            _payload(elem_tag, i) for i in items)
    if tag == TAG_COMPOUND:
        return b"".join(struct.pack(">b", t) + _str(k) + _payload(t, v) for k, (t, v) in value.items()) + b"\x00"
    raise ValueError(tag)


def write_structure(path, size, blocks, palette):
    """blocks: list of ((x, y, z), palette_index)."""
    root = {
        "DataVersion": (TAG_INT, DATA_VERSION),
        "size": (TAG_LIST, (TAG_INT, list(size))),
        "palette": (TAG_LIST, (TAG_COMPOUND, [{"Name": (TAG_STRING, n)} for n in palette])),
        "blocks": (TAG_LIST, (TAG_COMPOUND, [
            {"pos": (TAG_LIST, (TAG_INT, list(p))), "state": (TAG_INT, s)} for p, s in blocks])),
        "entities": (TAG_LIST, (TAG_COMPOUND, [])),
    }
    data = struct.pack(">b", TAG_COMPOUND) + _str("") + _payload(TAG_COMPOUND, root)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with gzip.open(path, "wb") as f:
        f.write(data)
    print("wrote", path)


out_dir = os.path.join(ROOT, "src", "main", "resources", "data", "craftingrequiem", "structure")
# 3x3x3 of air: the simplest possible test arena.
air = [((x, y, z), 0) for x in range(3) for y in range(3) for z in range(3)]
write_structure(os.path.join(out_dir, "empty_3x3x3.nbt"), (3, 3, 3), air, ["minecraft:air"])
# 9 wide, 3 high, 12 long: room for Made in Heaven's Accelerated Rush (9 blocks ahead, 3.5 to each side).
air = [((x, y, z), 0) for x in range(9) for y in range(3) for z in range(12)]
write_structure(os.path.join(out_dir, "empty_9x3x12.nbt"), (9, 3, 12), air, ["minecraft:air"])
# 5 wide, 10 high, 5 long: room for a tree (Accelerated World grows a sapling into one) and crops round it.
air = [((x, y, z), 0) for x in range(5) for y in range(10) for z in range(5)]
write_structure(os.path.join(out_dir, "empty_5x10x5.nbt"), (5, 10, 5), air, ["minecraft:air"])
