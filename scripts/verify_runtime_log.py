#!/usr/bin/env python3
"""Fail closed: fixture assertion success is not strict native acceptance."""
import argparse
from pathlib import Path
import math
import re

SEVERE = re.compile(r'\[[^\]\n]+/(?:WARN|ERROR|FATAL)\]')
STARTUP_TIMING = re.compile(
    r"^\[(?:\d{2}:\d{2}:\d{2}|\d{2}[A-Z][a-z]{2}\d{4} \d{2}:\d{2}:\d{2}\.\d{3})\] "
    r"\[(main|Render thread)/WARN\] \[net\.minecraftforge\.fml\.DeferredWorkQueue/?\]: "
    r"Mod '([a-z][a-z0-9_]*)' took ([0-9]+(?:\.[0-9]+)?) (ms|s|min|h) to run a deferred task\.$"
)

def startup_timing(line):
    match = STARTUP_TIMING.fullmatch(line)
    if match is None:
        return None
    seconds = float(match[3]) * {'ms':0.001,'s':1,'min':60,'h':3600}[match[4]]
    return (match[2],seconds) if math.isfinite(seconds) and seconds > 0 else None

NATIVE_TEST = re.compile(r'ABYSSAL_NATIVE_TEST id=([a-z0-9_.:-]+) result=(PASS|FAIL) required=(true|false)')

def execution_findings(text, expected_ids):
    rows=NATIVE_TEST.findall(text)
    expected=[(identity,'PASS','true') for identity in expected_ids]
    if not expected_ids or len(set(expected_ids))!=len(expected_ids) or sorted(rows)!=sorted(expected):
        return ['Native execution witnesses differ from exact authored required identities: '+str(rows)]
    return []

def findings(text, expected_tests, classified=None, expected_ids=None):
    issues = []
    if expected_tests <= 0:
        issues.append('Expected test count must be positive')
    summaries = re.findall(r'All (\d+) required tests passed', text)
    if summaries != [str(expected_tests)]:
        issues.append(f'Expected one {expected_tests}-test passing summary; observed {summaries}')
    if expected_ids is not None:
        if len(expected_ids)!=expected_tests: issues.append('Authored identity/count mismatch')
        issues.extend(execution_findings(text,expected_ids))
    for line_number, line in enumerate(text.splitlines(), 1):
        if SEVERE.search(line) and startup_timing(line) is None and line_number not in (classified or {}):
            issues.append(f'Unclassified runtime diagnostic at line {line_number}: {line}')
    return issues

if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('log', type=Path)
    parser.add_argument('--expected-tests', type=int, required=True)
    parser.add_argument('--scenario', required=True)
    args = parser.parse_args()
    from scenario_contract import scenario
    expected_ids=scenario(args.scenario)['tests']
    from startup_diagnostics import classified_lines, verified_c2me
    text=args.log.read_text()
    classifications=classified_lines(text,verified_c2me())
    issues = findings(text, args.expected_tests, classifications, expected_ids)
    for line_number,category in sorted(classifications.items()):
        print(f'Classified bootstrap diagnostic at line {line_number}: {category}')
    for line in text.splitlines():
        timing = startup_timing(line)
        if timing is not None:
            print(f'Startup performance diagnostic (not gameplay acceptance): {timing[0]} {timing[1]} seconds')
    for issue in issues:
        print(issue)
    if issues:
        raise SystemExit(1)
    print('PASS strict native fixture log')
