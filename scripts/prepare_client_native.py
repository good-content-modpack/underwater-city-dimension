#!/usr/bin/env python3
"""Pinned user-space narrator runtime dependency; no OS package installation."""
import ctypes
import hashlib
import os
import shutil
from pathlib import Path
import subprocess
import tarfile
import tempfile
import urllib.request

from work_paths import FLITE_COMMIT as COMMIT, owned_path
SHA256 = '1eebf476797cea10b4706cfbb9db9ba34f7b8ccb1fe7e0069b0b7528e0b0be46'
URL = 'https://codeload.github.com/festvox/flite/tar.gz/' + COMMIT


def verified_archive(base):
    archive = base / 'flite-source.tar.gz'
    if archive.is_symlink() or (archive.exists() and not archive.is_file()):
        raise RuntimeError('Unsafe Flite source archive path')
    if archive.is_file() and archive.stat().st_size <= 50_000_000:
        with archive.open('rb') as stream:
            if hashlib.file_digest(stream, 'sha256').hexdigest() == SHA256:
                return archive
    with urllib.request.urlopen(URL, timeout=60) as response:
        data = response.read(50_000_001)
    if len(data) > 50_000_000:
        raise RuntimeError('Oversized native dependency')
    if hashlib.sha256(data).hexdigest() != SHA256:
        raise RuntimeError('Pinned Flite source checksum mismatch')
    fd, temp = tempfile.mkstemp(prefix='.flite-', dir=base)
    try:
        with os.fdopen(fd, 'wb') as stream:
            stream.write(data)
        os.replace(temp, archive)
    finally:
        Path(temp).unlink(missing_ok=True)
    return archive


def prepare():
    BASE = owned_path('native-deps')
    BASE.mkdir(parents=True, exist_ok=True)
    archive = verified_archive(BASE)
    source = BASE / ('flite-' + COMMIT)
    prefix = BASE / 'flite-runtime'
    # Build from verified source in this invocation, not a leftover binary/report.
    for path in (source, prefix):
        if path.is_symlink() or path.resolve().parent!=BASE.resolve():
            raise RuntimeError('Unsafe native dependency output path')
        if path.exists(): shutil.rmtree(path)
    with tarfile.open(archive) as contents:
        contents.extractall(BASE, filter='data')
    if not (prefix / 'lib/libflite_cmu_us_kal16.so').is_file():
        (source / 'config/kal16.lv').write_text('LEXES += cmulex\nLANGS += usenglish\nVOXES += cmu_us_kal16\n')
        env = dict(os.environ, TMPDIR=str(BASE))
        with (BASE / 'flite-build.log').open('wb') as log:
            for command in ([str(source / 'configure'), '--enable-shared', '--with-audio=none',
                             '--with-langvox=kal16', '--prefix=' + str(prefix)],
                            ['make', '-j2', 'HOST_ONLY_DIRS='],
                            ['make', '-C', 'main', 'shared_libs']):
                subprocess.run(command, cwd=source, env=env, stdout=log,
                               stderr=subprocess.STDOUT, check=True, timeout=300)
        libraries=list((source / 'build').glob('*/lib'))
        if len(libraries)!=1:
            raise RuntimeError('Ambiguous native build architecture')
        (prefix / 'lib').mkdir(parents=True, exist_ok=True)
        for library in libraries[0].glob('*.so*'):
            dest=prefix / 'lib' / library.name
            dest.unlink(missing_ok=True)
            if library.is_symlink(): dest.symlink_to(os.readlink(library))
            else: shutil.copyfile(library, dest)
        shutil.copyfile(source / 'COPYING', prefix / 'COPYING')
    # Validate real libraries and the exact entry points Mojang text2speech uses.
    core = ctypes.CDLL(str(prefix / 'lib/libflite.so'), mode=ctypes.RTLD_GLOBAL)
    if core.flite_init() != 0:
        raise RuntimeError('Native Flite initialization failed')
    for name in ('usenglish', 'cmulex'):
        ctypes.CDLL(str(prefix / ('lib/libflite_' + name + '.so')), mode=ctypes.RTLD_GLOBAL)
    voice = ctypes.CDLL(str(prefix / 'lib/libflite_cmu_us_kal16.so'))
    voice.register_cmu_us_kal16.restype = ctypes.c_void_p
    voice.register_cmu_us_kal16.argtypes = [ctypes.c_char_p]
    if not voice.register_cmu_us_kal16(None):
        raise RuntimeError('Native narrator voice registration failed')
    print('Verified user-space pinned Flite narrator libraries')
    return prefix / 'lib'


if __name__ == '__main__':
    print(prepare())
