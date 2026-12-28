#!/usr/bin/env python3
"""Resolve authored execution identities; reject missing/renamed native methods."""
import argparse
import json
import re
from pathlib import Path
from check_completeness import ROOT,inspect_scenarios

def scenario(identifier,root=ROOT):
    rows,gaps=inspect_scenarios(json.loads((root/'harness/scenarios.json').read_text()),root)
    if identifier not in rows: raise ValueError('Unknown authored scenario '+identifier)
    row=rows[identifier]
    affected=[gap for gap in gaps if gap.startswith(identifier+': ')]
    if row.get('retired',False) or not row['implemented'] or not row['tests'] or not row['bindings'] or affected:
        raise ValueError('Scenario is not executable '+identifier + (': ' + '; '.join(affected) if affected else ''))
    native=set()
    has_native_binding=False
    for name in row['bindings']:
        path=root/name
        if path.name.endswith('GameTests.java'):
            has_native_binding=True
            methods=re.findall(r'@GameTest\([^)]*\)\s*public\s+static\s+void\s+(\w+)\s*\(',path.read_text())
            native.update((path.stem+'.'+method).lower() for method in methods)
    if has_native_binding and native!=set(row['tests']): raise ValueError('Native GameTest identities differ from authored scenario '+identifier)
    return row

if __name__=='__main__':
    parser=argparse.ArgumentParser(); parser.add_argument('scenario'); parser.add_argument('--count',action='store_true'); args=parser.parse_args()
    row=scenario(args.scenario)
    print(row['expected_tests'] if args.count else json.dumps(row,sort_keys=True))
