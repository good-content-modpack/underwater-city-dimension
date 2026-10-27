#!/usr/bin/env python3
"""Scoped-cache locking contracts, not native acceptance."""
from pathlib import Path
import tempfile
import unittest
from locked_gradle import lock_plan

class ParallelIsolation(unittest.TestCase):
    def test_independent_projects_and_owned_caches_have_no_global_lock(self):
        with tempfile.TemporaryDirectory(dir=Path.home() / '.tmp') as tmp:
            base = Path(tmp)
            plans = [lock_plan(base / ('sources/' + name), base / ('run-' + name), 'false',
                               str(base / ('run-' + name) / 'gradle-home')) for name in ('a','b')]
            self.assertEqual(len(plans[0]), 1)
            self.assertEqual(len(plans[1]), 1)
            self.assertNotEqual(plans[0][0][0], plans[1][0][0])
            self.assertFalse(plans[0][0][1])
            self.assertFalse(any('better-content-gradle.lock' in str(p) for plan in plans for p, _ in plan))

    def test_explicit_shared_cache_keeps_real_posix_forge_record_lock(self):
        with tempfile.TemporaryDirectory(dir=Path.home() / '.tmp') as tmp:
            base = Path(tmp)
            plan = lock_plan(base / 'sources/project', base / 'run', 'true', str(Path.home() / '.gradle'))
            self.assertEqual(plan, [(base / 'sources/project/.gradle/abyssal-build.lock', False),
                                    (base / '.worklane/forge-cache.lock', True)])

    def test_implicit_or_mismatched_shared_cache_and_unknown_mode_fail_closed(self):
        with tempfile.TemporaryDirectory(dir=Path.home() / '.tmp') as tmp:
            base = Path(tmp)
            for mode, cache in [('false', None), ('false', str(Path.home() / '.gradle')),
                                ('true', str(base / 'run/gradle-home')), ('anything', str(base))]:
                with self.subTest(mode=mode, cache=cache), self.assertRaises(ValueError):
                    lock_plan(base / 'sources/project', base / 'run', mode, cache)

if __name__ == '__main__':
    unittest.main()
