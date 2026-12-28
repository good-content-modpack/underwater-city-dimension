#!/usr/bin/env python3
"""Evidence-bound native startup warning labels, not correctness exemptions.

Missing/repeated groups keep their observations but do not acquire a verified label.
The runtime diagnostic gate independently blocks errors and actual failed operations.
"""
from collections import Counter
import hashlib
import json
import re
import zipfile
import zlib
from startup_diagnostics import BASE, CLIENT_PREFIX, classified_lines, verified_c2me

SHADERS={
    'json':'d4ea27980006208a198c7f181e25aab6d6abeea49518c8ddbd5fac2edc80d515',
    'vsh':'dad84bd4d8e538c775704199d3953055e12ec76450904ad46f39073982161cde',
    'fsh':'968b666a761dd7c3641b4aa852ce266680db57f82e3bb8d4218d8c7af51312d4'
}
SOUND_SHA1='40a4222b7ada165fa98cb9215129aeb8d9b6b379'
MESSAGES=[
    ('WARN','net.minecraft.client.sounds.SoundEngine/','Missing sound for event: minecraft:item.goat_horn.play'),
    ('WARN','net.minecraft.client.sounds.SoundEngine/','Missing sound for event: minecraft:entity.goat.screaming.horn_break'),
    ('WARN','net.minecraft.client.renderer.ShaderInstance/','Shader rendertype_entity_translucent_emissive could not find sampler named Sampler2 in the specified shader program.')
]


def verified_baseline():
    try:
        sound=BASE / ('gradle-home/caches/forge_gradle/assets/objects/'+SOUND_SHA1[:2]+'/'+SOUND_SHA1)
        if sound.is_symlink() or hashlib.sha1(sound.read_bytes()).hexdigest()!=SOUND_SHA1:
            return False
        data=json.loads(sound.read_text())
        if 'item.goat_horn.play' in data or 'entity.goat.screaming.horn_break' in data:
            return False
        jar=BASE / 'gradle-home/caches/forge_gradle/minecraft_repo/versions/1.20.1/client-extra.jar'
        if jar.is_symlink(): return False
        with zipfile.ZipFile(jar) as archive:
            for extension,pin in SHADERS.items():
                data=archive.read('assets/minecraft/shaders/core/rendertype_entity_translucent_emissive.'+extension)
                if hashlib.sha256(data).hexdigest()!=pin: return False
        return True
    except (OSError,ValueError,KeyError,zipfile.BadZipFile,zlib.error):
        return False


def asset_classifications(text, baseline_verified):
    parsed=[]; startup=True
    for index,line in enumerate(text.splitlines(),1):
        if 'Starting integrated minecraft server' in line: startup=False
        match=CLIENT_PREFIX.fullmatch(line) if startup and '[Render thread/' in line else None
        if match: parsed.append((index,tuple(match.groups())))
    counts=Counter(value for _,value in parsed)
    accepted={}
    if baseline_verified:
        # This count is an evidence predicate for the label, NOT a warning quota.
        # The two registered empty vanilla events form one exact complete group.
        if all(counts[message]==1 for message in MESSAGES[:2]):
            for index,value in parsed:
                if value in MESSAGES[:2]: accepted[index]='byte-verified vanilla empty sound-event startup probe'
        if counts[MESSAGES[2]]==1:
            for index,value in parsed:
                if value==MESSAGES[2]: accepted[index]='byte-verified vanilla unused Sampler2 optimized out at shader startup'
    return accepted


def classifications(text):
    accepted=classified_lines(text,verified_c2me(),client=True)
    accepted.update(asset_classifications(text,verified_baseline()))
    return accepted
