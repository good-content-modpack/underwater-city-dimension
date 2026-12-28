#!/usr/bin/env python3
"""Strict native capture correctness; separate from visual/manual/gameplay verdicts."""
import re
import json
from client_diagnostics import BASE, classifications
from verify_runtime_log import diagnostics, native_messages, startup_timing


def findings(text, classified=None):
    issues=[]
    tracked = ('NETWORK', 'PREPARED', 'CAPTURED', 'COMPLETE', 'TICKETS_RELEASED')
    markers = ['ABYSSAL_REVIEW_' + kind for kind in tracked]
    observed = [message for message in native_messages(text)
                if any(message == marker or message.startswith(marker + ' ') for marker in markers)]
    expected = [re.escape('ABYSSAL_REVIEW_NETWORK prefer_ipv6=false')]
    for scene in range(16):
        expected.append(re.escape(f'ABYSSAL_REVIEW_PREPARED scene={scene} explicit_full_chunks=9 max_in_flight=2'))
        expected.append(rf'ABYSSAL_REVIEW_CAPTURED scene={scene} file=.+? dimension=underwater_city:abyssal position=\([^)]+\)')
    expected += [re.escape('ABYSSAL_REVIEW_COMPLETE captures=16; human visual/gameplay acceptance remains pending'),
                 re.escape('ABYSSAL_REVIEW_TICKETS_RELEASED centers=6')]
    if len(observed) != len(expected) or any(not re.fullmatch(pattern, message) for pattern, message in zip(expected, observed)):
        issues.append('Native network/preparation/capture/completion/ticket-release observations differ from the exact order or scope')
    for item in diagnostics(text, classified):
        if item['blocking']:
            issues.append(f'Blocking native client diagnostic at line {item["line"]}: {item["record"]}')
    return issues


def verify():
    path=BASE / 'client/structural/logs/latest.log'
    text=path.read_text(); accepted=classifications(text)
    issues=findings(text,accepted)
    console=(BASE / 'review-client.log').read_text()
    for item in diagnostics(text, accepted):
        print(json.dumps(dict(item, source='native_log')))
    for item in diagnostics(console):
        print(json.dumps(dict(item, source='console')))
        if item['blocking']: issues.append('Blocking console diagnostic: '+item['record'])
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
