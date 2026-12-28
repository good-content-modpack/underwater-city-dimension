#!/usr/bin/env python3
import copy
import json
from pathlib import Path
import tempfile
import unittest
from scenario_contract import scenario
from check_completeness import inspect,inspect_scenarios,REQUIRED_IDS,GATES,HUMAN_ID

class ScenarioResolutionContracts(unittest.TestCase):
    def test_missing_binding_and_last_native_annotation_refuse_execution(self):
        with tempfile.TemporaryDirectory(dir=Path.home() / '.tmp') as directory:
            root = Path(directory)
            (root / 'harness').mkdir()
            binding = root / 'NativeGameTests.java'
            binding.write_text('@GameTest(template="empty") public static void proof() {}')
            row = dict(id='native', gate=1, kind='native', profile='structural', implemented=True,
                       bindings=[binding.name], tests=['nativegametests.proof'], expected_tests=1)
            scenarios = root / 'harness/scenarios.json'
            scenarios.write_text(json.dumps(dict(schema=1, scenarios=[row, dict(row, id='unrelated', bindings=['missing'])])))
            self.assertEqual(row, scenario('native', root))
            binding.write_text('public static void proof() {}')
            with self.assertRaisesRegex(ValueError, 'identities differ'):
                scenario('native', root)
            binding.unlink()
            with self.assertRaisesRegex(ValueError, 'missing scenario binding'):
                scenario('native', root)
            row['bindings'] = []
            scenarios.write_text(json.dumps(dict(schema=1, scenarios=[row])))
            with self.assertRaisesRegex(ValueError, 'not implemented'):
                scenario('native', root)


ROOT=Path(__file__).resolve().parents[1]
BOUND='scripts/check_completeness.py'

def contract():
    rows=[]
    for identifier in REQUIRED_IDS:
        human=identifier==HUMAN_ID
        rows.append({'id':identifier,'gate':GATES[identifier.split('.')[0]],'implementation':[BOUND],'tests':[BOUND],
            'profiles':['structural'],'verification_kinds':['human_acceptance' if human else 'native'],
            'scenarios':['human' if human else 'native'],'blocking_review_ready':not human,'blocking_human_acceptance':human})
    return {'schema':2,'requirements':rows}

def scenarios():
    return {'schema':1,'scenarios':[{'id':kind,'gate':1,'kind':'human_acceptance' if kind=='human' else 'native','profile':'structural',
        'implemented':True,'bindings':[BOUND],'expected_tests':1,'tests':['explicitTest']} for kind in ('native','human')]}

class CompletenessContracts(unittest.TestCase):
    def test_bindings_do_not_claim_runtime_acceptance(self):
        refs,gaps=inspect_scenarios(scenarios(),ROOT)
        self.assertEqual([],gaps); self.assertEqual([],inspect(contract(),ROOT,scenarios=refs))
    def test_missing_gameplay_cannot_be_hidden_by_generation(self):
        doc=contract(); row=next(r for r in doc['requirements'] if r['gate']==3); row['implementation']=[]
        self.assertEqual([],inspect(doc,ROOT,1)); self.assertIn(row['id']+': missing implementation',inspect(doc,ROOT))
    def test_missing_tests_and_nonexistent_files_block(self):
        doc=contract(); doc['requirements'][1]['tests']=[]; doc['requirements'][2]['implementation']=['src/DOES_NOT_EXIST.java']
        self.assertEqual(2,len(inspect(doc,ROOT)))
    def test_original_and_extended_scope_cannot_be_omitted(self):
        for index in (0,len(REQUIRED_IDS)-1):
            doc=contract(); doc['requirements'].pop(index)
            with self.assertRaises(ValueError): inspect(doc,ROOT)
    def test_duplicate_bad_gate_escape_and_schema_rejected(self):
        for mutation in ('duplicate','gate','escape','schema','bool_gate','profile','kind'):
            doc=contract(); row=doc['requirements'][0]
            if mutation=='duplicate': doc['requirements'][1]['id']=row['id']
            elif mutation=='gate': doc['requirements'].pop()
            elif mutation=='escape': row['implementation']=['../other_repo/source.java']
            elif mutation=='schema': doc['schema']=1
            elif mutation=='profile': row['profiles']=['unsupported']
            elif mutation=='kind': row['verification_kinds']=['camera_is_human']
            else: row['gate']=True
            with self.subTest(mutation=mutation),self.assertRaises(ValueError): inspect(doc,ROOT)
    def test_no_early_human_gate_or_machine_waiver(self):
        for identifier in (REQUIRED_IDS[0],HUMAN_ID):
            doc=contract(); row=next(row for row in doc['requirements'] if row['id']==identifier)
            row['blocking_review_ready']=not row['blocking_review_ready']
            with self.assertRaises(ValueError): inspect(doc,ROOT)
    def test_scenario_counts_identities_and_status_fail_closed(self):
        for mutation in ('count','duplicate','zero','status','path','ref'):
            doc=scenarios(); row=doc['scenarios'][0]
            if mutation=='count': row['expected_tests']=13
            elif mutation=='duplicate': row['tests']=['explicitTest']*2; row['expected_tests']=2
            elif mutation=='zero': row['tests']=[]; row['expected_tests']=0
            elif mutation=='status': row['implemented']=False
            elif mutation=='path': row['bindings']=['../outside.java']
            else: row['profile']='visual'
            if mutation in ('zero','status'):
                self.assertTrue(inspect_scenarios(doc,ROOT)[1])
            else:
                with self.subTest(mutation=mutation),self.assertRaises(ValueError):
                    refs,_=inspect_scenarios(doc,ROOT); inspect(contract(),ROOT,scenarios=refs)
    def test_retired_unreferenced_gaps_are_omitted_but_approved_corpus_stays_blocking(self):
        doc=json.loads((ROOT/'harness/requirements.json').read_text())
        scenarios_doc=json.loads((ROOT/'harness/scenarios.json').read_text())
        for row in scenarios_doc['scenarios']:
            if row['id'] in ('generation.restart','generation.corpus'):
                row['bindings']=['missing-retired-binding']
        referenced={name for row in doc['requirements'] for name in row['scenarios']}
        self.assertNotIn('generation.restart',referenced)
        self.assertIn('generation.corpus',referenced)
        _,gaps=inspect_scenarios(scenarios_doc,ROOT,1,referenced)
        self.assertFalse(any(gap.startswith('generation.restart:') for gap in gaps))
        self.assertIn('generation.corpus: scenario not implemented',gaps)
        self.assertIn('generation.corpus: missing scenario binding missing-retired-binding',gaps)
    def test_actual_contract_preserves_scope_and_reports_unimplemented_scenarios(self):
        refs,gaps=inspect_scenarios(json.loads((ROOT/'harness/scenarios.json').read_text()),ROOT)
        doc=json.loads((ROOT/'harness/requirements.json').read_text())
        inspect(doc,ROOT,scenarios=refs)
        self.assertEqual(set(REQUIRED_IDS),{row['id'] for row in doc['requirements']})
        # This tests declaration shape, not any historical/native result.
        self.assertIsInstance(gaps,list)

if __name__=='__main__': unittest.main()
