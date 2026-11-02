#!/usr/bin/env python3
"""Source wiring contracts for the canonical dimension (not native acceptance)."""
import json
from pathlib import Path
import tempfile
import unittest
from prepare_harness import prepare_control_dimension

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / 'src/main/java/com/bettercontent/abyssal'


class PromotionContracts(unittest.TestCase):
    def test_one_dimension_and_one_public_generator(self):
        resources = ROOT / 'src/main/resources/data/better_abyssal_city'
        self.assertEqual([p.name for p in (resources / 'dimension').glob('*.json')], ['abyssal.json'])
        data = json.loads((resources / 'dimension/abyssal.json').read_text())
        self.assertEqual(data['type'], 'better_abyssal_city:abyssal')
        self.assertEqual(data['generator']['type'], 'better_abyssal_city:metropolis')
        self.assertEqual(data['generator']['generator_version'], 12)
        self.assertNotIn('palette_profile', data['generator'])
        mod = (JAVA / 'AbyssalCityMod.java').read_text()
        self.assertNotIn('GENERATORS.register("city"', mod)
        self.assertIn('GENERATORS.register("metropolis"', mod)
        self.assertNotIn('register(event,GenerationGameTests.class)', mod)

    def test_commands_share_canonical_key(self):
        commands = (JAVA / 'HarnessCommands.java').read_text()
        self.assertIn('Boolean.getBoolean("abyssal.harness")', commands)
        self.assertIn('s.hasPermission(2)', commands)
        self.assertNotIn('Commands.literal("preview")', commands)
        self.assertNotIn('new CityPlanner(', commands)
        self.assertIn('generator.planner()', commands)
        self.assertIn('planner.version()', commands)
        self.assertIn('DIMENSION=HarnessCommands.DIMENSION', (JAVA / 'MetropolisGameTests.java').read_text())

    def test_control_is_vanilla_harness_only_and_inputs_are_immutable(self):
        with tempfile.TemporaryDirectory() as temp:
            world = Path(temp) / 'world'
            prepare_control_dimension(world)
            prepare_control_dimension(world)
            path = world / 'datapacks/abyssal-control/data/abyssal_harness/dimension/control.json'
            data = json.loads(path.read_text())
            self.assertEqual(data['generator']['type'], 'minecraft:flat')
            path.write_text('{}')
            with self.assertRaises(FileExistsError):
                prepare_control_dimension(world)
        self.assertFalse((ROOT / 'src/main/resources/data/abyssal_harness').exists())
        for provider in ('rbp', 'realisticphysics'):
            config = (ROOT / f'harness/config/{provider}/world_definitions/overworld.toml').read_text()
            self.assertIn('abyssal_harness:control', config)
            self.assertNotIn('metropolis_preview', config)


if __name__ == '__main__':
    unittest.main()
