#!/usr/bin/env python3
"""Synthetic retained fresh-writer/copy-reader contracts, never native acceptance."""
import contextlib
import io
import os
from pathlib import Path
import shutil
import tempfile
import unittest
from unittest.mock import patch
import verify_restart as driver
import prepare_harness as harness
from work_paths import work_root
# Retained adversarial fixtures must not poison a real managed runtime tree.
BASE = Path.home() / '.tmp/abyssal-synthetic-evidence'


def fixture():
    BASE.mkdir(parents=True, exist_ok=True)
    # Deliberately retain synthetic evidence on success/failure.
    return Path(tempfile.mkdtemp(prefix='restart-contract-', dir=BASE))


class RestartContracts(unittest.TestCase):
    def exercise(self, changed_source=False, changed_marker=False, out=None):
        out = fixture() if out is None else out
        marker = out / 'gametest/structural/restart-marker.dat'
        phases = []
        snapshots = {}
        def run(phase, work=None):
            phases.append(phase)
            if phase == 'write':
                self.assertFalse(marker.exists())
                marker.parent.mkdir(parents=True)
                marker.write_bytes(b'fresh writer marker')
                world = marker.parent / 'world'
                world.mkdir()
                (world / 'session.lock').write_bytes(b'lock')
                (world / 'level.dat').write_bytes(b'fresh saved edits')
            else:
                self.assertNotEqual(out, work)
                self.assertEqual(b'fresh saved edits', (work / 'gametest/structural/world/level.dat').read_bytes())
                if changed_marker:
                    (work / 'gametest/structural/restart-marker.dat').write_bytes(b'changed reader marker')
            identity = 'b' * 64 if changed_source and phase == 'read' else 'a' * 64
            (out / ('restart-' + phase + '.log')).write_text('Prototype source input SHA-256: ' + identity + '\n')
            if phase == 'write':
                snapshots.update({p: p.read_bytes() for p in out.rglob('*') if p.is_file()})
        with patch.object(driver, 'OUT', out), patch.object(driver, 'MARKER', marker), patch.object(driver, 'run', run), contextlib.redirect_stdout(io.StringIO()):
            try:
                driver.main()
            finally:
                for path, data in snapshots.items():
                    self.assertEqual(data, path.read_bytes(), 'Writer evidence must remain byte-identical')
        self.assertEqual(['write', 'read'], phases)
        return out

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
            self.assertTrue((path / 'restart-provenance.json').is_file())
            self.assertTrue((path / 'restart-read.log').is_file())
            self.assertTrue((path / 'gametest/structural/world/level.dat').is_file())

    def test_fresh_two_phase_sequence_and_repeat_refusal(self):
        out = self.exercise()
        marker = out / 'gametest/structural/restart-marker.dat'
        before = {p: p.read_bytes() for p in out.rglob('*') if p.is_file()}
        with patch.object(driver, 'OUT', out), patch.object(driver, 'MARKER', marker), patch.object(driver, 'run') as run:
            with self.assertRaisesRegex(FileExistsError, 'NEW owned ABYSSAL_WORK_ROOT'):
                driver.main()
            run.assert_not_called()
        self.assertEqual(before, {p: p.read_bytes() for p in out.rglob('*') if p.is_file()})

    def test_each_historical_marker_log_world_is_refused(self):
        for name in ('gametest/structural/restart-marker.dat', 'restart-write.log', 'restart-read.log', 'gametest/structural/world', 'gametest/structural/logs', 'restart-provenance.json'):
            out = fixture()
            path = out / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(b'historical evidence')
            with patch.object(driver, 'OUT', out), patch.object(driver, 'MARKER', out / 'gametest/structural/restart-marker.dat'), patch.object(driver, 'run') as run:
                with self.assertRaises(FileExistsError):
                    driver.main()
                run.assert_not_called()
            self.assertEqual(b'historical evidence', path.read_bytes())

    def test_stale_reader_is_refused_without_touching_writer(self):
        out = self.exercise()
        reader = out / 'existing-reader'
        reader.mkdir()
        evidence = reader / 'prior.log'
        evidence.write_bytes(b'keep reader evidence')
        with patch.object(driver, 'OUT', out), patch.object(driver, 'MARKER', out / 'gametest/structural/restart-marker.dat'):
            with self.assertRaises(FileExistsError):
                driver.copy_writer(reader)
        self.assertEqual(b'keep reader evidence', evidence.read_bytes())

    def test_unsafe_writer_files_are_refused(self):
        for kind in ('symlink', 'hardlink'):
            out = self.exercise()
            world = out / 'gametest/structural/world'
            file = world / 'unsafe'
            if kind == 'symlink':
                file.symlink_to(world / 'level.dat')
            else:
                import os
                os.link(world / 'level.dat', file)
            with patch.object(driver, 'OUT', out), patch.object(driver, 'MARKER', out / 'gametest/structural/restart-marker.dat'):
                with self.assertRaises((ValueError, RuntimeError)):
                    driver.copy_writer(out / 'new-reader')
            self.assertFalse((out / 'new-reader').exists())

    def test_legacy_read_admission_is_bound_to_writer_and_designated_reader(self):
        writer = work_root(str(fixture()))
        self.exercise(out=writer)
        reader = next(writer.glob('restart-reader-*'))
        dest = reader / 'gametest/structural'
        harness.validate_legacy_restart(reader, dest)

        relocated = work_root(str(fixture()))
        shutil.copytree(dest, relocated / 'gametest/structural')  # Only synthetic test bytes.
        env = {'ABYSSAL_ACCEPT_EULA': 'true', 'ABYSSAL_PREPARE_TARGET': 'gametest'}
        with patch.object(harness, 'BASE', relocated), patch.object(harness, 'prepare') as prepare, patch.dict(os.environ, env):
            # This synthetic legacy relocation is not the outer Metropolis reader.
            os.environ.pop('ABYSSAL_METROPOLIS_COPY', None)
            with self.assertRaisesRegex(RuntimeError, 'not designated'):
                harness.prepare_inputs('structural', 'read')
            prepare.assert_not_called()
        (writer / 'restart-write.log').write_text('different synthetic writer log')
        with self.assertRaisesRegex(RuntimeError, 'writer log differs'):
            harness.validate_legacy_restart(reader, dest)

    def test_changed_candidate_rejected(self):
        with self.assertRaisesRegex(RuntimeError, 'candidate changed'):
            self.exercise(changed_source=True)

    def test_changed_reader_marker_rejected(self):
        with self.assertRaisesRegex(RuntimeError, 'Copied restart marker changed'):
            self.exercise(changed_marker=True)


if __name__ == '__main__':
    unittest.main()
