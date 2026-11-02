#!/usr/bin/env python3
import json
import unittest
from pathlib import Path
from unittest.mock import patch
from verify_generation_corpus import validate
from scenario_contract import scenario as active_scenario

# Historical parser regressions only: the real scenario resolver rejects this
# retired corpus. Never use this synthetic bypass in execution/acceptance tooling.
def scenario(identifier):
    rows=json.loads((Path(__file__).resolve().parents[1]/'harness/scenarios.json').read_text())['scenarios']
    return next(row for row in rows if row['id']==identifier)

class RetiredCorpusContracts(unittest.TestCase):
    def test_legacy_corpus_cannot_be_admitted(self):
        with self.assertRaises(ValueError): active_scenario('generation.native')
        with self.assertRaises(ValueError): active_scenario('generation.corpus')

class CorpusContracts(unittest.TestCase):
    def setUp(self):
        mocked=patch('verify_generation_corpus.scenario', side_effect=scenario)
        mocked.start()
        self.addCleanup(mocked.stop)

    def fixture(self):
        count=scenario('generation.native')['expected_tests']
        return ('Prototype source input SHA-256: '+'a'*64+'\n'
                'ABYSSAL_COMPOSED_FULL seed=0 styles=2 chunks=338 authored_cells=899100 native_structural_cells=581142 settled_ticks=1200 settled_native_checks=153600 settled_styles=2\n'
                +''.join(f'ABYSSAL_NATIVE_TEST id={identity} result=PASS required=true\n' for identity in scenario('generation.native')['tests'])
                +f'All {count} required tests passed :)\nBUILD SUCCESSFUL\n')

    def test_complete(self):
        self.assertEqual(validate(self.fixture(),0)['native_structural_cells'],581142)

    def test_wrong_seed(self):
        with self.assertRaises(ValueError): validate(self.fixture(),1)

    def test_missing_duplicate_stale_observations(self):
        text=self.fixture()
        for candidate in (text.replace('ABYSSAL_COMPOSED_FULL','NOT_COMPLETE'),text+text,text.replace('BUILD SUCCESSFUL','BUILD FAILED'),text+'FAIL: authored inputs changed',text.replace('ABYSSAL_NATIVE_TEST','NOT_A_WITNESS'),text.replace('result=PASS','result=FAIL')):
            with self.subTest(candidate=candidate), self.assertRaises(ValueError): validate(candidate,0)

    def test_scope_and_settling(self):
        for old,new in [('styles=2','styles=1'),('settled_ticks=1200','settled_ticks=1199'),('native_structural_cells=581142','native_structural_cells=1'),('authored_cells=899100','authored_cells=1'),('settled_native_checks=153600','settled_native_checks=1199'),('settled_styles=2','settled_styles=1'),(' settled_native_checks=153600 settled_styles=2','')]:
            with self.subTest(old=old), self.assertRaises(ValueError): validate(self.fixture().replace(old,new),0)

    def test_native_summary_required(self):
        count=scenario('generation.native')['expected_tests']
        for candidate in (self.fixture().replace('required tests passed','unrelated tests passed'),self.fixture().replace(f'All {count}','All 0'),self.fixture()+f'All {count} required tests passed :)\n'):
            with self.subTest(candidate=candidate), self.assertRaises(ValueError): validate(candidate,0)

if __name__=='__main__': unittest.main()
