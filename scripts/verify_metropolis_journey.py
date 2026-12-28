#!/usr/bin/env python3
"""Strict ordinary v12 native journey observations; never visual/human acceptance."""
import argparse
import hashlib
import json
import math
from pathlib import Path
import re
import stat
from metropolis_runtime import require_owned, sha
from verify_metropolis import validate as native_validate, IDENTITY, fields
from verify_restart import tree_digest
from verify_runtime_log import diagnostics
from work_paths import no_symlinks

WALK_MILESTONES = ('spine-central', 'band-0', 'district-manufacturing', 'district-utilities',
                   'spine-west', 'band-64', 'district-civic', 'district-exchange',
                   'spine-central-upper', 'band-128', 'district-residential',
                   'district-exterior_works', 'spine-east', 'surface-overlook')
RAIL_IDS = ('rail-entry', 'east-board-edge', 'board-east', 'ride-east', 'dismount-east',
            'west-board-edge', 'board-west', 'ride-west', 'dismount-west')
RAIL_KINDS = ('WALK', 'WALK', 'BOARD', 'EAST', 'DISMOUNT', 'WALK', 'BOARD', 'WEST', 'DISMOUNT')


def pairs(items):
    result = {}
    for key, value in items:
        if key in result:
            raise ValueError('Duplicate JSON field: ' + key)
        result[key] = value
    return result


def decode(text):
    def constant(value):
        raise ValueError('Nonfinite JSON: ' + value)
    return json.loads(text, object_pairs_hook=pairs, parse_constant=constant)


def file(path):
    no_symlinks(path)
    info = path.stat()
    if not stat.S_ISREG(info.st_mode) or info.st_nlink != 1 or info.st_size > 64 * 1024 * 1024:
        raise ValueError('Unsafe/unbounded journey file: ' + str(path))
    return path.read_text()


def doc(path):
    value = decode(file(path))
    if not isinstance(value, dict):
        raise ValueError('Expected native object receipt')
    return value


def rows(path, limit):
    lines = file(path).splitlines()
    if not 1 <= len(lines) <= limit:
        raise ValueError('Missing/unbounded native samples: ' + str(path))
    result = [decode(line) for line in lines]
    if any(not isinstance(row, dict) for row in result):
        raise ValueError('Native sample is not an object')
    return result


def number(value):
    if type(value) not in (float, int) or not math.isfinite(value):
        raise ValueError('Expected finite native number')
    return value


def integer(value):
    if type(value) is not int:
        raise ValueError('Expected exact native integer, not a Boolean/coerced number')
    return value


def xyz(row):
    return tuple(number(row[key]) for key in ('x', 'y', 'z'))


def separation(a, b):
    return math.dist(xyz(a), xyz(b))


def center(seed, rx=0):
    mask = (1 << 64) - 1
    def keyed(x, z, salt):
        v = (seed & mask) ^ ((x * 0x9E3779B97F4A7C15) & mask) ^ ((z * 0xC2B2AE3D27D4EB4F) & mask) ^ salt
        v = ((v ^ (v >> 30)) * 0xBF58476D1CE4E5B9) & mask
        v = ((v ^ (v >> 27)) * 0x94D049BB133111EB) & mask
        v ^= v >> 31
        return v if v < 1 << 63 else v - (1 << 64)
    return rx * 1024 + 480 + keyed(rx, 0, 1) % 65, 480 + keyed(0, 0, 2) % 65


def milestones(seed):
    x, z = center(seed)
    points = ((x+33.5,1,z+6.5), (x+.5,1,z+.5), (x+229.5,1,z-155.5), (x-218.5,1,z+132.5),
              (x-190.5,65,z+6.5), (x-223.5,65,z+.5), (x-218.5,65,z-155.5), (x+5.5,65,z+132.5),
              (x+33.5,129,z+6.5), (x+.5,129,z+.5), (x+5.5,129,z-155.5), (x+229.5,129,z+132.5),
              (x+222.5,225,z+6.5), (x+264.5,225,z+9.5))
    return dict(zip(WALK_MILESTONES, points))


def validate_plan(plan, mode, seed):
    goals = plan['goals']
    if not isinstance(goals, list) or not 1 <= len(goals) <= 1000 or len({g['id'] for g in goals}) != len(goals):
        raise ValueError('Invalid/duplicate journey intentions')
    x, z = center(seed)
    if mode == 'walk':
        if tuple(g['milestone'] for g in goals if g['milestone']) != WALK_MILESTONES or any(g['kind'] != 'WALK' for g in goals):
            raise ValueError('Missing/reordered six districts, three bands or spines')
        expected = milestones(seed)
        for goal in goals:
            gx, gy, gz = xyz(goal)
            if not (abs(gx-x) < 400 and abs(gz-z) < 400 and -31 <= gy <= 225):
                raise ValueError('Walk intention outside candidate envelope')
            if goal['milestone'] and math.dist(xyz(goal), expected[goal['milestone']]) > .001:
                raise ValueError('Wrong seed-bound actual district/spine target')
        for before, after in zip(goals, goals[1:]):
            if separation(before, after) > 50 or abs(before['y']-after['y']) > 32:
                raise ValueError('Unbounded ordinary local walk segment')
        if xyz(goals[0]) != (x+.5, -31, z+.5):
            raise ValueError('Wrong cold transit entry')
    else:
        other, oz = center(seed, 1)
        expected = ((x+.5,-31,z-3.5), (x+.5,-31,z-1.5), (x+.5,-31,z+.5),
                    (other-11.5,-31,oz+.5), (other-11.5,-31,oz+.5),
                    (other+.5,-31,oz-1.5), (other+.5,-31,oz+.5),
                    (x+12.5,-31,z+.5), (x+12.5,-31,z+.5))
        if tuple(g['id'] for g in goals) != RAIL_IDS or tuple(g['kind'] for g in goals) != RAIL_KINDS:
            raise ValueError('Both real inter-city rail legs and dismounts required')
        if any(xyz(g) != pose for g, pose in zip(goals, expected)):
            raise ValueError('Wrong seed-bound inter-city stations')
    return goals


def invariants(row, baseline):
    integer(row.get('forced_chunks'))
    if (row.get('game_mode') != 'survival' or row.get('flying') is not False or row.get('mayfly') is not False
            or row.get('noclip') is not False or row.get('forced_chunks') != 0
            or number(row.get('health')) < baseline-.001 or number(row.get('fall_distance')) > 1):
        raise ValueError('Native continuous survival/health/default-physics/ticket invariant failed')


def distribution(values):
    ordered = sorted(values)
    return {'samples': len(values), 'p50_ms': ordered[(len(ordered)-1)//2]/1e6,
            'p95_ms': ordered[math.ceil(.95*len(ordered))-1]/1e6, 'max_ms': ordered[-1]/1e6}


def require_station_proximity(goal, actual):
    radius = 4.5 if goal['kind'] == 'BOARD' else 6
    if (math.hypot(actual['x'] - goal['x'], actual['z'] - goal['z']) > radius
            or abs(actual['y'] - goal['y']) > 2):
        raise ValueError('Native rail action occurred away from the intended station')


def passenger(row):
    value = row.get('passenger')
    if type(value) is not bool:
        raise ValueError('Native server sample needs a Boolean passenger observation')
    return value


def chunk_counts(chunks, first_tick, last_tick):
    loads = 0
    unloads = 0
    previous_tick = max(0, first_tick - 64)  # allow packet-backed cold loads before the first END sample
    for row in chunks:
        x, z, tick = (integer(row.get(key)) for key in ('x', 'z', 'tick'))
        action = row.get('action')
        if (max(abs(x), abs(z)) > 1_875_000 or not previous_tick <= tick <= last_tick + 1
                or action not in ('LOAD', 'UNLOAD') or (action == 'UNLOAD' and tick < first_tick)):
            raise ValueError('Invalid chunk coordinate, action or event outside the native journey window')
        loads += action == 'LOAD'
        unloads += action == 'UNLOAD'
        previous_tick = tick
    if not loads or not unloads:
        raise ValueError('Real ordinary chunk load AND unload evidence required')
    return loads, unloads


def validate(root, mode, seed, palette='vanilla_core'):
    if mode not in ('walk', 'rail') or palette not in ('vanilla_core', 'authored_modded'):
        raise ValueError('Unknown journey mode/palette')
    if type(seed) is not int or not -(1 << 63) <= seed < (1 << 63):
        raise ValueError('Require exact signed64 seed')
    require_owned(root)
    log = file(root / 'metropolis-journey-client.log')
    ids = IDENTITY.findall(log)
    if len(ids) != 1 or log.count('BUILD SUCCESSFUL') != 1 or 'BUILD FAILED' in log or 'FAIL: authored inputs changed' in log or any(d['blocking'] for d in diagnostics(log)):
        raise ValueError('Missing unchanged successful ordinary native client execution')
    boot_log = root / 'metropolis-bootstrap.log'
    boot = native_validate(file(boot_log), 'bootstrap', seed, palette)
    if boot['source_sha256'] != ids[0]:
        raise ValueError('Bootstrap/client candidate changed')
    target = root / 'client/structural/saves/metropolis-review-world'
    copy_path = root / 'client/structural/metropolis-copy.json'
    copy = doc(copy_path)
    for key in ('schema','seed','generator_version'):
        integer(copy.get(key))
    source = root / 'gametest/structural/world'
    if (copy.get('schema') != 1 or copy.get('kind') != 'client' or copy.get('mode') != 'explicit-fresh-writer-copy-not-same-path'
            or copy.get('source_world') != str(source) or copy.get('target_world') != str(target)
            or copy.get('source_log') != str(boot_log) or copy.get('source_log_sha256') != sha(boot_log)
            or copy.get('source_sha256') != ids[0] or copy.get('seed') != seed
            or copy.get('palette_profile') != palette or copy.get('generator_version') != 12
            or tree_digest(source) != copy.get('world_sha256')):
        raise ValueError('Fresh closed bootstrap copy provenance differs')
    if any(source.glob('dimensions/underwater_city/abyssal/region/*.mca')):
        raise ValueError('Ordinary journey cannot use pre-generated destination')
    out = root / 'metropolis-journey'
    if {p.name for p in out.iterdir()} != {'plan.json','entry.json','completion.json','server.jsonl','frames.jsonl','chunks.jsonl','goals.jsonl'}:
        raise ValueError('Missing/unexpected/failed journey evidence')
    plan, entry, complete = (doc(out / (name + '.json')) for name in ('plan','entry','completion'))
    for data in (plan, entry, complete):
        for key in ('schema','seed','generator_version'):
            integer(data.get(key))
        if (data.get('schema') != 1 or data.get('mode') != mode or data.get('seed') != seed
                or data.get('generator_version') != 12 or data.get('palette_profile') != palette
                or data.get('source_sha256') != ids[0] or data.get('dimension') != 'underwater_city:abyssal'):
            raise ValueError('Native source/seed/version/palette/dimension receipt mismatch')
    if (plan.get('initial_loaded_chunks') != 0 or plan.get('initial_teleports') != 1 or plan.get('copy_receipt_sha256') != sha(copy_path)
            or entry.get('initial_teleports') != 1 or entry.get('explicit_full_requests') != 0 or entry.get('forced_chunks') != 0
            or number(entry.get('cold_entry_ns')) <= 0):
        raise ValueError('Cold ordinary dimension-entry witness differs')
    for data, keys in ((plan,('initial_loaded_chunks','initial_teleports')),
                       (entry,('initial_teleports','explicit_full_requests','forced_chunks','cold_entry_ns')),
                       (complete,('goals','server_samples','frame_samples','chunk_events','loads','unloads','forward_ticks','client_ticks','initial_teleports','explicit_full_requests','forced_chunks','boards'))):
        for key in keys:
            integer(data.get(key))
    movement_stats = {}
    for key in ('walk_stat_cm','minecart_stat_cm'):
        movement_stats[key] = integer(complete.get(key))-integer(entry.get(key))
        if integer(entry.get(key)) < 0 or movement_stats[key] < 0:
            raise ValueError('Real vanilla movement stat reset/invalid')
    if movement_stats['walk_stat_cm' if mode == 'walk' else 'minecart_stat_cm'] < 180000:
        raise ValueError('Real vanilla movement stats did not record journey distance')
    goals = validate_plan(plan, mode, seed)
    observed = rows(out / 'goals.jsonl', 1000)
    if len(observed) != len(goals) or complete.get('goals') != len(goals):
        raise ValueError('Incomplete actual server waypoint inventory')
    baseline = number(entry.get('health'))
    if baseline <= 0:
        raise ValueError('Invalid initial real player health')
    for index, (goal, actual) in enumerate(zip(goals, observed)):
        invariants(actual, baseline);integer(actual.get('index'));xyz(actual)
        if (actual.get('index') != index or any(actual.get(key) != goal[key] for key in ('id','kind','milestone'))):
            raise ValueError('Unordered/duplicate/wrong actual waypoint')
        if goal['kind'] == 'WALK' and (math.hypot(actual['x']-goal['x'],actual['z']-goal['z']) > .8 or abs(actual['y']-goal['y']) >= .6 or actual.get('on_ground') is not True or actual.get('passenger') is not False or actual.get('floor_supported') is not True):
            raise ValueError('Server did not really stand at walk intention')
        if goal['kind'] in ('BOARD','EAST','WEST') and (actual.get('passenger') is not True or not re.fullmatch(r'[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}', actual.get('cart',''))):
            raise ValueError('Real native passenger/cart witness missing')
        if goal['kind'] == 'DISMOUNT' and (actual.get('passenger') is not False or actual.get('on_ground') is not True
                                               or actual.get('floor_supported') is not True):
            raise ValueError('Natural real dismount missing')
        if goal['kind'] in ('BOARD', 'DISMOUNT'):
            require_station_proximity(goal, actual)
        if goal['kind'] in ('EAST','WEST') and (abs(actual['x']-goal['x']) > 8 or abs(actual['z']-goal['z']) > 2):
            raise ValueError('Real inter-city destination arrival absent')
    samples = rows(out / 'server.jsonl', 36001 if mode == 'walk' else 18001)
    frames = rows(out / 'frames.jsonl', 200000)
    chunks = rows(out / 'chunks.jsonl', 200000)
    if len(samples) < 100 or len(frames) < 100:
        raise ValueError('Insufficient ordinary native timing/physics samples')
    distance = 0.0;air = 0;tick_ns = []
    for i, sample in enumerate(samples):
        invariants(sample, baseline);xyz(sample)
        for key in ('seq','tick','forced_chunks','loaded_chunks','forge_tick_ns'):
            integer(sample.get(key))
        riding = passenger(sample)
        if (sample.get('seq') != i or sample.get('dry_body') is not True or sample.get('body_clear') is not True
                or number(sample.get('loaded_chunks')) <= 0 or number(sample.get('forge_tick_ns')) <= 0):
            raise ValueError('Missing continuous native body/loading/tick observation')
        if i:
            limit = 4.5 if riding != passenger(samples[i-1]) else 2
            if sample['tick'] != samples[i-1]['tick']+1 or separation(sample,samples[i-1]) > limit:
                raise ValueError('Native server sample gap/position discontinuity')
            distance += separation(sample,samples[i-1])
        if mode == 'walk' and (sample.get('passenger') is not False or abs(number(sample.get('body_height'))-1.8) > .01 or abs(number(sample.get('body_width'))-.6) > .01):
            raise ValueError('Default real standing walking body changed')
        if sample.get('passenger') is not True:
            if sample.get('on_ground') is True and sample.get('floor_supported') is not True:
                raise ValueError('Actual on-ground floor support missing')
            air = 0 if sample.get('on_ground') is True else air+1
            if air > 12:
                raise ValueError('Unexpected native airborne interval')
        else:
            if sample.get('rail') is not True or type(sample.get('powered_rail')) is not bool:
                raise ValueError('Missing actual dry native rail observation')
            if (math.hypot(number(sample.get('cart_x'))-sample['x'],number(sample.get('cart_z'))-sample['z']) > 2
                    or abs(number(sample.get('cart_y'))-sample['y']) > 3):
                raise ValueError('Native passenger did not track actual minecart pose')
        tick_ns.append(sample['forge_tick_ns'])
    frame_ns = []
    for i, frame in enumerate(frames):
        integer(frame.get('seq'));integer(frame.get('interval_ns'))
        if frame.get('seq') != i or number(frame.get('interval_ns')) <= 0:
            raise ValueError('Invalid actual frame interval sequence')
        frame_ns.append(frame['interval_ns'])
    loads, unloads = chunk_counts(chunks, samples[0]['tick'], samples[-1]['tick'])
    legs = []
    if mode == 'rail':
        east, west = observed[2]['cart'], observed[6]['cart']
        if east == west or observed[3]['cart'] != east or observed[7]['cart'] != west:
            raise ValueError('Two ordinary carts / both actual legs required')
        for vehicle, direction, board, arrival in ((east,1,2,3),(west,-1,6,7)):
            travel = [row for row in samples if row.get('cart') == vehicle]
            if len(travel) < 100 or not any(row.get('powered_rail') is True for row in travel):
                raise ValueError('Missing long real powered-rail passenger leg')
            if direction*(number(travel[-1]['cart_x'])-number(travel[0]['cart_x'])) < abs(goals[arrival]['x']-goals[board]['x'])-10:
                raise ValueError('Minecart did not physically traverse ocean separation')
            legs.append({'direction':'east' if direction == 1 else 'west','cart':vehicle,'samples':len(travel),
                         'start_x':travel[0]['cart_x'],'end_x':travel[-1]['cart_x'],
                         'powered_samples':sum(row.get('powered_rail') is True for row in travel)})
    if (complete.get('status') != 'complete' or complete.get('server_samples') != len(samples)
            or complete.get('frame_samples') != len(frames) or complete.get('chunk_events') != len(chunks)
            or complete.get('loads') != loads or complete.get('unloads') != unloads
            or abs(number(complete.get('distance'))-distance) > 1e-5 or distance < (2000 if mode == 'walk' else 1800)
            or number(complete.get('forward_ticks')) < 100 or complete.get('initial_teleports') != 1
            or complete.get('explicit_full_requests') != 0 or complete.get('forced_chunks') != 0
            or complete.get('boards') != (0 if mode == 'walk' else 2)
            or complete.get('ordinary_loading') is not True or complete.get('human_acceptance') is not False):
        raise ValueError('Incomplete/wrong-scope ordinary journey completion')
    witnesses = [fields(line) for line in re.findall(r'ABYSSAL_METROPOLIS_JOURNEY_COMPLETE (mode=.+)$', log, re.MULTILINE)]
    expected = {'mode':mode,'seed':str(seed),'version':'12','palette_profile':palette,'goals':str(len(goals)),
                'initial_teleports':'1','forced_chunks':'0','explicit_full_requests':'0','ordinary_loading':'true','human_acceptance':'false'}
    if witnesses != [expected]:
        raise ValueError('Missing/duplicate native client completion witness')
    entries = [fields(line) for line in re.findall(r'ABYSSAL_METROPOLIS_JOURNEY_ENTRY (mode=.+)$',log,re.MULTILINE)]
    if entries != [dict(mode=mode,seed=str(seed),version='12',palette_profile=palette,goals=str(len(goals)),initial_loaded_chunks='0',initial_teleports='1',explicit_full_requests='0',forced_chunks='0',game_mode='SURVIVAL')]:
        raise ValueError('Missing/duplicate native cold-entry log witness')
    goal_logs = [fields(line) for line in re.findall(r'ABYSSAL_METROPOLIS_JOURNEY_GOAL (mode=.+)$',log,re.MULTILINE)]
    if len(goal_logs) != len(goals):
        raise ValueError('Incomplete native stage logs')
    for index, (logged, actual) in enumerate(zip(goal_logs,observed)):
        if (logged.get('mode') != mode or logged.get('index') != str(index) or logged.get('id') != actual['id'] or logged.get('kind') != actual['kind']
                or any(abs(number(float(logged[key]))-actual[key]) > 1e-6 for key in ('x','y','z'))):
            raise ValueError('Native waypoint log/actual server receipt differs')
    regions = list(target.glob('dimensions/underwater_city/abyssal/region/*.mca'))
    for region in regions:
        no_symlinks(region)
        if not stat.S_ISREG(region.stat().st_mode) or region.stat().st_nlink != 1:
            raise ValueError('Unsafe native world-region evidence')
    if not regions or any(path.is_symlink() for path in regions) or not any(path.stat().st_size > 8192 for path in regions):
        raise ValueError('No persisted ordinary-generated actual dimension region')
    return {'mode':mode,'seed':seed,'palette_profile':palette,'source_sha256':ids[0], 'goals':len(goals),
            'distance':distance,'chunk_loads':loads,'chunk_unloads':unloads,'cold_entry_ms':entry['cold_entry_ns']/1e6,
            'districts_visited':[name.removeprefix('district-') for name in WALK_MILESTONES if name.startswith('district-')] if mode == 'walk' else [],
            'bands_visited':[0,64,128] if mode == 'walk' else [],'spines_visited':['central','west','east'] if mode == 'walk' else [],
            'cities_visited':[0,1,0] if mode == 'rail' else [0],'rail_legs':legs,'native_movement_stats_delta_cm':movement_stats,
            'min_loaded_chunks':min(row['loaded_chunks'] for row in samples),'max_loaded_chunks':max(row['loaded_chunks'] for row in samples),
            'frame_interval':distribution(frame_ns),'forge_server_tick_event':distribution(tick_ns),
            'ordinary_loading':True,'human_acceptance':False,'visual_acceptance':False,'whole_frame_performance_acceptance':False,
            'scope':'observed real survival input/player/cart journey; not complete gameplay or whole-frame performance acceptance'}


if __name__ == '__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('root',type=Path);parser.add_argument('--mode',choices=('walk','rail'),required=True)
    parser.add_argument('--seed',type=int,required=True);parser.add_argument('--palette-profile',choices=('vanilla_core','authored_modded'),default='vanilla_core')
    args=parser.parse_args();print(json.dumps(validate(args.root,args.mode,args.seed,args.palette_profile),indent=2))
