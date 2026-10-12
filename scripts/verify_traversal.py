#!/usr/bin/env python3
"""Native movement observations, not an agent visual or final human verdict."""
import re
from client_diagnostics import BASE, classifications
from verify_runtime_log import SEVERE, startup_timing

EXPECT=re.compile(r'ABYSSAL_TRAVERSAL_EXPECT index=(\d+) id=([\w-]+) kind=(WALK|BOARD|RIDE|DISMOUNT) capture=(true|false)')
GOAL=re.compile(r'ABYSSAL_TRAVERSAL_GOAL index=(\d+) id=([\w-]+) kind=(WALK|BOARD|RIDE|DISMOUNT) position=\([^)]+\) mode=SURVIVAL fixture_tickets=0')
ENTRY=re.compile(r'ABYSSAL_TRAVERSAL_ENTRY seed=(-?\d+) goals=(\d+) fixture_tickets=0 initial_teleports=1 mode=SURVIVAL entry_method=vanilla_post_teleport')
WARMUP=re.compile(r'ABYSSAL_TRAVERSAL_WARMUP ticks=(\d+) seconds=(\d+) destination_preloaded=false')
COMPLETE=re.compile(r'ABYSSAL_TRAVERSAL_COMPLETE goals=(\d+) distance=([\d.]+) forward_ticks=(\d+) jumps=(\d+) fixture_tickets=0 initial_teleports=1 mode=SURVIVAL')


def findings(text, classified=None):
    issues=[]
    expected=EXPECT.findall(text); observed=GOAL.findall(text)
    entries=ENTRY.findall(text); completions=COMPLETE.findall(text)
    warmups=WARMUP.findall(text)
    if len(warmups)!=1 or int(warmups[0][0])<1200 or int(warmups[0][1])<60:
        issues.append('Missing/short/duplicate ordinary startup warmup without destination preparation')
    if text.count('ABYSSAL_TRAVERSAL_NETWORK prefer_ipv6=false')!=1:
        issues.append('Missing/duplicate native Boolean network observation')
    if text.count('ABYSSAL_TRAVERSAL_AUDIO music_volume=0.0 master_volume=1.0 backend=null device_acceptance=false')!=1:
        issues.append('Missing/duplicate scoped headless audio configuration observation')
    if len(entries)!=1 or len(completions)!=1:
        issues.append('Missing/duplicate native entry/completion')
    else:
        count=int(entries[0][1]); total,distance,forward,jumps=completions[0]
        if entries[0][0]!='7182' or count<250 or int(total)!=count or float(distance)<2000 or int(forward)<2000:
            issues.append('Incomplete native traversal workload')
        if len(expected)!=count or [row[0] for row in expected]!=list(map(str,range(count))):
            issues.append('Missing/duplicate/unordered authored route projection')
    if not expected or observed!=[row[:3] for row in expected] or len({row[1] for row in expected})!=len(expected):
        issues.append('Native server arrivals differ from complete authored route')
    captured=re.findall(r'ABYSSAL_TRAVERSAL_CAPTURE id=([\w-]+) position=\([^)]+\)',text)
    if captured!=[row[1] for row in expected if row[3]=='true']:
        issues.append('Native player-eye captures differ from required route scenes')
    ids={row[1] for row in expected}
    for city in (6,7):
        required={f'city-{city}-station',f'city-{city}-surface-hatch'}
        for band in range(3):
            required.add(f'city-{city}-band-{band}-intersection')
            for building in range(4):
                prefix=f'city-{city}-building-{band}-{building}'
                required.add(prefix+'-entrance')
                for floor in (0,1):
                    for room in ('left','right'): required.add(prefix+f'-floor-{floor}-{room}')
        if not required<=ids: issues.append('Required occupied city spaces absent: '+str(city))
    if [row[2] for row in expected if row[2]!='WALK']!=['BOARD','RIDE','DISMOUNT']:
        issues.append('Native boarding/journey/disembarking sequence absent or duplicated')
    if 'ABYSSAL_REVIEW_PREPARED' in text or 'ABYSSAL_REVIEW_CAPTURED' in text:
        issues.append('Ordinary traversal mixed with explicit spectator fixture preparation')
    for index,line in enumerate(text.splitlines(),1):
        if SEVERE.search(line) and startup_timing(line) is None and index not in (classified or {}):
            issues.append(f'Unclassified native traversal diagnostic at line {index}: {line}')
    return issues


def verify():
    text=(BASE/'runtime/structural/logs/latest.log').read_text()
    accepted=classifications(text)
    issues=findings(text,accepted)
    console=(BASE/'traversal-client.log').read_text()
    for line in console.splitlines():
        if '[ALSOFT]' in line and ('(EE)' in line or '(WW)' in line): issues.append('Unclassified audio diagnostic: '+line)
        if re.match(r'^\d{4}-\d{2}-\d{2} .+\b(?:WARN|ERROR|FATAL)\b',line): issues.append('Unclassified console bootstrap diagnostic: '+line)
    identities=[]
    for name in ('traversal-seed.log','traversal-client.log'):
        values=re.findall(r'^Prototype source input SHA-256: ([a-f0-9]{64})$',(BASE/name).read_text(),re.MULTILINE)
        if len(values)!=1: issues.append('Missing/ambiguous source identity: '+name)
        else: identities.append(values[0])
    if len(identities)==2 and identities[0]!=identities[1]: issues.append('Candidate changed between empty fixture and movement JVMs')
    seed_log=(BASE/'traversal-seed.log').read_text()
    if seed_log.count('ABYSSAL_TRAVERSAL_EMPTY_WORLD seed=7182 forced_chunks=0 loaded_chunks=0')!=1:
        issues.append('Fresh empty Abyssal world not observed natively')
    if issues: raise RuntimeError('\n'.join(issues))
    print('PASS native Survival traversal and player-eye capture correctness; visual/performance/human verdicts separate')

if __name__=='__main__': verify()
