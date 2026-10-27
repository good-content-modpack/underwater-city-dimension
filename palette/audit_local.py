#!/usr/bin/env python3
"""Read pinned local JARs only; emit reproducible static evidence to stdout.
No network, Gradle, registry bootstrap, pack mutation, or native acceptance.
"""
import argparse
import hashlib
import io
import json
from pathlib import Path
import tomllib
import zipfile

PINS = {
    'createdeco-2.0.3-1.20.1-forge.jar': '54c8ad5686b846310bca9e69982a455e668dede3',
    'immersive_weathering-1.20.1-2.0.5-forge.jar': 'd89ad3793ffb97df27f415ac6cc07c61460dd9f3',
    'create-1.20.1-6.0.8.jar': 'b13d912b9247a38d66d11598c121442585a1c1e9',
    'moonlight-1.20-2.16.34-forge.jar': '5e20f2f0ce56a534accb32f80853d5a246599a4d',
}


def inspect(data, label):
    with zipfile.ZipFile(io.BytesIO(data)) as jar:
        names = jar.namelist()
        meta = tomllib.loads(jar.read('META-INF/mods.toml').decode()) if 'META-INF/mods.toml' in names else {}
        result = {'artifact': label, 'sha1': hashlib.sha1(data).hexdigest(),
                  'sha256': hashlib.sha256(data).hexdigest(), 'mods': meta.get('mods', []),
                  'dependencies': meta.get('dependencies', {}), 'nested': []}
        for name in names:
            if name.startswith('META-INF/jarjar/') and name.endswith('.jar'):
                result['nested'].append(inspect(jar.read(name), name))
        if 'META-INF/jarjar/metadata.json' in names:
            result['jarjar_metadata'] = json.loads(jar.read('META-INF/jarjar/metadata.json'))
        return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--jars', type=Path, required=True)
    args = parser.parse_args()
    manifest = json.loads(Path(__file__).with_name('candidates.json').read_text())
    artifacts = []
    candidate_evidence = {}
    for filename in PINS:
        data = (args.jars / filename).read_bytes()
        if filename in PINS and hashlib.sha1(data).hexdigest() != PINS[filename]:
            raise SystemExit('Exact requested artifact mismatch: ' + filename)
        artifacts.append(inspect(data, filename))
        with zipfile.ZipFile(io.BytesIO(data)) as jar:
            for candidate in manifest['candidates']:
                ns, name = candidate['block'].split(':')
                state_path = f'assets/{ns}/blockstates/{name}.json'
                if state_path in jar.namelist():
                    loot_path = f'data/{ns}/loot_tables/blocks/{name}.json'
                    candidate_evidence[candidate['key']] = {
                        'artifact': filename, 'blockstate_path': state_path,
                        'blockstate': json.loads(jar.read(state_path)),
                        'loot_path': loot_path if loot_path in jar.namelist() else None,
                        'native_registry_verified': False,
                    }
    expected = {c['key'] for c in manifest['candidates'] if not c['block'].startswith('minecraft:')}
    if set(candidate_evidence) != expected:
        raise SystemExit('Missing static candidate evidence: ' + str(expected - set(candidate_evidence)))
    print(json.dumps({'schema': 1, 'evidence_level': 'static-artifact-only',
                      'artifacts': artifacts, 'candidate_evidence': candidate_evidence}, indent=2))


if __name__ == '__main__':
    main()
