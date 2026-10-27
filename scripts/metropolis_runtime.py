#!/usr/bin/env python3
"""Fresh v12 runtime commands and explicit provenance-bound closed-world copies."""
import fcntl
import hashlib
import json
import os
from pathlib import Path
import shutil
import stat
from review_client import ROOT, require_absent, run
from verify_restart import tree_digest
from verify_metropolis import validate
from work_paths import work_root, no_symlinks, OWNER

PROFILES = ('vanilla_core', 'authored_modded')


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def write_json(path, value):
    with path.open('x') as stream:
        json.dump(value, stream, indent=2)
        stream.write('\n')


def native(root, scenario, seed, palette, seconds=1800):
    log = root / ('metropolis-' + scenario + '.log')
    require_absent(log, root / 'gametest/structural/logs')
    env = dict(os.environ, ABYSSAL_WORK_ROOT=str(root), ABYSSAL_PREPARE_TARGET='gametest')
    if scenario == 'restart-read':
        env['ABYSSAL_METROPOLIS_COPY'] = 'restart'
    else:
        env.pop('ABYSSAL_METROPOLIS_COPY', None)
    command = [str(ROOT / 'scripts/gradle_isolated.sh'), 'verifyMetropolis', '-Pprofile=structural',
               '-PmetropolisScenario=' + scenario, '-PfixtureSeed=' + str(seed), '-PpaletteProfile=' + palette]
    run(command, log, seconds, env)
    result = validate(log.read_text(errors='replace'), scenario, seed, palette)
    result.update(log=str(log), log_sha256=sha(log))
    write_json(root / ('metropolis-' + scenario + '-result.json'), result)
    return result


def require_owned(root):
    marker = root / '.abyssal-runtime-owner'
    no_symlinks(marker)
    if not root.is_absolute() or not root.is_relative_to(Path.home()) or root == Path.home():
        raise ValueError('v12 copies require an absolute dedicated HOME-owned runtime')
    if not marker.is_file():
        raise ValueError('v12 copies require an already claimed owned runtime root: ' + str(root))
    info = marker.stat()
    if not stat.S_ISREG(info.st_mode) or info.st_uid != os.getuid() or info.st_nlink != 1 or marker.read_text() != OWNER:
        raise ValueError('Unsafe v12 runtime ownership marker: ' + str(marker))


def copy_world(source, target, receipt, source_log, seed, palette, kind):
    """Copy a just-closed verified writer; no player/historical save inference."""
    if kind not in ('client', 'restart'):
        raise ValueError('Unknown explicit v12 copy kind')
    require_absent(target, receipt)
    no_symlinks(source);no_symlinks(target);no_symlinks(receipt);no_symlinks(source_log)
    if source.name != 'world' or source.parent.name != 'structural' or source.parent.parent.name != 'gametest':
        raise ValueError('Only this fresh GameTest writer world may be copied')
    if source.is_relative_to(target) or target.is_relative_to(source):
        raise ValueError('Source and copied world paths must not overlap')
    scenario = 'bootstrap' if kind == 'client' else 'restart-write'
    if source_log != source.parents[2] / ('metropolis-' + scenario + '.log'):
        raise ValueError('Copy must consume this writer runtime\'s exact native scenario log')
    if kind == 'client':
        if target.name != 'metropolis-review-world' or target.parent.name != 'saves' or target.parents[1].name != 'structural' or target.parents[2].name != 'client':
            raise ValueError('Unexpected v12 client copy destination')
        dest = target.parents[1];target_root = target.parents[3]
    else:
        if target.name != 'world' or target.parent.name != 'structural' or target.parents[1].name != 'gametest':
            raise ValueError('Unexpected v12 restart copy destination')
        dest = target.parent;target_root = target.parents[2]
    if receipt != dest / 'metropolis-copy.json':
        raise ValueError('Copy receipt must be bound to its exact fresh target')
    require_owned(source.parents[2]);require_owned(target_root)
    observation = validate(source_log.read_text(errors='replace'), scenario, seed, palette)
    if kind == 'client' and any(source.glob('dimensions/better_abyssal_city/metropolis_preview/region/*.mca')):
        raise RuntimeError('Ordinary player loading cannot consume pre-generated metropolis regions')
    lock = source / 'session.lock'
    no_symlinks(lock)
    fd = os.open(lock, os.O_RDWR | os.O_NOFOLLOW)
    try:
        fcntl.lockf(fd, fcntl.LOCK_EX | fcntl.LOCK_NB)
        before = tree_digest(source)
        source_log_hash = sha(source_log)
        marker = source.parent / 'metropolis-restart.dat' if kind == 'restart' else None
        if marker is not None:
            no_symlinks(marker)
            if not marker.is_file() or marker.stat().st_nlink != 1:
                raise RuntimeError('Unsafe/missing actual v12 writer marker')
            marker_data = marker.read_bytes()
            require_absent(target.parent / marker.name)
        target.parent.mkdir(parents=True, exist_ok=True)
        shutil.copytree(source, target)
        if marker is not None:
            with (target.parent / marker.name).open('xb') as stream:
                stream.write(marker_data)
        if tree_digest(source) != before or tree_digest(target) != before or sha(source_log) != source_log_hash:
            raise RuntimeError('Closed writer changed or explicit v12 copy differs; all outputs retained')
        if marker is not None and marker.read_bytes() != marker_data:
            raise RuntimeError('Fresh writer marker changed during copy')
        data = {'schema': 1, 'kind': kind, 'mode': 'explicit-fresh-writer-copy-not-same-path',
                'source_world': str(source), 'target_world': str(target), 'source_log': str(source_log),
                'source_log_sha256': source_log_hash, 'world_sha256': before, 'seed': seed,
                'generator_version': 12, 'palette_profile': palette,
                'source_sha256': observation['source_sha256']}
        if marker is not None:
            data.update(marker_file=marker.name, marker_sha256=hashlib.sha256(marker_data).hexdigest())
        receipt.parent.mkdir(parents=True, exist_ok=True)
        write_json(receipt, data)
        return data
    finally:
        os.close(fd)


def validate_prepared_copy(base, profile, seed, kind, expected_palette=None):
    """Root prepare_harness handshake; call BEFORE admitting any copied save."""
    if profile != 'structural' or kind not in ('client', 'restart'):
        raise ValueError('v12 copy preparation requires structural client/restart scope')
    require_owned(base)
    dest = base / ('client' if kind == 'client' else 'gametest') / profile
    receipt = dest / 'metropolis-copy.json'
    target = dest / 'saves/metropolis-review-world' if kind == 'client' else dest / 'world'
    no_symlinks(receipt);no_symlinks(target)
    if not receipt.is_file() or receipt.stat().st_nlink != 1:
        raise RuntimeError('Missing/unsafe explicit fresh-world copy receipt')
    data = json.loads(receipt.read_text())
    if expected_palette is not None and data.get('palette_profile') != expected_palette:
        raise RuntimeError('Prepared v12 copy palette differs from requested palette profile')
    if kind == 'client' and (not (dest / 'saves').is_dir() or {path.name for path in (dest / 'saves').iterdir()} != {'metropolis-review-world'}):
        raise RuntimeError('Client saves must contain ONLY the explicitly verified fresh copy')
    if (data.get('schema') != 1 or data.get('kind') != kind or data.get('seed') != seed
            or data.get('generator_version') != 12 or data.get('target_world') != str(target)
            or data.get('mode') != 'explicit-fresh-writer-copy-not-same-path'):
        raise RuntimeError('v12 copy provenance path/seed/version/scope mismatch')
    if tree_digest(target) != data['world_sha256']:
        raise RuntimeError('Prepared v12 copy changed before native startup')
    source = Path(data['source_world']);source_log = Path(data['source_log'])
    no_symlinks(source);no_symlinks(source_log)
    if source.name != 'world' or source.parent.name != profile or source.parents[1].name != 'gametest':
        raise ValueError('Copied source is not a declared fresh GameTest writer')
    require_owned(source.parents[2])
    if not source.is_relative_to(Path.home()) or not source_log.is_relative_to(Path.home()):
        raise ValueError('Fresh writer provenance must stay beneath HOME')
    if tree_digest(source) != data['world_sha256'] or sha(source_log) != data['source_log_sha256']:
        raise RuntimeError('Original closed v12 writer evidence changed')
    expected = 'bootstrap' if kind == 'client' else 'restart-write'
    native_observation = validate(source_log.read_text(errors='replace'), expected, seed, data['palette_profile'])
    if native_observation['source_sha256'] != data['source_sha256']:
        raise RuntimeError('Fresh writer candidate identity differs')
    if kind == 'restart':
        if data.get('marker_file') != 'metropolis-restart.dat':
            raise ValueError('Unexpected copied restart marker name')
        for marker in (source.parent / 'metropolis-restart.dat', dest / 'metropolis-restart.dat'):
            no_symlinks(marker)
            if sha(marker) != data['marker_sha256']:
                raise RuntimeError('Copied/original v12 restart marker changed')
    return data


def fresh_root():
    if os.environ.get('ABYSSAL_ACCEPT_EULA') != 'true':
        raise RuntimeError('Native launch requires applicable prior EULA authorization and ABYSSAL_ACCEPT_EULA=true')
    if not os.environ.get('ABYSSAL_WORK_ROOT'):
        raise ValueError('Choose an explicit NEW ABYSSAL_WORK_ROOT; no default/historical runtime reuse')
    root = work_root()
    for name in ('gametest', 'client', 'server'):
        require_absent(root / name)
    for path in root.glob('metropolis-*'):
        require_absent(path)
    return root
