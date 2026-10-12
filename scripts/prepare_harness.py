#!/usr/bin/env python3
"""Prepare isolated fresh-compatible fixture inputs, never edit the main pack."""
import fcntl
import os
from pathlib import Path
import shutil
import sys
from prepare_dependencies import prepare

ROOT = Path(__file__).resolve().parents[1]
BASE = Path('/home/dev/workspace_artifacts/reviews/abyssal-mvp')
profile = sys.argv[1]
phase = sys.argv[2] if len(sys.argv) > 2 else 'none'
seed = int(sys.argv[3]) if len(sys.argv) > 3 else 7182
if not -(1 << 63) <= seed < (1 << 63):
    raise RuntimeError('Fixture seed must be a signed 64-bit integer')
if phase not in ('none', 'write', 'read'):
    raise RuntimeError('Invalid restart phase')
prepare(profile)
for category in ('runtime', 'gametest'):
    dest = BASE / category / profile
    dest.mkdir(parents=True, exist_ok=True)
    if category == 'gametest' and phase == 'read':
        if not (dest / 'world').is_dir() or not (dest / 'restart-marker.dat').is_file():
            raise RuntimeError('Restart read requires this invocation\'s fresh writer fixture')
        if (dest / 'world').is_symlink() or (dest / 'restart-marker.dat').is_symlink():
            raise RuntimeError('Unsafe restart fixture path')
    if category == 'gametest' and phase != 'read' and (dest / 'world').exists():
        world = dest / 'world'
        if world.is_symlink() or world.resolve().parent != dest.resolve():
            raise RuntimeError('Unsafe disposable world path')
        fd = os.open(world / 'session.lock', os.O_CREAT | os.O_RDWR | os.O_NOFOLLOW, 0o600)
        try:
            # Minecraft uses a POSIX record lock. Never remove a live fixture's world.
            fcntl.lockf(fd, fcntl.LOCK_EX | fcntl.LOCK_NB)
            shutil.rmtree(world)
        finally:
            os.close(fd)
    (dest / 'eula.txt').write_text('eula=true\n')
    shutil.copytree(ROOT / 'harness/defaultconfigs', dest / 'defaultconfigs', dirs_exist_ok=True)
    if profile != 'core':
        shutil.copytree(ROOT / 'harness/config', dest / 'config', dirs_exist_ok=True)
    (dest / 'server.properties').write_text(f'server-ip=127.0.0.1\nserver-port=25576\nview-distance=8\nsimulation-distance=6\nlevel-seed={seed}\nspawn-protection=0\nonline-mode=false\n')
    # Authored GameTest templates are copied, not obtained from an old world.
    shutil.copytree(ROOT / 'src/main/resources/gameteststructures', dest / 'gameteststructures', dirs_exist_ok=True)
print(f'Prepared {profile} isolated fixture inputs')
