#!/usr/bin/env python3
"""Pure dependency-selection contracts; no network, Gradle or native runtime."""
import copy
import json
from pathlib import Path
import sys
import unittest

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / 'scripts'))
from prepare_dependencies import selected_artifacts


class PaletteDependencyContracts(unittest.TestCase):
    def setUp(self):
        self.lock = json.loads((ROOT / 'dependencies.lock.json').read_text())

    def test_separate_explicit_profiles(self):
        for profile in ('structural', 'visual'):
            core = selected_artifacts(self.lock, profile, 'vanilla_core')
            authored = selected_artifacts(self.lock, profile, 'authored_modded')
            self.assertFalse(any('palette_profiles' in entry for entry in core))
            self.assertEqual({entry['id'] for entry in authored if 'palette_profiles' in entry},
                             {'createdeco', 'immersive_weathering', 'create', 'moonlight'})
            self.assertEqual(len(authored), len(core) + 4)
            self.assertEqual(core, selected_artifacts(self.lock, profile))

    def test_no_unknown_or_automatic_profile(self):
        for profile, palette in [('wrong', 'vanilla_core'), ('structural', 'wrong'), ('core', 'authored_modded')]:
            with self.assertRaises(ValueError):
                selected_artifacts(self.lock, profile, palette)

    def test_incomplete_authored_closure_fails(self):
        for missing in ('createdeco', 'immersive_weathering', 'create', 'moonlight'):
            lock = copy.deepcopy(self.lock)
            lock['artifacts'] = [entry for entry in lock['artifacts'] if entry['id'] != missing]
            with self.assertRaisesRegex(ValueError, 'Incomplete pinned authored'):
                selected_artifacts(lock, 'structural', 'authored_modded')

    def test_exact_audited_pins_unchanged(self):
        entries = {entry['id']: entry for entry in selected_artifacts(self.lock, 'visual', 'authored_modded')}
        expected = {
            'createdeco': (509285, 6373226, '54c8ad5686b846310bca9e69982a455e668dede3'),
            'immersive_weathering': (592449, 6116941, 'd89ad3793ffb97df27f415ac6cc07c61460dd9f3'),
            'create': (328085, 7178761, 'b13d912b9247a38d66d11598c121442585a1c1e9'),
            'moonlight': (499980, 8261419, '5e20f2f0ce56a534accb32f80853d5a246599a4d'),
        }
        for key, pin in expected.items():
            self.assertEqual((entries[key]['project'], entries[key]['file'], entries[key]['sha1']), pin)
            self.assertEqual(entries[key]['palette_profiles'], ['authored_modded'])


if __name__ == '__main__':
    unittest.main()
