#!/usr/bin/env python3
"""Exact v12 native execution witnesses, never v11 counts or a human verdict."""
import argparse
import json
from pathlib import Path
import re
from verify_runtime_log import diagnostics, native_messages, native_witnesses, passing_summaries

SCENARIOS = ('bootstrap', 'collision', 'structure', 'restart-write', 'restart-read')
TEST_ID = 'metropolisgametests.metropolisgenerationcontract'
IDENTITY = re.compile(r'^Prototype source input SHA-256: ([a-f0-9]{64})$', re.MULTILINE)


def fields(record):
    result = {}
    for token in record.split():
        key, value = token.split('=', 1)
        if key in result:
            raise ValueError('Duplicate native witness field: ' + key)
        result[key] = value
    return result


def validate_native_witness(text, scenario, seed, palette='vanilla_core'):
    """Task-local native body only: never a closed wrapper/copy qualification."""
    if scenario not in SCENARIOS or palette not in ('vanilla_core', 'authored_modded'):
        raise ValueError('Unknown v12 scenario/palette')
    tests = native_witnesses(text)
    if tests != [(TEST_ID, 'PASS', 'true', 'metropolisgenerationcontract')]:
        raise ValueError('Exact v12 native test identity/result differs')
    if passing_summaries(text) != ['1']:
        raise ValueError('Expected exactly one required v12 test summary')
    blocking = [row for row in diagnostics(text) if row['blocking']]
    if blocking:
        raise ValueError('Blocking native diagnostic: ' + blocking[0]['record'])
    records = [fields(row) for row in re.findall(r'ABYSSAL_METROPOLIS (scenario=.+)$', text, re.MULTILINE)]
    if len(records) != 1:
        raise ValueError('Missing/duplicate v12 scenario witness')
    result = records[0]
    if (result.get('scenario') != scenario or result.get('version') != '12' or result.get('seed') != str(seed)
            or result.get('dimension') != 'underwater_city:abyssal'):
        raise ValueError('Native scenario/seed/version/canonical dimension mismatch')
    marker = 'ABYSSAL_METROPOLIS_PALETTE '
    palettes = [fields(message.removeprefix(marker)) for message in native_messages(text) if message.startswith(marker)]
    if palettes != [dict(profile=palette, version='12', seed=str(seed), verified='true')]:
        raise ValueError('Missing/duplicate actual generator palette verification')
    if scenario == 'bootstrap':
        for key in ('loaded_chunks', 'forced_chunks', 'explicit_full_requests'):
            if result.get(key) != '0':
                raise ValueError('Ordinary-loading bootstrap is not empty: ' + key)
    else:
        if result.get('forced_fixture') != 'true' or result.get('ordinary_loading') != 'false':
            raise ValueError('Forced native fixtures cannot count as ordinary loading')
        if scenario == 'collision':
            if (result.get('fluid_control') != 'true'
                    or re.fullmatch(r'[1-9][0-9]*', result.get('generated_source_interfaces', '')) is None):
                raise ValueError('Missing verified vanilla flow control / generated source-interface activation')
            if (result.get('buildings') != '48' or result.get('spines') != '3'
                    or int(result.get('public_pieces', '0')) < 9
                    or int(result.get('authored_rooms', '0')) < 288
                    or int(result.get('room_targets', '0')) != int(result.get('authored_rooms', '0')) + 9
                    or int(result.get('visits', '0')) <= 0 or int(result.get('shape_queries', '0')) <= 0
                    or int(result.get('route_targets', '0')) <= 0 or int(result.get('minimum_settle_ticks', '0')) < 100
                    or result.get('max_step') != '0.5' or result.get('owned_tickets') != '0'):
                raise ValueError('Incomplete actual v12 collision/public-room/spine coverage')
        elif scenario == 'structure':
            counts = {}
            for key in ('authored_cells', 'native_checks', 'settled_ticks', 'settling_checks',
                        'generated_source_interfaces', 'requested_chunks', 'loaded_chunks_final', 'owned_tickets',
                        'sign_orientations', 'sign_mounted', 'sign_detached', 'sign_unsupported',
                        'sign_scope_negatives', 'sign_crush', 'sign_fixture_cells',
                        'sign_fixture_restored_cells', 'sign_owned_tickets'):
                value = result.get(key, '')
                if re.fullmatch(r'0|[1-9][0-9]*', value) is None:
                    raise ValueError('Missing/noncanonical full-city native count: ' + key)
                counts[key] = int(value)
            if (counts['native_checks'] < 100000 or counts['authored_cells'] < counts['native_checks']
                    or counts['settled_ticks'] < 1200 or counts['settling_checks'] < 1200
                    or result.get('coverage') != 'full' or counts['owned_tickets'] != 0
                    or result.get('fluid_control') != 'true' or counts['generated_source_interfaces'] <= 0
                    or counts['requested_chunks'] <= 0 or counts['loaded_chunks_final'] < counts['requested_chunks']):
                raise ValueError('Incomplete full-city v12 structural/settling/fluid/ticket witness')
            if (result.get('sign_shape_control') != 'true' or result.get('sign_fixture_restored') != 'true'
                    or any(counts[key] != expected for key, expected in (
                        ('sign_orientations', 4), ('sign_mounted', 4), ('sign_detached', 4),
                        ('sign_unsupported', 4), ('sign_scope_negatives', 5),
                        ('sign_crush', 0), ('sign_owned_tickets', 0)))
                    or counts['sign_fixture_cells'] <= 0
                    or counts['sign_fixture_restored_cells'] != counts['sign_fixture_cells']):
                raise ValueError('Incomplete v12 sign shape/support/negative/scope/restoration witness')
        else:
            if (result.get('persisted_edits') != '2' or result.get('control_intact') != 'true'
                    or result.get('sign_persisted') != 'true' or result.get('identity_persisted') != 'true'):
                raise ValueError('Incomplete v12 persisted construction/destruction witness')
            positions = []
            for key in ('edited', 'built'):
                value = result.get(key, '')
                if not re.fullmatch(r'0|-?[1-9][0-9]{0,18}', value) or not -(1 << 63) <= int(value) < (1 << 63):
                    raise ValueError('Invalid persisted block position: ' + key)
                positions.append(int(value))
            if positions[0] == positions[1]:
                raise ValueError('Persisted construction and destruction must be distinct')
    # Native records may not supply their own wrapper authority/source identity.
    result.pop('source_sha256', None)
    return dict(result, palette_profile=palette, wrapper_acceptance=False)


def validate(text, scenario, seed, palette='vanilla_core'):
    """Default: exact closed successful unchanged wrapper AND strict native witnesses."""
    identities = IDENTITY.findall(text)
    if len(identities) != 1:
        raise ValueError('Missing/ambiguous authored source identity')
    completion = f'ABYSSAL_WRAPPER_COMPLETE source_sha256={identities[0]}'
    lines = text.rstrip().splitlines()
    if (text.count('BUILD SUCCESSFUL') != 1 or 'BUILD FAILED' in text or 'FAIL: authored inputs changed' in text
            or lines[-1] != completion or sum(line.startswith('ABYSSAL_WRAPPER_COMPLETE ') for line in lines) != 1):
        raise ValueError('v12 run did not finish with unchanged successful candidate')
    result = validate_native_witness(text, scenario, seed, palette)
    return dict(result, source_sha256=identities[0], wrapper_acceptance=True)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('log', type=Path)
    parser.add_argument('--scenario', choices=SCENARIOS, required=True)
    parser.add_argument('--seed', type=int, required=True)
    parser.add_argument('--palette-profile', choices=('vanilla_core', 'authored_modded'), default='vanilla_core')
    parser.add_argument('--task-witness-only', action='store_true',
                        help='Validate only task-local native witnesses; wrapper_acceptance remains false, never copy eligible')
    args = parser.parse_args()
    verifier = validate_native_witness if args.task_witness_only else validate
    print(json.dumps(verifier(args.log.read_text(errors='replace'), args.scenario, args.seed, args.palette_profile), indent=2))
