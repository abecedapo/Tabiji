#!/usr/bin/env python3
"""Puts an .ico into a Windows program: tools/set_icon.py PROGRAM.exe ICON.ico (needs pip install lief)"""
import struct, sys
import lief

program, icon = sys.argv[1:3]
data = open(icon, "rb").read()
count = struct.unpack_from("<H", data, 4)[0]
pe = lief.PE.parse(program)
root = pe.resources
types = {c.id: c for c in root.childs}


def leaf(kind, ident, content):
    """type / name / language / data, the shape Windows expects"""
    if kind not in types: types[kind] = root.add_child(lief.PE.ResourceDirectory(kind))
    name = types[kind].add_child(lief.PE.ResourceDirectory(ident))
    node = lief.PE.ResourceData(list(content), 0)
    node.id = 1033
    name.add_child(node)


for kind in (3, 14):  # RT_ICON, RT_GROUP_ICON
    if kind in types:
        root.delete_child(types[kind]); types.pop(kind)
group = bytearray(struct.pack("<HHH", 0, 1, count))
for i in range(count):
    w, h, colours, reserved, planes, bits, size, offset = struct.unpack_from("<BBBBHHII", data, 6 + 16 * i)
    leaf(3, i + 1, data[offset:offset + size])
    group += struct.pack("<BBBBHHIH", w, h, colours, reserved, planes or 1, bits or 32, size, i + 1)
leaf(14, 1, group)
config = lief.PE.Builder.config_t()
config.resources = True
pe.write(program, config)
print("icon set,", count, "sizes")
