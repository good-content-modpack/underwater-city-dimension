#!/usr/bin/env python3
"""Fresh empty saved world + normal native client loading/input, no fixture tickets."""
import fcntl
import os
from pathlib import Path
import secrets
import shutil
import signal
import socket
import struct
import subprocess
import time
from review_client import ROOT, BASE, run, close, require_fresh_world, require_absent, client_preflight
from verify_traversal import verify

CAPTURES=BASE/'traversal-captures'


def available_display():
    for display in range(110,150):
        with socket.socket() as probe:
            probe.settimeout(.1)
            if probe.connect_ex(('127.0.0.1',6000+display))!=0: return display
    raise RuntimeError('No unoccupied authenticated TCP review display available')


def main():
    if BASE.is_symlink(): raise RuntimeError('Unsafe traversal output root')
    BASE.mkdir(parents=True,exist_ok=True)
    client_preflight(BASE, CAPTURES, 'traversal')
    from prepare_client_native import prepare
    libraries=prepare()
    run([str(ROOT/'scripts/gradle_isolated.sh'),'verifyFast','verifyWorld',
         '-Pprofile=structural','-PemptyFixture=true'],BASE/'traversal-seed.log',600,
        dict(os.environ, ABYSSAL_PREPARE_TARGET='gametest'))
    source=BASE/'gametest/structural/world'
    target=BASE/'client/structural/saves/traversal-world'
    target.parent.mkdir(parents=True,exist_ok=True)
    require_fresh_world(target)
    fd=os.open(source/'session.lock',os.O_RDWR|os.O_NOFOLLOW)
    try:
        fcntl.lockf(fd,fcntl.LOCK_EX|fcntl.LOCK_NB)
        shutil.copytree(source,target)
    finally: os.close(fd)
    if any(target.glob('dimensions/better_abyssal_city/abyssal/region/*.mca')):
        raise RuntimeError('Ordinary traversal requires no pre-generated Abyssal regions')
    require_absent(CAPTURES)
    CAPTURES.mkdir()
    with (BASE/'client/structural/options.txt').open('x') as options:
        options.write(
        'renderDistance:8\nsimulationDistance:6\nmaxFps:30\nfullscreen:false\n'
        'onboardAccessibility:false\nshowAutosaveIndicator:false\ntutorialStep:none\npauseOnLostFocus:false\n'
        'soundCategory_music:0.0\n')
    auth=BASE/'tmp/traversal.xauthority'; auth.parent.mkdir(parents=True,exist_ok=True)
    auth.touch(mode=0o600,exist_ok=False); os.chmod(auth,0o600)
    display=available_display()
    subprocess.run(['xauth','-f',str(auth),'add','127.0.0.1:'+str(display),'.',secrets.token_hex(16)],
                   check=True,timeout=10,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
    with (BASE/'traversal-xvfb.log').open('xb') as output:
        xvfb=subprocess.Popen(['Xvfb',':'+str(display),'-screen','0','1280x720x24',
                              '-nolock','-nolisten','unix','-nolisten','local','-listen','tcp','-auth',str(auth)],
                             stdout=output,stderr=subprocess.STDOUT,start_new_session=True)
        try:
            time.sleep(2)
            if xvfb.poll() is not None: raise RuntimeError('Owned native traversal display failed to start')
            env=dict(os.environ,ABYSSAL_PREPARE_TARGET='client',DISPLAY='127.0.0.1:'+str(display),XAUTHORITY=str(auth),
                     LIBGL_ALWAYS_SOFTWARE='1',ALSOFT_DRIVERS='null',ALSOFT_CONF=str(ROOT/'harness/config/alsoft.conf'),
                     LD_LIBRARY_PATH=str(libraries)+(':'+os.environ['LD_LIBRARY_PATH'] if os.environ.get('LD_LIBRARY_PATH') else ''))
            run([str(ROOT/'scripts/gradle_isolated.sh'),'runClient','-Pprofile=structural','-PclientTraversal=true'],
                BASE/'traversal-client.log',4200,env)
        finally:
            close(xvfb); auth.unlink(missing_ok=True)
    images=sorted(CAPTURES.glob('*.png'))
    if not images: raise RuntimeError('Native traversal did not capture any real player-eye images')
    for image in images:
        header=image.read_bytes()[:24]
        if header[:8]!=b'\x89PNG\r\n\x1a\n' or struct.unpack('>II',header[16:24])!=(1280,720):
            raise RuntimeError('Invalid native player-eye framebuffer '+str(image))
    verify()
    print('PASS native movement/captures; agent image inspection and final human judgments remain separate')


if __name__=='__main__':
    def terminated(signum,frame): raise KeyboardInterrupt('Traversal driver terminated')
    signal.signal(signal.SIGTERM,terminated)
    main()
