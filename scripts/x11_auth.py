"""Ephemeral fixture-only Xauthority without credentials in command arguments."""
from contextlib import contextmanager
import os
import secrets
import subprocess

from work_paths import no_symlinks


@contextmanager
def display_authority(auth, display):
    if type(display) is not int or not 0 <= display <= 59535:
        raise ValueError('Invalid local X11 display number')
    no_symlinks(auth)
    auth.parent.mkdir(parents=True, exist_ok=True)
    fd = os.open(auth, os.O_CREAT | os.O_EXCL | os.O_WRONLY | os.O_NOFOLLOW, 0o600)
    try:
        try:
            os.fchmod(fd, 0o600)
        finally:
            os.close(fd)
        command = f'add 127.0.0.1:{display} . {secrets.token_hex(16)}\n'
        subprocess.run(['xauth', '-q', '-f', str(auth), 'source', '-'], input=command, text=True,
                       check=True, timeout=10, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        yield auth
    finally:
        auth.unlink(missing_ok=True)
