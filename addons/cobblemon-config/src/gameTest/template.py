"""为隔离 GameTest 生成只含空气的锚点结构。"""
import gzip
import struct
from pathlib import Path

def string(s):
    return struct.pack('>H', len(s)) + s.encode()

def tag(t, name, payload):
    return bytes([t]) + string(name) + payload

def items(t, entries):
    return bytes([t]) + struct.pack('>i', len(entries)) + b''.join(entries)

def vector(n):
    return items(3, [struct.pack('>i', n)] * 3)

root = tag(3, 'DataVersion', struct.pack('>i', 3955))
root += tag(9, 'size', vector(3))
root += tag(9, 'palette', items(10, [tag(8, 'Name', string('minecraft:air')) + bytes([0])]))
root += tag(9, 'blocks', items(10, [tag(9, 'pos', vector(0)) + tag(3, 'state', bytes(4)) + bytes([0])]))
root += tag(9, 'entities', items(10, []))
target = Path('build/probe-resources/data/cobbleconfig/structure/probe.nbt')
target.parent.mkdir(parents=True, exist_ok=True)
target.write_bytes(gzip.compress(tag(10, '', root + bytes([0]))))
