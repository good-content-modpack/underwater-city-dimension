#!/usr/bin/env python3
"""Prepare fixture inputs without deleting or overwriting saves or evidence."""
import json
import os
from pathlib import Path
import sys
from prepare_dependencies import prepare
from review_client import require_absent
from work_paths import work_root

ROOT = Path(__file__).resolve().parents[1]
BASE = work_root()


def write_once(path, text):
    if path.exists():
        if path.is_symlink() or not path.is_file() or path.read_text() != text:
            raise FileExistsError(f'Refusing changed fixture input: {path}; choose a NEW owned ABYSSAL_WORK_ROOT')
        return
    with path.open('x') as stream:
        stream.write(text)


def copy_inputs(source, target, palette_profile=None):
    if not source.is_dir() or source.is_symlink():
        raise RuntimeError(f'Missing or unsafe authored fixture inputs: {source}')
    # Prepared inputs may be reused between seed and client launch, never replaced.
    # Refuse changed authored files instead of resetting runtime corrections.
    for file in sorted(source.rglob('*')):
        if file.is_file():
            relative = file.relative_to(source)
            dest = target / relative
            payload = file.read_bytes()
            if palette_profile == 'vanilla_core' and relative.as_posix() == 'rbp/block_definitions/abyssal_authored_infill.toml':
                # The vanilla fixture has neither Create Deco nor Immersive Weathering.
                # Preserve all vanilla entries and the exact authored physics settings.
                import tomllib
                blocks = tomllib.loads(payload.decode())['Blocks']
                vanilla = [block for block in blocks if block.startswith('minecraft:')]
                if not vanilla or any(not block.startswith(('minecraft:', 'createdeco:', 'immersive_weathering:')) for block in blocks):
                    raise ValueError('Unexpected authored infill provider set')
                original = ('Blocks = ' + json.dumps(blocks)).encode()
                if payload.count(original) != 1:
                    raise ValueError('Ambiguous authored infill block list')
                payload = payload.replace(original, ('Blocks = ' + json.dumps(vanilla)).encode())
            dest.parent.mkdir(parents=True, exist_ok=True)
            if dest.exists():
                if dest.is_symlink() or dest.read_bytes() != payload:
                    raise FileExistsError(f'Refusing changed fixture input: {dest}; choose a NEW owned ABYSSAL_WORK_ROOT')
            else:
                with dest.open('xb') as stream:
                    stream.write(payload)


def prepare_control_dimension(world):
    """Test-only vanilla world for physics scope negatives; never part of the mod jar."""
    pack = world / 'datapacks/abyssal-control'
    pack.mkdir(parents=True, exist_ok=True)
    write_once(pack / 'pack.mcmeta', json.dumps({'pack': {'pack_format': 15, 'description': 'Abyssal physics scope control (harness only)'}}) + '\n')
    dimension = pack / 'data/abyssal_harness/dimension/control.json'
    dimension.parent.mkdir(parents=True, exist_ok=True)
    write_once(dimension, json.dumps({'type': 'minecraft:overworld', 'generator': {
        'type': 'minecraft:flat', 'settings': {'biome': 'minecraft:plains',
        'layers': [{'block': 'minecraft:bedrock', 'height': 1}],
        'lakes': False, 'features': False, 'structure_overrides': []}}}) + '\n')


def prepare_inputs(profile, phase='none', seed=7182, palette_profile='vanilla_core'):
    if profile not in ('core', 'structural', 'visual'):
        raise ValueError('Unknown profile')
    if not -(1 << 63) <= seed < (1 << 63):
        raise RuntimeError('Fixture seed must be a signed 64-bit integer')
    if phase not in ('none', 'write', 'read'):
        raise RuntimeError('Invalid restart phase')
    if os.environ.get('ABYSSAL_ACCEPT_EULA') != 'true':
        raise RuntimeError('Native fixtures require explicit EULA acceptance: after authorization set ABYSSAL_ACCEPT_EULA=true')
    target = os.environ.get('ABYSSAL_PREPARE_TARGET', 'all')
    if target not in ('all', 'client', 'server', 'gametest'):
        raise ValueError('ABYSSAL_PREPARE_TARGET must be all/client/server/gametest')
    categories = ('client', 'server', 'gametest') if target == 'all' else (target,)
    if phase != 'none' and categories != ('gametest',):
        raise ValueError('Restart phases require ABYSSAL_PREPARE_TARGET=gametest')
    copy_kind = os.environ.get('ABYSSAL_METROPOLIS_COPY')
    if copy_kind is not None:
        expected_target = 'client' if copy_kind == 'client' else 'gametest'
        if copy_kind not in ('client', 'restart') or categories != (expected_target,) or phase != 'none':
            raise ValueError('Metropolis copy admission requires exact client/restart destination and no legacy restart phase')
        from metropolis_runtime import validate_prepared_copy
        validate_prepared_copy(BASE, profile, seed, copy_kind, palette_profile)
    # Check every selected destination BEFORE downloads, configuration writes or launch.
    for category in categories:
        dest = BASE / category / profile
        require_absent(dest / 'logs', dest / 'crash-reports')
        if copy_kind == 'client':
            require_absent(dest / 'world', dest / 'restart-marker.dat', dest / 'restart-copy.json')
        elif copy_kind == 'restart':
            require_absent(dest / 'saves', dest / 'restart-marker.dat', dest / 'restart-copy.json')
        elif category == 'gametest' and phase == 'read':
            require_absent(dest / 'saves')
            from verify_restart import tree_digest
            receipt = dest / 'restart-copy.json'
            if not receipt.is_file() or receipt.is_symlink():
                raise RuntimeError('Restart read requires explicit fresh-writer copy provenance in a NEW reader root')
            data = json.loads(receipt.read_text())
            import hashlib
            marker = dest / 'restart-marker.dat'
            if not marker.is_file() or marker.is_symlink() or not (dest / 'world').is_dir():
                raise RuntimeError('Restart read requires this invocation\'s copied fresh writer fixture')
            if data['world_sha256'] != tree_digest(dest / 'world') or data['marker_sha256'] != hashlib.sha256(marker.read_bytes()).hexdigest():
                raise RuntimeError('Copied restart fixture differs from recorded fresh writer bytes')
        else:
            require_absent(dest / 'saves', dest / 'world', dest / 'restart-marker.dat', dest / 'restart-copy.json', dest / 'metropolis-restart.dat', dest / 'metropolis-copy.json')
    prepare(profile, palette_profile)
    for category in categories:
        dest = BASE / category / profile
        dest.mkdir(parents=True, exist_ok=True)
        write_once(dest / 'eula.txt', 'eula=true\n')
        copy_inputs(ROOT / 'harness/defaultconfigs', dest / 'defaultconfigs')
        if profile != 'core':
            copy_inputs(ROOT / 'harness/config', dest / 'config', palette_profile)
        write_once(dest / 'server.properties', f'server-ip=127.0.0.1\nserver-port=25576\nview-distance=8\nsimulation-distance=6\nlevel-seed={seed}\nspawn-protection=0\nonline-mode=false\n')
        copy_inputs(ROOT / 'src/main/resources/gameteststructures', dest / 'gameteststructures')
        # Client review worlds are explicit copies of gametest bootstrap worlds.
        # Never alter a copied world's provenance, or inject fixtures into player saves.
        if category in ('gametest', 'server') and copy_kind is None and phase != 'read':
            prepare_control_dimension(dest / 'world')
    print(f'Prepared {profile} isolated fixture inputs without evidence replacement')


if __name__ == '__main__':
    prepare_inputs(sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else 'none', int(sys.argv[3]) if len(sys.argv) > 3 else 7182, sys.argv[4] if len(sys.argv) > 4 else 'vanilla_core')
