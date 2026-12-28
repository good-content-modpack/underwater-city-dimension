#!/usr/bin/env python3
"""Classifier/parser contracts only; no claim of native gameplay acceptance."""
import unittest
from unittest.mock import patch
import verify_client_review as review
from client_diagnostics import MESSAGES, asset_classifications
from verify_client_review import findings
from review_client import deadline_exceeded


def records(messages, thread='Render thread'):
    return '\n'.join(f'[01:02:03] [{thread}/{severity}] [{logger}]: {message}' for severity,logger,message in messages)


def captures():
    lines=['ABYSSAL_REVIEW_NETWORK prefer_ipv6=false']
    for i in range(16):
        lines.append(f'ABYSSAL_REVIEW_PREPARED scene={i} explicit_full_chunks=9 max_in_flight=2')
        lines.append(f'ABYSSAL_REVIEW_CAPTURED scene={i} file=/fixture/{i}.png dimension=underwater_city:abyssal position=(1.0, 2.0, 3.0)')
    lines.append('ABYSSAL_REVIEW_COMPLETE captures=16; human visual/gameplay acceptance remains pending')
    lines.append('ABYSSAL_REVIEW_TICKETS_RELEASED centers=6')
    return '\n'.join(lines)


class ClientReviewContracts(unittest.TestCase):
    def test_cache_wait_has_separate_budget(self):
        self.assertFalse(deadline_exceeded(900,0,None,600))
        self.assertTrue(deadline_exceeded(1200,0,None,600))
        self.assertFalse(deadline_exceeded(1000,0,950,600))
        self.assertTrue(deadline_exceeded(1550,0,950,600))

    def test_complete_order_required(self):
        self.assertEqual([],findings(captures()))
        self.assertTrue(findings(captures().replace('scene=7 ','scene=6 ')))
        for old,new in (('max_in_flight=2','max_in_flight=20'),('centers=6','centers=60')):
            self.assertTrue(findings(captures().replace(old,new,1)))
        lines=captures().splitlines()
        lines[1],lines[2]=lines[2],lines[1]
        self.assertTrue(findings('\n'.join(lines)))
        self.assertTrue(findings(captures()+'\nABYSSAL_REVIEW_TICKETS_RELEASED centers=60'))

    def test_unknown_diagnostic_blocks(self):
        self.assertTrue(findings(captures()+'\n[01:02:03] [Render thread/ERROR] [native/]: unexpected'))

    def test_unknown_and_repeated_warns_keep_complete_native_witnesses_required(self):
        warning = '\n[01:02:03] [Render thread/WARN] [native/]: unknown'
        self.assertEqual([], findings(captures() + warning * 20))
        self.assertTrue(findings(captures() + warning.replace('unknown', 'Failed to load chunk')))
        self.assertTrue(findings(captures().replace('scene=7 ', 'scene=6 ') + warning))
        for item in MESSAGES:
            changed = [('ERROR', item[1], item[2])]
            text = records(changed)
            self.assertEqual({}, asset_classifications(text, True))
            self.assertTrue(findings(captures() + '\n' + text, {len(captures().splitlines())+1: 'claimed benign'}))

    def test_console_warning_count_non_gating_and_errors_still_block(self):
        identity = 'Prototype source input SHA-256: ' + 'a' * 64 + '\n'
        warning = '2026-10-17 12:00:00,000 main WARN unknown console diagnostic\n[ALSOFT] (WW) optional device\n'
        for severity in ('WARN', 'ERROR'):
            console = identity + warning.replace(' WARN ', f' {severity} ') * 20
            def read(path, *args, **kwargs):
                return captures() if path.name == 'latest.log' else console if path.name == 'review-client.log' else identity
            with patch('pathlib.Path.read_text', read), patch.object(review, 'classifications', return_value={}), patch('builtins.print'):
                if severity == 'ERROR':
                    with self.assertRaises(RuntimeError): review.verify()
                else:
                    review.verify()

    def test_verified_exact_startup_assets(self):
        self.assertEqual(3,len(asset_classifications(records(MESSAGES),True)))
        self.assertEqual({},asset_classifications(records(MESSAGES),False))

    def test_partial_sound_group_rejected(self):
        self.assertEqual({},asset_classifications(records(MESSAGES[:1]),True))

    def test_repeated_shader_rejected(self):
        self.assertEqual({},asset_classifications(records([MESSAGES[2],MESSAGES[2]]),True))

    def test_wrong_thread_and_runtime_rejected(self):
        self.assertEqual({},asset_classifications(records(MESSAGES,'main'),True))
        self.assertEqual({},asset_classifications('Starting integrated minecraft server\n'+records(MESSAGES),True))

    def test_changed_payload_rejected(self):
        severity,logger,message=MESSAGES[2]
        self.assertEqual({},asset_classifications(records([(severity,logger,message+' additional failure')]),True))


if __name__=='__main__':
    unittest.main()
