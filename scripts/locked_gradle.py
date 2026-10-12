#!/usr/bin/env python3
"""POSIX record lock interoperable with the workspace Java FileChannel lock."""
import fcntl
import hashlib
import os
from pathlib import Path
import subprocess
import sys

root = Path(__file__).resolve().parents[1]
workspace = root.parents[1]
state = workspace / '.worklane'
if state.is_symlink():
    raise SystemExit('Unsafe workspace lock directory')
state.mkdir(exist_ok=True)
def source_identity():
    digest = hashlib.sha256()
    for path in sorted(root.rglob('*')):
        relative = path.relative_to(root)
        if any(part in {'.git', '.gradle', 'build', '__pycache__'} or part.startswith('run-') for part in relative.parts):
            continue
        if path.is_file():
            digest.update(relative.as_posix().encode() + b'\0' + path.read_bytes())
    return digest.hexdigest()

fd = os.open(state / 'forge-cache.lock', os.O_CREAT | os.O_WRONLY | os.O_NOFOLLOW, 0o600)
try:
    print('Waiting for workspace Forge cache record lock', flush=True)
    fcntl.lockf(fd, fcntl.LOCK_EX)
    before = source_identity()
    print(f'Prototype source input SHA-256: {before}', flush=True)
    result = subprocess.call([str(root / 'gradlew'), '--no-daemon', *sys.argv[1:]], cwd=root)
    if '--write-verification-metadata' not in sys.argv and source_identity() != before:
        print('FAIL: authored inputs changed during verification; result is not acceptance', file=sys.stderr)
        result = 1
    raise SystemExit(result)
finally:
    os.close(fd)
