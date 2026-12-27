"""Copy closed Java writer worlds without reopening the process-associated lock inode."""
from contextlib import contextmanager
import fcntl
import hashlib
import os
from pathlib import Path
import shutil
import stat

from work_paths import no_symlinks

SESSION_LOCK = 'session.lock'


def read_owned_evidence(path):
    no_symlinks(path)
    fd = os.open(path, os.O_RDONLY | os.O_NOFOLLOW | os.O_NONBLOCK)
    with os.fdopen(fd, 'rb') as stream:
        info = os.fstat(stream.fileno())
        if not stat.S_ISREG(info.st_mode) or info.st_uid != os.getuid() or info.st_nlink != 1:
            raise ValueError(f'Unsafe writer evidence: {path}')
        return stream.read()


@contextmanager
def closed_writer(world):
    lock = world / SESSION_LOCK
    no_symlinks(lock)
    fd = os.open(lock, os.O_RDWR | os.O_NOFOLLOW | os.O_NONBLOCK)
    try:
        info = os.fstat(fd)
        if not stat.S_ISREG(info.st_mode) or info.st_uid != os.getuid() or info.st_nlink != 1:
            raise RuntimeError(f'Unsafe writer session lock: {lock}')
        fcntl.lockf(fd, fcntl.LOCK_EX | fcntl.LOCK_NB)
        yield
    finally:
        os.close(fd)


def tree_digest(world):
    """Identity of persisted content, excluding the root's ephemeral session lock."""
    no_symlinks(world)
    if not world.is_dir():
        raise RuntimeError('Fresh writer world is missing')
    digest = hashlib.sha256()
    for path in sorted(world.rglob('*')):
        if path == world / SESSION_LOCK:
            continue
        no_symlinks(path)
        info = path.stat()
        directory = stat.S_ISDIR(info.st_mode)
        if info.st_uid != os.getuid() or (not directory and (not stat.S_ISREG(info.st_mode) or info.st_nlink != 1)):
            raise RuntimeError(f'Unsafe persisted writer file: {path}')
        name = path.relative_to(world).as_posix().encode()
        digest.update((b'D' if directory else b'F') + len(name).to_bytes(8, 'big') + name)
        if not directory:
            digest.update(info.st_size.to_bytes(8, 'big'))
            with path.open('rb') as stream:
                for block in iter(lambda: stream.read(1024 * 1024), b''):
                    digest.update(block)
    return digest.hexdigest()


def copy_world_tree(source, target):
    """Caller holds closed_writer through all reads and verification; never copy its lock."""
    def ignore(directory, names):
        return {SESSION_LOCK} if Path(directory) == source else set()

    shutil.copytree(source, target, ignore=ignore)


def require_copy_source(source, target, source_log, scenario):
    for value in (source, target, source_log):
        no_symlinks(value)
        if not value.is_absolute() or value.resolve() != value:
            raise ValueError(f'Copy evidence must use canonical absolute paths: {value}')
    if source.name != 'world' or source.parent.name != 'structural' or source.parents[1].name != 'gametest':
        raise ValueError('Only this fresh GameTest writer world may be copied')
    if source.is_relative_to(target) or target.is_relative_to(source):
        raise ValueError('Source and copied world paths must not overlap')
    if source_log != source.parents[2] / ('metropolis-' + scenario + '.log'):
        raise ValueError('Copy must consume this writer runtime\'s exact native scenario log')
