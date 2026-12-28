#!/usr/bin/env python3
"""Inspect the built distribution, not merely its source resource directory."""
import json
from pathlib import Path
import sys
import zipfile

CLASSES = 'com/goodcontent/underwatercity/'
DIMENSION = 'data/underwater_city/dimension/abyssal.json'


def require(condition, message):
    if not condition:
        raise ValueError(message)


def validate_canonical_jar(jar):
    names = jar.namelist()
    require(len(names) == len(set(names)), 'Duplicate JAR members')
    dimensions = [name for name in names if name.startswith('data/') and '/dimension/' in name and name.endswith('.json')]
    require(dimensions == [DIMENSION], f'Expected only the canonical Abyssal dimension: {dimensions}')
    data = json.loads(jar.read(DIMENSION))
    generator = data.get('generator') if isinstance(data, dict) else None
    require(isinstance(generator, dict) and data.get('type') == 'underwater_city:abyssal', 'Wrong dimension definition')
    require(generator.get('type') == 'underwater_city:metropolis', 'Wrong canonical dimension generator')
    require(type(generator.get('generator_version')) is int and generator['generator_version'] == 12, 'Wrong canonical generator version')
    require('palette_profile' not in generator, 'Production profile must remain resolved by generator')
    require(all(CLASSES + name + '.class' in names for name in ('AbyssalCityMod', 'MetropolisChunkGenerator',
              'AbyssalChunkGenerator', 'planning/CityPlanner', 'planning/MetropolisPlanner')), 'Canonical generator or planner class missing')
    # JVM UTF8 constant-pool entry for the exact registered resource path.
    mod = jar.read(CLASSES + 'AbyssalCityMod.class')
    require(b'\x01\x00\x04city' not in mod, 'Legacy codec registration remains')
    require(b'\x01\x00\x0ametropolis' in mod, 'Metropolis registration missing')


def verify(path):
    with zipfile.ZipFile(path) as jar:
        validate_canonical_jar(jar)
    print(f'Canonical dimension/package contract passed: {path}')


if __name__ == '__main__':
    verify(Path(sys.argv[1]))
