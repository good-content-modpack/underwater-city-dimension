#!/usr/bin/env python3
"""Package only this standalone generation prototype as a Prism instance export.
Build with verifyFast jar first: ForgeGradle's reobfJar finalizer is mandatory.
No saves, accounts, machine paths, main-pack files, or development-mapped JARs.
"""
import argparse
import configparser
import hashlib
import io
import json
import os
from pathlib import Path, PurePosixPath
import re
import tempfile
import tomllib
import zipfile
from prepare_dependencies import prepare
from verify_canonical_package import CLASSES, require, validate_canonical_jar

ROOT=Path(__file__).resolve().parents[1]
from work_paths import owned_path
DEFAULT_LOG=owned_path('prism-build.log')

HOWTO='''ABYSSAL CITY - GENERATION TEST (UNVALIDATED PROTOTYPE)

Import in Prism Launcher: Add Instance -> Import -> choose this ZIP.
Use Minecraft 1.20.1 / Forge 47.4.13 and Java 17. Prism downloads the game,
Forge and launcher libraries normally; all prototype mod JARs/configs are bundled.
This is NOT the main Better Content modpack and is NOT the completed Abyssal MVP.
The instance uses 4 GiB maximum heap and enables the /abyssal harness commands.

START HERE
1. Launch. Create a NEW singleplayer world in Creative with Allow Cheats ON.
   Normal world type is fine. Suggested seed: 7182.
2. In chat run: /abyssal enter 0
3. Inspect the city with: /abyssal inspect
4. Explore the lower/middle/upper layers (Y=0,64,128), enclosed stairs, deep
   service station near Y=-32, and the surface tower landing at Y=224.
5. For the second city: /abyssal enter 1
6. To inspect without collisions: /gamemode spectator
   Restore interaction with: /gamemode creative
7. Optional visibility aid: /effect give @s minecraft:night_vision 1000000 0 true
   Remove the aid with: /effect clear @s minecraft:night_vision
8. Rail test: obtain a minecart (/give @s minecraft:minecart), find the deep
   station, place it on the powered rail and ride. Keep simulation distance 6
   or higher; unloaded track is not active track. The trip has not been accepted.
9. Save, quit and reopen to check that your edits/destruction remain.

PLEASE REPORT
- Seed, coordinates, layer and screenshots of blocked routes or broken geometry.
- Intact structures shedding/crushing, stuck generation, or transport faults.
- Prism console output, .minecraft/logs/latest.log and crash reports on failure.

KNOWN LIMITS / WARNINGS
Generation-first slice only: ordinary water, no mystery fluid, pump/bulkhead,
Gatherer or Warden. RBP and C2ME are enabled; physics can modify the world.
Strict native acceptance remains blocked by unclassified diagnostics including
client-class probes, configuration corrections and DUMMY block-entity/air warnings.
Previous native assertions are not certification of this production/Prism artifact.
This exported ZIP has not received client launch, visual or gameplay acceptance.
Use disposable worlds, not an existing valued save. No old save is included.
No shaders or Embeddium/Oculus/DH visual profile are bundled in this baseline.

If /abyssal is missing, check Edit Instance -> Settings -> Java -> JVM arguments
contains -Dabyssal.harness=true, and that cheats are enabled in the world.
'''

def validate_archive(path, expected):
    with zipfile.ZipFile(path) as z:
        require(z.testzip() is None, 'Corrupt ZIP member')
        names=z.namelist()
        require(len(names)==len(set(names)) and set(names)==set(expected), 'Duplicate, extra, or missing ZIP members')
        for name in names:
            p=PurePosixPath(name)
            require(not p.is_absolute() and '..' not in p.parts and '\\' not in name, f'Unsafe archive path: {name}')
            require(not any(part in ('saves','logs','crash-reports','accounts.json') for part in p.parts), f'Private/runtime archive member: {name}')
        components=json.loads(z.read('mmc-pack.json'))['components']
        require(len(components)==2 and {c['uid']:c['version'] for c in components}=={
            'net.minecraft':'1.20.1','net.minecraftforge':'47.4.13'}, 'Unexpected Prism component versions')
        cfg=configparser.ConfigParser(); cfg.read_string(z.read('instance.cfg').decode())
        require(cfg['General']['InstanceType']=='OneSix' and cfg['General']['JvmArgs']=='-Dabyssal.harness=true'
                and cfg['General'].getboolean('OverrideJavaArgs'), 'Incorrect Prism launch settings')
        for name,body in expected.items():
            require(z.read(name)==body, f'Changed archive member: {name}')
        io_cfg=tomllib.loads(z.read('.minecraft/config/c2me.toml').decode())['ioSystem']
        require(io_cfg['replaceImpl']=='false' and io_cfg['async']=='false', 'Incorrect C2ME IO settings')
        require(len([n for n in names if n.startswith('.minecraft/mods/')])==4, 'Unexpected Prism mod closure')


def validate_production_jar(body):
    with zipfile.ZipFile(io.BytesIO(body)) as mod:
        require(mod.testzip() is None, 'Corrupt runtime JAR')
        validate_canonical_jar(mod)
        for name, development in (("MetropolisChunkGenerator", b'markPosForPostprocessing'),
                                  ("AbyssalChunkGenerator", b'fillFromNoise')):
            generator=mod.read(CLASSES + name + '.class')
            require(development not in generator and re.search(rb'm_[0-9]+_', generator),
                    f'{name}: missing production SRG references or found development mappings')
        mods=tomllib.loads(mod.read('META-INF/mods.toml').decode())['mods']
        require([entry.get('modId') for entry in mods]==['underwater_city'], 'Unexpected runtime mod identity')


def verify_build_binding(log, body):
    source=re.findall(r'^Prototype source input SHA-256: ([a-f0-9]{64})$',log,re.MULTILINE)
    digest=re.findall(r'^ABYSSAL_REOBF_JAR_SHA256 ([a-f0-9]{64})$',log,re.MULTILINE)
    completed=re.findall(r'^ABYSSAL_WRAPPER_COMPLETE source_sha256=([a-f0-9]{64})$',log,re.MULTILINE)
    require(re.search(r'^BUILD SUCCESSFUL(?: in .+)?$',log,re.MULTILINE)
            and re.search(r'^> Task :reobfJar$',log,re.MULTILINE) and 'FAIL: authored inputs changed' not in log,
            'Successful runtime reobfuscation is required')
    require(len(source)==1 and source==completed, 'Need an unambiguous completed build source identity')
    require(digest==[hashlib.sha256(body).hexdigest()], 'Runtime JAR does not match reobfuscation evidence')
    return source[0]


def publish_archive(output, entries):
    output.parent.mkdir(parents=True,exist_ok=True)
    if os.path.lexists(output):
        raise FileExistsError('Do not overwrite an existing delivery')
    fd, name=tempfile.mkstemp(prefix='.'+output.name+'.', suffix='.partial', dir=output.parent)
    temporary=Path(name)
    try:
        with os.fdopen(fd, 'w+b') as stream, zipfile.ZipFile(stream,'w',zipfile.ZIP_DEFLATED,compresslevel=6) as z:
            for name,data in sorted(entries.items()):
                info=zipfile.ZipInfo(name,date_time=(2026,1,1,0,0,0)); info.compress_type=zipfile.ZIP_DEFLATED
                info.external_attr=0o100644<<16
                z.writestr(info,data)
        validate_archive(temporary,entries)
        os.link(temporary,output)  # Atomic same-directory publication; never overwrite a competing file.
    finally:
        temporary.unlink()


def package(jar, output, build_log):
    body=jar.read_bytes()
    source_id=verify_build_binding(build_log.read_text(),body)
    validate_production_jar(body)
    if os.path.lexists(output):
        raise FileExistsError('Do not overwrite an existing delivery')
    dependencies=prepare('structural')
    entries={'.minecraft/mods/'+jar.name:body}
    for path in dependencies:
        entries['.minecraft/mods/'+path.name]=path.read_bytes()
    for path in sorted((ROOT/'harness/config').rglob('*')):
        if path.is_file():
            entries['.minecraft/config/'+path.relative_to(ROOT/'harness/config').as_posix()]=path.read_bytes()
    entries['mmc-pack.json']=(json.dumps({'formatVersion':1,'components':[
        {'uid':'net.minecraft','version':'1.20.1','important':True},
        {'uid':'net.minecraftforge','version':'47.4.13'}]},indent=2)+'\n').encode()
    entries['instance.cfg']=b'[General]\nInstanceType=OneSix\nname=Abyssal City - Generation Test (UNVALIDATED)\niconKey=default\nOverrideMemory=true\nMinMemAlloc=512\nMaxMemAlloc=4096\nOverrideJavaArgs=true\nJvmArgs=-Dabyssal.harness=true\nAutomaticJava=true\n'
    entries['.minecraft/options.txt']=b'version:3465\nrenderDistance:8\nsimulationDistance:6\nmaxFps:60\ngamma:1.0\n'
    entries['README-TEST.txt']=HOWTO.encode()
    entries['LICENSE-prototype.txt']=(ROOT/'LICENSE').read_bytes()
    entries['dependencies.lock.json']=(ROOT/'dependencies.lock.json').read_bytes()
    entries['CONTENTS.json']=(json.dumps({'schema':1,'purpose':'unvalidated standalone generation test',
        'minecraft':'1.20.1','forge':'47.4.13','profile':'structural','build_source_input_sha256':source_id,
        'acceptance':{'prism_client':'pending','visual':'pending','gameplay':'pending','strict_native':'blocked'},
        'files':[{'path':name,'sha256':hashlib.sha256(data).hexdigest(),'bytes':len(data)} for name,data in sorted(entries.items())]},indent=2)+'\n').encode()
    publish_archive(output,entries)
    print(f'PASS archive layout, hashes, dependency closure, production mappings and configs: {output}')
    print(f'Size: {output.stat().st_size} bytes; SHA-256: {hashlib.sha256(output.read_bytes()).hexdigest()}')

if __name__=='__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('--jar',type=Path,default=ROOT/'build/libs/underwater-city-dimension-0.1.0.jar')
    parser.add_argument('--output',type=Path,required=True)
    parser.add_argument('--build-log',type=Path,default=DEFAULT_LOG)
    args=parser.parse_args()
    package(args.jar,args.output,args.build_log)
