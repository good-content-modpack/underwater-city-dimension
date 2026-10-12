#!/usr/bin/env python3
"""Fresh native corpus; declarations are not results or a generation readiness verdict."""
import hashlib
import json
import os
from pathlib import Path
import re
import signal
import subprocess
import time
import uuid
from scenario_contract import ROOT, scenario
from verify_runtime_log import execution_findings
from review_client import deadline_exceeded

OUT = Path('/home/dev/workspace_artifacts/reviews/abyssal-mvp')
FULL = re.compile(r'^.*ABYSSAL_COMPOSED_FULL seed=(-?\d+) styles=(\d+) chunks=(\d+) authored_cells=(\d+) native_structural_cells=(\d+) settled_ticks=(\d+) settled_native_checks=(\d+) settled_styles=(\d+)\s*$', re.MULTILINE)
IDENTITY = re.compile(r'^Prototype source input SHA-256: ([a-f0-9]{64})$', re.MULTILINE)


def validate(text, seed):
    identities = IDENTITY.findall(text)
    rows = FULL.findall(text)
    if len(identities) != 1 or len(rows) != 1:
        raise ValueError('Missing/ambiguous native source identity or complete envelope observation')
    observed, styles, chunks, cells, managed, ticks, native_checks, settled_styles = map(int, rows[0])
    if observed != seed or styles != 2 or chunks < 2 or cells < 50000 or managed < 50000 or managed > cells or ticks != 1200 or native_checks < ticks or settled_styles != 2:
        raise ValueError('Wrong seed or incomplete authored composed-envelope observation')
    # verifyWorld owns strict diagnostics; independently require its authored
    # native summary too, not an unrelated successful Gradle invocation.
    if execution_findings(text,scenario('generation.native')['tests']):
        raise ValueError('Native execution identities differ from complete authored scenario')
    summaries = re.findall(r'All (\d+) required tests passed :\)', text)
    if summaries != [str(scenario('generation.native')['expected_tests'])]:
        raise ValueError('Missing/wrong/duplicate authored native summary')
    if text.count('BUILD SUCCESSFUL') != 1 or 'BUILD FAILED' in text or 'FAIL: authored inputs changed' in text:
        raise ValueError('Native verification did not complete successfully')
    return {'source_sha256': identities[0], 'seed': seed, 'styles': styles,
            'chunks': chunks, 'authored_cells': cells, 'native_structural_cells': managed,
            'settled_ticks': ticks, 'settled_native_checks': native_checks, 'settled_styles': settled_styles}


def close(process):
    try:
        os.killpg(process.pid, signal.SIGTERM)
    except ProcessLookupError:
        return
    deadline = time.monotonic() + 15
    while time.monotonic() < deadline:
        process.poll()
        try:
            os.killpg(process.pid, 0)
        except ProcessLookupError:
            return
        time.sleep(.1)
    os.killpg(process.pid, signal.SIGKILL)
    process.wait(timeout=15)
    deadline = time.monotonic() + 15
    while time.monotonic() < deadline:
        try:
            os.killpg(process.pid, 0)
        except ProcessLookupError:
            return
        time.sleep(.1)
    raise RuntimeError('Owned corpus process group did not close')


def run(seed, path):
    command = [str(ROOT/'scripts/gradle_isolated.sh'), 'verifyFast', 'verifyWorld',
               '-Pprofile=structural', '-PfixtureSeed='+str(seed)]
    start = time.monotonic()
    acquired = None
    with path.open('wb') as output:
        process = subprocess.Popen(command, cwd=ROOT, stdout=output,
                                   stderr=subprocess.STDOUT, start_new_session=True)
        try:
            while process.poll() is None:
                if acquired is None and IDENTITY.search(path.read_text(errors='replace')):
                    acquired = time.monotonic()
                if deadline_exceeded(time.monotonic(), start, acquired, 900):
                    raise RuntimeError('Bounded corpus lock/runtime deadline exceeded; inspect '+str(path))
                time.sleep(1)
            if process.returncode:
                raise RuntimeError('Native seed '+str(seed)+' failed; inspect '+str(path))
        finally:
            close(process)
    result = validate(path.read_text(errors='replace'), seed)
    result['log_sha256'] = hashlib.sha256(path.read_bytes()).hexdigest()
    result['log'] = str(path)
    return result


def main():
    contract = json.loads((ROOT/'harness/scenarios.json').read_text())
    seeds = contract['generation_corpus']['seeds']
    row = scenario('generation.corpus')
    if len(seeds) < 8 or len(set(seeds)) != len(seeds) or any(type(seed) is not int or not -(1<<63) <= seed < (1<<63) for seed in seeds):
        raise ValueError('Invalid authored native seed corpus')
    if row['tests'] != ['corpus.seed.'+str(seed) for seed in seeds]:
        raise ValueError('Corpus execution identities differ from seed contract')
    output = OUT/'generation-corpus'/uuid.uuid4().hex
    output.mkdir(parents=True)
    results = []
    for seed, identity in zip(seeds, row['tests']):
        result = run(seed, output/(str(seed)+'.log'))
        if results and result['source_sha256'] != results[0]['source_sha256']:
            raise RuntimeError('Candidate changed across corpus; no combined result is valid')
        result['execution_identity'] = identity
        results.append(result)
        print('PASS '+identity+' source='+result['source_sha256'], flush=True)
        # Explicit per-invocation yielding for shared Forge users.
        time.sleep(5)
    receipt = {'schema': 1, 'scope': 'fresh development-native composed corpus only; not traversal/performance/visual/human acceptance',
               'source_sha256': results[0]['source_sha256'], 'profile': 'structural',
               'scenario': row['id'], 'results': results}
    (output/'result.json').write_text(json.dumps(receipt, indent=2)+'\n')
    print('PASS authored native corpus '+str(output/'result.json'), flush=True)


if __name__ == '__main__':
    def terminated(signum, frame):
        raise KeyboardInterrupt('Corpus driver terminated')
    signal.signal(signal.SIGTERM, terminated)
    main()
