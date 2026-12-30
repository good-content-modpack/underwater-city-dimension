"""Dispose only new, synthetic scratch trees after the entire contract passes."""
from contextvars import ContextVar
from os.path import samestat
from pathlib import Path
import shutil
import tempfile
import unittest


_owned = ContextVar('synthetic_roots', default=None)


def scratch(base, prefix):
    if base.resolve() != base or base.parent != Path.home() / '.tmp' or base.name not in {
            'abyssal-synthetic-evidence', 'abyssal-metropolis-synthetic', 'abyssal-metropolis-journey-synthetic'}:
        raise ValueError('invalid synthetic parent')
    if '/' in prefix:
        raise ValueError('invalid synthetic prefix')
    path = Path(tempfile.mkdtemp(prefix=prefix, dir=base))
    roots = _owned.get()
    if roots is not None:
        roots.append((path, path.stat()))
    return path


class SyntheticCase(unittest.TestCase):
    def run(self, result=None):
        roots = []
        token = _owned.set(roots)
        def issues(r):
            return sum(len(getattr(r, k, ())) for k in ('errors', 'failures', 'skipped', 'unexpectedSuccesses', 'expectedFailures'))
        before = issues(result)
        try:
            # Keep failed, skipped and interrupted cases. Assertions about retained
            # writer/reader evidence run before cleanup, including negative controls.
            result = super().run(result)
        finally:
            _owned.reset(token)
        if issues(result) == before:
            for path, original in roots:
                if path.exists() and path.resolve() == path and samestat(path.stat(), original):
                    shutil.rmtree(path)
        return result
