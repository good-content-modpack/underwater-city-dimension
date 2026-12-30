#!/usr/bin/env python3
"""Bounded retention contracts; every subprocess/native entry point is mocked."""
import contextlib
import io
import os
from pathlib import Path
from synthetic_case import SyntheticCase, scratch
import subprocess
import tomllib
import unittest
from unittest.mock import patch
import prepare_harness as harness
import review_client as review
import traverse_client as traversal
import verify_restart as restart


def fixture():
    root = Path.home() / '.tmp/abyssal-synthetic-evidence'
    root.mkdir(parents=True, exist_ok=True)
    return scratch(root, 'retention-contract-')


def stub_java(out):
    java = out / 'fixture-sdk/bin/java'
    java.parent.mkdir(parents=True)
    java.write_text('#!/bin/sh\ntouch -- "${0}.invoked"\nexit 99\n')
    java.chmod(0o700)
    return java


def snapshot(root):
    return {str(p.relative_to(root)): p.read_bytes() for p in root.rglob('*') if p.is_file() and not p.is_symlink()}


class EvidenceRetentionContracts(SyntheticCase):
    def test_only_successful_contract_scratch_is_retired(self):
        paths = []
        class Inner(SyntheticCase):
            def runTest(inner):
                paths.append(fixture())
                inner.assertTrue(paths[-1].is_dir())
                if len(paths) == 2:
                    inner.fail('intentional control')
        self.assertTrue(Inner().run().wasSuccessful())
        self.assertFalse(paths[0].exists())
        self.assertFalse(Inner().run().wasSuccessful())
        self.assertTrue(paths[1].is_dir())
        paths[1].rmdir()  # empty control fixture, not native evidence

    def setUp(self):
        # These synthetic cases choose their own fresh/legacy scenarios below.
        # A real v12 reader's inherited selector must not admit their mock BASE
        # as a copied world. Restore the caller's environment after every case.
        selector = patch.dict(os.environ)
        selector.start()
        self.addCleanup(selector.stop)
        os.environ.pop('ABYSSAL_METROPOLIS_COPY', None)

    def test_shared_cache_bad_opt_in_refused_before_gradle(self):
        out = fixture()
        java = stub_java(out)
        env = dict(os.environ, ABYSSAL_WORK_ROOT=str(out / 'runtime'),
                   ABYSSAL_SHARED_GRADLE_CACHE='arbitrary-cache-path',
                   JAVA_HOME=str(java.parent.parent))
        result = subprocess.run([str(review.ROOT / 'scripts/gradle_isolated.sh'), 'help'],
                                env=env, capture_output=True, text=True, timeout=5)
        self.assertEqual(2, result.returncode)
        self.assertIn('must be true or false', result.stderr)
        self.assertNotIn('Waiting for shared', result.stdout)
        self.assertFalse(java.with_suffix('.invoked').exists())

    def test_shared_cache_symlink_refused_before_gradle(self):
        out = fixture()
        home = out / 'synthetic-home'
        home.mkdir()
        target = out / 'valuable-cache'
        target.mkdir()
        (target / 'keep').write_bytes(b'unchanged')
        (home / '.gradle').symlink_to(target, target_is_directory=True)
        java = stub_java(out)
        env = dict(os.environ, HOME=str(home), ABYSSAL_WORK_ROOT=str(home / 'runtime'),
                   ABYSSAL_SHARED_GRADLE_CACHE='true',
                   JAVA_HOME=str(java.parent.parent))
        result = subprocess.run([str(review.ROOT / 'scripts/gradle_isolated.sh'), 'help'],
                                env=env, capture_output=True, text=True, timeout=5)
        self.assertNotEqual(0, result.returncode)
        self.assertIn('symlink', result.stderr)
        self.assertNotIn('Waiting for shared', result.stdout)
        self.assertEqual(b'unchanged', (target / 'keep').read_bytes())
        self.assertFalse(java.with_suffix('.invoked').exists())

    def test_existing_console_log_refused_before_spawn(self):
        out = fixture()
        log = out / 'native.log'
        log.write_bytes(b'previous failure\n')
        with patch.object(review.subprocess, 'Popen') as spawn:
            with self.assertRaisesRegex(FileExistsError, 'NEW owned ABYSSAL_WORK_ROOT'):
                review.run(['never-run'], log, 1)
            spawn.assert_not_called()
        self.assertEqual(b'previous failure\n', log.read_bytes())

    def test_existing_capture_world_and_native_logs_refused_before_work(self):
        for module, prefix in ((review, 'review'), (traversal, 'traversal')):
            names = (prefix + '-captures/frame.png', 'client/structural/saves/' + prefix + '-world/level.dat',
                     'client/structural/logs/latest.log', 'gametest/structural/world/level.dat',
                     prefix + '-client.log', prefix + '-seed.log', prefix + '-xvfb.log')
            # review capture naming differs from its invocation prefix.
            for name in names:
                if name.startswith('review-captures/'):
                    name = name.replace('review-captures/', 'client-captures/', 1)
                out = fixture()
                captures = out / ('client-captures' if module is review else 'traversal-captures')
                file = out / name
                file.parent.mkdir(parents=True, exist_ok=True)
                file.write_bytes(b'old evidence')
                before = snapshot(out)
                with patch.object(module, 'BASE', out), patch.object(module, 'CAPTURES', captures), patch.object(module, 'run') as run:
                    with self.assertRaises(FileExistsError):
                        module.main()
                    run.assert_not_called()
                self.assertEqual(before, snapshot(out))

    def test_existing_harness_world_marker_or_logs_refused_before_download(self):
        for name in ('world/level.dat', 'logs/latest.log', 'restart-marker.dat', 'crash-reports/failure.txt', 'saves/valued/level.dat'):
            out = fixture()
            file = out / 'gametest/structural' / name
            file.parent.mkdir(parents=True, exist_ok=True)
            file.write_bytes(b'valuable old bytes')
            before = snapshot(out)
            with patch.object(harness, 'BASE', out), patch.object(harness, 'prepare') as prepare, patch.dict(os.environ, ABYSSAL_ACCEPT_EULA='true', ABYSSAL_PREPARE_TARGET='gametest'):
                with self.assertRaises(FileExistsError):
                    harness.prepare_inputs('structural')
                prepare.assert_not_called()
            self.assertEqual(before, snapshot(out))

    def test_fresh_preparation_and_client_after_seed_do_not_touch_seed(self):
        out = fixture()
        with patch.object(harness, 'BASE', out), patch.object(harness, 'prepare'), contextlib.redirect_stdout(io.StringIO()), patch.dict(os.environ, ABYSSAL_ACCEPT_EULA='true', ABYSSAL_PREPARE_TARGET='gametest'):
            harness.prepare_inputs('structural')
            world = out / 'gametest/structural/world'
            fml = tomllib.loads((world.parent / 'config/fml.toml').read_text())
            self.assertEqual(1, fml['maxThreads'], 'Create must load serially as in the pack')
            self.assertTrue((world / 'datapacks/abyssal-control/pack.mcmeta').is_file())
            (world / 'level.dat').write_bytes(b'just created seed')
            log = out / 'gametest/structural/logs/latest.log'
            log.parent.mkdir()
            log.write_bytes(b'just completed seed log')
            before = snapshot(out / 'gametest')
            with patch.dict(os.environ, ABYSSAL_PREPARE_TARGET='client'):
                harness.prepare_inputs('structural')
            self.assertEqual(before, snapshot(out / 'gametest'))
            self.assertTrue((out / 'client/structural/eula.txt').is_file())

    def test_exclusive_log_creation_retains_even_spawn_failure(self):
        out = fixture()
        log = out / 'attempt.log'
        with patch.object(review.subprocess, 'Popen', side_effect=OSError('synthetic start failure')):
            with self.assertRaises(OSError):
                review.run(['never-run'], log, 1)
        self.assertTrue(log.is_file())
        with self.assertRaises(FileExistsError):
            review.run(['never-run'], log, 1)

    def test_fresh_reader_preparation_validates_copy_without_touching_writer(self):
        out = restart.work_root(fixture())
        marker = out / 'gametest/structural/restart-marker.dat'
        world = marker.parent / 'world'
        world.mkdir(parents=True)
        marker.write_bytes(b'fresh writer marker')
        (world / 'session.lock').write_bytes(b'lock')
        (world / 'level.dat').write_bytes(b'fresh edits')
        (out / 'restart-write.log').write_bytes(b'writer log')
        with patch.object(restart, 'OUT', out), patch.object(restart, 'MARKER', marker), contextlib.redirect_stdout(io.StringIO()):
            reader, provenance = restart.copy_writer(out / 'new-reader')
        before = snapshot(out / 'gametest')
        with patch.object(harness, 'BASE', reader), patch.object(harness, 'prepare'), contextlib.redirect_stdout(io.StringIO()), patch.dict(os.environ, ABYSSAL_ACCEPT_EULA='true', ABYSSAL_PREPARE_TARGET='gametest'):
            harness.prepare_inputs('structural', 'read')
        self.assertEqual(before, snapshot(out / 'gametest'))
        self.assertEqual(provenance['world_sha256'], restart.tree_digest(reader / 'gametest/structural/world'))
        log = reader / 'gametest/structural/logs/latest.log'
        log.parent.mkdir()
        log.write_bytes(b'failed reader evidence')
        with patch.object(harness, 'BASE', reader), patch.object(harness, 'prepare') as prepare, patch.dict(os.environ, ABYSSAL_ACCEPT_EULA='true', ABYSSAL_PREPARE_TARGET='gametest'):
            with self.assertRaises(FileExistsError):
                harness.prepare_inputs('structural', 'read')
            prepare.assert_not_called()
        self.assertEqual(b'failed reader evidence', log.read_bytes())


if __name__ == '__main__':
    unittest.main()
