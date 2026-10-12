#!/usr/bin/env python3
"""Resolve authored execution identities; reject missing/renamed native methods."""
import argparse
import json
import re
from pathlib import Path
from check_completeness import ROOT,inspect_scenarios

def scenario(identifier,root=ROOT):
    rows,_=inspect_scenarios(json.loads((root/'harness/scenarios.json').read_text()),root)
    if identifier not in rows: raise ValueError('Unknown authored scenario '+identifier)
    row=rows[identifier]
    if not row['implemented'] or not row['tests']: raise ValueError('Scenario is not executable '+identifier)
    native=set()
    for name in row['bindings']:
        path=root/name
        if path.name.endswith('GameTests.java'):
            methods=re.findall(r'@GameTest\([^)]*\)\s*public\s+static\s+void\s+(\w+)\s*\(',path.read_text())
            native.update((path.stem+'.'+method).lower() for method in methods)
    if native and native!=set(row['tests']): raise ValueError('Native GameTest identities differ from authored scenario '+identifier)
    return row

if __name__=='__main__':
    parser=argparse.ArgumentParser(); parser.add_argument('scenario'); parser.add_argument('--count',action='store_true'); args=parser.parse_args()
    row=scenario(args.scenario)
    print(row['expected_tests'] if args.count else json.dumps(row,sort_keys=True))
