#!/usr/bin/env python3
"""Driver freshness and unchanged-candidate contracts; not native acceptance."""
import contextlib
import io
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import verify_restart as driver

BASE = Path('/home/dev/workspace_artifacts/reviews/abyssal-mvp/tmp')


class RestartContracts(unittest.TestCase):
    def exercise(self, changed_source=False, changed_marker=False):
        BASE.mkdir(parents=True, exist_ok=True)
        # Retain the unique synthetic fixture on success and failure; no teardown purge.
        with contextlib.nullcontext(tempfile.mkdtemp(dir=BASE)) as directory:
            out = Path(directory)
            marker = out / 'marker.dat'
            marker.write_bytes(b'historical marker')
            phases = []
            def run(phase):
                phases.append(phase)
                if phase == 'write':
                    self.assertFalse(marker.exists(), 'Historical marker must be removed before writer')
                    marker.write_bytes(b'fresh writer marker')
                elif changed_marker:
                    marker.write_bytes(b'mutated reader marker')
                identity = 'a' * 64 if phase == 'write' or not changed_source else 'b' * 64
                (out / ('restart-' + phase + '.log')).write_text('Prototype source input SHA-256: ' + identity + '\n')
            with patch.object(driver, 'OUT', out), patch.object(driver, 'MARKER', marker), patch.object(driver, 'run', run), contextlib.redirect_stdout(io.StringIO()):
                driver.main()
            self.assertEqual(['write', 'read'], phases)

    def test_fixture_retained_on_success_and_failure(self):
        made = []
        create = tempfile.mkdtemp
        def record_fixture(**kwargs):
            path = create(**kwargs)
            made.append(Path(path))
            return path
        with patch.object(tempfile, 'mkdtemp', side_effect=record_fixture):
            self.exercise()
            with self.assertRaisesRegex(RuntimeError, 'candidate changed'):
                self.exercise(changed_source=True)
        self.assertEqual(2, len(made))
        for path in made:
            self.assertTrue(path.is_dir())
            self.assertTrue((path / 'marker.dat').is_file())
            self.assertTrue((path / 'restart-read.log').is_file())

    def test_fresh_two_phase_sequence(self):
        self.exercise()

    def test_changed_candidate_rejected(self):
        with self.assertRaisesRegex(RuntimeError, 'candidate changed'):
            self.exercise(changed_source=True)

    def test_changed_marker_rejected(self):
        with self.assertRaisesRegex(RuntimeError, 'marker changed'):
            self.exercise(changed_marker=True)


if __name__ == '__main__':
    unittest.main()
