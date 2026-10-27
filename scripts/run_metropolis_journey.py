#!/usr/bin/env python3
"""One retained fresh ordinary journey; isolated bounded run, coordinate actual conflicts."""
import argparse
import os
from pathlib import Path
import secrets
import signal
import subprocess
import time
from metropolis_runtime import PROFILES, fresh_root, native, copy_world, write_json
from review_client import ROOT, require_absent, run, close
from traverse_client import available_display
from verify_metropolis_journey import validate


def arguments(mode, seed, palette, seconds):
    if mode not in ('walk', 'rail') or palette not in PROFILES:
        raise ValueError('Require explicit walk|rail and known palette')
    if type(seed) is not int or not -(1 << 63) <= seed < (1 << 63):
        raise ValueError('Require signed64 seed')
    if type(seconds) is not int or not 60 <= seconds <= (1800 if mode == 'walk' else 900):
        raise ValueError('Bound journey launch to60..1800walk /60..900rail seconds')


def execute(mode, seed, palette, seconds):
    arguments(mode, seed, palette, seconds)
    root = fresh_root()  # EULA, ownership and fresh world/log scope checked before downloads or launch.
    require_absent(root / 'metropolis-journey-result.json', root / 'metropolis-journey-client.log',
                   root / 'metropolis-journey-xvfb.log', root / 'metropolis-journey')
    bootstrap = native(root, 'bootstrap', seed, palette, min(seconds, 900))
    copy_world(root / 'gametest/structural/world', root / 'client/structural/saves/metropolis-review-world',
               root / 'client/structural/metropolis-copy.json', Path(bootstrap['log']), seed, palette, 'client')
    output = root / 'metropolis-journey';output.mkdir()
    options = root / 'client/structural/options.txt'
    with options.open('x') as stream:
        stream.write('renderDistance:8\nsimulationDistance:6\nmaxFps:30\nfullscreen:false\ngamma:0.5\n'
                     'onboardAccessibility:false\nshowAutosaveIndicator:false\ntutorialStep:none\n'
                     'pauseOnLostFocus:false\nsoundCategory_music:0.0\n')
    from prepare_client_native import prepare
    libraries = prepare()
    auth = root / 'tmp/metropolis-journey.xauthority';auth.parent.mkdir(parents=True, exist_ok=True)
    auth.touch(mode=0o600, exist_ok=False)
    display = available_display()
    try:
        subprocess.run(['xauth', '-f', str(auth), 'add', '127.0.0.1:' + str(display), '.', secrets.token_hex(16)],
                       check=True, timeout=10, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        with (root / 'metropolis-journey-xvfb.log').open('xb') as log:
            xvfb = subprocess.Popen(['Xvfb', ':' + str(display), '-screen', '0', '1280x720x24', '-nolock',
                                     '-nolisten', 'unix', '-nolisten', 'local', '-listen', 'tcp', '-auth', str(auth)],
                                    stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
            try:
                time.sleep(2)
                if xvfb.poll() is not None:
                    raise RuntimeError('Owned ordinary-journey framebuffer unavailable; all evidence retained')
                env = dict(os.environ, ABYSSAL_WORK_ROOT=str(root), ABYSSAL_PREPARE_TARGET='client',
                           ABYSSAL_METROPOLIS_COPY='client', DISPLAY='127.0.0.1:' + str(display), XAUTHORITY=str(auth),
                           LIBGL_ALWAYS_SOFTWARE='1', LP_NUM_THREADS='2', ALSOFT_DRIVERS='null', ALSOFT_CONF=str(ROOT / 'harness/config/alsoft.conf'),
                           LD_LIBRARY_PATH=str(libraries) + (':' + os.environ['LD_LIBRARY_PATH'] if os.environ.get('LD_LIBRARY_PATH') else ''))
                command = [str(ROOT / 'scripts/gradle_isolated.sh'), 'runClient', '-Pprofile=structural',
                           '-PmetropolisJourney=' + mode, '-PfixtureSeed=' + str(seed), '-PpaletteProfile=' + palette]
                run(command, root / 'metropolis-journey-client.log', seconds, env)
            finally:
                close(xvfb)
    finally:
        # Ephemeral X credential only; no world/log/receipt/partial failure is deleted.
        auth.unlink(missing_ok=True)
    result = validate(root, mode, seed, palette)
    write_json(root / 'metropolis-journey-result.json', result)
    print('PASS observed native ordinary SURVIVAL ' + mode + ' journey; NOT visual/human/full-gameplay acceptance: ' + str(root))
    return result


if __name__ == '__main__':
    def terminated(signum, frame):
        raise KeyboardInterrupt('Owned ordinary journey interrupted; all evidence retained')
    signal.signal(signal.SIGTERM, terminated)
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--mode', choices=('walk','rail'), required=True)
    parser.add_argument('--seed', type=int, default=7182)
    parser.add_argument('--palette-profile', choices=PROFILES, default='vanilla_core')
    parser.add_argument('--seconds', type=int)
    args = parser.parse_args()
    execute(args.mode, args.seed, args.palette_profile, args.seconds if args.seconds is not None else (1800 if args.mode == 'walk' else 900))
