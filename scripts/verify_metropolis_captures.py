#!/usr/bin/env python3
"""Validate retained real-v12-framebuffer observations, not visual/human acceptance."""
import argparse
import hashlib
import json
import math
from pathlib import Path
import re
import zlib
from native_png import png_dimensions
from verify_metropolis import IDENTITY, fields
from verify_runtime_log import diagnostics

DISTRICTS = ('civic', 'residential', 'manufacturing', 'utilities', 'exchange', 'exterior_works')
SCENES = tuple((district + '-' + view, 'player-height') for district in DISTRICTS for view in ('frontage', 'interior')) + tuple(
    (district + '-atrium', 'player-height') for district in DISTRICTS) + tuple(
    ('landmark-' + district + '-frontage', 'player-height') for district in ('civic', 'utilities', 'exterior_works')) + tuple(
    ('primary-band-' + str(band), 'player-height') for band in (0, 64, 128)) + (('buried-transit', 'player-height'),) + tuple(
    ('surface-spine-' + str(i), 'player-height') for i in range(3)) + tuple(('overview-sweep-' + str(i), 'overview') for i in range(4))


def finite_number(value):
    if type(value) not in (int, float) or not math.isfinite(value):
        raise ValueError('Expected finite capture observation')
    return value


def require_camera_capture(camera, capture, data, png, kind):
    for key in ('x', 'y', 'z', 'yaw', 'pitch'):
        observed = finite_number(data.get(key))
        planned = finite_number(float(camera[key]))
        delta = observed - planned
        if abs(math.remainder(delta, 360) if key == 'yaw' else delta) > .001:
            raise ValueError('Framebuffer camera coordinate differs: ' + key)
    ticks = data.get('stable_client_ticks')
    gamma = finite_number(data.get('gamma'))
    logged_gamma = finite_number(float(capture.get('gamma', 'nan')))
    filename = Path(capture.get('file', ''))
    if (type(ticks) is not int or ticks < 160 or str(ticks) != capture.get('stable_ticks')
            or gamma != logged_gamma or not 0 <= gamma <= .500001
            or filename.name != png.name or filename.resolve() != png.resolve()
            or data.get('night_vision') is not False or capture.get('night_vision') != 'false'):
        raise ValueError('Lighting/stability/file observation differs')
    if data.get('rendered_first_person_pose') is not True:
        raise ValueError('Observed first-person framebuffer pose required')
    if kind == 'player-height' and abs(finite_number(data.get('eye_height')) - 1.62) > .01:
        raise ValueError('Actual standing-height observation missing')


def full_chunk_nbt(payload, chunk_x, chunk_z):
    """Bounded structural NBT read and full-chunk identity; not generator-version evidence."""
    view = memoryview(payload)
    pos = 0
    remaining_tags = 1_000_000
    observed = {}
    sizes = {1: 1, 2: 2, 3: 4, 4: 8, 5: 4, 6: 8}

    def take(size):
        nonlocal pos
        if size < 0 or size > len(payload) - pos:
            raise ValueError('Truncated NBT')
        start = pos
        pos += size
        return view[start:pos]

    def integer(size, signed=True):
        return int.from_bytes(take(size), 'big', signed=signed)

    def string():
        # Only vanilla ASCII field names/status are interpreted; other strings may use modified UTF-8.
        return bytes(take(integer(2, signed=False)))

    def parse(tag, depth):
        nonlocal remaining_tags
        remaining_tags -= 1
        if depth > 64 or remaining_tags < 0:
            raise ValueError('NBT limits exceeded')
        if tag in sizes:
            take(sizes[tag])
        elif tag in (7, 11, 12):
            take(integer(4) * {7: 1, 11: 4, 12: 8}[tag])
        elif tag == 8:
            take(integer(2, signed=False))
        elif tag == 9:
            element = integer(1, signed=False)
            count = integer(4)
            if count < 0 or element > 12 or element == 0 and count != 0:
                raise ValueError('Invalid NBT list')
            if element in sizes:
                take(count * sizes[element])
            elif count <= remaining_tags:
                for _ in range(count):
                    parse(element, depth+1)
            else:
                raise ValueError('NBT list exceeds bounds')
        elif tag == 10:
            while child := integer(1, signed=False):
                key = string()
                if depth == 0 and key in (b'xPos', b'zPos', b'DataVersion', b'Status'):
                    if key in observed or child != (8 if key == b'Status' else 3):
                        raise ValueError('Duplicate or invalid root chunk field')
                    observed[key] = string() if child == 8 else integer(4)
                else:
                    parse(child, depth+1)
        else:
            raise ValueError('Invalid NBT data type')

    try:
        if integer(1, signed=False) != 10:
            return False
        string()  # named root compound (the name is normally empty)
        parse(10, 0)
        return (pos == len(payload) and observed.get(b'xPos') == chunk_x and observed.get(b'zPos') == chunk_z
                and observed.get(b'DataVersion', 0) > 0 and observed.get(b'Status') in (b'full', b'minecraft:full'))
    except ValueError:
        return False


def allocated_region(path):
    region = re.fullmatch(r'r\.(0|-?[1-9][0-9]{0,8})\.(0|-?[1-9][0-9]{0,8})\.mca', path.name)
    if not region or path.is_symlink():
        return False
    region_x, region_z = map(int, region.groups())
    size = path.stat().st_size
    if size < 12288 or size % 4096:
        return False
    with path.open('rb') as stream:
        locations = stream.read(4096)
        if len(locations) != 4096:
            return False
        allocated = set()
        readable = False
        for offset in range(0, len(locations), 4):
            sector = int.from_bytes(locations[offset:offset+3], 'big')
            count = locations[offset+3]
            if sector == 0 and count == 0:
                continue
            span = set(range(sector, sector+count))
            if sector < 2 or not count or sector + count > size // 4096 or allocated & span:
                return False
            stream.seek(sector * 4096)
            header = stream.read(5)
            if len(header) != 5:
                return False
            length = int.from_bytes(header[:4], 'big')
            compression = header[4]
            if not 1 <= length <= count * 4096 - 4 or (compression & 127) not in (1, 2, 3):
                return False
            allocated.update(span)
            # An external .mcc stub is not itself a readable region record.
            if compression & 128 or readable:
                continue
            payload = stream.read(length-1)
            if compression in (1, 2):
                decoder = zlib.decompressobj(31 if compression == 1 else 15)
                try:
                    payload = decoder.decompress(payload, 16 * 1024 * 1024)
                except zlib.error:
                    continue
                if not decoder.eof or decoder.unused_data:
                    continue
            slot = offset // 4
            readable = full_chunk_nbt(payload, region_x * 32 + slot % 32, region_z * 32 + slot // 32)
        return readable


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
                or data.get('dimension') != 'underwater_city:abyssal' or data.get('file') != png.name):
            raise ValueError('Framebuffer receipt identity differs from scene')
        require_camera_capture(camera, capture, data, png, kind)
        if (data.get('fixture_tickets') != 0 or data.get('explicit_full_requests') != 0
                or data.get('loading') != 'ordinary-player-tickets-after-camera-relocation'
                or data.get('traversal_acceptance') is not False or data.get('human_acceptance') is not False):
            raise ValueError('Lighting/stability/scope guard differs')
        expected_mesh = 'body-floor-compiled' if kind == 'player-height' else 'not-applicable-overview'
        if (type(data.get('client_loaded_radius')) is not int or data['client_loaded_radius'] != 2
                or type(data.get('client_loaded_chunks')) is not int or data['client_loaded_chunks'] != 25
                or data.get('local_mesh_condition') != expected_mesh or data.get('render_dispatcher_idle') is not True
                or data.get('dry_body_verified') is not (kind == 'player-height')):
            raise ValueError('Actual client cache/local mesh/dispatcher readiness observation missing or wrong scope')
        if png_dimensions(png) != (1280, 720):
            raise ValueError('Framebuffer dimensions differ')
        results.append({'scene': index, 'id': name, 'kind': kind, 'file': str(png),
                        'png_sha256': hashlib.sha256(png.read_bytes()).hexdigest(), 'camera': data})
    if {path.name for path in out.iterdir()} != expected:
        raise ValueError('Unexpected/stale capture output member')
    regions = root / 'client/structural/saves/metropolis-review-world/dimensions/underwater_city/abyssal/region'
    if not any(allocated_region(path) for path in regions.glob('*.mca') if path.is_file()):
        raise ValueError('No readable persisted full chunk record in the Abyssal region; generator version is a separate run witness')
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
