#!/usr/bin/env python3
"""Fresh two-process saved-edit acceptance, isolated from all main-pack inputs."""
import hashlib
import fcntl
import json
import shutil
import stat
import uuid
import os
from pathlib import Path
import signal
import re
import subprocess
import time

ROOT = Path(__file__).resolve().parents[1]
from work_paths import work_root, no_symlinks
from review_client import require_absent
OUT = work_root()
MARKER = OUT / 'gametest/structural/restart-marker.dat'


def tree_digest(world):
    """Identity of persisted regular files and directories, never followed links."""
    no_symlinks(world)
    if not world.is_dir():
        raise RuntimeError('Fresh writer world is missing')
    digest = hashlib.sha256()
    for path in sorted(world.rglob('*')):
        no_symlinks(path)
        info = path.stat()
        if info.st_uid != os.getuid() or (not path.is_dir() and (not stat.S_ISREG(info.st_mode) or info.st_nlink != 1)):
            raise RuntimeError(f'Unsafe persisted writer file: {path}')
        name = path.relative_to(world).as_posix().encode()
        digest.update(('D' if path.is_dir() else 'F').encode() + len(name).to_bytes(8, 'big') + name)
        if path.is_file():
            digest.update(info.st_size.to_bytes(8, 'big'))
        if path.is_file():
            with path.open('rb') as stream:
                for block in iter(lambda: stream.read(1024 * 1024), b''):
                    digest.update(block)
    return digest.hexdigest()


def copy_writer(reader_root):
    """Explicit restart-from-copy; writer save, marker and logs stay untouched."""
    require_absent(reader_root)
    world = OUT / 'gametest/structural/world'
    no_symlinks(MARKER)
    info = MARKER.stat()
    if not stat.S_ISREG(info.st_mode) or info.st_nlink != 1 or info.st_uid != os.getuid():
        raise RuntimeError('Unsafe fresh writer marker')
    no_symlinks(world / 'session.lock')
    fd = os.open(world / 'session.lock', os.O_RDWR | os.O_NOFOLLOW)
    try:
        fcntl.lockf(fd, fcntl.LOCK_EX | fcntl.LOCK_NB)
        before = tree_digest(world)
        marker = MARKER.read_bytes()
        root = work_root(str(reader_root))
        dest = root / 'gametest/structural'
        dest.mkdir(parents=True)
        shutil.copytree(world, dest / 'world')
        with (dest / 'restart-marker.dat').open('xb') as stream:
            stream.write(marker)
        if tree_digest(world) != before or tree_digest(dest / 'world') != before or MARKER.read_bytes() != marker:
            raise RuntimeError('Fresh writer changed or explicit reader copy differs; all evidence retained')
        provenance = {'schema': 1, 'mode': 'restart-from-copy-not-same-path',
                      'writer_root': str(OUT), 'reader_root': str(root),
                      'world_sha256': before, 'marker_sha256': hashlib.sha256(marker).hexdigest(),
                      'writer_log_sha256': hashlib.sha256((OUT / 'restart-write.log').read_bytes()).hexdigest()}
        with (dest / 'restart-copy.json').open('x') as stream:
            json.dump(provenance, stream, indent=2)
        with (OUT / 'restart-provenance.json').open('x') as stream:
            json.dump(provenance, stream, indent=2)
        print('Explicit fresh-writer restart copy: ' + str(root), flush=True)
        return root, provenance
    finally:
        os.close(fd)


def run(phase, work=None):
    command = [str(ROOT / 'scripts/gradle_isolated.sh'), 'verifyWorld',
               '-Pprofile=structural', '-PrestartPhase=' + phase]
    path = OUT / ('restart-' + phase + '.log')
    require_absent(path)
    with path.open('xb') as log:
        env = dict(os.environ, ABYSSAL_WORK_ROOT=str(work or OUT), ABYSSAL_PREPARE_TARGET='gametest')
        process = subprocess.Popen(command, cwd=ROOT, env=env, stdout=log,
                                   stderr=subprocess.STDOUT, start_new_session=True)
        try:
            code = process.wait(timeout=300)
        finally:
            # Include descendants whose parent exits first; this group belongs to us.
            try:
                os.killpg(process.pid, signal.SIGTERM)
            except ProcessLookupError:
                pass
            try:
                process.wait(timeout=15)
            except subprocess.TimeoutExpired:
                os.killpg(process.pid, signal.SIGKILL)
                process.wait(timeout=15)
            deadline = time.monotonic() + 15
            while True:
                try:
                    os.killpg(process.pid, 0)
                except ProcessLookupError:
                    break
                if time.monotonic() >= deadline:
                    os.killpg(process.pid, signal.SIGKILL)
                    raise RuntimeError('Owned restart process group did not close')
                time.sleep(0.1)
        if code:
            raise RuntimeError('Restart ' + phase + ' failed; inspect ' + str(log.name))


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    # Fail before launching anything; never delete or overwrite a historical run.
    require_absent(MARKER, OUT / 'gametest/structural/world', OUT / 'gametest/structural/logs',
                   OUT / 'restart-write.log', OUT / 'restart-read.log', OUT / 'restart-provenance.json')
    run('write')
    if not MARKER.is_file() or MARKER.is_symlink():
        raise RuntimeError('Fresh native writer did not publish its marker')
    digest = hashlib.sha256(MARKER.read_bytes()).hexdigest()
    reader, provenance = copy_writer(OUT / ('restart-reader-' + uuid.uuid4().hex))
    run('read', reader)
    identities = []
    for phase in ('write', 'read'):
        log = (OUT / ('restart-' + phase + '.log')).read_text(errors='replace')
        matches = re.findall(r'^Prototype source input SHA-256: ([a-f0-9]{64})$', log, re.MULTILINE)
        if len(matches) != 1:
            raise RuntimeError('Missing/ambiguous source identity for restart ' + phase)
        identities.append(matches[0])
    if identities[0] != identities[1]:
        raise RuntimeError('Authored candidate changed across restart JVMs')
    if hashlib.sha256(MARKER.read_bytes()).hexdigest() != digest:
        raise RuntimeError('Restart marker changed during reader')
    if tree_digest(OUT / 'gametest/structural/world') != provenance['world_sha256']:
        raise RuntimeError('Writer save changed during reader; all evidence retained')
    if hashlib.sha256((OUT / 'restart-write.log').read_bytes()).hexdigest() != provenance['writer_log_sha256']:
        raise RuntimeError('Writer log changed during reader; all evidence retained')
    reader_marker = reader / 'gametest/structural/restart-marker.dat'
    if hashlib.sha256(reader_marker.read_bytes()).hexdigest() != digest:
        raise RuntimeError('Copied restart marker changed during reader')
    print('PASS native saved construction/destruction across two JVMs via explicit fresh-writer copy; writer evidence retained')


if __name__ == '__main__':
    def terminated(signum, frame):
        raise KeyboardInterrupt('Restart driver terminated')
    signal.signal(signal.SIGTERM, terminated)
    main()
