#!/usr/bin/env python3
"""Owned, user-space output paths shared by Python, shell and Gradle tooling."""
import argparse
import os
import stat
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
OWNER = 'underwater-city-dimension-runtime-v1\n'


def no_symlinks(path):
    for part in (path, *path.parents):
        if part.is_symlink():
            raise ValueError(f'Unsafe symlink in runtime path: {part}; choose a real owned directory')


def work_root(value=None):
    raw = value if value is not None else os.environ.get('ABYSSAL_WORK_ROOT', str(ROOT / '.runtime'))
    path = Path(raw).expanduser()
    home = Path.home().resolve()
    if not path.is_absolute() or '..' in path.parts or any(char.isspace() for char in str(path)):
        raise ValueError('ABYSSAL_WORK_ROOT must be an absolute path without whitespace or .. components (Java option environment compatibility)')
    no_symlinks(path)
    path = path.resolve()
    if not path.is_relative_to(home) or path == home or path in ROOT.parents or path == ROOT:
        raise ValueError('ABYSSAL_WORK_ROOT must be a dedicated owned directory beneath HOME, not HOME or a project ancestor')
    if path.is_relative_to(ROOT) and not path.is_relative_to(ROOT / '.runtime'):
        raise ValueError('Inside this project, ABYSSAL_WORK_ROOT must be .runtime or a child of .runtime')
    marker = path / '.abyssal-runtime-owner'
    no_symlinks(marker)
    if path.exists() and not path.is_dir():
        raise ValueError('ABYSSAL_WORK_ROOT must be a directory')
    if marker.exists():
        info = marker.stat()
        if not stat.S_ISREG(info.st_mode) or info.st_uid != os.getuid() or info.st_nlink != 1:
            raise ValueError('Unsafe runtime ownership marker; choose a new empty owned directory')
        if marker.read_text() != OWNER:
            raise ValueError('Runtime ownership marker differs; choose a new empty owned directory')
    elif path.exists() and any(path.iterdir()):
        raise ValueError('Refusing nonempty unmarked ABYSSAL_WORK_ROOT; choose a NEW empty directory, never a player save or shared artifacts')
    path.mkdir(parents=True, exist_ok=True)
    if not marker.exists():
        with marker.open('x') as stream:
            stream.write(OWNER)
    # Never follow a nested writable path into another project/save/cache.
    # Flite's built .so links are the sole exception and must remain internal.
    native = path / 'native-deps'
    for directory, dirs, files in os.walk(path, followlinks=False):
        base = Path(directory)
        for name in dirs:
            no_symlinks(base / name)
        for name in files:
            child = base / name
            if child.is_symlink():
                if child.is_relative_to(native) and '.so' in child.name and child.resolve().is_relative_to(native):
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
