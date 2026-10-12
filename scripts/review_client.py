#!/usr/bin/env python3
"""Fresh native integrated-client capture; never a manual or performance verdict."""
import fcntl
import os
from pathlib import Path
import secrets
import shutil
import signal
import struct
import subprocess
import time

ROOT = Path(__file__).resolve().parents[1]
BASE = Path('/home/dev/workspace_artifacts/reviews/abyssal-mvp')
CAPTURES = BASE / 'client-captures'


def close(process):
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
            return
        if time.monotonic() >= deadline:
            os.killpg(process.pid, signal.SIGKILL)
            raise RuntimeError('Owned review process group did not close')
        time.sleep(.1)


def deadline_exceeded(now, start, acquired, seconds):
    # Shared-cache contention is bounded independently, not gameplay/runtime time.
    return now>=(start+1200 if acquired is None else acquired+seconds)


def run(command, log, seconds, env=None):
    with log.open('wb') as stream:
        process = subprocess.Popen(command, cwd=ROOT, env=env, stdout=stream,
                                   stderr=subprocess.STDOUT, start_new_session=True)
        start=time.monotonic(); acquired=None
        try:
            while process.poll() is None:
                if acquired is None and b'Prototype source input SHA-256:' in log.read_bytes():
                    acquired=time.monotonic()
                if deadline_exceeded(time.monotonic(),start,acquired,seconds):
                    raise subprocess.TimeoutExpired(command,1200 if acquired is None else seconds)
                time.sleep(.25)
            result=process.returncode
        finally:
            close(process)
        if result:
            raise RuntimeError('Native review command failed; inspect ' + str(log))


def remove_idle_world(world):
    if world.is_symlink() or world.resolve().parent != (BASE / 'runtime/structural/saves').resolve():
        raise RuntimeError('Unsafe review world path')
    if not world.exists():
        return
    fd = os.open(world / 'session.lock', os.O_CREAT | os.O_RDWR | os.O_NOFOLLOW, 0o600)
    try:
        fcntl.lockf(fd, fcntl.LOCK_EX | fcntl.LOCK_NB)
        shutil.rmtree(world)
    finally:
        os.close(fd)


def main():
    if BASE.is_symlink(): raise RuntimeError('Unsafe review output root')
    BASE.mkdir(parents=True, exist_ok=True)
    from prepare_client_native import prepare
    native_libraries=prepare()
    run([str(ROOT / 'scripts/gradle_isolated.sh'), 'verifyFast', 'verifyWorld',
         '-Pprofile=structural'], BASE / 'review-seed.log', 600)
    source = BASE / 'gametest/structural/world'
    target = BASE / 'runtime/structural/saves/review-world'
    target.parent.mkdir(parents=True, exist_ok=True)
    remove_idle_world(target)
    fd = os.open(source / 'session.lock', os.O_RDWR | os.O_NOFOLLOW)
    try:
        fcntl.lockf(fd, fcntl.LOCK_EX | fcntl.LOCK_NB)
        shutil.copytree(source, target)
    finally:
        os.close(fd)
    if CAPTURES.is_symlink():
        raise RuntimeError('Unsafe captures path')
    if CAPTURES.exists():
        shutil.rmtree(CAPTURES)
    CAPTURES.mkdir()
    # Fixture-only CPU rendering/audio profile. No pointer injection.
    (BASE / 'runtime/structural/options.txt').write_text(
        'renderDistance:8\nsimulationDistance:6\nmaxFps:30\nfullscreen:false\n'
        'onboardAccessibility:false\nshowAutosaveIndicator:false\ntutorialStep:none\n')
    auth = BASE / 'tmp/review.xauthority'
    auth.parent.mkdir(parents=True, exist_ok=True)
    auth.touch(mode=0o600)
    os.chmod(auth, 0o600)
    display = 110
    subprocess.run(['xauth', '-f', str(auth), 'add', '127.0.0.1:' + str(display),
                    '.', secrets.token_hex(16)], check=True, timeout=10,
                   stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    with (BASE / 'review-xvfb.log').open('wb') as stream:
        # No /tmp locks or UNIX sockets. The temporary TCP display is cookie-authenticated.
        xvfb = subprocess.Popen(['Xvfb', ':' + str(display), '-screen', '0', '1280x720x24',
                                 '-nolock', '-nolisten', 'unix', '-nolisten', 'local',
                                 '-listen', 'tcp', '-auth', str(auth)],
                                stdout=stream, stderr=subprocess.STDOUT, start_new_session=True)
        try:
            time.sleep(2)
            if xvfb.poll() is not None:
                raise RuntimeError('Owned review display failed to start')
            env = dict(os.environ, DISPLAY='127.0.0.1:' + str(display), XAUTHORITY=str(auth),
                       LIBGL_ALWAYS_SOFTWARE='1', ALSOFT_DRIVERS='null',
                       ALSOFT_CONF=str(ROOT / 'harness/config/alsoft.conf'),
                       LD_LIBRARY_PATH=str(native_libraries)+(':'+os.environ['LD_LIBRARY_PATH'] if os.environ.get('LD_LIBRARY_PATH') else ''))
            run([str(ROOT / 'scripts/gradle_isolated.sh'), 'runClient',
                 '-Pprofile=structural', '-PclientReview=true'], BASE / 'review-client.log', 600, env)
        finally:
            close(xvfb)
            auth.unlink(missing_ok=True)
    images = sorted(CAPTURES.glob('*.png'))
    if len(images) != 16:
        raise RuntimeError('Native review incomplete: expected sixteen real framebuffers')
    for image in images:
        header = image.read_bytes()[:24]
        if header[:8] != b'\x89PNG\r\n\x1a\n' or struct.unpack('>II', header[16:24]) != (1280, 720):
            raise RuntimeError('Invalid native framebuffer ' + str(image))
    from verify_client_review import verify
    verify()
    print('Native framebuffers captured; visual/gameplay/performance acceptance NOT inferred')


if __name__ == '__main__':
    def terminated(signum, frame):
        raise KeyboardInterrupt('Native review terminated')
    signal.signal(signal.SIGTERM, terminated)
    main()
