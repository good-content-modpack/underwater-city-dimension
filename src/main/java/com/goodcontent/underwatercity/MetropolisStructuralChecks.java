package com.goodcontent.underwatercity;

import com.goodcontent.underwatercity.planning.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import com.mojang.datafixers.util.Either;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.*;
import net.minecraftforge.fml.ModList;
import xbigellx.rbp.internal.level.RBPLevel;
import xbigellx.rbp.internal.physics.*;
import xbigellx.realisticphysics.RealisticPhysics;

/** Complete v12 city envelope. Explicit forced mechanical fixture, never ordinary-loading proof. */
public final class MetropolisStructuralChecks {
    private MetropolisStructuralChecks() {}
    public static void run(GameTestHelper helper,ServerLevel world) {
        try {
            if(!ModList.get().isLoaded("rbp")||!ModList.get().isLoaded("c2me")) throw new IllegalStateException("Pinned structural provider profile required");
            RBPLevel nativeLevel=nativeLevel(world);controls(helper);
            new Sweep(helper,world,nativeLevel).start();
        } catch(RuntimeException failure) { helper.fail(failure.toString()); }
    }
    private static RBPLevel nativeLevel(ServerLevel world) {
        var handler=RealisticPhysics.physicsManager().findPhysicsHandler(BlockPhysicsHandler.class,world).orElseThrow();
        return (RBPLevel)handler.getLevel();
    }
    private static void controls(GameTestHelper helper) {
        var world=helper.getLevel();var level=nativeLevel(world);
        // Relative zero is the live GameTest structure block. Use interior air
        // above it and retain the loaded, vacant, block-entity-free checks.
        BlockPos anchor=helper.absolutePos(new BlockPos(1,1,1)),standing=anchor.above();
        // The underground GameTest clearing can end against a deepslate wall.
        // A vacant cell there can still have lateral support. Require an air
        // shell around the entire falling control, including diagonal contacts.
        BlockPos floating=new BlockPos(anchor.getX()+4,240,anchor.getZ());
        var cells=new ArrayList<>(List.of(anchor,standing));
        for(BlockPos pos:BlockPos.betweenClosed(floating.offset(-1,-1,-1),floating.offset(1,1,1)))
            cells.add(pos.immutable());
        try (var fixture=MetropolisFluidChecks.snapshotVacant(world,cells)) {
            fixture.set(anchor,Blocks.BEDROCK.defaultBlockState());
            fixture.set(standing,Blocks.IRON_BLOCK.defaultBlockState());
            fixture.set(floating,Blocks.IRON_BLOCK.defaultBlockState());
            var context=level.getBlockContext(standing);
            if(!context.hasBlockDefinition()||context.blockDefinition().physics().strength()!=3200000
                ||!level.physics().physicsEngine().shouldForceBreakBlock(level,context,100000000))
                throw new IllegalStateException("Finite destructible authored frame control missing/conflicted");
            var result=level.physics().physicsEngine().processBlock(level,level.getBlockContext(floating),new BlockProcessingOptions(BlockProcessingDetail.NORMAL),ignored->{});
            if(result!=ProcessedBlockOperation.FALL) throw new IllegalStateException("Unsupported frame control must fall, not be immune: "+result);
        }
    }
    private static void log(String text) { com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_METROPOLIS {} dimension={}",text,HarnessCommands.DIMENSION.location()); }
    private static final class Sweep {
        final GameTestHelper helper;final ServerLevel world;final RBPLevel nativeLevel;final MetropolisPlanner planner;
        final AuthoredPaletteSpec.Profile palette;final List<MetropolisBlueprint.ChunkColumn> columns;
        final List<BlockPos> managedPositions=new ArrayList<>();final Set<ChunkPos> owned=new HashSet<>();
        final Map<ChunkPos,CompletableFuture<Either<ChunkAccess,ChunkHolder.ChunkLoadingFailure>>> pending=new LinkedHashMap<>();
        int requested,loaded,column,cell,phase;long authored,checks,settlingChecks,settleStart;byte[] raster;boolean done,fluidStarted;
        MetropolisSignPhysicsChecks signControls;
        MetropolisSignPhysicsChecks.Receipt signReceipt;
        final MetropolisFluidChecks fluid;
        final CityPlanner.Material[] materials=CityPlanner.Material.values();
        Sweep(GameTestHelper helper,ServerLevel world,RBPLevel nativeLevel) {
            this.helper=helper;this.world=world;this.nativeLevel=nativeLevel;this.fluid=new MetropolisFluidChecks(world);
            var generator=(MetropolisChunkGenerator)world.getChunkSource().getGenerator();planner=(MetropolisPlanner)generator.planner();palette=generator.paletteProfile();
            var b=planner.blueprint(0,0);
            // One-chunk explicit support-search margin; no hidden force-loading is counted as gameplay evidence.
            Set<MetropolisBlueprint.ChunkColumn> padded=new HashSet<>(b.columns());
            for(var c:b.columns()) for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++) padded.add(new MetropolisBlueprint.ChunkColumn(c.x()+dx,c.z()+dz));
            columns=padded.stream().sorted(Comparator.comparingInt(MetropolisBlueprint.ChunkColumn::z).thenComparingInt(MetropolisBlueprint.ChunkColumn::x)).toList();
        }
        void release() {
            try {fluid.close();}
            finally {try {if(signControls!=null)signControls.close();}
                finally {for(var p:owned) world.setChunkForced(p.x,p.z,false);owned.clear();}}
        }
        void fail(RuntimeException failure) {
            done=true;
            try {release();} catch(RuntimeException cleanup) {if(failure!=cleanup) failure.addSuppressed(cleanup);}
            helper.fail(failure.toString());
        }
        void start() {
            helper.onEachTick(()->{if(done)return;try {step();}catch(RuntimeException error){fail(error);}});
            helper.runAtTickTime(23998,()->{if(!done)fail(new IllegalStateException("Full v12 structural envelope timed out phase="+phase+" column="+column+" authored="+authored+" checks="+checks));});
        }
        void physical(BlockPos pos) {
            var context=nativeLevel.getBlockContext(pos);
            if(!context.hasBlockDefinition()) throw new IllegalStateException("Unmanaged v12 architecture "+world.getBlockState(pos)+" at "+pos);
            var operation=nativeLevel.physics().physicsEngine().processBlock(nativeLevel,context,new BlockProcessingOptions(BlockProcessingDetail.NORMAL),result->{
                if(result.operation()==ProcessedBlockOperation.CRUSH) {
                    MetropolisSupportDiagnostics.emitCallback(world,nativeLevel,pos,result.blockContext(),phase);
                    throw new IllegalStateException("v12 crush at "+pos);
                }
            });
            if(operation==ProcessedBlockOperation.FALL||operation==ProcessedBlockOperation.CRUSH) {
                MetropolisSupportDiagnostics.emit(world,nativeLevel,pos,operation,phase);
                throw new IllegalStateException("v12 unsupported "+operation+" "+world.getBlockState(pos)+" at "+pos+" phase="+phase);
            }
        }
        void step() {
            fluid.tick(helper.getTick());
            var iterator=pending.entrySet().iterator();
            while(iterator.hasNext()) {var e=iterator.next();if(e.getValue().isDone()) {e.getValue().join().left().orElseThrow();var p=e.getKey();if(!world.getForcedChunks().contains(p.toLong())) {world.setChunkForced(p.x,p.z,true);owned.add(p);}loaded++;iterator.remove();}}
            while(pending.size()<2&&requested<columns.size()) {var c=columns.get(requested++);var p=new ChunkPos(c.x(),c.z());pending.put(p,world.getChunkSource().getChunkFuture(p.x,p.z,ChunkStatus.FULL,true));}
            if(loaded<columns.size())return;
            if(signReceipt==null) {
                var fixture=columns.get(0);
                if(signControls==null)signControls=new MetropolisSignPhysicsChecks(helper,world,nativeLevel,fixture.x(),fixture.z());
                signReceipt=signControls.step();
                if(signReceipt==null)return;
                signReceipt.requireVerified();
                log("stage=sign-controls "+signReceipt.logFields());
            }
            if(!fluidStarted) {var first=columns.get(0);fluid.start(helper.getTick(),first.x(),first.z());fluidStarted=true;}
            if(phase==1) {
                long began=System.nanoTime();
                for(int n=0;n<64&&(n==0||System.nanoTime()-began<20_000_000L);n++) {
                    BlockPos pos=managedPositions.get((int)((settlingChecks*104729L)%managedPositions.size()));
                    if(world.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)==null)throw new IllegalStateException("Forced envelope disappeared during settling");
                    physical(pos);settlingChecks++;
                }
                if(helper.getTick()-settleStart<1200)return;
                phase=2;column=0;cell=0;raster=null;
                log("stage=structure-resweep seed="+world.getSeed()+" settling_checks="+settlingChecks);
            }
            int reads=0,physics=0;long began=System.nanoTime();
            // Seed 7182 alone needs over 2.2M physics calls: 64 per tick cannot
            // complete in 24k ticks. Batch more cells within the same 20 ms slice;
            // retain the full scan, 1,200 settling ticks, resweep and hard deadline.
            while(column<columns.size()&&reads<100000&&physics<512&&(reads==0||System.nanoTime()-began<20_000_000L)) {
                var c=columns.get(column);
                if(raster==null) raster=planner.chunk(c.x(),c.z()).rasterize(c.x(),c.z());
                if(cell==raster.length) {column++;cell=0;raster=null;if(column%100==0)log("stage=structure-progress phase="+phase+" columns="+column+"/"+columns.size()+" native_checks="+checks);continue;}
                int at=cell++;reads++;byte material=raster[at];if(material<0)continue;
                var type=materials[material];BlockPos pos=new BlockPos(c.x()*16+at%16,CityPlanner.MIN_Y+at/256,c.z()*16+(at/16)%16);
                var actualChunk=world.getChunkSource().getChunkNow(c.x(),c.z());if(actualChunk==null)throw new IllegalStateException("Explicit structural chunk missing "+c);
                var actual=actualChunk.getBlockState(pos);var expected=CityPalette.state(type,palette);
                if(!actual.equals(expected))throw new IllegalStateException("v12 authored geometry changed "+pos+" expected="+expected+" actual="+actual+" phase="+phase);
                if(actual.hasBlockEntity()) {
                    var be=actualChunk.getBlockEntities().get(pos);
                    if(be==null||!be.getType().isValid(actual)||actualChunk.pendingBlockEntities.containsKey(pos))throw new IllegalStateException("v12 real block entity/pending NBT failure "+pos);
                }
                if(phase==2)continue;
                authored++;
                if(actual.isAir()||actual.is(Blocks.WATER)||actual.is(Blocks.POWERED_RAIL)||actual.is(Blocks.REDSTONE_BLOCK))continue;
                physical(pos);physics++;checks++;managedPositions.add(pos);
            }
            if(column==columns.size()) {
                if(phase==0) {
                    if(checks<100000||authored<checks)throw new IllegalStateException("Incomplete authored full-city envelope");
                    phase=1;settleStart=helper.getTick();log("stage=structure-settle authored_cells="+authored+" native_checks="+checks+" forced_chunks="+owned.size());
                } else {
                    fluid.requireVerified();
                    if(signReceipt==null)throw new IllegalStateException("Mandatory native sign controls missing");
                    signReceipt.requireVerified();
                    int loadedFinal=world.getChunkSource().getLoadedChunksCount();done=true;release();
                    if(!world.getForcedChunks().isEmpty())throw new IllegalStateException("Structural fixture leaked forced tickets");
                    log("scenario=structure version=12 seed="+world.getSeed()+" authored_cells="+authored+" native_checks="+checks+" settled_ticks=1200 settling_checks="+settlingChecks+" coverage=full forced_fixture=true ordinary_loading=false owned_tickets=0 fluid_control=true generated_source_interfaces="+MetropolisChunkGenerator.postprocessedSources(world)+" requested_chunks="+columns.size()+" loaded_chunks_final="+loadedFinal+" "+signReceipt.logFields());
                    helper.succeed();
                }
            }
        }
    }
}
