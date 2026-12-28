#!/usr/bin/env python3
"""Authored scope closure only. No file binding or declared scenario is a pass."""
import argparse
import json
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
ORIGINAL_IDS='''generation.layered_cities generation.immutable_chunk_local_plans generation.c2me_native_determinism generation.rbp_modules_all_orientations generation.damage_outcomes generation.partial_loading_and_seams generation.saved_edits_no_regeneration generation.two_city_rail_journey hydraulics.distinct_water_like_fluid_and_bucket hydraulics.pressure_32768_cap_and_unknown_boundaries hydraulics.fair_bounded_flooding_and_impulses hydraulics.no_competing_native_flow hydraulics.bulkhead_invalidation hydraulics.pump_verified_isolation_mass_accounting hydraulics.buffer_forge_extraction_save_reload hydraulics.atmosphere_and_placeholder_art actors.loaded_only_persistent_pairs actors.real_finite_harvest_carry_deposit actors.local_navigation_and_roles actors.warden_bounded_permission_checked_destruction actors.dead_vs_unavailable_bond_response actors.inventory_nest_bond_save_reload integrated.two_real_clients_unchanged_artifact integrated.breach_repair_reclaim_travel integrated.concurrent_save_restart integrated.performance_profiles_and_budgets integrated.shader_dh_visual_profile integrated.manual_architecture_and_gameplay integrated.strict_logs_and_producer_cleanup'''.split()
REQUIRED_IDS=ORIGINAL_IDS+'''generation.native_player_traversal generation.composed_city_full_stability generation.agent_visual_readiness integrated.complete_player_loop integrated.packaged_payload_verification'''.split()
GATES={'generation':1,'hydraulics':2,'actors':3,'integrated':4}
KINDS={'source','native','performance','agent_assessment','human_acceptance'}
PROFILES={'core','structural','visual','distributable'}
HUMAN_ID='integrated.manual_architecture_and_gameplay'


def safe_file(root,name):
    if not isinstance(name,str) or not name:
        raise ValueError('Bindings must be nonempty path strings')
    path=Path(name)
    if path.is_absolute() or '..' in path.parts or not (root/path).resolve().is_relative_to(root.resolve()):
        raise ValueError('Binding escapes owning repository')
    return (root/path).is_file()


def inspect_scenarios(document,root,through_gate=4,referenced=None):
    if document.get('schema')!=1 or not isinstance(document.get('scenarios'),list):
        raise ValueError('Invalid scenario contract')
    seen=set(); gaps=[]
    for row in document['scenarios']:
        identifier=row.get('id'); gate=row.get('gate')
        if not isinstance(identifier,str) or not identifier or identifier in seen or type(gate)!=int or gate not in range(1,5):
            raise ValueError('Invalid/duplicate scenario')
        seen.add(identifier)
        if row.get('profile') not in PROFILES or row.get('kind') not in KINDS:
            raise ValueError('Invalid scenario profile/kind')
        if type(row.get('implemented'))!=bool or not isinstance(row.get('bindings'),list):
            raise ValueError('Scenario implementation status/bindings required')
        retired=row.get('retired',False)
        if type(retired)!=bool: raise ValueError('Invalid scenario retirement state')
        in_scope=gate<=through_gate and not (retired and referenced is not None and identifier not in referenced)
        for path in row['bindings']:
            exists=safe_file(root,path)
            if in_scope and not exists: gaps.append(identifier+': missing scenario binding '+path)
        tests=row.get('tests')
        if not isinstance(tests,list) or any(not isinstance(test,str) or not test for test in tests) or len(tests)!=len(set(tests)):
            raise ValueError('Exact unique scenario test identities required')
        if type(row.get('expected_tests'))!=int or row['expected_tests']!=len(tests):
            raise ValueError('Scenario count does not match authored identities')
        if in_scope and row['kind']!='human_acceptance':
            if retired or not row['implemented'] or not row['bindings'] or not tests:
                gaps.append(identifier+': scenario not implemented')
    return {row['id']:row for row in document['scenarios']},gaps


def inspect(document,root,through_gate=4,scenarios=None):
    if document.get('schema')!=2 or through_gate not in range(1,5):
        raise ValueError('Invalid completeness schema or gate')
    rows=document.get('requirements')
    if not isinstance(rows,list) or not rows: raise ValueError('Requirements must be a nonempty list')
    seen=set(); gates=set(); gaps=[]
    for row in rows:
        identifier=row.get('id'); gate=row.get('gate')
        if not isinstance(identifier,str) or identifier in seen or identifier not in REQUIRED_IDS or type(gate)!=int or gate!=GATES[identifier.split('.')[0]]:
            raise ValueError('Requirement moved, omitted, duplicated or outside approved scope')
        seen.add(identifier); gates.add(gate)
        kinds=row.get('verification_kinds'); profiles=row.get('profiles'); refs=row.get('scenarios')
        for values,allowed,label in [(kinds,KINDS,'verification kinds'),(profiles,PROFILES,'profiles')]:
            if not isinstance(values,list) or not values or len(values)!=len(set(values)) or any(value not in allowed for value in values):
                raise ValueError('Explicit valid '+label+' required')
        if type(row.get('blocking_review_ready'))!=bool or type(row.get('blocking_human_acceptance'))!=bool:
            raise ValueError('Explicit stopping status required')
        human=identifier==HUMAN_ID
        if row['blocking_review_ready']==human or row['blocking_human_acceptance']!=human or ('human_acceptance' in kinds)!=human:
            raise ValueError('Human acceptance must remain separate; machine criteria cannot be waived')
        if not isinstance(refs,list) or not refs or len(refs)!=len(set(refs)) or any(not isinstance(ref,str) for ref in refs):
            raise ValueError('Explicit scenario references required')
        if scenarios is not None:
            for ref in refs:
                scenario=scenarios.get(ref)
                if scenario is None or scenario['gate']>gate or scenario['kind'] not in kinds or scenario['profile'] not in profiles:
                    raise ValueError('Unknown/incompatible scenario reference')
        for kind in ('implementation','tests'):
            paths=row.get(kind)
            if not isinstance(paths,list): raise ValueError('Bindings must be explicit path lists')
            for name in paths:
                exists=safe_file(root,name)
                if gate<=through_gate and not exists: gaps.append(f'{identifier}: missing {kind} binding {name}')
            if gate<=through_gate and not paths: gaps.append(f'{identifier}: missing {kind}')
    if seen!=set(REQUIRED_IDS) or gates!={1,2,3,4}: raise ValueError('Complete approved scope must remain declared')
    return gaps


if __name__=='__main__':
    parser=argparse.ArgumentParser(); parser.add_argument('--through-gate',type=int,default=4); args=parser.parse_args()
    requirements=json.loads((ROOT/'harness/requirements.json').read_text())
    inspect(requirements,ROOT,args.through_gate)  # Validate exact IDs and reference shapes before extracting the scope.
    referenced={name for row in requirements['requirements'] for name in row['scenarios']}
    scenarios,scenario_gaps=inspect_scenarios(json.loads((ROOT/'harness/scenarios.json').read_text()),ROOT,args.through_gate,referenced)
    gaps=inspect(requirements,ROOT,args.through_gate,scenarios)+scenario_gaps
    for gap in gaps: print(gap)
    print('Source scope closure: '+('INCOMPLETE' if gaps else 'bindings present; execution/readiness/approval NOT inferred'))
    raise SystemExit(1 if gaps else 0)
