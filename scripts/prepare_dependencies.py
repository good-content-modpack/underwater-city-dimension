#!/usr/bin/env python3
"""Pinned downloads, exact hashes, and mandatory Forge dependency closure checks."""
import argparse
import hashlib
import io
import json
from pathlib import Path
import tomllib
import urllib.request
import zipfile

ROOT = Path(__file__).resolve().parents[1]
from work_paths import owned_path


def output_path():
    return owned_path('dependencies')

def metadata(data):
    mods, requirements = set(), set()
    with zipfile.ZipFile(io.BytesIO(data)) as archive:
        if 'META-INF/mods.toml' in archive.namelist():
            info = tomllib.loads(archive.read('META-INF/mods.toml').decode())
            mods.update(m['modId'] for m in info.get('mods', []))
            for deps in info.get('dependencies', {}).values():
                requirements.update(d['modId'] for d in deps if d.get('mandatory', False))
        if 'META-INF/jarjar/metadata.json' in archive.namelist():
            embedded = json.loads(archive.read('META-INF/jarjar/metadata.json'))
            for item in embedded.get('jars', []):
                child_mods, child_requirements = metadata(archive.read(item['path']))
                mods.update(child_mods)
                requirements.update(child_requirements)
    return mods, requirements

def selected_artifacts(lock, profile, palette_profile='vanilla_core'):
    if profile not in ('core', 'structural', 'visual'):
        raise ValueError('Unknown profile')
    if palette_profile not in ('vanilla_core', 'authored_modded'):
        raise ValueError('Unknown palette profile; explicitly select vanilla_core or authored_modded')
    if palette_profile == 'authored_modded' and profile == 'core':
        raise ValueError('authored_modded requires structural or visual dependencies; no downgrade')
    entries = [entry for entry in lock['artifacts'] if profile in entry['profiles']
               and ('palette_profiles' not in entry or palette_profile in entry['palette_profiles'])]
    if palette_profile == 'authored_modded':
        expected = {'createdeco', 'immersive_weathering', 'create', 'moonlight'}
        actual = {entry['id'] for entry in entries if 'palette_profiles' in entry}
        if actual != expected:
            raise ValueError(f'Incomplete pinned authored palette dependency closure: expected={sorted(expected)}, actual={sorted(actual)}')
    return entries


def prepare(profile, palette_profile='vanilla_core'):
    lock = json.loads((ROOT / 'dependencies.lock.json').read_text())
    entries = selected_artifacts(lock, profile, palette_profile)
    output = output_path()
    output.mkdir(parents=True, exist_ok=True)
    present = {'minecraft', 'forge', 'underwater_city'}
    required = set()
    paths = []
    for entry in entries:
        path = output / entry['filename']
        if not path.exists():
            url = f"https://www.cursemaven.com/curse/maven/{entry['id']}-{entry['project']}/{entry['file']}/{entry['id']}-{entry['project']}-{entry['file']}.jar"
            print(f"Fetching {entry['filename']}", flush=True)
            with urllib.request.urlopen(url, timeout=90) as response:
                data = response.read(128 * 1024 * 1024 + 1)
            if len(data) > 128 * 1024 * 1024:
                raise ValueError('Artifact exceeds bounded download size')
            if hashlib.sha1(data).hexdigest() != entry['sha1']:
                raise ValueError(f"Hash mismatch for {entry['filename']}")
            partial = path.with_suffix('.partial')
            partial.write_bytes(data)
            partial.replace(path)
        data = path.read_bytes()
        if hashlib.sha1(data).hexdigest() != entry['sha1']:
            raise ValueError(f"Hash mismatch for cached {entry['filename']}")
        mods, deps = metadata(data)
        present.update(mods)
        required.update(deps)
        paths.append(path)
        print(f"Verified {path.name}: mods={sorted(mods)}, mandatory={sorted(deps)}", flush=True)
    missing = required - present
    if missing:
        raise ValueError(f"Unpinned mandatory dependencies: {sorted(missing)}")
    return paths

if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('profile', choices=('core', 'structural', 'visual'))
    parser.add_argument('--palette-profile', choices=('vanilla_core', 'authored_modded'), default='vanilla_core')
    args = parser.parse_args()
    prepare(args.profile, args.palette_profile)
