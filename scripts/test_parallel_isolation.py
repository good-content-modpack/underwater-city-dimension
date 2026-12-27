#!/usr/bin/env python3
"""Scoped-cache locking contracts, not native acceptance."""
from contextlib import contextmanager, redirect_stdout
from io import StringIO
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
from locked_gradle import lock_plan, main, require_cache_args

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
            shared = (Path.home() / '.worklane/forge-cache.lock', True)
            self.assertEqual(plan, [(base / 'sources/project/.gradle/abyssal-build.lock', False), shared])
            self.assertEqual(shared, lock_plan(Path.home() / 'direct-checkout', base / 'run', 'true',
                                              str(Path.home() / '.gradle'))[-1])

    def test_mutable_tree_inspection_and_gradle_happen_inside_the_project_lock(self):
        with tempfile.TemporaryDirectory(dir=Path.home() / '.tmp') as tmp:
            base = Path(tmp)
            active = []

            @contextmanager
            def hold(path, record=False):
                self.assertEqual(base / '.gradle/abyssal-build.lock', path)
                self.assertFalse(record)
                active.append(path)
                try:
                    yield
                finally:
                    active.pop()

            def scan():
                self.assertEqual(1, len(active))
                return base

            def gradle(command, *, cwd, env):
                self.assertEqual(1, len(active))
                self.assertEqual(base, cwd)
                self.assertEqual(str(base / 'gradle-home'), env['GRADLE_USER_HOME'])
                self.assertEqual(str(base / 'tmp'), env['TMPDIR'])
                return 0

            with patch('locked_gradle.ROOT', base), patch('locked_gradle.locked', hold), \
                    patch('locked_gradle.work_root', scan), patch('locked_gradle.source_identity', return_value='a'*64), \
                    patch('locked_gradle.subprocess.call', gradle), patch.dict('os.environ', {}, clear=True):
                # This test runs inside verifyFast during real native qualification.
                # Assert the mock receipt here; never emit it into the outer wrapper log.
                with redirect_stdout(StringIO()) as output:
                    self.assertEqual(0, main(['help']))
                lines = output.getvalue().splitlines()
                self.assertIn('Prototype source input SHA-256: ' + 'a'*64, lines)
                self.assertEqual('ABYSSAL_WRAPPER_COMPLETE source_sha256=' + 'a'*64, lines[-1])
            self.assertEqual([], active)

    def test_cli_cache_override_refused_before_work_root_or_gradle(self):
        for options in (('-g', '/bad'), ('-g/bad',), ('--gradle-user-home', '/bad'),
                        ('--gradle-user-home=/bad',), ('-Dgradle.user.home=/bad',),
                        ('--system-prop', 'gradle.user.home=/bad')):
            with self.subTest(options=options), patch('locked_gradle.work_root') as root, patch('locked_gradle.subprocess.call') as launch:
                with self.assertRaisesRegex(ValueError, 'user-home override'):
                    main(list(options))
                root.assert_not_called()
                launch.assert_not_called()
        for name in ('JAVA_OPTS', 'GRADLE_OPTS', 'JAVA_TOOL_OPTIONS', '_JAVA_OPTIONS', 'JDK_JAVA_OPTIONS'):
            with self.assertRaisesRegex(ValueError, name):
                require_cache_args(['help'], {name: '-Dgradle.user.home=/bad'})
        require_cache_args(['-Pprofile=structural', 'compileJava'], {'JAVA_OPTS': '-Xmx1G'})

    def test_implicit_or_mismatched_shared_cache_and_unknown_mode_fail_closed(self):
        with tempfile.TemporaryDirectory(dir=Path.home() / '.tmp') as tmp:
            base = Path(tmp)
            for mode, cache in [('false', None), ('false', str(Path.home() / '.gradle')),
                                ('true', str(base / 'run/gradle-home')), ('anything', str(base))]:
                with self.subTest(mode=mode, cache=cache), self.assertRaises(ValueError):
                    lock_plan(base / 'sources/project', base / 'run', mode, cache)

if __name__ == '__main__':
    unittest.main()
