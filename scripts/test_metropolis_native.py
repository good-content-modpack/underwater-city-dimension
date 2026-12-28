#!/usr/bin/env python3
"""Synthetic v12 native/copy contracts. NO Gradle, Minecraft or native execution."""
import json
import re
import os
from pathlib import Path
import tempfile
import subprocess
import sys
import select
import contextlib
import io
import prepare_harness as harness
import unittest
from unittest.mock import patch
import metropolis_runtime as runtime
from verify_metropolis import validate, validate_native_witness, TEST_ID, SCENARIOS


def fixture_log(scenario='bootstrap', seed=7182, palette='vanilla_core'):
    fields = {
        'bootstrap': 'loaded_chunks=0 forced_chunks=0 explicit_full_requests=0',
        'collision': 'fluid_control=true generated_source_interfaces=12345 buildings=48 spines=3 public_pieces=9 authored_rooms=400 room_targets=409 visits=123 shape_queries=999 route_targets=1000 minimum_settle_ticks=100 max_step=0.5 forced_fixture=true ordinary_loading=false owned_tickets=0',
        'structure': 'authored_cells=1000000 native_checks=100000 settled_ticks=1200 settling_checks=1200 coverage=full forced_fixture=true ordinary_loading=false owned_tickets=0 fluid_control=true generated_source_interfaces=12345 requested_chunks=2048 loaded_chunks_final=2048 sign_shape_control=true sign_orientations=4 sign_mounted=4 sign_detached=4 sign_unsupported=4 sign_scope_negatives=5 sign_crush=0 sign_fixture_restored=true sign_fixture_cells=1000 sign_fixture_restored_cells=1000 sign_owned_tickets=0',
        'restart-write': 'edited=123 built=456 persisted_edits=2 control_intact=true sign_persisted=true identity_persisted=true forced_fixture=true ordinary_loading=false',
        'restart-read': 'edited=123 built=456 persisted_edits=2 control_intact=true sign_persisted=true identity_persisted=true forced_fixture=true ordinary_loading=false',
    }
    return ('Prototype source input SHA-256: ' + 'a' * 64 + '\n'
            f'ABYSSAL_METROPOLIS_PALETTE profile={palette} version=12 seed={seed} verified=true\n'
            f'ABYSSAL_METROPOLIS scenario={scenario} version=12 seed={seed} {fields[scenario]} dimension=underwater_city:abyssal\n'
            f'ABYSSAL_NATIVE_TEST id={TEST_ID} result=PASS required=true native_id=metropolisgenerationcontract\n'
            'All 1 required tests passed :)\nBUILD SUCCESSFUL\n'
            'ABYSSAL_WRAPPER_COMPLETE source_sha256=' + 'a' * 64 + '\n')


def raw_native_log(scenario='bootstrap', seed=7182, palette='vanilla_core'):
    return ''.join(line for line in fixture_log(scenario, seed, palette).splitlines(keepends=True)
                   if not line.startswith(('Prototype source input SHA-256:', 'ABYSSAL_WRAPPER_COMPLETE '))
                   and line.strip() != 'BUILD SUCCESSFUL')


def fixture():
    base = Path.home() / '.tmp/abyssal-metropolis-synthetic'
    base.mkdir(parents=True, exist_ok=True)
    # Retain synthetic success/failure evidence outside real managed runtimes.
    return Path(tempfile.mkdtemp(prefix='native-', dir=base))


class MetropolisNativeContracts(unittest.TestCase):
    def test_canonical_identity_and_restart_sign_witnesses_cannot_be_grandfathered(self):
        for scenario in SCENARIOS:
            text=fixture_log(scenario)
            for value in ('underwater_city:metropolis_preview', 'minecraft:overworld', ''):
                candidate=text.replace('dimension=underwater_city:abyssal', 'dimension='+value)
                with self.subTest(scenario=scenario, dimension=value), self.assertRaises(ValueError):
                    validate(candidate,scenario,7182)
        for scenario in ('restart-write','restart-read'):
            for field in ('sign_persisted=true', 'identity_persisted=true'):
                with self.subTest(scenario=scenario, missing=field), self.assertRaises(ValueError):
                    validate(fixture_log(scenario).replace(field,''),scenario,7182)

    def test_conflicting_palette_record_and_wrong_native_name_are_not_filtered_away(self):
        original = raw_native_log()
        conflicting = original + 'ABYSSAL_METROPOLIS_PALETTE profile=vanilla_core version=11 seed=7182 verified=false\n'
        wrong_name = original.replace('native_id=metropolisgenerationcontract', 'native_id=' + TEST_ID)
        for text in (conflicting, wrong_name, original.replace('verified=true', 'verified=trueX')):
            with self.assertRaises(ValueError):
                validate_native_witness(text, 'bootstrap', 7182)

    def test_restart_witness_requires_distinct_signed_long_edit_positions(self):
        source = raw_native_log('restart-read')
        self.assertEqual('-9223372036854775808', validate_native_witness(
            source.replace('edited=123', 'edited=-9223372036854775808'), 'restart-read', 7182)['edited'])
        for value in ('', '456', '+5', '01', '9223372036854775808'):
            with self.assertRaises(ValueError):
                validate_native_witness(source.replace('edited=123', 'edited=' + value), 'restart-read', 7182)

    def test_all_exact_scenarios_and_explicit_palettes(self):
        for scenario in SCENARIOS:
            for palette in ('vanilla_core', 'authored_modded'):
                self.assertEqual('12', validate(fixture_log(scenario, palette=palette), scenario, 7182, palette)['version'])

    def test_task_native_witness_is_explicitly_not_wrapper_qualification(self):
        for scenario in SCENARIOS:
            for palette in ('vanilla_core', 'authored_modded'):
                raw = raw_native_log(scenario, palette=palette)
                observed = validate_native_witness(raw, scenario, 7182, palette)
                self.assertIs(observed['wrapper_acceptance'], False)
                self.assertNotIn('source_sha256', observed)
                with self.assertRaises(ValueError):
                    validate(raw, scenario, 7182, palette)
                self.assertIs(validate(fixture_log(scenario, palette=palette), scenario, 7182, palette)['wrapper_acceptance'], True)
        spoofed = raw_native_log().replace('scenario=bootstrap ', 'scenario=bootstrap wrapper_acceptance=true source_sha256=' + 'b' * 64 + ' ')
        result = validate_native_witness(spoofed, 'bootstrap', 7182)
        self.assertIs(result['wrapper_acceptance'], False)
        self.assertNotIn('source_sha256', result)
        self.assertIs(validate_native_witness(fixture_log(), 'bootstrap', 7182)['wrapper_acceptance'], False)

    def test_task_witness_preserves_native_metrics_tests_palette_and_all_errors(self):
        mutations = [('bootstrap', 'loaded_chunks=0', 'loaded_chunks=1'),
                     ('bootstrap', 'result=PASS', 'result=FAIL'),
                     ('bootstrap', 'required=true', 'required=false'),
                     ('bootstrap', 'All 1 required', 'All 0 required'),
                     ('bootstrap', 'version=12', 'version=11'),
                     ('bootstrap', 'seed=7182', 'seed=7'),
                     ('bootstrap', 'profile=vanilla_core', 'profile=authored_modded'),
                     ('collision', 'fluid_control=true', 'fluid_control=false'),
                     ('collision', 'generated_source_interfaces=12345', 'generated_source_interfaces=0'),
                     ('collision', 'room_targets=409', 'room_targets=400'),
                     ('collision', 'shape_queries=999', 'shape_queries=0'),
                     ('collision', 'minimum_settle_ticks=100', 'minimum_settle_ticks=99'),
                     ('collision', 'ordinary_loading=false', 'ordinary_loading=true'),
                     ('collision', 'owned_tickets=0', 'owned_tickets=1'),
                     ('structure', 'settled_ticks=1200', 'settled_ticks=1199'),
                     ('restart-write', 'persisted_edits=2', 'persisted_edits=0'),
                     ('restart-read', 'control_intact=true', 'control_intact=false')]
        for scenario, old, new in mutations:
            with self.subTest(scenario=scenario, old=old), self.assertRaises(ValueError):
                validate_native_witness(raw_native_log(scenario).replace(old, new), scenario, 7182)
        for text in (raw_native_log() + raw_native_log(),
                     raw_native_log() + '[12:00:00] [Server thread/ERROR] [native/]: Actual generation failure\n',
                     raw_native_log() + '[12:00:00] [Server thread/ERROR] [net.minecraftforge.fml.loading.RuntimeDistCleaner/DISTXFORM]: Attempted to load client class for invalid dist DEDICATED_SERVER\n'):
            with self.assertRaises(ValueError):
                validate_native_witness(text, 'bootstrap', 7182)

    def test_task_witness_cli_requires_flag_and_never_supplies_wrapper_identity(self):
        log = fixture() / 'raw-native.log';log.write_text(raw_native_log())
        command = [sys.executable, '-B', str(Path(__file__).with_name('verify_metropolis.py')), str(log), '--scenario', 'bootstrap', '--seed', '7182']
        explicit = subprocess.run(command + ['--task-witness-only'], capture_output=True, text=True, timeout=10)
        self.assertEqual(0, explicit.returncode, explicit.stderr)
        result = json.loads(explicit.stdout)
        self.assertIs(result['wrapper_acceptance'], False);self.assertNotIn('source_sha256', result)
        default = subprocess.run(command, capture_output=True, text=True, timeout=10)
        self.assertNotEqual(0, default.returncode)
        self.assertIn('Missing/ambiguous authored source identity', default.stderr)

    def test_raw_native_task_pass_cannot_admit_world_copy(self):
        for kind in ('client', 'restart'):
            source, target, receipt, log, base = self.make_writer(kind)
            scenario = 'bootstrap' if kind == 'client' else 'restart-write'
            log.write_text(raw_native_log(scenario))
            before = runtime.tree_digest(source), log.read_bytes()
            self.assertIs(validate_native_witness(log.read_text(), scenario, 7182)['wrapper_acceptance'], False)
            with self.assertRaises(ValueError):
                runtime.copy_world(source, target, receipt, log, 7182, 'vanilla_core', kind)
            self.assertFalse(target.exists());self.assertFalse(receipt.exists())
            self.assertEqual(before, (runtime.tree_digest(source), log.read_bytes()))

    def test_wrong_missing_duplicate_execution_witnesses_refused(self):
        original = fixture_log()
        for text in (original + original, original.replace(TEST_ID, 'generationgametests.adjacentcitychunksmatchplan'),
                     original.replace('result=PASS', 'result=FAIL'), original.replace('required=true', 'required=false'),
                     original.replace('All 1 required', 'All 0 required'), original.replace('BUILD SUCCESSFUL', 'BUILD FAILED'),
                     original + 'FAIL: authored inputs changed during verification', original.replace('version=12', 'version=11')):
            with self.subTest(text=text), self.assertRaises(ValueError):
                validate(text, 'bootstrap', 7182)

    def test_seed_palette_and_nonempty_bootstrap_refused(self):
        for text in (fixture_log(seed=7), fixture_log(palette='authored_modded'), fixture_log().replace('loaded_chunks=0', 'loaded_chunks=1'),
                     fixture_log().replace('forced_chunks=0', 'forced_chunks=1'), fixture_log().replace('explicit_full_requests=0', 'explicit_full_requests=9')):
            with self.assertRaises(ValueError):
                validate(text, 'bootstrap', 7182)

    def test_missing_actual_collision_dryness_or_completeness_refused(self):
        text = fixture_log('collision')
        for old, new in (('buildings=48', 'buildings=47'), ('public_pieces=9', 'public_pieces=0'), ('room_targets=409', 'room_targets=400'),
                         ('shape_queries=999', 'shape_queries=0'), ('minimum_settle_ticks=100', 'minimum_settle_ticks=99'),
                         ('route_targets=1000', 'route_targets=0'), ('max_step=0.5', 'max_step=1.0'),
                         ('ordinary_loading=false', 'ordinary_loading=true'), ('owned_tickets=0', 'owned_tickets=1')):
            with self.subTest(old=old), self.assertRaises(ValueError):
                validate(text.replace(old, new), 'collision', 7182)

    def test_collision_requires_verified_flow_and_positive_generated_source_interfaces(self):
        original = fixture_log('collision')
        mutations = [original.replace('fluid_control=true ', ''),
                     original.replace('fluid_control=true', 'fluid_control=false'),
                     original.replace('fluid_control=true', 'fluid_control=True'),
                     original.replace('generated_source_interfaces=12345 ', '')]
        for count in ('0', '-1', '1.5', 'nan', '+1', '01', 'true'):
            mutations.append(original.replace('generated_source_interfaces=12345', 'generated_source_interfaces=' + count))
        mutations.append(original.replace('fluid_control=true', 'fluid_control=true fluid_control=false'))
        mutations.append(original.replace('generated_source_interfaces=12345', 'generated_source_interfaces=12345 generated_source_interfaces=0'))
        for text in mutations:
            with self.subTest(text=text), self.assertRaises(ValueError):
                validate(text, 'collision', 7182)
        self.assertEqual('12345', validate(original, 'collision', 7182)['generated_source_interfaces'])

    def test_full_city_structural_native_gates_in_both_validation_modes(self):
        original = fixture_log('structure')
        mutations = [('native_checks=100000', 'native_checks=99999'),
                     ('authored_cells=1000000', 'authored_cells=99999'),
                     ('settled_ticks=1200', 'settled_ticks=1199'),
                     ('settling_checks=1200', 'settling_checks=1199'),
                     ('coverage=full', 'coverage=partial'), ('coverage=full', 'coverage=FULL'),
                     ('owned_tickets=0', 'owned_tickets=1'),
                     ('fluid_control=true', 'fluid_control=false'), ('fluid_control=true', 'fluid_control=True'),
                     ('generated_source_interfaces=12345', 'generated_source_interfaces=0'),
                     ('requested_chunks=2048', 'requested_chunks=0'),
                     ('loaded_chunks_final=2048', 'loaded_chunks_final=2047'),
                     ('loaded_chunks_final=2048', 'loaded_chunks_final=0'),
                     ('forced_fixture=true', 'forced_fixture=false'),
                     ('ordinary_loading=false', 'ordinary_loading=true')]
        invalid = [original.replace(old, new) for old, new in mutations]
        invalid.append(original.replace('authored_cells=1000000', 'authored_cells=1').replace('native_checks=100000', 'native_checks=1'))
        for text in invalid:
            for verifier in (validate_native_witness, validate):
                with self.subTest(text=text, verifier=verifier.__name__), self.assertRaises(ValueError):
                    verifier(text, 'structure', 7182)
        # Exact native lower bounds remain valid; do not demand guessed city counts.
        boundary = original.replace('authored_cells=1000000', 'authored_cells=100000')
        self.assertIs(validate(boundary, 'structure', 7182)['wrapper_acceptance'], True)
        self.assertIs(validate_native_witness(boundary, 'structure', 7182)['wrapper_acceptance'], False)

    def test_all_full_city_fields_required_canonical_and_unique(self):
        original = fixture_log('structure')
        values = dict(authored_cells='1000000', native_checks='100000', settled_ticks='1200',
                      settling_checks='1200', generated_source_interfaces='12345', requested_chunks='2048',
                      loaded_chunks_final='2048', owned_tickets='0')
        mutations = []
        for key, value in dict(values, coverage='full', fluid_control='true').items():
            token = key + '=' + value
            mutations.extend((original.replace(token, ''), original.replace(token, token + ' ' + token)))
        for key, value in values.items():
            for wrong in ('+' + value, '0' + value, value + '.0', '1_000', '-1', 'nan', 'true', '\u0661'):
                mutations.append(original.replace(key + '=' + value, key + '=' + wrong))
        for text in mutations:
            for verifier in (validate_native_witness, validate):
                with self.subTest(text=text, verifier=verifier.__name__), self.assertRaises(ValueError):
                    verifier(text, 'structure', 7182)

    def test_sign_controls_required_canonical_unique_in_both_modes(self):
        original = fixture_log('structure')
        integers = dict(sign_orientations='4', sign_mounted='4', sign_detached='4',
                        sign_unsupported='4', sign_scope_negatives='5', sign_crush='0',
                        sign_fixture_cells='1000', sign_fixture_restored_cells='1000', sign_owned_tickets='0')
        values = dict(integers, sign_shape_control='true', sign_fixture_restored='true')
        mutations = []
        for key, value in values.items():
            token = key + '=' + value
            mutations.extend((original.replace(token, ''), original.replace(token, token + ' ' + token),
                              original.replace(token, token + ' ' + key + '=false')))
        for key, value in integers.items():
            for wrong in ('-1', '-0', '+' + value, '0' + value, value + '.0', '1_000',
                          'nan', 'true', 'False', '\u0661', '1e3'):
                mutations.append(original.replace(key + '=' + value, key + '=' + wrong))
        for key in ('sign_shape_control', 'sign_fixture_restored'):
            for wrong in ('false', 'True', 'TRUE', 'False', '1', '0', 'yes'):
                mutations.append(original.replace(key + '=true', key + '=' + wrong))
        for text in mutations:
            for verifier in (validate_native_witness, validate):
                with self.subTest(text=text, verifier=verifier.__name__), self.assertRaises(ValueError):
                    verifier(text, 'structure', 7182)

    def test_sign_controls_exact_counts_and_positive_equal_restoration(self):
        original = fixture_log('structure')
        expected = dict(sign_orientations=4, sign_mounted=4, sign_detached=4,
                        sign_unsupported=4, sign_scope_negatives=5, sign_crush=0, sign_owned_tickets=0)
        invalid = []
        for key, value in expected.items():
            for wrong in (value + 1, max(0, value - 1)):
                if wrong != value:
                    invalid.append(original.replace(f'{key}={value}', f'{key}={wrong}'))
        invalid.extend((original.replace('sign_fixture_cells=1000', 'sign_fixture_cells=0'),
                        original.replace('sign_fixture_restored_cells=1000', 'sign_fixture_restored_cells=0'),
                        original.replace('sign_fixture_restored_cells=1000', 'sign_fixture_restored_cells=999'),
                        original.replace('sign_fixture_cells=1000', 'sign_fixture_cells=1001'),
                        original.replace('sign_fixture_cells=1000', 'sign_fixture_cells=0')
                                .replace('sign_fixture_restored_cells=1000', 'sign_fixture_restored_cells=0')))
        for verifier in (validate_native_witness, validate):
            for text in invalid:
                with self.subTest(text=text, verifier=verifier.__name__), self.assertRaises(ValueError):
                    verifier(text, 'structure', 7182)
            # Restoration is based on real observed N, not a guessed fixed fixture size.
            minimum = original.replace('sign_fixture_cells=1000', 'sign_fixture_cells=1').replace(
                'sign_fixture_restored_cells=1000', 'sign_fixture_restored_cells=1')
            result = verifier(minimum, 'structure', 7182)
            self.assertEqual('1', result['sign_fixture_cells'])
            self.assertEqual('1', result['sign_fixture_restored_cells'])
            self.assertIs(result['wrapper_acceptance'], verifier is validate)

    def test_old_structural_witness_without_sign_controls_is_not_promoted(self):
        old = re.sub(r' sign_[a-z_]+=\S+', '', fixture_log('structure'))
        self.assertNotIn('sign_', old)
        for verifier in (validate_native_witness, validate):
            with self.assertRaises(ValueError):
                verifier(old, 'structure', 7182)

    def test_structural_settling_and_real_errors_not_waived(self):
        with self.assertRaises(ValueError):
            validate(fixture_log('structure').replace('settled_ticks=1200', 'settled_ticks=1199'), 'structure', 7182)
        with self.assertRaises(ValueError):
            validate(fixture_log() + '[12:00:00] [Server thread/ERROR] [native/]: Actual generation failure\n', 'bootstrap', 7182)

    def make_writer(self, kind='client'):
        out = fixture()
        runtime.work_root(str(out / 'writer'))
        runtime.work_root(str(out / 'reader'))
        source = out / 'writer/gametest/structural/world'
        source.mkdir(parents=True)
        (source / 'session.lock').write_bytes(b'lock')
        (source / 'level.dat').write_bytes(b'SYNTHETIC unit-test saved edit, not a real world')
        scenario = 'bootstrap' if kind == 'client' else 'restart-write'
        log = out / ('writer/metropolis-' + scenario + '.log')
        log.write_text(fixture_log(scenario))
        base = out / 'reader'
        target = base / ('client/structural/saves/metropolis-review-world' if kind == 'client' else 'gametest/structural/world')
        receipt = base / ('client' if kind == 'client' else 'gametest') / 'structural/metropolis-copy.json'
        if kind == 'restart':
            (source.parent / 'metropolis-restart.dat').write_bytes(b'SYNTHETIC marker')
        return source, target, receipt, log, base

    def test_fresh_client_and_restart_copies_keep_writer_bytes(self):
        for kind in ('client', 'restart'):
            source, target, receipt, log, base = self.make_writer(kind)
            before = runtime.tree_digest(source)
            log_bytes = log.read_bytes()
            data = runtime.copy_world(source, target, receipt, log, 7182, 'vanilla_core', kind)
            self.assertEqual(before, runtime.tree_digest(source))
            self.assertEqual(before, runtime.tree_digest(target))
            self.assertEqual(log_bytes, log.read_bytes())
            self.assertEqual(data, runtime.validate_prepared_copy(base, 'structural', 7182, kind))
            self.assertEqual('explicit-fresh-writer-copy-not-same-path', data['mode'])

    def test_stale_copy_destinations_refused_without_overwrite(self):
        source, target, receipt, log, base = self.make_writer()
        target.mkdir(parents=True)
        stale = target / 'level.dat'
        stale.write_bytes(b'historical player state')
        with self.assertRaises(FileExistsError):
            runtime.copy_world(source, target, receipt, log, 7182, 'vanilla_core', 'client')
        self.assertEqual(b'historical player state', stale.read_bytes())
        self.assertFalse(receipt.exists())

    def test_pre_generated_client_source_and_unsafe_world_refused(self):
        source, target, receipt, log, base = self.make_writer()
        region = source / 'dimensions/underwater_city/abyssal/region/old.mca'
        region.parent.mkdir(parents=True)
        region.write_bytes(b'pre-generated')
        with self.assertRaisesRegex(RuntimeError, 'pre-generated'):
            runtime.copy_world(source, target, receipt, log, 7182, 'vanilla_core', 'client')
        self.assertFalse(target.exists())
        source, target, receipt, log, base = self.make_writer()
        (source / 'link').symlink_to(source / 'level.dat')
        with self.assertRaises(ValueError):
            runtime.copy_world(source, target, receipt, log, 7182, 'vanilla_core', 'client')
        self.assertFalse(target.exists())

    def test_changed_copy_receipt_source_or_marker_refused(self):
        for change in ('target', 'writer', 'log', 'marker', 'scope'):
            source, target, receipt, log, base = self.make_writer('restart')
            runtime.copy_world(source, target, receipt, log, 7182, 'vanilla_core', 'restart')
            if change in ('target', 'writer'):
                ((target if change == 'target' else source) / 'level.dat').write_bytes(b'changed')
            elif change == 'log':
                log.write_text(log.read_text() + 'changed writer log')
            elif change == 'marker':
                (target.parent / 'metropolis-restart.dat').write_bytes(b'changed')
            else:
                data = json.loads(receipt.read_text());data['seed'] = 7;receipt.write_text(json.dumps(data))
            with self.subTest(change=change), self.assertRaises((ValueError, RuntimeError)):
                runtime.validate_prepared_copy(base, 'structural', 7182, 'restart')

    def test_copy_palette_and_unrelated_historical_save_are_refused(self):
        source, target, receipt, log, base = self.make_writer()
        runtime.copy_world(source, target, receipt, log, 7182, 'vanilla_core', 'client')
        with self.assertRaisesRegex(RuntimeError, 'palette'):
            runtime.validate_prepared_copy(base, 'structural', 7182, 'client', 'authored_modded')
        old = target.parent / 'historical-player-world/level.dat';old.parent.mkdir();old.write_bytes(b'keep original valued state')
        with self.assertRaisesRegex(RuntimeError, 'ONLY'):
            runtime.validate_prepared_copy(base, 'structural', 7182, 'client', 'vanilla_core')
        self.assertEqual(b'keep original valued state', old.read_bytes())

    def test_actual_prepare_harness_admits_verified_client_and_restart_copy(self):
        for kind in ('client', 'restart'):
            source, target, receipt, log, base = self.make_writer(kind)
            runtime.copy_world(source, target, receipt, log, 7182, 'vanilla_core', kind)
            before = runtime.tree_digest(source), runtime.tree_digest(target), log.read_bytes(), receipt.read_bytes()
            target_kind = 'client' if kind == 'client' else 'gametest'
            with patch.object(harness, 'BASE', base), patch.object(harness, 'prepare') as download, patch.dict(os.environ, ABYSSAL_ACCEPT_EULA='true', ABYSSAL_PREPARE_TARGET=target_kind, ABYSSAL_METROPOLIS_COPY=kind), contextlib.redirect_stdout(io.StringIO()):
                harness.prepare_inputs('structural', 'none', 7182, 'vanilla_core')
                download.assert_called_once_with('structural', 'vanilla_core')
            self.assertEqual(before, (runtime.tree_digest(source), runtime.tree_digest(target), log.read_bytes(), receipt.read_bytes()))
            self.assertTrue((receipt.parent / 'eula.txt').is_file())

    def test_actual_prepare_harness_refuses_native_logs_before_download_or_write(self):
        for kind in ('client', 'restart'):
            source, target, receipt, log, base = self.make_writer(kind)
            runtime.copy_world(source, target, receipt, log, 7182, 'vanilla_core', kind)
            prior = receipt.parent / 'logs/latest.log';prior.parent.mkdir();prior.write_bytes(b'previous native failure')
            before = {path: path.read_bytes() for path in base.rglob('*') if path.is_file()}
            target_kind = 'client' if kind == 'client' else 'gametest'
            with patch.object(harness, 'BASE', base), patch.object(harness, 'prepare') as download, patch.dict(os.environ, ABYSSAL_ACCEPT_EULA='true', ABYSSAL_PREPARE_TARGET=target_kind, ABYSSAL_METROPOLIS_COPY=kind):
                with self.assertRaises(FileExistsError):
                    harness.prepare_inputs('structural', 'none', 7182, 'vanilla_core')
                download.assert_not_called()
            self.assertEqual(before, {path: path.read_bytes() for path in base.rglob('*') if path.is_file()})

    def test_actual_prepare_harness_rejects_copy_destination_scope_mismatch(self):
        source, target, receipt, log, base = self.make_writer()
        runtime.copy_world(source, target, receipt, log, 7182, 'vanilla_core', 'client')
        with patch.object(harness, 'BASE', base), patch.object(harness, 'prepare') as download, patch.dict(os.environ, ABYSSAL_ACCEPT_EULA='true', ABYSSAL_PREPARE_TARGET='gametest', ABYSSAL_METROPOLIS_COPY='client'):
            with self.assertRaises(ValueError):
                harness.prepare_inputs('structural', 'none', 7182, 'vanilla_core')
            download.assert_not_called()
        self.assertFalse((base / 'gametest').exists())

    @staticmethod
    def release_lock_holder(process):
        try:
            process.communicate('x', timeout=5)
        except subprocess.TimeoutExpired:
            process.kill()
            process.communicate()
            raise

    def test_stalled_synthetic_lock_holder_is_killed_and_reaped(self):
        from unittest.mock import Mock, call
        failure = subprocess.TimeoutExpired('synthetic lock holder', 5)
        process = Mock()
        process.communicate.side_effect = [failure, ('', '')]
        with self.assertRaises(subprocess.TimeoutExpired) as caught:
            self.release_lock_holder(process)
        self.assertIs(failure, caught.exception)
        self.assertEqual([call.communicate('x', timeout=5), call.kill(), call.communicate()], process.mock_calls)

    def test_live_writer_session_lock_refused_without_copy(self):
        source, target, receipt, log, base = self.make_writer()
        code = ('import fcntl,os,sys\nfd=os.open(sys.argv[1],os.O_RDWR)\n'
                'fcntl.lockf(fd,fcntl.LOCK_EX)\nprint("ready",flush=True)\nsys.stdin.read(1)\n')
        process = subprocess.Popen([sys.executable, '-B', '-c', code, str(source / 'session.lock')],
                                   stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True)
        try:
            self.assertTrue(select.select([process.stdout], [], [], 5)[0], 'Synthetic lock holder did not become ready')
            self.assertEqual('ready', process.stdout.readline().strip())
            with self.assertRaises(BlockingIOError):
                runtime.copy_world(source, target, receipt, log, 7182, 'vanilla_core', 'client')
            self.assertFalse(target.exists())
            self.assertFalse(receipt.exists())
        finally:
            self.release_lock_holder(process)

    def test_explicit_fresh_root_and_prior_eula_are_required(self):
        out = fixture() / 'runtime'
        with patch.dict(os.environ, ABYSSAL_WORK_ROOT=str(out), ABYSSAL_ACCEPT_EULA='false'):
            with self.assertRaises(RuntimeError):
                runtime.fresh_root()
        self.assertFalse(out.exists())
        with patch.dict(os.environ, ABYSSAL_WORK_ROOT=str(out), ABYSSAL_ACCEPT_EULA='true'):
            self.assertEqual(out, runtime.fresh_root())
            stale = out / 'metropolis-old.log';stale.write_bytes(b'keep historical failure')
            with self.assertRaises(FileExistsError):
                runtime.fresh_root()
            self.assertEqual(b'keep historical failure', stale.read_bytes())

    def test_unowned_source_or_wrong_copy_path_is_refused(self):
        source, target, receipt, log, base = self.make_writer()
        wrong = base / 'arbitrary-player-world'
        with self.assertRaises(ValueError):
            runtime.copy_world(source, wrong, receipt, log, 7182, 'vanilla_core', 'client')
        self.assertFalse(wrong.exists())
        unowned = base.parent / 'unowned/client/structural/saves/metropolis-review-world'
        with self.assertRaisesRegex(ValueError, 'already claimed'):
            runtime.copy_world(source, unowned, unowned.parents[1] / 'metropolis-copy.json', log, 7182, 'vanilla_core', 'client')
        self.assertFalse(unowned.exists())

    def test_native_runner_binds_exact_task_profile_seed_scope(self):
        out = fixture()
        def run(command, log, seconds, env):
            self.assertIn('verifyMetropolis', command)
            self.assertIn('-PmetropolisScenario=collision', command)
            self.assertIn('-PfixtureSeed=7182', command)
            self.assertEqual('gametest', env['ABYSSAL_PREPARE_TARGET'])
            log.write_text(fixture_log('collision'))
        with patch.object(runtime, 'run', run):
            result = runtime.native(out, 'collision', 7182, 'vanilla_core', 60)
        self.assertEqual('collision', result['scenario'])
        before = (out / 'metropolis-collision.log').read_bytes()
        with patch.object(runtime, 'run') as run:
            with self.assertRaises(FileExistsError):
                runtime.native(out, 'collision', 7182, 'vanilla_core', 60)
            run.assert_not_called()
        self.assertEqual(before, (out / 'metropolis-collision.log').read_bytes())


if __name__ == '__main__':
    unittest.main()
