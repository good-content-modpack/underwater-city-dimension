#!/usr/bin/env python3
"""Reproduce the authored empty GameTest fixture, without importing any save."""
import gzip
from pathlib import Path
import struct

root=Path(__file__).resolve().parents[1]
out=root/'src/main/resources/gameteststructures/module.nbt'
def name(s):
    b=s.encode(); return struct.pack('>H',len(b))+b
def int_tag(n,v): return b'\x03'+name(n)+struct.pack('>i',v)
def list_tag(n,t,values): return b'\x09'+name(n)+bytes([t])+struct.pack('>i',len(values))+b''.join(values)
body=int_tag('DataVersion',3465)
body+=list_tag('size',3,[struct.pack('>i',v) for v in (64,320,64)])
body+=list_tag('palette',10,[b'\x08'+name('Name')+name('minecraft:air')+b'\x00'])
body+=list_tag('blocks',10,[])+list_tag('entities',10,[])+b'\x00'
out.parent.mkdir(parents=True,exist_ok=True)
# Fixed timestamp makes this authored input reproducible byte-for-byte.
out.write_bytes(gzip.compress(b'\x0a\x00\x00'+body,mtime=0))
