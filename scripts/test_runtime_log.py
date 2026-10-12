#!/usr/bin/env python3
import unittest
from verify_runtime_log import findings, startup_timing

GOOD='[00:00:00] [Server thread/INFO] [minecraft/GameTestServer]: All 7 required tests passed :)\n'

class RuntimeLogContract(unittest.TestCase):
    def test_positive(self):
        self.assertEqual([], findings(GOOD,7))
    def test_empty_and_wrong_count_fail(self):
        self.assertTrue(findings('',7))
        self.assertTrue(findings(GOOD,5))
    def test_duplicate_summary_fails(self):
        self.assertTrue(findings(GOOD+GOOD,7))
    def test_errors_and_warnings_are_not_waived_by_test_success(self):
        for severity in ('WARN','ERROR','FATAL'):
            with self.subTest(severity=severity):
                self.assertTrue(findings(GOOD+f'[00:00:01] [main/{severity}] [dependency/]: message\n',7))
    def test_zero_test_count_is_never_acceptance(self):
        self.assertTrue(findings('All 0 required tests passed',0))
    def test_startup_duration_is_diagnostic_not_gameplay_failure(self):
        timing="[00:00:00] [main/WARN] [net.minecraftforge.fml.DeferredWorkQueue]: Mod 'rbp' took 1200 ms to run a deferred task."
        self.assertEqual(('rbp',1.2),startup_timing(timing))
        self.assertEqual([],findings(GOOD+timing,7))
        for malformed in (timing.replace('1200','0'),timing.replace('/WARN','/ERROR'),timing+' Extra failure',timing.replace('main','Server thread'),timing.replace('DeferredWorkQueue','OtherLogger')):
            self.assertIsNone(startup_timing(malformed))
            self.assertTrue(findings(GOOD+malformed,7))
    def test_exact_required_native_identities_not_counts_alone(self):
        witness='ABYSSAL_NATIVE_TEST id=author.case result=PASS required=true\n'
        summary='All 1 required tests passed :)\n'
        self.assertEqual([],findings(summary+witness,1,expected_ids=['author.case']))
        for text in (summary,summary+witness+witness,summary+witness.replace('author.case','unrelated.case'),summary+witness.replace('PASS','FAIL'),summary+witness.replace('required=true','required=false')):
            with self.subTest(text=text): self.assertTrue(findings(text,1,expected_ids=['author.case']))
        self.assertTrue(findings(summary+witness,1,expected_ids=['author.case','author.case']))
    def test_native_dist_probe_is_not_silently_whitelisted(self):
        self.assertTrue(findings(GOOD+'[12Oct2026 00:20:13.839] [main/ERROR] [net.minecraftforge.fml.loading.RuntimeDistCleaner/DISTXFORM]: Attempted to load class net/minecraft/client/Options for invalid dist DEDICATED_SERVER\n',7))

if __name__ == '__main__':
    unittest.main()
