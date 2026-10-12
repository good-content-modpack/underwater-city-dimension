#!/usr/bin/env python3
import unittest
from verify_generation_corpus import validate
from scenario_contract import scenario

class CorpusContracts(unittest.TestCase):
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
