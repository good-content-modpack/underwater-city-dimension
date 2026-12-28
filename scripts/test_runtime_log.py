#!/usr/bin/env python3
import unittest
import verify_runtime_log as n
from verify_runtime_log import findings, startup_timing, diagnostics

GOOD='[00:00:00] [Server thread/INFO] [minecraft/GameTestServer]: All 7 required tests passed :)\n'

class RuntimeLogContract(unittest.TestCase):
    def test_positive(self):
        self.assertEqual([], findings(GOOD,7))
    def test_empty_and_wrong_count_fail(self):
        self.assertTrue(findings('',7))
        self.assertTrue(findings(GOOD,5))
    def test_duplicate_summary_fails(self):
        self.assertTrue(findings(GOOD+GOOD,7))
    def test_errors_block_but_unknown_repeated_warns_are_non_gating(self):
        for severity in ('WARN','ERROR','FATAL'):
            with self.subTest(severity=severity):
                record = f'[00:00:01] [main/{severity}] [dependency/]: message'
                text = GOOD + (record + '\n') * 20
                self.assertEqual(severity != 'WARN', bool(findings(text,7)))
                rows = diagnostics(text)
                self.assertEqual(20, len(rows))
                self.assertEqual(record, rows[0]['record'])
                self.assertEqual('dependency/', rows[0]['logger'])
                self.assertEqual(2, rows[0]['line'])

    def test_failed_operation_and_error_cannot_be_hidden_by_classification(self):
        for severity in ('INFO', 'WARN', 'ERROR', 'FATAL'):
            text = GOOD + f'[00:00:01] [main/{severity}] [any/]: Failed to save chunk'
            self.assertTrue(findings(text, 7, {2: 'claimed benign'}))
            self.assertTrue(diagnostics(text, {2: 'claimed benign'})[0]['blocking'])
        self.assertTrue(findings(GOOD + '[00:00:01] [main/ERROR] [any/]: optional probe', 7, {2: 'claimed benign'}))
        for message in ("Couldn't load tag", 'Unable to reload resources', 'java.lang.IllegalStateException: crash'):
            self.assertTrue(findings(GOOD + message, 7))

    def test_console_audio_and_lag_diagnostics(self):
        text = '2026-10-17 12:00:00,000 main WARN terminal unavailable\n[ALSOFT] (WW) unknown device\n'
        rows = diagnostics(text)
        self.assertEqual(2, len(rows))
        self.assertTrue(all(not row['blocking'] for row in rows))
        self.assertTrue(diagnostics('[ALSOFT] (EE) device failure')[0]['blocking'])
        lag = "[00:00:01] [Server thread/WARN] [minecraft/MinecraftServer]: Can't keep up!"
        self.assertEqual([], findings(GOOD + lag, 7))
        self.assertEqual('performance', diagnostics(lag)[0]['category'])
    def test_zero_test_count_is_never_acceptance(self):
        self.assertTrue(findings('All 0 required tests passed',0))
    def test_startup_duration_is_diagnostic_not_gameplay_failure(self):
        timing="[00:00:00] [main/WARN] [net.minecraftforge.fml.DeferredWorkQueue]: Mod 'rbp' took 1200 ms to run a deferred task."
        self.assertEqual(('rbp',1.2),startup_timing(timing))
        self.assertEqual([],findings(GOOD+timing,7))
        for malformed in (timing.replace('1200','0'),timing.replace('/WARN','/ERROR'),timing+' Extra failure',timing.replace('main','Server thread'),timing.replace('DeferredWorkQueue','OtherLogger')):
            self.assertIsNone(startup_timing(malformed))
            self.assertEqual('/ERROR' in malformed, bool(findings(GOOD+malformed,7)))
            self.assertIsNone(diagnostics(malformed)[0]['startup_timing'])
    def test_exact_required_native_identities_not_counts_alone(self):
        witness='ABYSSAL_NATIVE_TEST id=author.case result=PASS required=true\n'
        summary='All 1 required tests passed :)\n'
        self.assertEqual([],findings(summary+witness,1,expected_ids=['author.case']))
        for text in (summary,summary+witness+witness,summary+witness.replace('author.case','unrelated.case'),summary+witness.replace('PASS','FAIL'),summary+witness.replace('required=true','required=false')):
            with self.subTest(text=text): self.assertTrue(findings(text,1,expected_ids=['author.case']))
        self.assertTrue(findings(summary+witness,1,expected_ids=['author.case','author.case']))
    def test_malformed_witness_and_quoted_summary_cannot_qualify_native_run(self):
        witness='ABYSSAL_NATIVE_TEST id=author.case result=PASS required=true native_id=author.case\n'
        summary='All 1 required tests passed :)\n'
        self.assertFalse(findings(summary+witness,1,expected_ids=['author.case']))
        for text in ('Expected but never saw: '+summary+witness,
                     summary+witness.replace('required=true','required=trueish'),
                     summary+witness+'ABYSSAL_NATIVE_TEST id=extra invalid\n'):
            with self.subTest(text=text):
                self.assertTrue(findings(text,1,expected_ids=['author.case']))
    def test_native_dist_probe_is_not_silently_whitelisted(self):
        self.assertTrue(findings(GOOD+'[12Oct2026 00:20:13.839] [main/ERROR] [net.minecraftforge.fml.loading.RuntimeDistCleaner/DISTXFORM]: Attempted to load class net/minecraft/client/Options for invalid dist DEDICATED_SERVER\n',7))

class NativeOptionalProbeTest(unittest.TestCase):
    def record(self, message, logger='io.netty.util.internal.PlatformDependent0/'):
        return f'[18Oct2026 11:25:01.042] [main/DEBUG] [{logger}]: {message}'

    def jarjar(self):
        return self.record('Failed to load resource META-INF/jarjar/metadata.json from , it does not contain dependency information.',
                           'net.minecraftforge.fml.loading.moddiscovery.AbstractJarFileDependencyLocator/')

    def stack(self, index=0):
        header, (heading, frame) = list(n.NETTY_PROBES.items())[index]
        return [self.record(header), heading, '\tat ' + frame + '(Native.java:31) ~[netty-common-4.1.82.Final.jar:4.1.82.Final]']

    def blocking(self, lines):
        return [row for row in n.diagnostics('\n'.join(lines)) if row['blocking']]

    def test_exact_probes_retain_record_and_continuation_provenance(self):
        lines = [self.jarjar()] + self.stack() + self.stack(1) + ['']
        proof = n.native_probe_lines(lines)
        self.assertEqual([1, 3, 6], list(proof))
        self.assertEqual(lines[1], proof[3]['parent_record'])
        self.assertEqual(2, proof[3]['parent_line'])
        self.assertEqual([], self.blocking(lines))

    def test_changed_optional_resource_provenance_still_blocks(self):
        original = self.jarjar()
        for before, after in [('main/DEBUG', 'other/DEBUG'), ('main/DEBUG', 'main/INFO'),
                              ('main/DEBUG', 'main/ERROR'), ('main/DEBUG', 'main/FATAL'),
                              ('AbstractJarFileDependencyLocator/', 'Other/'),
                              ('metadata.json', 'required.json'), ('18Oct2026', '99Oct2026')]:
            with self.subTest(after=after):
                line = original.replace(before, after)
                self.assertEqual({}, n.native_probe_lines([line]))
                self.assertTrue(self.blocking([line]))
        for signal in ['AssertionError: invariant', 'OutOfMemoryError: heap', 'Failed to parse required recipe']:
            line = original.replace('from ,', 'from nativeFixture ' + signal + ',')
            self.assertEqual({}, n.native_probe_lines([line]))
            self.assertTrue(self.blocking([line]))
        self.assertTrue(self.blocking([original + ' result=FAIL']))
        self.assertTrue(self.blocking([original, 'java.lang.IllegalStateException: required resource failure']))

    def test_netty_context_cannot_hide_unexpected_exceptions_or_required_failures(self):
        for index in (0, 1):
            good = self.stack(index)
            cases = [good[1:], good[:2], [good[0], good[1], '\tat other.Class.run(Other.java:1)'],
                     [good[0].replace('main/DEBUG', 'Server thread/DEBUG'), *good[1:]],
                     [good[0].replace('main/DEBUG', 'main/ERROR'), *good[1:]],
                     [good[0].replace('main/DEBUG', 'main/FATAL'), *good[1:]],
                     [good[0].replace('PlatformDependent0/', 'other/'), *good[1:]],
                     [good[0], 'java.lang.IllegalStateException: unexpected', good[2]],
                     good + ['Caused by: java.lang.IllegalStateException: required load failed'],
                     good + ['Suppressed: java.lang.RuntimeException: required parse failed'],
                     good + ['not a stack frame'],
                     [good[0], self.record('different record', 'other/'), *good[1:]]]
            for lines in cases:
                with self.subTest(lines=lines):
                    self.assertEqual({}, n.native_probe_lines(lines))
                    self.assertTrue(self.blocking(lines))
        for message in ['Failed to load required data', 'Failed to parse recipe', 'AssertionError: broken',
                        'java.lang.IllegalStateException: uncaught', 'result=FAIL']:
            self.assertTrue(self.blocking([self.record(message)]))


if __name__ == '__main__':
    unittest.main()
