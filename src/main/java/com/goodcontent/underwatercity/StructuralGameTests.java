package com.goodcontent.underwatercity;

import com.goodcontent.underwatercity.planning.CityPlanner;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.fml.ModList;
import xbigellx.rbp.internal.level.RBPLevel;
import xbigellx.rbp.internal.physics.BlockPhysicsHandler;
import xbigellx.rbp.internal.physics.BlockProcessingDetail;
import xbigellx.rbp.internal.physics.BlockProcessingOptions;
import xbigellx.rbp.internal.physics.ProcessedBlockOperation;
import xbigellx.realisticphysics.RealisticPhysics;

@PrefixGameTestTemplate(false)
public final class StructuralGameTests {
    private StructuralGameTests() {}
    @GameTest(templateNamespace=AbyssalCityMod.ID,template="module",timeoutTicks=1800,batch="room")
    public static void room(GameTestHelper helper) { check(helper,"room"); }
    @GameTest(templateNamespace=AbyssalCityMod.ID,template="module",timeoutTicks=1800,batch="stack")
    public static void stackedFloors(GameTestHelper helper) { check(helper,"stack"); }
    @GameTest(templateNamespace=AbyssalCityMod.ID,template="module",timeoutTicks=1800,batch="bridge")
    public static void bridge(GameTestHelper helper) { check(helper,"bridge"); }
    @GameTest(templateNamespace=AbyssalCityMod.ID,template="module",timeoutTicks=2400,batch="tower")
    public static void tower(GameTestHelper helper) { check(helper,"tower"); }

    @GameTest(templateNamespace=AbyssalCityMod.ID,template="module",timeoutTicks=1800,batch="elevated")
    public static void upperLevelFullFoundations(GameTestHelper helper) { check(helper,"elevated"); }

    @GameTest(templateNamespace=AbyssalCityMod.ID,template="probe",timeoutTicks=100,batch="physics-control")
    public static void supportsAreManagedFiniteAndCannotFloat(GameTestHelper helper) {
        var handler=RealisticPhysics.physicsManager().findPhysicsHandler(BlockPhysicsHandler.class,helper.getLevel()).orElseThrow();
        RBPLevel level=(RBPLevel)handler.getLevel();
        helper.setBlock(BlockPos.ZERO,Blocks.BEDROCK);
        helper.setBlock(new BlockPos(0,1,0),Blocks.IRON_BLOCK);
        var anchored=level.getBlockContext(helper.absolutePos(new BlockPos(0,1,0)));
        if(!anchored.hasBlockDefinition()||anchored.blockDefinition().physics().strength()!=3200000) {
            helper.fail("Prototype finite frame definition is missing or conflicted"); return;
        }
        if(!level.physics().physicsEngine().shouldForceBreakBlock(level,anchored,100000000)) {
            helper.fail("Frame must remain destructible under sufficient force"); return;
        }
        helper.setBlock(new BlockPos(2,4,0),Blocks.IRON_BLOCK);
        var floating=level.getBlockContext(helper.absolutePos(new BlockPos(2,4,0)));
        var op=level.physics().physicsEngine().processBlock(level,floating,
                new BlockProcessingOptions(BlockProcessingDetail.NORMAL),ignored->{});
        if(op!=ProcessedBlockOperation.FALL) { helper.fail("Unsupported frame must still fall: "+op); return; }
        helper.succeed();
    }

    @GameTest(templateNamespace=AbyssalCityMod.ID,template="probe",timeoutTicks=100,batch="fixture-control")
    public static void clearingAirRemovesPendingBlockEntityNbt(GameTestHelper helper) {
        var pos=helper.absolutePos(new BlockPos(1,1,1));
        var chunk=helper.getLevel().getChunkAt(pos);
        FixturePlacement.set(helper.getLevel(),pos,Blocks.AIR.defaultBlockState());
        var stale=new net.minecraft.nbt.CompoundTag();
        stale.putString("id","DUMMY"); stale.putInt("x",pos.getX()); stale.putInt("y",pos.getY()); stale.putInt("z",pos.getZ());
        chunk.setBlockEntityNbt(stale);
        if(chunk.getBlockEntityNbt(pos)==null) { helper.fail("Regression setup did not create pending NBT"); return; }
        FixturePlacement.set(helper.getLevel(),pos,Blocks.AIR.defaultBlockState());
        if(chunk.getBlockEntityNbt(pos)!=null) { helper.fail("Cleared air retained block-entity NBT"); return; }
        helper.succeed();
    }

    @GameTest(templateNamespace=AbyssalCityMod.ID,template="module",timeoutTicks=28000,batch="rotation-matrix")
    public static void everyModuleInEveryHorizontalOrientation(GameTestHelper helper) { rotationRound(helper,0,new java.util.HashSet<>()); }

    @GameTest(templateNamespace=AbyssalCityMod.ID,template="module",timeoutTicks=1600,batch="damage")
    public static void damagedShellStaysBrokenAndSeveredFootingsFall(GameTestHelper helper) {
        BlockPos[] damageWindow={null}; long[] damageEnd={Long.MAX_VALUE}; boolean[] done={false};
        helper.onEachTick(()->{
            if(done[0]||damageWindow[0]==null) return;
            if(!helper.getLevel().getBlockState(damageWindow[0]).isAir()) {
                done[0]=true; helper.fail("Destroyed shell cell was reconstructed"); return;
            }
            if(helper.getTick()>=damageEnd[0]) { done[0]=true; helper.succeed(); }
        });
        check(helper,"room",net.minecraft.world.level.block.Rotation.NONE,positions->{
            var world=helper.getLevel();
            var handler=RealisticPhysics.physicsManager().findPhysicsHandler(BlockPhysicsHandler.class,world).orElseThrow();
            var nativeLevel=(RBPLevel)handler.getLevel();
            var window=positions.stream().filter(p->world.getBlockState(p).is(Blocks.GLASS)).findFirst().orElseThrow();
            world.destroyBlock(window,false);
            if(!world.getBlockState(window).isAir()) { helper.fail("Window breach did not remove real geometry"); return; }
            var frame=helper.absolutePos(new BlockPos(8,49,8));
            var intact=nativeLevel.physics().physicsEngine().processBlock(nativeLevel,nativeLevel.getBlockContext(frame),
                    new BlockProcessingOptions(BlockProcessingDetail.NORMAL),ignored->{});
            if(intact==ProcessedBlockOperation.FALL||intact==ProcessedBlockOperation.CRUSH) {
                helper.fail("Localized window breach condemned supported frame: "+intact); return;
            }
            // Sever every foundation at the same two-cell plane: no remaining ground path.
            int cutY=frame.getY()-2; int removed=0;
            for(BlockPos p:positions) if(p.getY()>=cutY&&p.getY()<cutY+2&&world.getBlockState(p).is(Blocks.IRON_BLOCK)) {
                world.destroyBlock(p,false); removed++;
            }
            if(removed==0) { helper.fail("Damage fixture did not sever actual footing blocks"); return; }
            var severed=nativeLevel.physics().physicsEngine().processBlock(nativeLevel,nativeLevel.getBlockContext(frame),
                    new BlockProcessingOptions(BlockProcessingDetail.NORMAL),ignored->{});
            if(severed!=ProcessedBlockOperation.FALL) { helper.fail("Severed room must predict FALL, not float: "+severed); return; }
            // Install no new GameTest tasks from its task-map iterator. One existing observer
            // waits for 100 real ticks and checks that the breach is never reconstructed.
            damageWindow[0]=window; damageEnd[0]=helper.getTick()+100;
        });
    }

    private static void rotationRound(GameTestHelper helper,int round,java.util.Set<BlockPos> previous) {
        previous.stream().sorted(java.util.Comparator.<BlockPos>comparingInt(p->p.getY()).reversed()).forEach(pos->FixturePlacement.set(helper.getLevel(),pos,Blocks.AIR.defaultBlockState()));
        if(round==20) { helper.succeed(); return; }
        String kind=new String[]{"room","stack","bridge","elevated","tower"}[round/4];
        var rotation=net.minecraft.world.level.block.Rotation.values()[round%4];
        check(helper,kind,rotation,positions->{
            if(round==19) { helper.succeed(); return; }
            var server=helper.getLevel().getServer();
            // GameTestHelper iterates a fastutil task map; never register the next round
            // from inside that iterator. Dispatch on the server queue instead.
            server.tell(new net.minecraft.server.TickTask(server.getTickCount()+1,()->rotationRound(helper,round+1,positions)));
        });
    }

    private static void check(GameTestHelper helper,String kind) {
        check(helper,kind,net.minecraft.world.level.block.Rotation.NONE,ignored->helper.succeed());
    }
    private static void check(GameTestHelper helper,String kind,net.minecraft.world.level.block.Rotation rotation,java.util.function.Consumer<java.util.Set<BlockPos>> onSuccess) {
        long start=helper.getTick();
        if(!ModList.get().isLoaded("rbp")||!ModList.get().isLoaded("c2me")) {
            helper.fail("Structural gate requires pinned RBP, Realistic Physics and C2ME"); return;
        }
        if(RealisticPhysics.physicsManager()==null) { helper.fail("Physics manager unavailable"); return; }
        BlockPhysicsHandler handler=RealisticPhysics.physicsManager().findPhysicsHandler(BlockPhysicsHandler.class,helper.getLevel()).orElse(null);
        if(handler==null || !(handler.getLevel() instanceof RBPLevel level)) { helper.fail("Native RBP world profile inactive"); return; }
        int removed=FixturePlacement.cleanEmptyTemplate(helper.getLevel(),helper.absolutePos(BlockPos.ZERO),helper.absolutePos(new BlockPos(63,319,63)));
        com.mojang.logging.LogUtils.getLogger().info("Structural fixture {} origin={} stale pending entities removed={}",kind,helper.absolutePos(BlockPos.ZERO),removed);
        Map<BlockPos,BlockState> expected=new LinkedHashMap<>();
        // Template-relative Y=0 is a deliberately unmanaged ground anchor, not an unbreakable building frame.
        for(int x=0;x<64;x++) for(int z=0;z<64;z++) helper.setBlock(new BlockPos(x,0,z),Blocks.BEDROCK);
        var module=new CityPlanner(7182).structuralModule(kind);
        int minX=Integer.MAX_VALUE,minZ=Integer.MAX_VALUE;
        for(var p:module) for(int x:new int[]{p.box().x0(),p.box().x1()-1}) for(int z:new int[]{p.box().z0(),p.box().z1()-1}) {
            var turned=new BlockPos(x,0,z).rotate(rotation);
            minX=Math.min(minX,turned.getX()); minZ=Math.min(minZ,turned.getZ());
        }
        for(CityPlanner.Placement p:module) {
            var b=p.box(); BlockState state=CityPalette.state(p.material()).rotate(rotation);
            for(int y=b.y0();y<b.y1();y++) for(int z=b.z0();z<b.z1();z++) for(int x=b.x0();x<b.x1();x++) {
                BlockPos turned=new BlockPos(x,y,z).rotate(rotation);
                BlockPos local=turned.offset(8-minX,49,8-minZ);
                BlockPos absolute=helper.absolutePos(local);
                expected.put(absolute,state);
            }
        }
        // Assemble finalized geometry bottom-up. Do not briefly place a solid shell, carve it,
        // and install foundations last: asynchronous RBP can legitimately condemn that intermediate state.
        List<BlockPos> assembly=new ArrayList<>(expected.keySet());
        assembly.sort(Comparator.<BlockPos>comparingInt(p->p.getY())
                .thenComparingInt(p->expected.get(p).is(Blocks.IRON_BLOCK)?0:1)
                .thenComparingInt(p->Math.min(Math.floorMod(p.getX()-helper.absolutePos(new BlockPos(8,0,8)).getX(),4),
                        Math.floorMod(p.getZ()-helper.absolutePos(new BlockPos(8,0,8)).getZ(),4))));
        for(BlockPos pos:assembly) FixturePlacement.set(helper.getLevel(),pos,expected.get(pos));
        List<BlockPos> candidates=expected.entrySet().stream().filter(e->!e.getValue().isAir()).map(Map.Entry::getKey).toList();
        int[] cursor={0},managed={0}; boolean[] failed={false};
        helper.onEachTick(()->{
            if(failed[0]) return;
            try {
                for(int n=0;n<64&&cursor[0]<candidates.size();n++,cursor[0]++) {
                    BlockPos pos=candidates.get(cursor[0]); var context=level.getBlockContext(pos);
                    if(!context.hasBlockDefinition()) throw new IllegalStateException("Unmanaged architectural block "+expected.get(pos)+" at "+pos);
                    managed[0]++;
                    var op=level.physics().physicsEngine().processBlock(level,context,
                            new BlockProcessingOptions(BlockProcessingDetail.NORMAL),result->{
                                if(result.operation()==ProcessedBlockOperation.CRUSH) throw new IllegalStateException("Crush predicted while checking "+pos);
                            });
                    if(op==ProcessedBlockOperation.FALL||op==ProcessedBlockOperation.CRUSH)
                        throw new IllegalStateException(kind+" predicts "+op+" at "+pos+" "+expected.get(pos)
                                +"; fixture-relative="+pos.subtract(helper.absolutePos(new BlockPos(8,49,8)))
                                +"; native weight="+level.physics().getBlockWeight(context)
                                +"; strength="+context.blockDefinition().physics().strength());
                }
                for(int n=0;n<Math.min(64,candidates.size());n++) {
                    BlockPos pos=candidates.get((int)((helper.getTick()*64+n)%candidates.size()));
                    if(!helper.getLevel().getBlockState(pos).equals(expected.get(pos)))
                        throw new IllegalStateException("Module changed during observation at "+pos);
                }
            } catch(RuntimeException error) { failed[0]=true; helper.fail(error.getMessage()); }
        });
        helper.runAtTickTime(start+1200,()->{
            if(failed[0]) return;
            if(cursor[0]<candidates.size()||managed[0]==0) { helper.fail("Native checks incomplete"); return; }
            for(var e:expected.entrySet()) if(!helper.getLevel().getBlockState(e.getKey()).equals(e.getValue())) {
                helper.fail("Module changed after 1200 ticks at "+e.getKey()); return;
            }
            failed[0]=true; // Close this round's per-tick observer before replacing its geometry.
            onSuccess.accept(java.util.Set.copyOf(expected.keySet()));
        });
    }
}
