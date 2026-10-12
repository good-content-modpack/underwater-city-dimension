#!/usr/bin/env python3
"""Strict native capture correctness; separate from visual/manual/gameplay verdicts."""
import re
from client_diagnostics import BASE, classifications
from verify_runtime_log import SEVERE, startup_timing


def findings(text, classified=None):
    issues=[]
    if text.count('ABYSSAL_REVIEW_NETWORK prefer_ipv6=false')!=1: issues.append('Missing/duplicate native Boolean network preference observation')
    prepared=re.findall(r'ABYSSAL_REVIEW_PREPARED scene=(\d+) explicit_full_chunks=9 max_in_flight=2',text)
    if prepared!=[str(i) for i in range(16)]: issues.append('Expected sixteen bounded native preparations')
    if text.count('ABYSSAL_REVIEW_TICKETS_RELEASED centers=6')!=1: issues.append('Missing/duplicate owned native ticket release')
    scenes=re.findall(r'ABYSSAL_REVIEW_CAPTURED scene=(\d+) file=.+? dimension=better_abyssal_city:abyssal position=\([^)]+\)',text)
    if scenes!=[str(i) for i in range(16)]: issues.append('Expected exactly sixteen ordered native scene observations')
    if text.count('ABYSSAL_REVIEW_COMPLETE captures=16; human visual/gameplay acceptance remains pending')!=1:
        issues.append('Missing/duplicate native capture completion')
    for index,line in enumerate(text.splitlines(),1):
        if SEVERE.search(line) and startup_timing(line) is None and index not in (classified or {}):
            issues.append(f'Unclassified native client diagnostic at line {index}: {line}')
    return issues


def verify():
    path=BASE / 'runtime/structural/logs/latest.log'
    text=path.read_text(); accepted=classifications(text)
    issues=findings(text,accepted)
    console=(BASE / 'review-client.log').read_text()
    for line in console.splitlines():
        if '[ALSOFT]' in line and ('(EE)' in line or '(WW)' in line):
            issues.append('Unclassified audio backend diagnostic: '+line)
        if re.match(r'^\d{4}-\d{2}-\d{2} .+\b(?:WARN|ERROR|FATAL)\b',line):
            issues.append('Unclassified console bootstrap diagnostic: '+line)
    identities=[]
    for name in ('review-seed.log','review-client.log'):
        values=re.findall(r'^Prototype source input SHA-256: ([a-f0-9]{64})$',(BASE / name).read_text(),re.MULTILINE)
        if len(values)!=1: issues.append('Missing/ambiguous candidate source identity: '+name)
        else: identities.append(values[0])
    if len(identities)==2 and identities[0]!=identities[1]: issues.append('Candidate changed between seeding and client JVMs')
    for index,category in sorted(accepted.items()): print(f'Classified startup diagnostic at line {index}: {category}')
    for line in text.splitlines():
        timing=startup_timing(line)
        if timing is not None: print(f'Startup performance diagnostic (not gameplay acceptance): {timing}')
    if issues:
        raise RuntimeError('\n'.join(issues))
    print('PASS strict native client capture correctness; visual/gameplay/performance verdicts remain separate')


if __name__=='__main__':
    verify()
