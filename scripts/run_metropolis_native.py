#!/usr/bin/env python3
"""Explicit one-shot v12 native gate. Schedule clearance BEFORE invoking this driver."""
import argparse
import hashlib
import uuid
from pathlib import Path
from metropolis_runtime import PROFILES, fresh_root, native, copy_world, write_json, sha
from verify_restart import tree_digest
from review_client import require_absent
from work_paths import work_root


def execute(scenario, seed, palette, seconds):
    root = fresh_root()
    require_absent(root / 'metropolis-native-result.json')
    if scenario != 'restart':
        result = native(root, scenario, seed, palette, seconds)
    else:
        writer = native(root, 'restart-write', seed, palette, seconds)
        reader = work_root(str(root / ('metropolis-reader-' + uuid.uuid4().hex)))
        target = reader / 'gametest/structural/world'
        provenance = copy_world(root / 'gametest/structural/world', target,
                                target.parent / 'metropolis-copy.json', Path(writer['log']), seed, palette, 'restart')
        observed = native(reader, 'restart-read', seed, palette, seconds)
        for key in ('source_sha256', 'seed', 'version', 'edited', 'built', 'palette_profile'):
            if writer[key] != observed[key]:
                raise RuntimeError('v12 writer/reader identity differs: ' + key)
        if (tree_digest(root / 'gametest/structural/world') != provenance['world_sha256']
                or sha(Path(writer['log'])) != provenance['source_log_sha256']
                or sha(root / 'gametest/structural/metropolis-restart.dat') != provenance['marker_sha256']
                or sha(target.parent / 'metropolis-restart.dat') != provenance['marker_sha256']):
            raise RuntimeError('v12 writer evidence or copied marker changed during restart; all outputs retained')
        result = {'scenario': 'restart', 'writer': writer, 'reader': observed, 'copy': provenance}
    receipt = {'schema': 1, 'scope': 'v12 development-native named gate only; not ordinary traversal, visual or human acceptance',
               'human_acceptance': False, 'result': result}
    write_json(root / 'metropolis-native-result.json', receipt)
    print('PASS named v12 gate; human acceptance NOT inferred: ' + str(root / 'metropolis-native-result.json'))
    return receipt


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--scenario', choices=('bootstrap', 'collision', 'structure', 'restart'), required=True)
    parser.add_argument('--seed', type=int, default=7182)
    parser.add_argument('--palette-profile', choices=PROFILES, default='vanilla_core')
    parser.add_argument('--seconds', type=int, default=1800)
    args = parser.parse_args()
    if not -(1 << 63) <= args.seed < (1 << 63) or not 60 <= args.seconds <= 3600:
        parser.error('Require signed 64-bit seed and bounded 60..3600 seconds')
    execute(args.scenario, args.seed, args.palette_profile, args.seconds)
