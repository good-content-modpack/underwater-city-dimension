#!/usr/bin/env python3
"""Project output lock; shared Forge record lock ONLY for explicit shared cache."""
from contextlib import contextmanager, ExitStack
import fcntl
import hashlib
import os
from pathlib import Path
import stat
import subprocess
import sys
from work_paths import ROOT, canonical_runtime_path, work_root, no_symlinks, require_owned_directory


def source_identity(root, output_root):
    digest = hashlib.sha256()
    # Prune rather than scanning generated worlds/caches on every invocation.
    for directory, dirs, files in os.walk(root):
        base = Path(directory)
        dirs[:] = sorted(name for name in dirs if name not in {'.git', '.gradle', '.runtime', 'build', '__pycache__'}
                         and not name.startswith('run-') and base / name != output_root)
        for name in sorted(files):
            path = base / name
            relative = path.relative_to(root)
            # Forge initializes these log sinks on the first clean Gradle run.
            # They are outputs, not authored resources or verification inputs.
            if base == root / 'logs' and name in ('latest.log', 'debug.log'):
                continue
            digest.update(relative.as_posix().encode() + b'\0' + path.read_bytes())
    return digest.hexdigest()


@contextmanager
def locked(path, record=False):
    no_symlinks(path)
    path.parent.mkdir(parents=True, exist_ok=True)
    fd = os.open(path, os.O_CREAT | os.O_RDWR | os.O_NOFOLLOW, 0o600)
    try:
        info = os.fstat(fd)
        if not stat.S_ISREG(info.st_mode) or info.st_uid != os.getuid() or info.st_nlink != 1:
            raise ValueError('Unsafe shared Gradle lock: expected owned regular file with one link')
        (fcntl.lockf if record else fcntl.flock)(fd, fcntl.LOCK_EX)
        yield
    finally:
        os.close(fd)


def lock_plan(root, output_root, shared, actual_cache):
    if shared not in ('true', 'false'):
        raise ValueError('ABYSSAL_SHARED_GRADLE_CACHE must be true or false')
    expected = Path.home() / '.gradle' if shared == 'true' else output_root / 'gradle-home'
    if actual_cache is None or Path(actual_cache) != expected:
        raise ValueError('Gradle cache differs from the explicitly selected owned isolation mode')
    no_symlinks(expected)
    plan = [(root / '.gradle/abyssal-build.lock', False)]
    if shared == 'true':
        # Genuine shared mutable Forge cache: retain interoperability with all
        # remaining Java FileChannel/POSIX record-lock users during migration.
        plan.append((Path.home() / '.worklane/forge-cache.lock', True))
    return plan


def require_cache_args(args, environment):
    # The wrapper processes CLI and Java options as well as GRADLE_USER_HOME.
    for arg in args:
        if (arg.startswith('-g') or arg == '--gradle-user-home' or arg.startswith('--gradle-user-home=')
                or 'gradle.user.home' in arg):
            raise ValueError('Gradle user-home overrides are not allowed; use the selected isolation mode')
    for name in ('JAVA_OPTS', 'GRADLE_OPTS', 'JAVA_TOOL_OPTIONS', '_JAVA_OPTIONS', 'JDK_JAVA_OPTIONS'):
        if 'gradle.user.home' in environment.get(name, ''):
            raise ValueError(f'Gradle user-home override in {name}; use the selected isolation mode')


def main(args):
    require_cache_args(args, os.environ)
    shared = os.environ.get('ABYSSAL_SHARED_GRADLE_CACHE', 'false')
    if shared not in ('true', 'false'):
        raise ValueError('ABYSSAL_SHARED_GRADLE_CACHE must be true or false')
    # A nested tooling contract may already hold the project lock. Reject invalid
    # destinations without claiming, creating or walking a runtime tree first.
    if 'ABYSSAL_WORK_ROOT' in os.environ:
        canonical_runtime_path(Path(os.environ['ABYSSAL_WORK_ROOT']).expanduser())
    java = os.environ.get('JAVA_HOME')
    if java and not os.access(Path(java) / 'bin/java', os.X_OK):
        raise ValueError(f'Missing Java 17 SDK: {java}; set JAVA_HOME to an installed Java 17 SDK')
    # Reject an unsafe shared cache before waiting on a parent Gradle invocation.
    # Repeat the full path validation under lock; this preflight grants no access.
    if shared == 'true':
        no_symlinks(Path.home() / '.gradle')
    with ExitStack() as stack:
        print('Waiting for project output flock', flush=True)
        stack.enter_context(locked(ROOT / '.gradle/abyssal-build.lock'))
        # The previous owner may still be writing/removing files before this point.
        output_root = work_root()
        cache = Path.home() / '.gradle' if shared == 'true' else output_root / 'gradle-home'
        plan = lock_plan(ROOT, output_root, shared, os.environ.get('GRADLE_USER_HOME', str(cache)))
        for path, record in plan[1:]:
            print('Waiting for shared Forge cache record lock', flush=True)
            stack.enter_context(locked(path, record=record))
        tmpdir = output_root / 'tmp'
        for path in (cache, tmpdir):
            no_symlinks(path)
            path.mkdir(mode=0o700, exist_ok=True)
            require_owned_directory(path)
        env = dict(os.environ, ABYSSAL_WORK_ROOT=str(output_root), GRADLE_USER_HOME=str(cache), TMPDIR=str(tmpdir))
        if java:
            env['PATH'] = str(Path(java) / 'bin') + os.pathsep + env.get('PATH', '')
        for name in ('JAVA_OPTS', 'JAVA_TOOL_OPTIONS'):
            env[name] = env.get(name, '') + ' -Djava.io.tmpdir=' + str(tmpdir)
        before = source_identity(ROOT, output_root)
        print(f'Prototype source input SHA-256: {before}', flush=True)
        result = subprocess.call([str(ROOT / 'gradlew'), '--no-daemon', '--max-workers=2', *args], cwd=ROOT, env=env)
        if '--write-verification-metadata' not in args:
            if source_identity(ROOT, output_root) != before:
                print('FAIL: authored inputs changed during verification; result is not acceptance', file=sys.stderr)
                result = 1
            if result == 0:
                print(f'ABYSSAL_WRAPPER_COMPLETE source_sha256={before}', flush=True)
        return result


if __name__ == '__main__':
    try:
        raise SystemExit(main(sys.argv[1:]))
    except ValueError as error:
        print(error, file=sys.stderr)
        raise SystemExit(2) from error
