#!/usr/bin/env python3
"""SYNTHETIC contracts only. No native world, Gradle, render or movement acceptance."""
import copy
import json
import math
import os
from pathlib import Path
from synthetic_case import SyntheticCase, scratch
import unittest
from unittest.mock import patch
import metropolis_runtime as runtime
import verify_metropolis_journey as verifier
import run_metropolis_journey as driver

SEED=7182
PALETTE='authored_modded'
SOURCE='a'*64


def write(path, data):
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_text(json.dumps(data))


def lines(path, records):
    path.write_text(''.join(json.dumps(row)+'\n' for row in records))


def boot_log():
    return (f'Prototype source input SHA-256: {SOURCE}\n'
            f'ABYSSAL_METROPOLIS_PALETTE profile={PALETTE} version=12 seed={SEED} verified=true\n'
            f'ABYSSAL_METROPOLIS scenario=bootstrap version=12 seed={SEED} loaded_chunks=0 forced_chunks=0 explicit_full_requests=0 dimension=underwater_city:abyssal\n'
            'ABYSSAL_NATIVE_TEST id=metropolisgametests.metropolisgenerationcontract result=PASS required=true native_id=metropolisgenerationcontract\n'
            'All 1 required tests passed :)\nBUILD SUCCESSFUL\n'
            f'ABYSSAL_WRAPPER_COMPLETE source_sha256={SOURCE}\n')


def fixture(mode='walk'):
    base=Path.home()/'.tmp/abyssal-metropolis-journey-synthetic';base.mkdir(parents=True,exist_ok=True)
    root=scratch(base,mode+'-');runtime.work_root(str(root))
    source=root/'gametest/structural/world';source.mkdir(parents=True)
    (source/'level.dat').write_bytes(b'SYNTHETIC non-Minecraft test fixture; NOT native evidence')
    (source/'session.lock').write_bytes(b'lock')
    log=root/'metropolis-bootstrap.log';log.write_text(boot_log())
    target=root/'client/structural/saves/metropolis-review-world';receipt=root/'client/structural/metropolis-copy.json'
    runtime.copy_world(source,target,receipt,log,SEED,PALETTE,'client')
    region=target/'dimensions/underwater_city/abyssal/region/r.0.0.mca';region.parent.mkdir(parents=True)
    region.write_bytes(b'SYNTHETIC NOT A REAL MINECRAFT REGION'+b'\0'*8192)
    out=root/'metropolis-journey';out.mkdir()
    common=dict(schema=1,mode=mode,seed=SEED,generator_version=12,palette_profile=PALETTE,source_sha256=SOURCE,dimension='underwater_city:abyssal')
    x,z=verifier.center(SEED)
    if mode=='walk':
        goals=[dict(id='transit-entry',kind='WALK',x=x+.5,y=-31,z=z+.5,milestone='')]
        for name,pose in verifier.milestones(SEED).items():
            previous=goals[-1];n=max(1,math.ceil(math.dist(verifier.xyz(previous),pose)/40))
            for i in range(1,n):
                point=[previous[k]+(v-previous[k])*i/n for k,v in zip(('x','y','z'),pose)]
                goals.append(dict(id='synthetic-local-'+str(len(goals)),kind='WALK',**dict(zip(('x','y','z'),point)),milestone=''))
            goals.append(dict(id=name,kind='WALK',**dict(zip(('x','y','z'),pose)),milestone=name))
    else:
        other,oz=verifier.center(SEED,1)
        poses=((x+.5,-31,z-3.5),(x+.5,-31,z-1.5),(x+.5,-31,z+.5),(other-11.5,-31,oz+.5),(other-11.5,-31,oz+.5),(other+.5,-31,oz-1.5),(other+.5,-31,oz+.5),(x+12.5,-31,z+.5),(x+12.5,-31,z+.5))
        milestones=('city-0','','','city-1','','','','city-0-return','')
        goals=[dict(id=name,kind=kind,**dict(zip(('x','y','z'),pose)),milestone=mark) for name,kind,pose,mark in zip(verifier.RAIL_IDS,verifier.RAIL_KINDS,poses,milestones)]
    write(out/'plan.json',dict(common,goals=goals,initial_loaded_chunks=0,initial_teleports=1,copy_receipt_sha256=runtime.sha(receipt)))
    write(out/'entry.json',dict(common,cold_entry_ns=1_000_000,health=20,walk_stat_cm=0,minecart_stat_cm=0,initial_teleports=1,explicit_full_requests=0,forced_chunks=0))
    observed=[];vehicle=None
    for i,g in enumerate(goals):
        riding=g['kind'] in ('BOARD','EAST','WEST')
        if g['kind']=='BOARD':vehicle='00000000-0000-0000-0000-'+('000000000001' if i==2 else '000000000002')
        row=dict(x=g['x'],y=g['y'],z=g['z'],tick=i+1,index=i,id=g['id'],kind=g['kind'],milestone=g['milestone'],health=20,
                 game_mode='survival',flying=False,mayfly=False,noclip=False,forced_chunks=0,passenger=riding,on_ground=not riding,floor_supported=not riding,fall_distance=0,body_height=1.8,body_width=.6)
        if riding:row.update(cart=vehicle,cart_x=g['x'],cart_y=g['y'],cart_z=g['z'],rail=True,powered_rail=True)
        observed.append(row)
    samples=[]
    for i,actual in enumerate(observed):
        previous=observed[max(0,i-1)];n=max(1,math.ceil(verifier.separation(previous,actual)))
        for part in range(1,n+1):
            row=dict(actual,seq=len(samples),tick=len(samples)+1,dry_body=True,body_clear=True,forge_tick_ns=1_000_000,loaded_chunks=100)
            for axis in ('x','y','z'):row[axis]=previous[axis]+(actual[axis]-previous[axis])*part/n
            if row['passenger']:
                row.update(cart_x=row['x'],cart_y=row['y'],cart_z=row['z'])
            samples.append(row)
    while len(samples)<100:samples.append(dict(samples[-1],seq=len(samples),tick=len(samples)+1))
    distance=sum(verifier.separation(a,b) for a,b in zip(samples,samples[1:]))
    frames=[dict(seq=i,interval_ns=33_333_333) for i in range(100)]
    chunks=[dict(action='LOAD',x=0,z=0,tick=0),dict(action='UNLOAD',x=0,z=0,tick=len(samples))]
    for channel,records in (('goals',observed),('server',samples),('frames',frames),('chunks',chunks)):lines(out/(channel+'.jsonl'),records)
    write(out/'completion.json',dict(common,status='complete',walk_stat_cm=250000 if mode=='walk' else 1000,minecart_stat_cm=200000 if mode=='rail' else 0,goals=len(goals),server_samples=len(samples),frame_samples=len(frames),chunk_events=2,loads=1,unloads=1,distance=distance,
                                    forward_ticks=1000,client_ticks=len(samples),initial_teleports=1,explicit_full_requests=0,forced_chunks=0,boards=0 if mode=='walk' else 2,ordinary_loading=True,human_acceptance=False))
    native=(f'Prototype source input SHA-256: {SOURCE}\n'
            f'ABYSSAL_METROPOLIS_JOURNEY_ENTRY mode={mode} seed={SEED} version=12 palette_profile={PALETTE} goals={len(goals)} initial_loaded_chunks=0 initial_teleports=1 explicit_full_requests=0 forced_chunks=0 game_mode=SURVIVAL\n')
    for i,a in enumerate(observed):native+=f'ABYSSAL_METROPOLIS_JOURNEY_GOAL mode={mode} index={i} id={a["id"]} kind={a["kind"]} x={a["x"]} y={a["y"]} z={a["z"]}\n'
    native+=f'ABYSSAL_METROPOLIS_JOURNEY_COMPLETE mode={mode} seed={SEED} version=12 palette_profile={PALETTE} goals={len(goals)} initial_teleports=1 forced_chunks=0 explicit_full_requests=0 ordinary_loading=true human_acceptance=false\nBUILD SUCCESSFUL\n'
    (root/'metropolis-journey-client.log').write_text(native)
    return root


class JourneyContracts(SyntheticCase):
    def test_both_complete_synthetic_execution_contracts(self):
        for mode in ('walk','rail'):
            result=verifier.validate(fixture(mode),mode,SEED,PALETTE)
            self.assertTrue(result['ordinary_loading']);self.assertFalse(result['human_acceptance']);self.assertFalse(result['visual_acceptance'])
            self.assertGreater(result['distance'],1800)

    def test_missing_or_reordered_district_band_spine_refused(self):
        for mutate in ('missing','wrong-pose','reordered'):
            root=fixture();path=root/'metropolis-journey/plan.json';data=json.loads(path.read_text())
            if mutate=='missing':data['goals']=[g for g in data['goals'] if g['milestone']!='district-civic']
            elif mutate=='wrong-pose':next(g for g in data['goals'] if g['milestone']=='district-civic')['x']+=1
            else:data['goals'][0],data['goals'][-1]=data['goals'][-1],data['goals'][0]
            write(path,data)
            with self.assertRaises(ValueError):verifier.validate(root,'walk',SEED,PALETTE)

    def test_actual_body_survival_health_tickets_and_sample_gaps_refused(self):
        mutations=(('health',19),('flying',True),('mayfly',True),('noclip',True),('forced_chunks',1),('dry_body',False),('body_clear',False),('floor_supported',False),('body_height',.5),('game_mode','creative'),('fall_distance',2),('seq',99),('tick',999),('x',9000))
        for key,value in mutations:
            root=fixture();path=root/'metropolis-journey/server.jsonl';data=verifier.rows(path,40000);data[20][key]=value;lines(path,data)
            with self.subTest(key=key),self.assertRaises(ValueError):verifier.validate(root,'walk',SEED,PALETTE)

    def test_rail_cannot_claim_second_leg_without_distinct_native_cart(self):
        root=fixture('rail');path=root/'metropolis-journey/goals.jsonl';data=verifier.rows(path,1000);data[6]['cart']=data[2]['cart'];lines(path,data)
        with self.assertRaises(ValueError):verifier.validate(root,'rail',SEED,PALETTE)

    def test_rail_requires_native_powered_rail_and_progress(self):
        for mutation in ('no-power','no-progress','not-passenger'):
            root=fixture('rail');path=root/'metropolis-journey/server.jsonl';data=verifier.rows(path,40000)
            for row in data:
                if row.get('passenger'):
                    if mutation=='no-power':row['powered_rail']=False
                    elif mutation=='no-progress':row['cart_x']=100
                    else:row['rail']=False
            lines(path,data)
            with self.subTest(mutation=mutation),self.assertRaises(ValueError):verifier.validate(root,'rail',SEED,PALETTE)

    def test_source_seed_profile_and_copy_scope_are_bound(self):
        for key,value in (('source_sha256','b'*64),('seed',7),('palette_profile','vanilla_core'),('generator_version',11)):
            root=fixture();path=root/'metropolis-journey/completion.json';data=json.loads(path.read_text());data[key]=value;write(path,data)
            with self.subTest(key=key),self.assertRaises(ValueError):verifier.validate(root,'walk',SEED,PALETTE)
        root=fixture();(root/'gametest/structural/world/level.dat').write_bytes(b'mutated closed writer')
        with self.assertRaises(ValueError):verifier.validate(root,'walk',SEED,PALETTE)

    def test_copy_receipt_schema_must_be_supported_even_when_digest_matches(self):
        root=fixture(); receipt=root/'client/structural/metropolis-copy.json'
        data=json.loads(receipt.read_text());data['schema']=2;write(receipt,data)
        plan=root/'metropolis-journey/plan.json'
        data=json.loads(plan.read_text());data['copy_receipt_sha256']=runtime.sha(receipt);write(plan,data)
        with self.assertRaisesRegex(ValueError,'bootstrap copy provenance'):
            verifier.validate(root,'walk',SEED,PALETTE)

    def test_prior_failure_extra_output_and_bad_timing_are_not_waived(self):
        for mutation in ('failure','frame','unloads','duplicate-json','missing-region'):
            root=fixture();out=root/'metropolis-journey'
            if mutation=='failure':write(out/'failure.json',{'reason':'retained native failure'})
            elif mutation=='frame':lines(out/'frames.jsonl',[dict(seq=i,interval_ns=0) for i in range(100)])
            elif mutation=='unloads':lines(out/'chunks.jsonl',[dict(action='LOAD')])
            elif mutation=='duplicate-json':(out/'entry.json').write_text('{"seed":7182,"seed":7182}')
            else:(root/'client/structural/saves/metropolis-review-world/dimensions/underwater_city/abyssal/region/r.0.0.mca').rename(root/'synthetic-region-retained-missing-test.mca')
            with self.subTest(mutation=mutation),self.assertRaises(ValueError):verifier.validate(root,'walk',SEED,PALETTE)

    def test_native_log_completion_and_each_server_goal_are_exact(self):
        for mutation in ('missing-entry','duplicate-completion','wrong-goal','changed-source','real-error'):
            root=fixture();path=root/'metropolis-journey-client.log';text=path.read_text()
            if mutation=='missing-entry':text='\n'.join(line for line in text.splitlines() if 'JOURNEY_ENTRY' not in line)
            elif mutation=='duplicate-completion':text+='\n'+next(line for line in text.splitlines() if 'JOURNEY_COMPLETE' in line)+'\n'
            elif mutation=='wrong-goal':text=text.replace('index=0 id=transit-entry','index=0 id=forged')
            elif mutation=='changed-source':text=text.replace(SOURCE,'b'*64)
            else:text+='[12:00:00] [Server thread/ERROR] [native/]: Real journey failure\n'
            path.write_text(text)
            with self.subTest(mutation=mutation),self.assertRaises(ValueError):verifier.validate(root,'walk',SEED,PALETTE)

    def test_invalid_launch_arguments_and_missing_eula_stop_before_native(self):
        with patch.object(driver,'native') as native:
            for args in (('bad',7182,PALETTE,60),('walk',1<<63,PALETTE,60),('rail',7182,PALETTE,901),('walk',True,PALETTE,60)):
                with self.assertRaises(ValueError):driver.execute(*args)
            with patch.dict(os.environ,ABYSSAL_ACCEPT_EULA='false'):
                with self.assertRaises(RuntimeError):driver.execute('walk',7182,PALETTE,60)
            native.assert_not_called()

    def test_actual_vanilla_movement_stats_are_required_and_never_reset(self):
        for mode,stat,value in (('walk','walk_stat_cm',0),('rail','minecart_stat_cm',0),('walk','walk_stat_cm',True),('rail','walk_stat_cm',-1)):
            root=fixture(mode);path=root/'metropolis-journey/completion.json';data=json.loads(path.read_text());data[stat]=value;write(path,data)
            with self.subTest(mode=mode,stat=stat),self.assertRaises(ValueError):verifier.validate(root,mode,SEED,PALETTE)

    def test_receipts_reject_boolean_and_coerced_integer_fields(self):
        for name,key,value in (('plan','schema',True),('plan','seed',7182.0),('entry','initial_teleports',True),('completion','forced_chunks',False)):
            root=fixture();path=root/('metropolis-journey/'+name+'.json');data=json.loads(path.read_text());data[key]=value;write(path,data)
            with self.subTest(name=name,key=key),self.assertRaises(ValueError):verifier.validate(root,'walk',SEED,PALETTE)

    def test_client_readiness_observes_real_cache_not_always_true_level_api(self):
        base=Path(__file__).resolve().parents[1]/'src/main/java/com/goodcontent/underwatercity'
        source=(base/'MetropolisJourneyHarness.java').read_text()
        pathfinder=(base/'LoadedWalkPath.java').read_text()
        self.assertNotIn('mc.level.hasChunk',source)
        self.assertNotIn('world.hasChunkAt',pathfinder)
        self.assertEqual(2,source.count('LoadedWalkPath.received('))
        self.assertIn('!LoadedWalkPath.received(mc.level,mc.player.blockPosition())',source)
        self.assertIn('if(!LoadedWalkPath.received(mc.level,rail))return;',source)
        self.assertIn('world.getChunkSource().getChunk(cx,cz,ChunkStatus.FULL,false)',pathfinder)
        self.assertIn('chunk!=null&&!(chunk instanceof EmptyLevelChunk)',pathfinder)
        self.assertIn('if(!loaded(world,body)',pathfinder)
        # Missing data is still bounded; rail legs get enough ticks for vanilla speed.
        self.assertIn('if(++boardAge>200)throw',source)
        self.assertIn('?4000:2400',source)
        self.assertIn('||++goalTicks>waypointDeadline)',source)
        self.assertIn('if(!mc.level.getBlockState(rail).is(BlockTags.RAILS)||!mc.level.getFluidState(rail).isEmpty())throw',source)

    def test_station_witness_must_match_horizontal_and_vertical_location(self):
        for action,radius in (('BOARD',4.5),('DISMOUNT',6)):
            goal=dict(kind=action,x=-15,y=23,z=100)
            verifier.require_station_proximity(goal,dict(x=-15+radius,y=25,z=100))
            for observed in (dict(x=-14+radius,y=23,z=100),dict(x=-15,y=26,z=100)):
                with self.assertRaisesRegex(ValueError,'intended station'):
                    verifier.require_station_proximity(goal,observed)

    def test_passenger_flags_and_chunk_observations_are_literal_and_timed(self):
        self.assertIs(verifier.passenger({'passenger':False}),False)
        for row in ({},{'passenger':0},{'passenger':'false'}):
            with self.assertRaisesRegex(ValueError,'Boolean passenger'):
                verifier.passenger(row)
        load=dict(action='LOAD',x=-2,z=1,tick=99)
        unload=dict(action='UNLOAD',x=-2,z=1,tick=205)
        self.assertEqual((1,1),verifier.chunk_counts([load,unload],100,205))
        for case in ([{'action':'LOAD'},unload], [dict(load,x=True),unload],
                     [load,dict(unload,tick=99)], [load,dict(unload,tick=207)]):
            with self.assertRaises(ValueError):
                verifier.chunk_counts(case,100,205)

    def test_native_source_has_only_one_entry_no_motion_or_preloading_writes(self):
        stage=Path(__file__).resolve().parents[1]
        source=(stage/'src/main/java/com/goodcontent/underwatercity/MetropolisJourneyHarness.java').read_text()
        self.assertEqual(1,source.count('.teleportTo('))
        for forbidden in ('.setPos(','.setDeltaMovement(','.moveTo(','.startRiding(','.setChunkForced(','.getChunkFuture(','.addRegionTicket('):
            self.assertNotIn(forbidden,source)
        self.assertIn('mc.gameMode.useItemOn(',source);self.assertIn('mc.gameMode.interact(',source)
        self.assertIn('mc.options.keyUp.setDown(forward)',source)


if __name__=='__main__':unittest.main()
