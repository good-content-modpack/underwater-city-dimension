#!/usr/bin/env python3
"""Narrow, pinned-input classifications for Forge userdev / C2ME startup probes.
Labels describe verified warnings only; they never exempt ERROR/FATAL or failed operations.
Unclassified/repeated warnings remain diagnostic-only without acquiring a verified label.
"""
from collections import Counter
import hashlib
from pathlib import Path
import re
from prepare_dependencies import output_path

C2ME_SHA1='f70f85cfd8bfdc94bf608c7f527bb5f1fa8d1776'
from work_paths import work_root
BASE=work_root()
FORGE_LIBRARIES={
    'javafmllanguage':'0cf01e2179f72bd2829c65f5226d7dd0cfb6c686',
    'lowcodelanguage':'e3f96129ea14eba84316f2d69816253e228e6e4c',
    'mclanguage':'85796906112d9b621a7b2996f8bfda49da991ef0',
    'fmlcore':'f77e3021d1eb31d61f8d1b92d18ed4fb3c2806e5'
}
PREFIX=re.compile(r'^\[(?:\d{2}:\d{2}:\d{2}|\d{2}[A-Z][a-z]{2}\d{4} \d{2}:\d{2}:\d{2}\.\d{3})\] \[main/(WARN|ERROR)\] \[([^\]]+)\]: (.+)$')

def verified_c2me():
    path=output_path()/'c2meF-0.2.0+alpha.13-all.jar'
    return path.is_file() and hashlib.sha1(path.read_bytes()).hexdigest()==C2ME_SHA1

def optional_groups():
    groups=[[
        ('WARN','mixin/','Error loading class: twilightforest/world/components/TFCavesCarver (java.lang.ClassNotFoundException: twilightforest.world.components.TFCavesCarver)'),
        ('WARN','mixin/','@Mixin target twilightforest.world.components.TFCavesCarver was not found c2me.mixins.json:MixinTFCavesCarver')]]
    for target,mixin in [('OptionInstance','ISimpleOption'),('Options','MixinGameOptions')]:
        cls='net/minecraft/client/'+target
        groups.append([
            ('ERROR','net.minecraftforge.fml.loading.RuntimeDistCleaner/DISTXFORM',f'Attempted to load class {cls} for invalid dist DEDICATED_SERVER'),
            ('WARN','mixin/',f'Error loading class: {cls} (java.lang.RuntimeException: Attempted to load class {cls} for invalid dist DEDICATED_SERVER)'),
            ('WARN','mixin/',f'@Mixin target net.minecraft.client.{target} was not found c2me_client_uncapvd.mixins.json:{mixin}')])
    for cls in ['me/jellysquid/mods/sodium/client/gui/SodiumGameOptionPages','net/caffeinemc/sodium/config/user/UserConfigCategories']:
        groups.append([('WARN','mixin/',f'Error loading class: {cls} (java.lang.ClassNotFoundException: {cls.replace("/",".")})')])
    return groups

CLIENT_PREFIX=re.compile(PREFIX.pattern.replace('\\[main/', '\\[(?:main|Render thread)/'))

def classified_lines(text, c2me_verified=False, client=False):
    lines=text.splitlines(); parsed=[]; startup=True
    for index,line in enumerate(lines,1):
        if 'Started game test server' in line or (client and 'Starting integrated minecraft server' in line): startup=False
        match=(CLIENT_PREFIX if client else PREFIX).fullmatch(line) if startup else None
        if match: parsed.append((index,tuple(match.groups())))
    counts=Counter(value for _,value in parsed)
    accepted={}
    if c2me_verified:
        groups=optional_groups()
        if client: groups=groups[:1]+groups[3:]
        for group in groups:
            # Client-side mixins declared by this exact fork probe absent server/client targets.
            # Partial/repeated/other-side/class/logger/later records cannot acquire
            # this verified label. Lack of a label alone is not correctness failure.
            if all(counts[value]==1 for value in group) and all('[main/' in lines[index-1] for index,value in parsed if value in group):
                for index,value in parsed:
                    if value in group and value[0]=='WARN': accepted[index]='pinned C2ME absent-target startup probe'
    for index,(severity,logger,message) in parsed:
        if severity!='WARN' or counts[severity,logger,message]!=1: continue
        if logger=='net.minecraftforge.fml.loading.moddiscovery.ModFileParser/LOADING' and '[main/' in lines[index-1]:
            match=re.fullmatch(r'Mod file (.+)/net\.minecraftforge/(javafmllanguage|lowcodelanguage|mclanguage|fmlcore)/1\.20\.1-47\.4\.13/([a-f0-9]{1,40})/([^/]+) is missing mods\.toml file',message)
            if match:
                prefix,library,sha,filename=match.groups()
                path=Path(prefix)/'net.minecraftforge'/library/'1.20.1-47.4.13'/sha/filename
                if sha.zfill(40)==FORGE_LIBRARIES[library] and filename==library+'-1.20.1-47.4.13.jar' and path.resolve().is_relative_to((BASE/'gradle-home').resolve()) and path.is_file() and hashlib.sha1(path.read_bytes()).hexdigest()==sha.zfill(40):
                    accepted[index]='verified Forge language/core library, not a mod container'
        if logger=='net.minecraft.server.packs.VanillaPackResourcesBuilder/':
            match=re.fullmatch(r"Assets URL 'union:(.+forge-1\.20\.1-47\.4\.13_mapped_official_1\.20\.1\.jar)%23[0-9]+!/(assets|data)/\.mcassetsroot' uses unexpected schema",message)
            if match:
                path=Path(match[1]); allowed=[BASE/'gradle-home',Path(__file__).resolve().parents[1]/'build/fg_cache']
                if (path.name=='forge-1.20.1-47.4.13_mapped_official_1.20.1.jar' and path.is_file()
                        and any(path.resolve().is_relative_to(root.resolve()) for root in allowed)):
                    accepted[index]='Forge secure userdev union-resource URL diagnostic'
    return accepted
