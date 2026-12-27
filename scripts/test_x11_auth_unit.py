"""No X display or subprocess: test credential handling only."""
from pathlib import Path
import stat
import subprocess
import tempfile
import unittest
from unittest.mock import patch

from x11_auth import display_authority


class DisplayAuthorityTest(unittest.TestCase):
    def test_cookie_is_input_only_and_ephemeral_file_survives_only_inside_context(self):
        cookie = 'a7' * 16
        with tempfile.TemporaryDirectory(dir=Path.home() / '.tmp') as temp:
            path = Path(temp) / 'nested' / 'display.cookie'
            with patch('x11_auth.secrets.token_hex', return_value=cookie), patch('x11_auth.subprocess.run') as launch:
                with display_authority(path, 114) as authority:
                    self.assertEqual(path, authority)
                    self.assertEqual(0o600, stat.S_IMODE(path.stat().st_mode))
                    args, settings = launch.call_args
                    self.assertEqual(['xauth', '-q', '-f', str(path), 'source', '-'], args[0])
                    self.assertNotIn(cookie, str(args))
                    self.assertEqual(f'add 127.0.0.1:114 . {cookie}\n', settings['input'])
                    self.assertEqual(subprocess.DEVNULL, settings['stdout'])
                    self.assertEqual(subprocess.DEVNULL, settings['stderr'])
                self.assertFalse(path.exists())

    def test_launch_failure_cleans_only_the_new_credential(self):
        with tempfile.TemporaryDirectory(dir=Path.home() / '.tmp') as temp:
            path = Path(temp) / 'display.cookie'
            with patch('x11_auth.subprocess.run', side_effect=RuntimeError('synthetic xauth failure')) as launch:
                with self.assertRaisesRegex(RuntimeError, 'xauth failure'), display_authority(path, 114):
                    self.fail('must not give a failed credential to caller')
                self.assertFalse(path.exists())
                path.write_bytes(b'existing owner evidence')
                with self.assertRaises(FileExistsError), display_authority(path, 114):
                    self.fail('existing authority must stay untouched')
                self.assertEqual(b'existing owner evidence', path.read_bytes())
                self.assertEqual(1, launch.call_count)


if __name__ == '__main__':
    unittest.main()
