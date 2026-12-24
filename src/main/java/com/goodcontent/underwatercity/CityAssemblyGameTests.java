package com.goodcontent.underwatercity;

import com.goodcontent.underwatercity.planning.CityPlanner;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import com.mojang.datafixers.util.Either;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import xbigellx.rbp.internal.level.RBPLevel;
import xbigellx.rbp.internal.physics.*;
import xbigellx.realisticphysics.RealisticPhysics;

/** Complete final-raster envelopes; explicit structural fixtures, NOT ordinary player loading. */
@PrefixGameTestTemplate(false)
public final class CityAssemblyGameTests {
    private CityAssemblyGameTests() {}
    @GameTest(templateNamespace=AbyssalCityMod.ID,template="probe",timeoutTicks=16000,batch="composed-cities")
    public static void bothCityStylesHaveSupportedComposedArchitecture(GameTestHelper helper) {
        var world=helper.getLevel().getServer().getLevel(HarnessCommands.DIMENSION);
        if(world==null) { helper.fail("Abyssal world missing"); return; }
        String expectedSeed=System.getProperty("abyssal.expectedSeed");
        if(expectedSeed==null||world.getSeed()!=Long.parseLong(expectedSeed)) {
            helper.fail("Authored fixture seed differs from native world: expected="+expectedSeed+", actual="+world.getSeed()); return;
        }
        var planner=new CityPlanner(world.getSeed()); List<ChunkPos> chunks=new ArrayList<>();
        Set<String> styles=new HashSet<>();
        for(int rx:new int[]{6,7}) {
            var city=planner.city(rx,7); var c=city.center(); styles.add(city.identity());
            for(int cx=Math.floorDiv(c.x()-96,16);cx<=Math.floorDiv(c.x()+96,16);cx++)
                for(int cz=Math.floorDiv(c.z()-96,16);cz<=Math.floorDiv(c.z()+96,16);cz++) chunks.add(new ChunkPos(cx,cz));
        }
        if(styles.size()!=2) { helper.fail("Both architectural styles required"); return; }
        var pending=new ArrayDeque<CompletableFuture<Either<ChunkAccess,ChunkHolder.ChunkLoadingFailure>>>();
        Set<ChunkPos> tickets=new HashSet<>(); Map<ChunkPos,byte[]> expected=new HashMap<>();
        List<BlockPos> settlingCells=new ArrayList<>(); Set<Integer> settlingRegions=new HashSet<>();
        int[] request={0},loaded={0},chunkIndex={0},cell={0},phase={0}; long[] settled={Long.MAX_VALUE},checked={0},managed={0},settleChecks={0}; boolean[] done={false};
        Runnable close=()->{ for(var p:tickets) world.setChunkForced(p.x,p.z,false); tickets.clear(); };
        helper.onEachTick(()->{
            if(done[0]) return;
            try {
                while(pending.size()<2&&request[0]<chunks.size()) {
                    var p=chunks.get(request[0]++); pending.add(world.getChunkSource().getChunkFuture(p.x,p.z,ChunkStatus.FULL,true));
                }
                if(!pending.isEmpty()&&pending.peek().isDone()) {
                    pending.remove().join().left().orElseThrow(); var p=chunks.get(loaded[0]++);
                    if(!world.getForcedChunks().contains(p.toLong())) { world.setChunkForced(p.x,p.z,true); tickets.add(p); }
                }
                if(loaded[0]<chunks.size()) return;
                if(settled[0]==Long.MAX_VALUE) {
                    settled[0]=Long.MIN_VALUE;
                    com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_COMPOSED_STAGE seed={} stage=sweep chunks={}",world.getSeed(),chunks.size());
                }
                var handler=RealisticPhysics.physicsManager().findPhysicsHandler(BlockPhysicsHandler.class,world).orElseThrow();
                var nativeLevel=(RBPLevel)handler.getLevel();
                if(phase[0]==1) {
                    // GameTest servers have no ordinary players. Do not infer active
                    // native physics from enabled configuration or elapsed ticks:
                    // explicitly drive bounded native engine work during every tick.
                    long settleSlice=System.nanoTime();
                    for(int n=0;n<128&&(n==0||System.nanoTime()-settleSlice<20_000_000L);n++) {
                        var pos=settlingCells.get((int)((settleChecks[0]*104729L)%settlingCells.size()));
                        if(world.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)==null)
                            throw new IllegalStateException("Settling native envelope unavailable at "+pos);
                        var operation=nativeLevel.physics().physicsEngine().processBlock(nativeLevel,nativeLevel.getBlockContext(pos),
                                new BlockProcessingOptions(BlockProcessingDetail.NORMAL),result->{
                                    if(result.operation()==ProcessedBlockOperation.CRUSH) throw new IllegalStateException("Settling composed crush at "+pos);
                                });
                        if(operation==ProcessedBlockOperation.FALL||operation==ProcessedBlockOperation.CRUSH)
                            throw new IllegalStateException("Settling native city predicts "+operation+" at "+pos);
                        settleChecks[0]++; settlingRegions.add(Math.floorDiv(pos.getX(),CityPlanner.REGION));
                    }
                    if(helper.getTick()-settled[0]<1200) return;
                    if(settleChecks[0]<1200||settlingRegions.size()!=2) throw new IllegalStateException("Native settling work did not cover both styles");
                    phase[0]=2; chunkIndex[0]=0; cell[0]=0;
                    com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_COMPOSED_STAGE seed={} stage=resweep settled_native_checks={} settled_styles={}",world.getSeed(),settleChecks[0],settlingRegions.size());
                }
                int scans=0,physics=0;
                long sliceStart=System.nanoTime();
                // Keep the synthetic full-envelope sweep cooperative too. This
                // is not a gameplay-performance verdict or a warning exemption.
                while(chunkIndex[0]<chunks.size()&&scans<20000&&physics<128&&System.nanoTime()-sliceStart<20_000_000L) {
                    var cp=chunks.get(chunkIndex[0]);
                    byte[] voxel=expected.computeIfAbsent(cp,p->planner.chunk(p.x,p.z).rasterize(p.x,p.z));
                    if(cell[0]==voxel.length) { cell[0]=0; chunkIndex[0]++; continue; }
                    int index=cell[0]++; scans++;
                    byte material=voxel[index]; if(material<0) continue;
                    var pos=new BlockPos(cp.x*16+index%16,CityPlanner.MIN_Y+index/256,cp.z*16+(index/16)%16);
                    // No implicit world loading during comparison or stability scanning.
                    var actualChunk=world.getChunkSource().getChunkNow(cp.x,cp.z);
                    if(actualChunk==null) throw new IllegalStateException("Explicit structural envelope unavailable at "+cp);
                    var state=actualChunk.getBlockState(pos); var target=CityPalette.state(CityPlanner.Material.values()[material]);
                    if(!state.equals(target)) throw new IllegalStateException("Complete composed geometry differs at "+pos+": expected "+target+", got "+state+", phase="+phase[0]);
                    // Inspect the real map without getBlockEntity(), which could
                    // lazily create an instance and conceal the original defect.
                    if(state.hasBlockEntity()) {
                        var entity=actualChunk.getBlockEntities().get(pos);
                        if(entity==null||!entity.getType().isValid(state)||actualChunk.pendingBlockEntities.containsKey(pos))
                            throw new IllegalStateException("Generated furnishing lacks valid actual block entity or retains pending NBT at "+pos+", phase="+phase[0]);
                    }
                    if(phase[0]==2) continue;
                    checked[0]++;
                    if(state.isAir()||state.is(Blocks.WATER)||state.is(Blocks.POWERED_RAIL)||state.is(Blocks.REDSTONE_BLOCK)) continue;
                    physics++; managed[0]++; settlingCells.add(pos);
                    var context=nativeLevel.getBlockContext(pos);
                    if(!context.hasBlockDefinition()) throw new IllegalStateException("Unmanaged composed architecture "+state+" at "+pos);
                    var operation=nativeLevel.physics().physicsEngine().processBlock(nativeLevel,context,new BlockProcessingOptions(BlockProcessingDetail.NORMAL),result->{
                        if(result.operation()==ProcessedBlockOperation.CRUSH) throw new IllegalStateException("Composed crush at "+pos);
                    });
                    if(operation==ProcessedBlockOperation.FALL||operation==ProcessedBlockOperation.CRUSH) throw new IllegalStateException("Composed city predicts "+operation+" for "+state+" at "+pos);
                }
                if(chunkIndex[0]==chunks.size()) {
                    if(phase[0]==0) {
                        phase[0]=1; settled[0]=helper.getTick();
                        com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_COMPOSED_STAGE seed={} stage=settle authored_cells={} native_structural_cells={}",world.getSeed(),checked[0],managed[0]);
                    }
                    else if(phase[0]==2) {
                        if(managed[0]<50000||checked[0]<managed[0]) throw new IllegalStateException("Complete envelope coverage unexpectedly small");
                        com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_COMPOSED_FULL seed={} styles={} chunks={} authored_cells={} native_structural_cells={} settled_ticks=1200 settled_native_checks={} settled_styles={}",world.getSeed(),styles.size(),chunks.size(),checked[0],managed[0],settleChecks[0],settlingRegions.size());
                        done[0]=true; close.run(); helper.succeed();
                    }
                }
            } catch(RuntimeException error) { done[0]=true; close.run(); helper.fail(error.toString()); }
        });
        helper.runAtTickTime(15999,()->{ if(!done[0]) { done[0]=true; close.run(); helper.fail("Complete composed observation timed out"); } });
    }
}
