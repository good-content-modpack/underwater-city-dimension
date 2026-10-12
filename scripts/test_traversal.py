#!/usr/bin/env python3
import unittest
from verify_traversal import findings


def fixture():
    names=[]
    for city in (6,7):
        names.extend([f'city-{city}-station',f'city-{city}-surface-hatch'])
        for band in range(3):
            names.append(f'city-{city}-band-{band}-intersection')
            for building in range(4):
                prefix=f'city-{city}-building-{band}-{building}'
                names.append(prefix+'-entrance')
                for floor in (0,1):
                    for room in ('left','right'): names.append(prefix+f'-floor-{floor}-{room}')
    while len(names)<250: names.append('walk-'+str(len(names)))
    rows=[(name,'WALK') for name in names]+[('rail-board','BOARD'),('rail-ride','RIDE'),('rail-exit','DISMOUNT')]
    lines=['ABYSSAL_TRAVERSAL_NETWORK prefer_ipv6=false','ABYSSAL_TRAVERSAL_AUDIO music_volume=0.0 master_volume=1.0 backend=null device_acceptance=false','ABYSSAL_TRAVERSAL_WARMUP ticks=1201 seconds=60 destination_preloaded=false',f'ABYSSAL_TRAVERSAL_ENTRY seed=7182 goals={len(rows)} fixture_tickets=0 initial_teleports=1 mode=SURVIVAL entry_method=vanilla_post_teleport']
    for index,(name,kind) in enumerate(rows):
        lines.append(f'ABYSSAL_TRAVERSAL_EXPECT index={index} id={name} kind={kind} capture=true')
        lines.append(f'ABYSSAL_TRAVERSAL_GOAL index={index} id={name} kind={kind} position=(0, 1, 0) mode=SURVIVAL fixture_tickets=0')
        lines.append(f'ABYSSAL_TRAVERSAL_CAPTURE id={name} position=(0, 1, 0)')
    lines.append(f'ABYSSAL_TRAVERSAL_COMPLETE goals={len(rows)} distance=2200.5 forward_ticks=2200 jumps=0 fixture_tickets=0 initial_teleports=1 mode=SURVIVAL')
    return '\n'.join(lines)+'\n'


class TraversalContracts(unittest.TestCase):
    def test_complete_shape_not_native_result(self): self.assertEqual([],findings(fixture()))
    def test_missing_duplicate_or_skipped_arrivals(self):
        for text in (fixture().replace('GOAL index=0','MISSING index=0'),fixture()+fixture(),fixture().replace('GOAL index=1','GOAL index=0')):
            with self.subTest(text=text): self.assertTrue(findings(text))
    def test_no_spectator_preload_or_wrong_seed(self):
        for text in (fixture()+'ABYSSAL_REVIEW_PREPARED\n',fixture().replace('mode=SURVIVAL','mode=SPECTATOR'),fixture().replace('seed=7182','seed=0'),fixture().replace('fixture_tickets=0','fixture_tickets=9')):
            with self.subTest(text=text): self.assertTrue(findings(text))
    def test_all_spaces_captures_and_rail_required(self):
        for text in (fixture().replace('city-7-building-2-3-floor-1-right','unrelated-space'),fixture().replace('CAPTURE id=walk-200','MISSING id=walk-200'),fixture().replace('kind=RIDE','kind=WALK')):
            with self.subTest(text=text): self.assertTrue(findings(text))
    def test_runtime_diagnostics_not_waived(self):
        warning='[12Oct2026 12:00:00.000] [Server thread/WARN] [minecraft/MinecraftServer]: Can\'t keep up!\n'
        self.assertTrue(findings(fixture()+warning))
    def test_source_scope_and_workload(self):
        for text in (fixture().replace('distance=2200.5','distance=1'),fixture().replace('forward_ticks=2200','forward_ticks=0'),fixture().replace('initial_teleports=1','initial_teleports=2'),fixture().replace('WARMUP','MISSING_WARM'),fixture().replace('seconds=60','seconds=59'),fixture().replace('destination_preloaded=false','destination_preloaded=true'),fixture().replace('master_volume=1.0','master_volume=0.0'),fixture().replace('device_acceptance=false','device_acceptance=true')):
            with self.subTest(text=text): self.assertTrue(findings(text))

if __name__=='__main__': unittest.main()
