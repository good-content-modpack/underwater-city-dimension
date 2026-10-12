#!/usr/bin/env python3
"""Fresh two-process saved-edit acceptance, isolated from all main-pack inputs."""
import hashlib
import os
from pathlib import Path
import signal
import re
import subprocess
import time

ROOT = Path(__file__).resolve().parents[1]
OUT = Path('/home/dev/workspace_artifacts/reviews/abyssal-mvp')
MARKER = OUT / 'gametest/structural/restart-marker.dat'


def run(phase):
    command = [str(ROOT / 'scripts/gradle_isolated.sh'), 'verifyWorld',
               '-Pprofile=structural', '-PrestartPhase=' + phase]
    with (OUT / ('restart-' + phase + '.log')).open('wb') as log:
        process = subprocess.Popen(command, cwd=ROOT, stdout=log,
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
    # Never consume a marker from a historical run. The writer creates the save anew.
    MARKER.unlink(missing_ok=True)
    run('write')
    if not MARKER.is_file() or MARKER.is_symlink():
        raise RuntimeError('Fresh native writer did not publish its marker')
    digest = hashlib.sha256(MARKER.read_bytes()).hexdigest()
    run('read')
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
    print('PASS native saved construction/destruction across two JVMs')


if __name__ == '__main__':
    def terminated(signum, frame):
        raise KeyboardInterrupt('Restart driver terminated')
    signal.signal(signal.SIGTERM, terminated)
    main()
