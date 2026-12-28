#!/usr/bin/env python3
"""Test shell-only isolation with stub JVM/compilation commands; no suites are launched."""
import os
from pathlib import Path
import subprocess
import tempfile
import unittest

SCRIPT = Path(__file__).resolve().with_name('verify_fast.sh')


class FastShellContracts(unittest.TestCase):
    def run_fixture(self, root, fail_find):
        bin_dir = root / 'bin'
        bin_dir.mkdir(exist_ok=True)
        for command, script in {
            'find': 'printf "%s\\0" "$1/Source.java"\nexit "$FAIL_FIND"\n',
            'javac': '''set -eu
while [[ "$1" != -d ]]; do shift; done
printf 'compile %s\\n' "$2" >> "$TRACE"
[[ -z "$(ls -A -- "$2")" ]]
printf 'mock compiler output' > "$2/synthetic"
''',
            'java': '''set -eu
while [[ "$1" != -cp ]]; do shift; done
[[ -f "$2/synthetic" ]]
printf 'suite %s\\n' "$2" >> "$TRACE"
''',
        }.items():
            path = bin_dir / command
            path.write_text('#!/bin/bash\n' + script)
            path.chmod(0o700)
        trace = root / 'trace'
        env = dict(os.environ, JAVA_HOME=str(root), PATH=str(bin_dir) + os.pathsep + os.environ['PATH'],
                   TRACE=str(trace), FAIL_FIND=str(int(fail_find)), TMPDIR=str(root))
        return subprocess.run(['bash', str(SCRIPT)], env=env, capture_output=True, timeout=10), trace

    def test_partial_find_output_is_never_compiled(self):
        with tempfile.TemporaryDirectory(dir=Path.home() / '.tmp') as directory:
            root = Path(directory)
            result, trace = self.run_fixture(root, True)
            self.assertNotEqual(0, result.returncode)
            self.assertFalse(trace.exists())
            self.assertEqual([], list(root.glob('abyssal-fast.*')))

    def test_each_invocation_uses_fresh_classes_and_cleans_up(self):
        with tempfile.TemporaryDirectory(dir=Path.home() / '.tmp') as directory:
            root = Path(directory)
            for _ in range(2):
                result, trace = self.run_fixture(root, False)
                self.assertEqual(0, result.returncode, result.stderr.decode())
            rows = trace.read_text().splitlines()
            compiled = [row.split(' ', 1)[1] for row in rows if row.startswith('compile ')]
            self.assertEqual(2, len(set(compiled)))
            for folder in compiled:
                self.assertEqual(6, rows.count('suite ' + folder))
                self.assertFalse(Path(folder).exists())


if __name__ == '__main__':
    unittest.main()
