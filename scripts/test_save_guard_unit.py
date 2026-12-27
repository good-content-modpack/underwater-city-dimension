"""Unit coverage only: temporary byte fixtures and mock verifier/launcher boundaries."""
import builtins
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

from saved_world import closed_writer, copy_world_tree, read_owned_evidence, require_copy_source, tree_digest
from verify_metropolis import validate
from verify_runtime_log import diagnostics
from work_paths import OWNER, require_claimed_runtime, work_root


class SaveGuardUnitTest(unittest.TestCase):
    def test_digest_and_copy_never_reopen_root_record_lock(self):
        with tempfile.TemporaryDirectory() as temp:
            source, target = Path(temp)/'writer', Path(temp)/'reader'
            level = source/'data'
            level.mkdir(parents=True)
            lock = source/'session.lock'
            lock.write_bytes(b'ephemeral')
            (source/'level.dat').write_bytes(b'test; not a Minecraft save')
            (level/'session.lock').write_bytes(b'ordinary nested file')
            path_open, open_file = Path.open, builtins.open

            def refuse_path_lock(path, *args, **kwargs):
                if path == lock:
                    self.fail('digest attempted to reopen the record lock')
                return path_open(path, *args, **kwargs)

            def refuse_copy_lock(path, *args, **kwargs):
                if not isinstance(path, int) and Path(path) == lock:
                    self.fail('copy attempted to reopen the record lock')
                return open_file(path, *args, **kwargs)

            with closed_writer(source), patch.object(Path, 'open', refuse_path_lock), patch('builtins.open', refuse_copy_lock):
                before = tree_digest(source)
                copy_world_tree(source, target)
                self.assertEqual(before, tree_digest(source))
                self.assertEqual(before, tree_digest(target))
            self.assertFalse((target/'session.lock').exists())
            self.assertEqual(b'ordinary nested file', (target/'data/session.lock').read_bytes())
            self.assertEqual(b'ephemeral', lock.read_bytes())

    def test_self_referential_copy_and_unrelated_writer_log_rejected(self):
        with tempfile.TemporaryDirectory() as temp:
            base = Path(temp)
            source = base/'writer/gametest/structural/world'
            target = base/'reader/gametest/structural/world'
            log = base/'writer/metropolis-restart-write.log'
            require_copy_source(source, target, log, 'restart-write')
            for invalid in (source, source/'child', source.parent):
                with self.assertRaisesRegex(ValueError, 'must not overlap'):
                    require_copy_source(source, invalid, log, 'restart-write')
            with self.assertRaisesRegex(ValueError, 'exact native scenario log'):
                require_copy_source(source, target, base/'reader/metropolis-restart-write.log', 'restart-write')

    def test_root_rejects_unsafe_root_and_child_or_partial_tree(self):
        with tempfile.TemporaryDirectory() as temp, patch.object(Path, 'home', return_value=Path(temp)):
            home = Path(temp)
            unsafe = home/'group-writable'
            unsafe.mkdir(mode=0o700)
            unsafe.chmod(0o770)
            with patch('work_paths.owner_group_is_private', return_value=False), self.assertRaisesRegex(ValueError, 'not writable by others'):
                work_root(str(unsafe))
            self.assertFalse((unsafe/'.abyssal-runtime-owner').exists())
            root = work_root(str(home/'owned'))
            child = root/'bad'
            child.mkdir()
            child.chmod(0o777)
            with self.assertRaisesRegex(ValueError, 'not writable by others'):
                work_root(str(root))
            child.chmod(0o700)
            def incomplete(path, *, followlinks, onerror):
                self.assertEqual(root, path)
                onerror(PermissionError('synthetic inaccessible subtree'))
            with patch('work_paths.os.walk', incomplete), self.assertRaisesRegex(RuntimeError, 'fully inspect'):
                work_root(str(root))

    def test_claim_rejects_dotdot_nonowned_paths_and_linked_evidence(self):
        with tempfile.TemporaryDirectory(dir=Path.home() / '.tmp') as temp:
            inside = Path(temp) / 'home'
            inside.mkdir()
            outside = Path(temp) / 'outside'
            outside.mkdir()
            marker = outside / '.abyssal-runtime-owner'
            marker.write_text(OWNER)
            with patch.object(Path, 'home', return_value=inside):
                self.assertEqual(inside / 'valid', require_claimed_runtime(work_root(str(inside / 'valid'))))
                self.assertRaises(ValueError, require_claimed_runtime, inside / '../outside')
                self.assertRaises(ValueError, require_claimed_runtime, outside)
                alternate = inside / 'alias'
                alternate.symlink_to(outside, target_is_directory=True)
                self.assertRaisesRegex(ValueError, 'Unsafe symlink', require_claimed_runtime, alternate)
            log = inside / 'writer.log'
            log.write_bytes(b'owned writer evidence')
            self.assertEqual(b'owned writer evidence', read_owned_evidence(log))
            other = inside / 'linked.log'
            os.link(log, other)
            self.assertRaisesRegex(ValueError, 'Unsafe writer evidence', read_owned_evidence, log)

    def test_requires_terminal_wrapper_completion_not_just_gradle_summary(self):
        digest = 'a'*64
        partial = f'Prototype source input SHA-256: {digest}\nBUILD SUCCESSFUL\n'
        complete = f'ABYSSAL_WRAPPER_COMPLETE source_sha256={digest}\n'
        with patch('verify_metropolis.validate_native_witness', return_value={}) as native:
            for text in (partial, partial + complete.replace(digest, 'b'*64), partial + complete + complete,
                         partial + complete + 'later failure\n'):
                with self.assertRaisesRegex(ValueError, 'unchanged successful'):
                    validate(text, 'bootstrap', 7182)
            native.assert_not_called()
            self.assertEqual({'wrapper_acceptance': True, 'source_sha256': digest},
                             validate(partial + complete, 'bootstrap', 7182))

    def test_audio_label_never_overrides_outer_error_or_fatal(self):
        rows = diagnostics('[ALSOFT] (WW) ordinary warning\n'
                           '[12:00:00] [main/ERROR] [forge/]: [ALSOFT] (WW) provider error\n'
                           '[12:00:01] [main/FATAL] [forge/]: [ALSOFT] (EE) provider error')
        self.assertEqual([('WARN', False), ('ERROR', True), ('FATAL', True)],
                         [(row['severity'], row['blocking']) for row in rows])


if __name__ == '__main__':
    unittest.main()
