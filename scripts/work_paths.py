#!/usr/bin/env python3
"""Owned, user-space output paths shared by Python, shell and Gradle tooling."""
import argparse
from functools import lru_cache
import grp
import os
import pwd
import re
import stat
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
OWNER = 'underwater-city-dimension-runtime-v1\n'
FLITE_COMMIT = 'e9e2e37c329dbe98bfeb27a1828ef9a71fa84f88'
FLITE_LIBRARY = re.compile(r'libflite(?:_[A-Za-z0-9_]+)?\.so(?:\.\d+)*')


def require_absent(*paths):
    """No evidence/save may be silently reused, truncated, moved or pruned."""
    for path in paths:
        if path.exists() or path.is_symlink():
            raise FileExistsError(f'Refusing existing world/capture/log evidence: {path}; choose a NEW owned ABYSSAL_WORK_ROOT. Existing bytes are retained.')


def flite_link(child, native):
    if not child.is_relative_to(native) or not FLITE_LIBRARY.fullmatch(child.name):
        return False
    directory = child.parent.relative_to(native).parts
    if directory != ('flite-runtime', 'lib') and not (len(directory) == 4
            and directory[:2] == ('flite-' + FLITE_COMMIT, 'build') and directory[3] == 'lib'):
        return False
    try:
        target = child.resolve(strict=True)
        return (target.parent == child.parent and FLITE_LIBRARY.fullmatch(target.name) is not None
                and target.is_file())
    except (OSError, RuntimeError):
        return False


def no_symlinks(path):
    for part in (path, *path.parents):
        if part.is_symlink():
            raise ValueError(f'Unsafe symlink in runtime path: {part}; choose a real owned directory')


@lru_cache(maxsize=None)
def owner_group_is_private(uid, gid):
    # Support the usual 0002 umask only for a known single-user primary group.
    try:
        owner = pwd.getpwuid(uid)
        group = grp.getgrgid(gid)
    except KeyError:
        return False
    return (gid == owner.pw_gid and all(name == owner.pw_name for name in group.gr_mem)
            and all(entry.pw_uid == uid for entry in pwd.getpwall() if entry.pw_gid == gid))


def require_owned_directory(path):
    info = path.lstat()
    if (not stat.S_ISDIR(info.st_mode) or info.st_uid != os.getuid() or info.st_mode & 0o002
            or (info.st_mode & 0o020 and not owner_group_is_private(info.st_uid, info.st_gid))):
        raise ValueError(f'Runtime directory must be real, owned, and not writable by others: {path}')


def fail_walk(error):
    raise RuntimeError(f'Could not fully inspect owned runtime tree: {error}') from error


def canonical_runtime_path(path):
    home = Path.home().resolve()
    if not path.is_absolute() or '..' in path.parts or any(char.isspace() for char in str(path)):
        raise ValueError('ABYSSAL_WORK_ROOT must be an absolute path without whitespace or .. components (Java option environment compatibility)')
    no_symlinks(path)
    if path.resolve() != path:
        raise ValueError('ABYSSAL_WORK_ROOT must be a canonical path')
    if not path.is_relative_to(home) or path == home or path in ROOT.parents or path == ROOT:
        raise ValueError('ABYSSAL_WORK_ROOT must be a dedicated owned directory beneath HOME, not HOME or a project ancestor')
    if path.is_relative_to(ROOT) and not path.is_relative_to(ROOT / '.runtime'):
        raise ValueError('Inside this project, ABYSSAL_WORK_ROOT must be .runtime or a child of .runtime')
    return path


def require_claimed_runtime(path):
    path = canonical_runtime_path(path)
    marker = path / '.abyssal-runtime-owner'
    no_symlinks(marker)
    try:
        require_owned_directory(path)
        info = marker.lstat()
    except FileNotFoundError as missing:
        raise ValueError('Runtime must be already claimed before use') from missing
    if not stat.S_ISREG(info.st_mode) or info.st_uid != os.getuid() or info.st_nlink != 1:
        raise ValueError('Unsafe runtime ownership marker; choose a new empty owned directory')
    if marker.read_text() != OWNER:
        raise ValueError('Runtime ownership marker differs; choose a new empty owned directory')
    return path


def work_root(value=None):
    raw = value if value is not None else os.environ.get('ABYSSAL_WORK_ROOT', str(ROOT / '.runtime'))
    path = canonical_runtime_path(Path(raw).expanduser())
    marker = path / '.abyssal-runtime-owner'
    no_symlinks(marker)
    # The user must choose trustworthy ancestors; do not adopt an unsafe runtime root itself.
    if path.exists():
        require_owned_directory(path)
    if marker.exists():
        require_claimed_runtime(path)
    elif path.exists() and any(path.iterdir()):
        raise ValueError('Refusing nonempty unmarked ABYSSAL_WORK_ROOT; choose a NEW empty directory, never a player save or shared artifacts')
    path.mkdir(mode=0o700, parents=True, exist_ok=True)
    if not marker.exists():
        with marker.open('x') as stream:
            stream.write(OWNER)
    # Never follow a nested writable path into another project/save/cache.
    # Flite's built .so links are the sole exception and must remain internal.
    native = path / 'native-deps'
    for directory, dirs, files in os.walk(path, followlinks=False, onerror=fail_walk):
        base = Path(directory)
        require_owned_directory(base)
        for name in dirs:
            no_symlinks(base / name)
            require_owned_directory(base / name)
        for name in files:
            child = base / name
            if child.is_symlink():
                if flite_link(child, native):
                    continue
                raise ValueError(f'Unsafe symlink in runtime path: {child}; choose a new owned root')
            info = child.stat()
            if not stat.S_ISREG(info.st_mode) or info.st_nlink != 1 or info.st_uid != os.getuid():
                raise ValueError(f'Runtime file must be regular, owned and not hardlinked: {child}; choose a new owned root')
    return path


def owned_path(*parts):
    root = work_root()
    path = root.joinpath(*parts)
    if '..' in path.parts or not path.is_relative_to(root):
        raise ValueError('Output path escapes ABYSSAL_WORK_ROOT')
    no_symlinks(path)
    return path


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--part', default='')
    args = parser.parse_args()
    print(owned_path(args.part))
