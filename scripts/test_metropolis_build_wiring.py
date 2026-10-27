#!/usr/bin/env python3
"""Static wiring regression tests; NOT Forge/native/visual acceptance."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]

class MetropolisBuildWiring(unittest.TestCase):
    def setUp(self):
        self.build = (ROOT / 'build.gradle.kts').read_text()

    def test_dedicated_c2me_override_is_narrow_and_not_client_or_global(self):
        flag = '-Dc2me.base.config.override.clientSideConfig.modifyMaxVDConfig.enabled=false'
        self.assertEqual(self.build.count(flag), 2)
        common, runs = self.build.split('        create("client") {', 1)
        client, dedicated = runs.split('        create("server") {', 1)
        self.assertNotIn(flag, common)
        self.assertNotIn(flag, client)
        server, gametest = dedicated.split('        create("gameTestServer") {', 1)
        self.assertIn(flag, server)
        self.assertIn(flag, gametest)

    def test_task_witness_does_not_expect_unfinished_wrapper_receipt(self):
        self.assertIn('"--task-witness-only"', self.build)
        self.assertNotIn('tasks.named("runGameTestServer")', self.build)
        self.assertIn('tasks.matching { it.name=="runGameTestServer" }.configureEach', self.build)
        runtime = (ROOT / 'scripts/metropolis_runtime.py').read_text()
        self.assertIn("validate(log.read_text(errors='replace'), scenario, seed, palette)", runtime)
        self.assertNotIn('task-witness-only', runtime)

    def test_journey_is_explicit_separate_client_and_pure_contract_is_wired(self):
        self.assertIn('if(metropolisJourney!="none")', self.build)
        self.assertNotIn('property("abyssal.metropolisJourney", "none")', self.build)
        self.assertIn('property("abyssal.metropolisJourney", metropolisJourney)', self.build)
        self.assertIn('!metropolisReview&&!clientReview&&!clientTraversal&&metropolisScenario=="none"', self.build)
        self.assertIn('MetropolisJourneyContracts', (ROOT / 'planner/build.gradle.kts').read_text())
        self.assertIn('MetropolisJourneyContracts', (ROOT / 'scripts/verify_fast.sh').read_text())

if __name__ == '__main__':
    unittest.main()
