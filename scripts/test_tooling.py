#!/usr/bin/env python3
"""Bounded tooling contracts: no Gradle, downloads or Minecraft/native launch."""
import fcntl
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch
from work_paths import ROOT, work_root, owned_path
from locked_gradle import locked, source_identity


class ToolingContracts(unittest.TestCase):
    def setUp(self):
        base = Path.home() / '.tmp'
        base.mkdir(exist_ok=True)
        self.temp = tempfile.TemporaryDirectory(prefix='abyssal-tooling-', dir=base)
        self.addCleanup(self.temp.cleanup)
        self.base = Path(self.temp.name)

    def test_root_claim_and_reuse(self):
        root = self.base / 'owned'
        self.assertEqual(root, work_root(str(root)))
        (root / 'tmp').mkdir()
        (root / 'tmp/example').write_text('kept')
        self.assertEqual(root, work_root(str(root)))
        with patch.dict(os.environ, ABYSSAL_WORK_ROOT=str(root)):
            self.assertEqual(root / 'client/structural', owned_path('client', 'structural'))
            for value in ('../escape', '/home/dev/escape'):
                with self.assertRaises(ValueError):
                    owned_path(value)

    def test_reject_unsafe_or_unowned_roots(self):
        populated = self.base / 'existing'
        populated.mkdir()
        (populated / 'player-world').write_text('valuable')
        link = self.base / 'linked'
        link.symlink_to(populated, target_is_directory=True)
        for value in ('relative', str(Path.home()), str(ROOT), str(ROOT / 'src/runtime'), '/tmp/abyssal', str(populated), str(link), str(self.base / '../escape')):
            with self.subTest(value=value), self.assertRaises(ValueError):
                work_root(value)
        self.assertEqual('valuable', (populated / 'player-world').read_text())

    def test_descendant_symlink_rejected(self):
        root = work_root(str(self.base / 'owned'))
        (root / 'client').mkdir()
        (root / 'client/structural').symlink_to(self.base, target_is_directory=True)
        with self.assertRaisesRegex(ValueError, 'symlink'):
            work_root(str(root))

    def test_cache_links_and_hardlinks_cannot_escape(self):
        root = work_root(str(self.base / 'owned'))
        (root / 'gradle-home').mkdir()
        link = root / 'gradle-home/cache'
        link.symlink_to(self.base, target_is_directory=True)
        with self.assertRaisesRegex(ValueError, 'symlink'):
            work_root(str(root))
        link.unlink()
        valuable = self.base / 'valuable'
        valuable.write_text('keep')
        os.link(valuable, root / 'build.log')
        with self.assertRaisesRegex(ValueError, 'hardlinked'):
            work_root(str(root))
        self.assertEqual('keep', valuable.read_text())

    def test_internal_flite_library_link_is_allowed(self):
        root = work_root(str(self.base / 'owned'))
        libs = root / 'native-deps/flite-runtime/lib'
        libs.mkdir(parents=True)
        (libs / 'libflite.so.1').write_text('synthetic')
        link = libs / 'libflite.so'
        link.symlink_to('libflite.so.1')
        self.assertEqual(root, work_root(str(root)))
        (root / 'native-deps/flite-build.log').write_text('synthetic')
        unrelated = root / 'native-deps/unrelated.so'
        unrelated.symlink_to('flite-build.log')
        with self.assertRaisesRegex(ValueError, 'symlink'):
            work_root(str(root))
        unrelated.unlink()
        link.unlink()
        link.symlink_to('libflite.so.999')
        with self.assertRaisesRegex(ValueError, 'symlink'):
            work_root(str(root))
        link.unlink()
        link.symlink_to(self.base / 'outside.so')
        with self.assertRaisesRegex(ValueError, 'symlink'):
            work_root(str(root))

    def test_forge_root_log_sinks_are_not_authored_inputs(self):
        root = self.base / 'repo'
        logs = root / 'logs'
        logs.mkdir(parents=True)
        before = source_identity(root, root / '.runtime')
        for name in ('latest.log', 'debug.log'):
            (logs / name).write_text('generated')
        self.assertEqual(before, source_identity(root, root / '.runtime'))
        (logs / 'other.log').write_text('not a known sink')
        self.assertNotEqual(before, source_identity(root, root / '.runtime'))
        (logs / 'other.log').unlink()
        (root / 'src/logs').mkdir(parents=True)
        (root / 'src/logs/latest.log').write_text('authored')
        self.assertNotEqual(before, source_identity(root, root / '.runtime'))

    def test_generated_state_does_not_change_source_identity(self):
        root = self.base / 'repo'
        root.mkdir()
        (root / 'authored.py').write_text('a')
        output = root / '.runtime'
        before = source_identity(root, output)
        output.mkdir()
        (output / 'world').write_text('generated')
        (root / 'build').mkdir()
        (root / 'build/class').write_text('generated')
        self.assertEqual(before, source_identity(root, output))
        (root / 'authored.py').write_text('b')
        self.assertNotEqual(before, source_identity(root, output))

    def test_both_lock_protocols_exclude_a_second_process(self):
        # Only synthetic local locks, never the actual shared heavy slot.
        for record in (False, True):
            path = self.base / ('record' if record else 'flock')
            code = ('import fcntl, os, sys\n'
                    'fd=os.open(sys.argv[1],os.O_RDWR)\n'
                    'try:\n'
                    ' (fcntl.lockf if sys.argv[2]=="True" else fcntl.flock)(fd,fcntl.LOCK_EX|fcntl.LOCK_NB)\n'
                    'except BlockingIOError:\n sys.exit(3)\n')
            with locked(path, record=record):
                result = subprocess.run([sys.executable, '-B', '-c', code, str(path), str(record)], timeout=5)
                self.assertEqual(3, result.returncode)
            result = subprocess.run([sys.executable, '-B', '-c', code, str(path), str(record)], timeout=5)
            self.assertEqual(0, result.returncode)

    def test_shell_rejects_unsafe_paths_before_launch(self):
        env = dict(os.environ, ABYSSAL_WORK_ROOT=str(ROOT / 'src/unsafe-runtime'), JAVA_HOME=str(self.base / 'missing-sdk'))
        result = subprocess.run([str(ROOT / 'scripts/gradle_isolated.sh'), 'verifyGeneration'],
                                env=env, capture_output=True, text=True, timeout=5)
        self.assertNotEqual(0, result.returncode)
        expected = 'must be .runtime' if ROOT.is_relative_to(Path.home().resolve()) else 'beneath HOME'
        self.assertIn(expected, result.stderr)
        self.assertNotIn('Waiting for shared', result.stdout)
        self.assertFalse((ROOT / 'src/unsafe-runtime').exists())

    def test_generation_entry_point_is_build_only(self):
        wrapper = (ROOT / 'scripts/verify_generation.sh').read_text()
        self.assertIn('verifyGeneration -Pprofile=core', wrapper)
        build = (ROOT / 'build.gradle.kts').read_text()
        task = build.split('tasks.register("verifyGeneration") {', 1)[1].split('tasks.register("verifyFull")', 1)[0]
        self.assertIn('"verifyFast", "jar", toolingContracts', task)
        for forbidden in ('verifyFull', 'verifyWorld', 'verifyCoverage', 'runClient', 'runGameTestServer'):
            self.assertNotIn(forbidden, task)
        self.assertIn('":planner:check"', build.split('tasks.register("verifyFast")', 1)[1].split('val prepareHarness', 1)[0])
        self.assertNotIn('workspace_artifacts', build)
        self.assertIn('workingDirectory(workRoot.resolve("gametest/$profile"))', build)


if __name__ == '__main__':
    unittest.main()
