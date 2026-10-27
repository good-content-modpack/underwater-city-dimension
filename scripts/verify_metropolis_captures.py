#!/usr/bin/env python3
"""Validate retained real-v12-framebuffer observations, not visual/human acceptance."""
import argparse
import hashlib
import json
import math
from pathlib import Path
import re
import struct
import zlib
from verify_metropolis import IDENTITY, fields
from verify_runtime_log import diagnostics

DISTRICTS = ('civic', 'residential', 'manufacturing', 'utilities', 'exchange', 'exterior_works')
SCENES = tuple((district + '-' + view, 'player-height') for district in DISTRICTS for view in ('frontage', 'interior')) + tuple(
    (district + '-atrium', 'player-height') for district in DISTRICTS) + tuple(
    ('landmark-' + district + '-frontage', 'player-height') for district in ('civic', 'utilities', 'exterior_works')) + tuple(
    ('primary-band-' + str(band), 'player-height') for band in (0, 64, 128)) + (('buried-transit', 'player-height'),) + tuple(
    ('surface-spine-' + str(i), 'player-height') for i in range(3)) + tuple(('overview-sweep-' + str(i), 'overview') for i in range(4))


def png_dimensions(path):
    data = path.read_bytes()
    if data[:8] != b'\x89PNG\r\n\x1a\n':
        raise ValueError('Not a native PNG: ' + str(path))
    offset = 8
    dimensions = None
    channels = None
    compressed = []
    ended = False
    while offset < len(data):
        if offset + 12 > len(data):
            raise ValueError('Truncated PNG chunk')
        size, = struct.unpack('>I', data[offset:offset + 4])
        kind = data[offset + 4:offset + 8]
        body = data[offset + 8:offset + 8 + size]
        if len(body) != size or offset + size + 12 > len(data):
            raise ValueError('Truncated PNG body')
        crc, = struct.unpack('>I', data[offset + 8 + size:offset + 12 + size])
        if zlib.crc32(kind + body) != crc:
            raise ValueError('PNG checksum mismatch')
        if kind == b'IHDR':
            if dimensions is not None or size != 13:
                raise ValueError('Ambiguous PNG dimensions')
            dimensions = struct.unpack('>II', body[:8])
            if body[8] != 8 or body[9] not in (2, 6) or body[10:] != b'\0\0\0':
                raise ValueError('Unexpected native RGB/RGBA PNG format')
            channels = 4 if body[9] == 6 else 3
            if not 0 < dimensions[0] <= 4096 or not 0 < dimensions[1] <= 4096:
                raise ValueError('Unbounded PNG dimensions')
        elif kind == b'IDAT':
            compressed.append(body)
        offset += size + 12
        if kind == b'IEND':
            ended = True
            break
    if not ended or offset != len(data) or dimensions is None or not compressed:
        raise ValueError('Incomplete/trailing PNG data')
    stride = dimensions[0] * channels + 1
    size = stride * dimensions[1]
    decoder = zlib.decompressobj()
    pixels = decoder.decompress(b''.join(compressed), size + 1)
    if len(pixels) != size or not decoder.eof or decoder.unconsumed_tail or any(pixels[row * stride] > 4 for row in range(dimensions[1])):
        raise ValueError('Invalid/truncated native PNG pixels')
    return dimensions


def validate(root, seed, palette='vanilla_core'):
    log = (root / 'metropolis-client.log').read_text(errors='replace')
    source_ids = IDENTITY.findall(log)
    if len(source_ids) != 1 or log.count('BUILD SUCCESSFUL') != 1 or 'BUILD FAILED' in log or 'FAIL: authored inputs changed' in log:
        raise ValueError('Missing/ambiguous unchanged successful client identity')
    bootstrap = json.loads((root / 'metropolis-bootstrap-result.json').read_text())
    if bootstrap['source_sha256'] != source_ids[0] or bootstrap['seed'] != str(seed) or bootstrap['palette_profile'] != palette:
        raise ValueError('Candidate/seed/palette changed between empty bootstrap and client')
    if any(row['blocking'] for row in diagnostics(log)):
        raise ValueError('Blocking native client diagnostic')
    cameras = [fields(line) for line in re.findall(r'ABYSSAL_METROPOLIS_CAMERA (scene=.+)$', log, re.MULTILINE)]
    captured = [fields(line) for line in re.findall(r'ABYSSAL_METROPOLIS_CAPTURE (scene=.+)$', log, re.MULTILINE)]
    if len(cameras) != len(SCENES) or len(captured) != len(SCENES):
        raise ValueError('Incomplete/duplicate native camera or framebuffer inventory')
    completion = re.findall(r'ABYSSAL_METROPOLIS_CAPTURE_COMPLETE seed=(-?\d+) version=12 captures=(\d+) forced_chunks=0 explicit_full_requests=0 traversal=false human_acceptance=false', log)
    if completion != [(str(seed), str(len(SCENES)))]:
        raise ValueError('Missing/duplicate native ordinary-player-loading completion')
    out = root / 'metropolis-captures'
    expected = set()
    results = []
    for index, (name, kind) in enumerate(SCENES):
        base = f'{index:02d}-{name}'
        png, meta_path = out / (base + '.png'), out / (base + '.json')
        expected.update((png.name, meta_path.name))
        data = json.loads(meta_path.read_text())
        camera, capture = cameras[index], captured[index]
        for observation in (camera, capture):
            if (observation.get('scene') != str(index) or observation.get('id') != name or observation.get('kind') != kind
                    or observation.get('seed') != str(seed) or observation.get('version') != '12'):
                raise ValueError('Wrong/duplicate/unordered native scene identity')
        if (camera.get('explicit_full_requests') != '0' or camera.get('forced_chunks') != '0'
                or camera.get('loading') != 'ordinary-player-tickets' or camera.get('traversal') != 'false'):
            raise ValueError('Forced fixture/preloading mislabeled ordinary player loading')
        if (data.get('schema') != 1 or data.get('scene') != index or data.get('id') != name or data.get('kind') != kind
                or data.get('seed') != seed or data.get('generator_version') != 12 or data.get('palette_profile') != palette
                or data.get('dimension') != 'better_abyssal_city:metropolis_preview' or data.get('file') != png.name):
            raise ValueError('Framebuffer receipt identity differs from scene')
        for key in ('x', 'y', 'z', 'yaw', 'pitch'):
            if not isinstance(data.get(key), (float, int)) or not math.isfinite(data[key]) or abs(data[key] - float(camera[key])) > .001:
                raise ValueError('Framebuffer camera coordinate differs: ' + key)
        if (data.get('night_vision') is not False or not 0 <= data.get('gamma', 9) <= .500001
                or capture.get('night_vision') != 'false' or not 0 <= float(capture.get('gamma', '9')) <= .500001
                or data.get('stable_client_ticks', 0) < 160 or int(capture.get('stable_ticks', '0')) < 160
                or data.get('fixture_tickets') != 0 or data.get('explicit_full_requests') != 0
                or data.get('loading') != 'ordinary-player-tickets-after-camera-relocation'
                or data.get('traversal_acceptance') is not False or data.get('human_acceptance') is not False):
            raise ValueError('Lighting/stability/scope guard differs')
        expected_mesh = 'body-floor-compiled' if kind == 'player-height' else 'not-applicable-overview'
        if (type(data.get('client_loaded_radius')) is not int or data['client_loaded_radius'] != 2
                or type(data.get('client_loaded_chunks')) is not int or data['client_loaded_chunks'] != 25
                or data.get('local_mesh_condition') != expected_mesh or data.get('render_dispatcher_idle') is not True
                or data.get('dry_body_verified') is not (kind == 'player-height')):
            raise ValueError('Actual client cache/local mesh/dispatcher readiness observation missing or wrong scope')
        if kind == 'player-height' and (abs(data.get('eye_height', 0) - 1.62) > .01 or data.get('dry_body_verified') is not True):
            raise ValueError('Actual standing-height/dry-body observation missing')
        if png_dimensions(png) != (1280, 720):
            raise ValueError('Framebuffer dimensions differ')
        results.append({'scene': index, 'id': name, 'kind': kind, 'file': str(png),
                        'png_sha256': hashlib.sha256(png.read_bytes()).hexdigest(), 'camera': data})
    if {path.name for path in out.iterdir()} != expected:
        raise ValueError('Unexpected/stale capture output member')
    regions = root / 'client/structural/saves/metropolis-review-world/dimensions/better_abyssal_city/metropolis_preview/region'
    if not any(path.stat().st_size > 8192 for path in regions.glob('*.mca')):
        raise ValueError('No actual ordinary-player-generated persisted v12 region')
    return {'schema': 1, 'source_sha256': source_ids[0], 'seed': seed, 'palette_profile': palette,
            'loading': 'ordinary-player-tickets-after-camera-relocation', 'traversal_acceptance': False,
            'visual_acceptance': False, 'human_acceptance': False, 'captures': results}


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('root', type=Path)
    parser.add_argument('--seed', type=int, required=True)
    parser.add_argument('--palette-profile', choices=('vanilla_core', 'authored_modded'), default='vanilla_core')
    args = parser.parse_args()
    print(json.dumps(validate(args.root, args.seed, args.palette_profile), indent=2))
