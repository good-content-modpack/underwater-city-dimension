#!/usr/bin/env python3
"""Synthetic capture-verifier tests, NOT screenshots or rendered acceptance."""
import json
from pathlib import Path
import struct
import tempfile
import unittest
import zlib
from verify_metropolis_captures import SCENES, validate, png_dimensions


def png(width=1280, height=720):
    def chunk(kind, body):
        return struct.pack('>I', len(body)) + kind + body + struct.pack('>I', zlib.crc32(kind + body))
    header = struct.pack('>IIBBBBB', width, height, 8, 6, 0, 0, 0)
    # Deliberately synthetic black fixture; never presented as a real render.
    pixels = zlib.compress((b'\0' + b'\0\0\0\xff' * width) * height)
    return b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', header) + chunk(b'IDAT', pixels) + chunk(b'IEND', b'')


def fixture():
    base = Path.home() / '.tmp/abyssal-metropolis-synthetic'
    base.mkdir(parents=True, exist_ok=True)
    root = Path(tempfile.mkdtemp(prefix='capture-', dir=base))
    out = root / 'metropolis-captures'
    out.mkdir()
    lines = ['Prototype source input SHA-256: ' + 'a' * 64]
    data_png = png()
    for index, (name, kind) in enumerate(SCENES):
        file = f'{index:02d}-{name}.png'
        (out / file).write_bytes(data_png)
        meta = {'schema': 1, 'scene': index, 'id': name, 'kind': kind, 'seed': 7182, 'generator_version': 12,
                'dimension': 'better_abyssal_city:abyssal', 'palette_profile': 'vanilla_core',
                'file': file, 'x': 1.5, 'y': 1, 'z': -2.5, 'yaw': 90, 'pitch': 4,
                'eye_height': 1.62, 'gamma': .5, 'night_vision': False, 'stable_client_ticks': 160,
                'client_loaded_radius': 2, 'client_loaded_chunks': 25, 'render_dispatcher_idle': True,
                'local_mesh_condition': 'body-floor-compiled' if kind == 'player-height' else 'not-applicable-overview',
                'fixture_tickets': 0, 'explicit_full_requests': 0, 'loading': 'ordinary-player-tickets-after-camera-relocation',
                'traversal_acceptance': False, 'human_acceptance': False, 'dry_body_verified': kind == 'player-height'}
        (out / file.replace('.png', '.json')).write_text(json.dumps(meta))
        lines.append(f'ABYSSAL_METROPOLIS_CAMERA scene={index} id={name} kind={kind} seed=7182 version=12 x=1.5 y=1 z=-2.5 yaw=90 pitch=4 explicit_full_requests=0 forced_chunks=0 loading=ordinary-player-tickets traversal=false')
        lines.append(f'ABYSSAL_METROPOLIS_CAPTURE scene={index} id={name} kind={kind} seed=7182 version=12 gamma=0.5 night_vision=false stable_ticks=160 file={out / file}')
    lines += [f'ABYSSAL_METROPOLIS_CAPTURE_COMPLETE seed=7182 version=12 captures={len(SCENES)} forced_chunks=0 explicit_full_requests=0 traversal=false human_acceptance=false', 'BUILD SUCCESSFUL']
    (root / 'metropolis-client.log').write_text('\n'.join(lines) + '\n')
    (root / 'metropolis-bootstrap-result.json').write_text(json.dumps({'source_sha256': 'a' * 64, 'seed': '7182', 'palette_profile': 'vanilla_core'}))
    region = root / 'client/structural/saves/metropolis-review-world/dimensions/better_abyssal_city/abyssal/region/test.mca'
    region.parent.mkdir(parents=True)
    region.write_bytes(b'SYNTHETIC unit-test region-size fixture\n' + b'\0' * 8193)
    return root


class MetropolisCaptureContracts(unittest.TestCase):
    def test_complete_synthetic_inventory_is_scoped_not_visual_acceptance(self):
        root = fixture()
        result = validate(root, 7182)
        self.assertEqual(32, len(result['captures']))
        self.assertFalse(result['visual_acceptance'])
        self.assertFalse(result['human_acceptance'])
        self.assertFalse(result['traversal_acceptance'])

    def test_wrong_or_duplicate_native_captures_refused(self):
        for change in ('duplicate', 'version', 'seed', 'fixture', 'gamma', 'completion'):
            root = fixture();path = root / 'metropolis-client.log';text = path.read_text()
            if change == 'duplicate':
                text += next(line for line in text.splitlines() if 'ABYSSAL_METROPOLIS_CAPTURE scene=0 ' in line) + '\n'
            elif change == 'version':
                text = text.replace('version=12', 'version=11')
            elif change == 'seed':
                text = text.replace('seed=7182', 'seed=7')
            elif change == 'fixture':
                text = text.replace('forced_chunks=0', 'forced_chunks=9')
            elif change == 'gamma':
                text = text.replace('gamma=0.5', 'gamma=1.0')
            else:
                text = text.replace('CAPTURE_COMPLETE', 'NOT_COMPLETE')
            path.write_text(text)
            with self.subTest(change=change), self.assertRaises(ValueError):
                validate(root, 7182)

    def test_metadata_pose_lighting_height_dryness_scope_bound_to_native(self):
        for key, value in (('dimension', 'better_abyssal_city:metropolis_preview'), ('x', 2000), ('night_vision', True), ('gamma', 1), ('eye_height', 0),
                           ('dry_body_verified', False), ('human_acceptance', True), ('palette_profile', 'authored_modded'),
                           ('explicit_full_requests', 9), ('stable_client_ticks', 159)):
            root = fixture();path = root / 'metropolis-captures/00-civic-frontage.json';data = json.loads(path.read_text());data[key] = value;path.write_text(json.dumps(data))
            with self.subTest(key=key), self.assertRaises(ValueError):
                validate(root, 7182)

    def test_real_cache_and_mesh_readiness_fields_required_and_strict(self):
        root = fixture();path = root / 'metropolis-captures/00-civic-frontage.json'
        original = json.loads(path.read_text())
        cases = [('client_loaded_radius', 1), ('client_loaded_radius', 2.0), ('client_loaded_radius', '2'),
                 ('client_loaded_chunks', 24), ('client_loaded_chunks', 25.0), ('client_loaded_chunks', '25'),
                 ('render_dispatcher_idle', False), ('render_dispatcher_idle', 1), ('render_dispatcher_idle', 'true'),
                 ('local_mesh_condition', 'not-applicable-overview'), ('local_mesh_condition', 'uncompiled')]
        for key in ('client_loaded_radius', 'client_loaded_chunks', 'local_mesh_condition', 'render_dispatcher_idle'):
            data = dict(original);data.pop(key);path.write_text(json.dumps(data))
            with self.subTest(missing=key), self.assertRaisesRegex(ValueError, 'readiness'):
                validate(root, 7182)
        for key, value in cases:
            data = dict(original);data[key] = value;path.write_text(json.dumps(data))
            with self.subTest(key=key, value=value), self.assertRaisesRegex(ValueError, 'readiness'):
                validate(root, 7182)
        # Old retained receipts lack all four observations and are not grandfathered.
        data = dict(original)
        for key in ('client_loaded_radius', 'client_loaded_chunks', 'local_mesh_condition', 'render_dispatcher_idle'):
            data.pop(key)
        path.write_text(json.dumps(data))
        with self.assertRaisesRegex(ValueError, 'readiness'):
            validate(root, 7182)

    def test_overview_cannot_claim_body_floor_mesh_or_dry_body_verification(self):
        root = fixture();index = next(i for i, (_, kind) in enumerate(SCENES) if kind == 'overview')
        path = root / 'metropolis-captures' / f'{index:02d}-{SCENES[index][0]}.json'
        original = json.loads(path.read_text())
        for key, value in (('local_mesh_condition', 'body-floor-compiled'), ('dry_body_verified', True),
                           ('client_loaded_chunks', 0), ('render_dispatcher_idle', False)):
            data = dict(original);data[key] = value;path.write_text(json.dumps(data))
            with self.subTest(key=key), self.assertRaisesRegex(ValueError, 'readiness'):
                validate(root, 7182)

    def test_source_identity_and_stale_members_refused(self):
        root = fixture()
        (root / 'metropolis-captures/historical.png').write_bytes(png())
        with self.assertRaisesRegex(ValueError, 'stale'):
            validate(root, 7182)
        root = fixture()
        path = root / 'metropolis-bootstrap-result.json';data = json.loads(path.read_text());data['source_sha256'] = 'b' * 64;path.write_text(json.dumps(data))
        with self.assertRaisesRegex(ValueError, 'Candidate'):
            validate(root, 7182)

    def test_corrupt_or_wrong_sized_framebuffer_refused(self):
        root = fixture();image = root / 'metropolis-captures/00-civic-frontage.png';image.write_bytes(png(32, 32))
        with self.assertRaisesRegex(ValueError, 'dimensions'):
            validate(root, 7182)
        image.write_bytes(b'not a PNG')
        with self.assertRaises(ValueError):
            png_dimensions(image)
        data = bytearray(png());data[30] ^= 1;image.write_bytes(data)
        with self.assertRaisesRegex(ValueError, 'checksum'):
            png_dimensions(image)


if __name__ == '__main__':
    unittest.main()
