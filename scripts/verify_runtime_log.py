#!/usr/bin/env python3
"""Fail closed: fixture assertion success is not strict native acceptance."""
import argparse
import datetime
import json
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

RECORD = re.compile(r'^\[([^\]]+)\] \[([^\]]+)/(TRACE|DEBUG|INFO|WARN|ERROR|FATAL)\] \[([^\]]+)\]: (.*)$')
FAILED_OPERATION = re.compile(
    r'(?:(?:Failed|Unable) to|Could not|Couldn\x27t) (?:load|save|decode|parse|start|execute|apply|create|read|write|reload)\b|'
    r'Error loading (?:recipe|tag|registry|datapack)\b|'
    r'^\s*(?:Caused by:\s*|Suppressed:\s*|Exception in thread "[^"]+" )?(?:[\w$]+\.)*\w*(?:Exception|Error)(?::|$)|'
    r'Exception in server tick loop|Encountered an unexpected exception|Tried to load a DUMMY|'
    r'Unexpected registry error|\b(?:AssertionError|OutOfMemoryError|MixinApplyError|InjectionError)\b|'
    r'\brequired tests? failed\b|result=FAIL\b', re.IGNORECASE)


# Same inspected Forge 47.4.13 optional FileNotFound catch and Minecraft 1.20.1
# Netty 4.1.82 caught-capability fallback as the Fonts native-input contract.
# This is exact record/continuation attribution, never a blanket DEBUG waiver.
OPTIONAL_JARJAR = re.compile(r'Failed to load resource META-INF/jarjar/metadata\.json from [^,\r\n]*, it does not contain dependency information\.')
STACK_FRAME = re.compile(r'\s+at [\w.$/<>]+\([^()\r\n]*\)(?: ~\[[^\]\r\n]*\])?')
NETTY_PROBES = {
    'direct buffer constructor: unavailable': (
        'java.lang.UnsupportedOperationException: Reflective setAccessible(true) disabled',
        'io.netty.util.internal.ReflectionUtil.trySetAccessible'),
    'jdk.internal.misc.Unsafe.allocateUninitializedArray(int): unavailable': (
        'java.lang.IllegalAccessException: class io.netty.util.internal.PlatformDependent0$7 '
        '(in module io.netty.common) cannot access class jdk.internal.misc.Unsafe '
        '(in module java.base) because module java.base does not export jdk.internal.misc to module io.netty.common',
        'io.netty.util.internal.PlatformDependent0$7.run'),
}


def native_probe_lines(lines):
    groups, group, proven = [], [], {}
    for number, line in enumerate(lines, 1):
        if RECORD.fullmatch(line) and group:
            groups.append(group)
            group = []
        group.append((number, line))
    if group:
        groups.append(group)
    for group in groups:
        parent, record = group[0]
        match = RECORD.fullmatch(record)
        if not match:
            continue
        stamp, thread, level, logger, message = match.groups()
        try:
            datetime.datetime.strptime(stamp, '%d%b%Y %H:%M:%S.%f')
        except ValueError:
            continue
        if thread != 'main' or level != 'DEBUG':
            continue
        number, category = parent, None
        if (logger == 'net.minecraftforge.fml.loading.moddiscovery.AbstractJarFileDependencyLocator/'
                and OPTIONAL_JARJAR.fullmatch(message)
                and not FAILED_OPERATION.search(message.removeprefix('Failed to load resource '))):
            category = 'native-optional-jarjar-probe'
        probe = NETTY_PROBES.get(message) if logger == 'io.netty.util.internal.PlatformDependent0/' else None
        continuation = list(group[1:])
        while continuation and not continuation[-1][1].strip():
            continuation.pop()
        if probe and len(continuation) >= 2 and continuation[0][1] == probe[0]:
            frames = [text for _, text in continuation[1:]]
            if all(STACK_FRAME.fullmatch(text) for text in frames) and any(
                    re.match(r'\s+at ' + re.escape(probe[1]) + r'\(', text) for text in frames):
                number, category = continuation[0][0], 'native-netty-reflection-probe'
        if category:
            proven[number] = {'category': category, 'parent_line': parent, 'parent_record': record}
    return proven


def diagnostics(text, classified=None):
    """Every warning is retained; severity/count alone cannot make WARN blocking.

    Compatibility labels explain observations, never waive ERROR/FATAL or failed
    operations. Scoped workload budgets belong to their owning scenario gates.
    """
    rows = []
    lines = text.splitlines()
    probes = native_probe_lines(lines)
    for number, line in enumerate(lines, 1):
        match = RECORD.fullmatch(line)
        severity = match[3] if match else next((s for s in ('FATAL', 'ERROR', 'WARN') if re.search(r'\b' + s + r'\b', line)), None)
        if '[ALSOFT]' in line and severity not in ('ERROR', 'FATAL'):
            severity = 'ERROR' if '(EE)' in line else 'WARN' if '(WW)' in line else severity
        message = match[5] if match else line
        failure = number not in probes and bool(FAILED_OPERATION.search(message))
        if severity not in ('WARN', 'ERROR', 'FATAL') and not failure and "Can't keep up!" not in message and number not in probes:
            continue
        timing = startup_timing(line)
        # An externally supplied classification cannot relabel an ERROR as benign.
        category = (probes[number]['category'] if number in probes else 'failed_operation' if failure else 'error' if severity in ('ERROR', 'FATAL') else
                    (classified or {}).get(number, 'startup_performance' if timing else
                                           'performance' if "Can't keep up!" in message else 'unclassified'))
        rows.append({'line': number, 'record': line, 'severity': severity,
                     'thread': match[2] if match else None, 'logger': match[4] if match else None,
                     'native_probe': probes.get(number),
                     'category': category, 'blocking': failure or severity in ('ERROR', 'FATAL'),
                     'startup_timing': {'mod': timing[0], 'seconds': timing[1]} if timing else None})
    return rows


NATIVE_TEST = re.compile(r'ABYSSAL_NATIVE_TEST id=([a-z0-9_.:-]+) result=(PASS|FAIL) required=(true|false)(?: native_id=([a-z0-9_.:-]+))?')
SUMMARY = re.compile(r'All ([1-9][0-9]*) required tests passed(?: :\))?')


def native_messages(text):
    for line in text.splitlines():
        record = RECORD.fullmatch(line)
        yield record[5] if record else line


def native_witnesses(text):
    rows = []
    for message in native_messages(text):
        if 'ABYSSAL_NATIVE_TEST' not in message:
            continue
        match = NATIVE_TEST.fullmatch(message)
        if match is None:
            raise ValueError('Malformed native execution witness: ' + message)
        rows.append(match.groups())
    return rows


def passing_summaries(text):
    return [match[1] for message in native_messages(text) if (match := SUMMARY.fullmatch(message))]


def execution_findings(text, expected_ids):
    try:
        rows = [record[:3] for record in native_witnesses(text)]
    except ValueError as failure:
        return [str(failure)]
    expected=[(identity,'PASS','true') for identity in expected_ids]
    if not expected_ids or len(set(expected_ids))!=len(expected_ids) or sorted(rows)!=sorted(expected):
        return ['Native execution witnesses differ from exact authored required identities: '+str(rows)]
    return []

def findings(text, expected_tests, classified=None, expected_ids=None):
    issues = []
    if expected_tests <= 0:
        issues.append('Expected test count must be positive')
    summaries = passing_summaries(text)
    if summaries != [str(expected_tests)]:
        issues.append(f'Expected one {expected_tests}-test passing summary; observed {summaries}')
    if expected_ids is not None:
        if len(expected_ids)!=expected_tests: issues.append('Authored identity/count mismatch')
        issues.extend(execution_findings(text,expected_ids))
    for item in diagnostics(text, classified):
        if item['blocking']:
            issues.append(f'Blocking runtime diagnostic at line {item["line"]}: {item["record"]}')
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
    for item in diagnostics(text, classifications):
        print(json.dumps(item))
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
