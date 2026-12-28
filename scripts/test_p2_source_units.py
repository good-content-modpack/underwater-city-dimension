"""Synthetic PNG, source cache, and import contracts; no Forge/download/session launch."""
import hashlib
import io
import os
from pathlib import Path
import struct
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch
import zlib

from native_png import png_dimensions
from prepare_client_native import verified_archive


def chunk(kind, payload):
    return struct.pack('>I', len(payload)) + kind + payload + struct.pack('>I', zlib.crc32(kind + payload))


class SourceUnits(unittest.TestCase):
    def test_full_png_requires_header_first_contiguous_data_and_empty_end(self):
        sig = b'\x89PNG\r\n\x1a\n'
        header = chunk(b'IHDR', struct.pack('>IIBBBBB', 1280, 720, 8, 2, 0, 0, 0))
        data = zlib.compress(bytes((1280 * 3 + 1) * 720))
        idat, end = chunk(b'IDAT', data), chunk(b'IEND', b'')
        halves = [chunk(b'IDAT', v) for v in (data[:10], data[10:])]
        with tempfile.TemporaryDirectory() as tmp:
            p = Path(tmp) / 'synthetic.png'
            p.write_bytes(sig + header + b''.join(halves) + end)
            self.assertEqual((1280, 720), png_dimensions(p))
            for malformed in ((sig + header)[:24], sig + idat + header + end,
                              sig + header + halves[0] + chunk(b'tEXt', b'key\0value') + halves[1] + end,
                              sig + header + idat + chunk(b'IEND', b'not empty'),
                              sig + header + chunk(b'BADX', b'critical') + idat + end):
                with self.subTest(length=len(malformed)):
                    p.write_bytes(malformed)
                    with self.assertRaises(ValueError):
                        png_dimensions(p)

    def test_unverified_download_never_poisons_cache_and_bad_existing_file_can_recover(self):
        with tempfile.TemporaryDirectory() as tmp:
            base = Path(tmp)
            valid = b'synthetic reviewed input'
            with patch('prepare_client_native.SHA256', hashlib.sha256(valid).hexdigest()):
                path = base / 'flite-source.tar.gz'
                with patch('prepare_client_native.urllib.request.urlopen', return_value=io.BytesIO(b'network error page')):
                    with self.assertRaisesRegex(RuntimeError, 'checksum mismatch'):
                        verified_archive(base)
                self.assertFalse(path.exists())
                path.write_bytes(b'old poisoned file')
                with patch('prepare_client_native.urllib.request.urlopen', return_value=io.BytesIO(valid)) as fetch:
                    self.assertEqual(path, verified_archive(base))
                    self.assertEqual(path, verified_archive(base))
                    fetch.assert_called_once()
                self.assertEqual(valid, path.read_bytes())
                self.assertEqual([path], list(base.iterdir()))

    def test_corrupted_shader_deflate_cannot_abort_a_diagnostic_review(self):
        import client_diagnostics as client
        class Archive:
            def __enter__(self): return self
            def __exit__(self, *args): return False
            def read(self, name): raise zlib.error('synthetically corrupted payload')
        with patch('pathlib.Path.read_bytes', return_value=b'{}'), patch('pathlib.Path.read_text', return_value='{}'), \
                patch('client_diagnostics.SOUND_SHA1', hashlib.sha1(b'{}').hexdigest()), \
                patch('client_diagnostics.zipfile.ZipFile', return_value=Archive()):
            self.assertFalse(client.verified_baseline())

    def test_dependency_selection_and_restart_import_do_not_activate_an_owned_runtime(self):
        with tempfile.TemporaryDirectory() as tmp:
            home = Path(tmp).resolve()
            out = home / 'outside/unclaimed'
            code = ('from prepare_dependencies import selected_artifacts; import verify_restart; '
                    'assert selected_artifacts({"artifacts":[]}, "core") == []; assert verify_restart.OUT is None')
            result = subprocess.run([sys.executable, '-B', '-c', code], check=False,
                                    cwd=Path(__file__).parent, capture_output=True, text=True,
                                    env=dict(os.environ, HOME=str(home), ABYSSAL_WORK_ROOT=str(out)), timeout=5)
            self.assertEqual(0, result.returncode, result.stderr)
            self.assertFalse(out.parent.exists())


if __name__ == '__main__':
    unittest.main()
