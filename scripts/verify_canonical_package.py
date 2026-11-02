#!/usr/bin/env python3
"""Inspect the built distribution, not merely its source resource directory."""
import json
from pathlib import Path
import sys
import zipfile


def verify(path):
    with zipfile.ZipFile(path) as jar:
        dimensions = [name for name in jar.namelist()
                      if name.startswith('data/') and '/dimension/' in name and name.endswith('.json')]
        assert dimensions == ['data/better_abyssal_city/dimension/abyssal.json'], dimensions
        data = json.loads(jar.read(dimensions[0]))
        assert data['type'] == 'better_abyssal_city:abyssal'
        assert data['generator']['type'] == 'better_abyssal_city:metropolis'
        assert data['generator']['generator_version'] == 12
        assert 'palette_profile' not in data['generator'], 'Production profile must remain resolved by generator'
        # JVM UTF8 constant-pool entry for the exact registered resource path.
        mod = jar.read('com/bettercontent/abyssal/AbyssalCityMod.class')
        assert b'\x01\x00\x04city' not in mod, 'Legacy codec registration remains'
        assert b'\x01\x00\x0ametropolis' in mod, 'Metropolis registration missing'
    print(f'Canonical dimension/package contract passed: {path}')


if __name__ == '__main__':
    verify(Path(sys.argv[1]))
