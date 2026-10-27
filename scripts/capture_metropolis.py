#!/usr/bin/env python3
"""One fresh, isolated bounded v12 capture run; coordinate actual conflicts, no pointer input."""
import argparse
import os
import secrets
import signal
import subprocess
import time
from pathlib import Path
from metropolis_runtime import PROFILES, fresh_root, native, copy_world, write_json
from review_client import ROOT, require_absent, run, close
from traverse_client import available_display
from verify_metropolis_captures import validate


def execute(seed, palette, seconds):
    root = fresh_root()
    require_absent(root / 'metropolis-review-result.json', root / 'metropolis-client.log', root / 'metropolis-xvfb.log')
    bootstrap = native(root, 'bootstrap', seed, palette, min(seconds, 900))
    target = root / 'client/structural/saves/metropolis-review-world'
    copy_world(root / 'gametest/structural/world', target, root / 'client/structural/metropolis-copy.json',
               Path(bootstrap['log']), seed, palette, 'client')
    captures = root / 'metropolis-captures'
    require_absent(captures)
    captures.mkdir()
    options = root / 'client/structural/options.txt'
    with options.open('x') as stream:
        stream.write('renderDistance:8\nsimulationDistance:6\nmaxFps:30\nfullscreen:false\n'
                     'gamma:0.5\nonboardAccessibility:false\nshowAutosaveIndicator:false\n'
                     'tutorialStep:none\npauseOnLostFocus:false\nsoundCategory_music:0.0\n')
    # Native build support only; does not alter worlds, captures or candidate code.
    from prepare_client_native import prepare
    libraries = prepare()
    auth = root / 'tmp/metropolis.xauthority'
    auth.parent.mkdir(parents=True, exist_ok=True)
    auth.touch(mode=0o600, exist_ok=False)
    display = available_display()
    subprocess.run(['xauth', '-f', str(auth), 'add', '127.0.0.1:' + str(display), '.', secrets.token_hex(16)],
                   check=True, timeout=10, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    try:
        with (root / 'metropolis-xvfb.log').open('xb') as output:
            xvfb = subprocess.Popen(['Xvfb', ':' + str(display), '-screen', '0', '1280x720x24',
                                     '-nolock', '-nolisten', 'unix', '-nolisten', 'local', '-listen', 'tcp', '-auth', str(auth)],
                                    stdout=output, stderr=subprocess.STDOUT, start_new_session=True)
            try:
                time.sleep(2)
                if xvfb.poll() is not None:
                    raise RuntimeError('Owned metropolis framebuffer display failed; logs retained')
                env = dict(os.environ, ABYSSAL_WORK_ROOT=str(root), ABYSSAL_PREPARE_TARGET='client',
                           ABYSSAL_METROPOLIS_COPY='client', DISPLAY='127.0.0.1:' + str(display), XAUTHORITY=str(auth),
                           LIBGL_ALWAYS_SOFTWARE='1', LP_NUM_THREADS='2', ALSOFT_DRIVERS='null', ALSOFT_CONF=str(ROOT / 'harness/config/alsoft.conf'),
                           LD_LIBRARY_PATH=str(libraries) + (':' + os.environ['LD_LIBRARY_PATH'] if os.environ.get('LD_LIBRARY_PATH') else ''))
                command = [str(ROOT / 'scripts/gradle_isolated.sh'), 'runClient', '-Pprofile=structural',
                           '-PmetropolisReview=true', '-PfixtureSeed=' + str(seed), '-PpaletteProfile=' + palette]
                run(command, root / 'metropolis-client.log', seconds, env)
            finally:
                close(xvfb)
    finally:
        # Credential cookie only. All worlds, marker, log and capture evidence stays.
        auth.unlink(missing_ok=True)
    result = validate(root, seed, palette)
    write_json(root / 'metropolis-review-result.json', result)
    print('PASS real v12 framebuffer inventory/ordinary-player-loading observations; NOT traversal, visual or human acceptance: ' + str(root))
    return result


if __name__ == '__main__':
    def terminated(signum, frame):
        raise KeyboardInterrupt('Owned metropolis capture terminated; evidence retained')
    signal.signal(signal.SIGTERM, terminated)
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--seed', type=int, default=7182)
    parser.add_argument('--palette-profile', choices=PROFILES, default='vanilla_core')
    parser.add_argument('--seconds', type=int, default=2400)
    args = parser.parse_args()
    if not -(1 << 63) <= args.seed < (1 << 63) or not 60 <= args.seconds <= 3600:
        parser.error('Require signed 64-bit seed and bounded 60..3600 seconds')
    execute(args.seed, args.palette_profile, args.seconds)
