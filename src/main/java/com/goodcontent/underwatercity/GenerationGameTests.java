package com.goodcontent.underwatercity;

import com.goodcontent.underwatercity.planning.CityPlanner;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.fml.ModList;

@PrefixGameTestTemplate(false)
public final class GenerationGameTests {
    private GenerationGameTests() {}
    @GameTest(templateNamespace=AbyssalCityMod.ID,template="probe",timeoutTicks=100,batch="spawn-policy")
    public static void runtimeNaturalSpawnListsAreEmpty(GameTestHelper helper) {
        var world=helper.getLevel().getServer().getLevel(HarnessCommands.DIMENSION);
        if(world==null) { helper.fail("Abyssal dimension missing"); return; }
        var generator=world.getChunkSource().getGenerator();
        for(var biome:generator.getBiomeSource().possibleBiomes())
            for(var category:net.minecraft.world.entity.MobCategory.values()) for(int y:new int[]{-31,1,65,129,225})
                if(!generator.getMobsAt(biome,world.structureManager(),category,new BlockPos(6639,y,7708)).unwrap().isEmpty()) {
                    helper.fail("Inherited runtime spawning remains enabled for "+category+" at "+y); return;
                }
        helper.succeed();
    }
    @GameTest(templateNamespace=AbyssalCityMod.ID,template="probe",timeoutTicks=2400,batch="seams")
    public static void partialThenShuffledNineChunksMatchWithoutReconstruction(GameTestHelper helper) {
        if(!ModList.get().isLoaded("c2me")) { helper.fail("C2ME required"); return; }
        var world=helper.getLevel().getServer().getLevel(HarnessCommands.DIMENSION);
        if(world==null) { helper.fail("Abyssal dimension missing"); return; }
        var planner=new CityPlanner(world.getSeed()); var center=planner.center(8,9);
        int cx=Math.floorDiv(center.x(),16),cz=Math.floorDiv(center.z(),16),size=16*16*(CityPlanner.MAX_Y-CityPlanner.MIN_Y);
        var futures=new java.util.ArrayList<java.util.concurrent.CompletableFuture<com.mojang.datafixers.util.Either<net.minecraft.world.level.chunk.ChunkAccess,net.minecraft.server.level.ChunkHolder.ChunkLoadingFailure>>>();
        byte[][] plans=new byte[9][];
        for(int i=0;i<9;i++) { futures.add(null); plans[i]=planner.chunk(cx+i%3-1,cz+i/3-1).rasterize(cx+i%3-1,cz+i/3-1); }
        futures.set(0,world.getChunkSource().getChunkFuture(cx-1,cz-1,ChunkStatus.FULL,true));
        int[] cursor={0},stage={0}; boolean[] done={false}; BlockPos[] removed={null}; long[] editedAt={0};
        helper.onEachTick(()->{
            if(done[0]) return;
            try {
                if(stage[0]==2) {
                    if(!world.getBlockState(removed[0]).isAir()) throw new IllegalStateException("Repeated FULL request reconstructed destroyed frame");
                    if(helper.getTick()-editedAt[0]>=100) { done[0]=true; helper.succeed(); }
                    return;
                }
                int limit=(stage[0]==0?1:9)*size;
                for(int n=0;n<4096&&cursor[0]<limit;n++,cursor[0]++) {
                    int which=cursor[0]/size,index=cursor[0]%size;
                    var future=futures.get(which); if(future==null||!future.isDone()) return;
                    var chunk=future.join().left().orElseThrow();
                    int x=(cx+which%3-1)*16+index%16,z=(cz+which/3-1)*16+(index/16)%16,y=CityPlanner.MIN_Y+index/256;
                    byte m=plans[which][index];
                    var expected=m<0?AbyssalChunkGenerator.background(y):CityPalette.state(CityPlanner.Material.values()[m]);
                    var pos=new BlockPos(x,y,z); var actual=chunk.getBlockState(pos);
                    if(!actual.equals(expected)) throw new IllegalStateException("Native partial/shuffled seam differs at "+pos);
                    if(removed[0]==null&&actual.is(net.minecraft.world.level.block.Blocks.IRON_BLOCK)) removed[0]=pos;
                }
                if(cursor[0]==size&&stage[0]==0) {
                    // The first FULL chunk is checked before requesting the remaining neighbors.
                    for(int i:new int[]{8,4,2,6,1,7,3,5}) futures.set(i,world.getChunkSource().getChunkFuture(cx+i%3-1,cz+i/3-1,ChunkStatus.FULL,true));
                    stage[0]=1;
                } else if(cursor[0]==9*size) {
                    if(removed[0]==null) throw new IllegalStateException("Fixture contains no frame to destroy");
                    world.destroyBlock(removed[0],false);
                    for(int i=8;i>=0;i--) world.getChunkSource().getChunkFuture(cx+i%3-1,cz+i/3-1,ChunkStatus.FULL,true);
                    editedAt[0]=helper.getTick(); stage[0]=2;
                }
            } catch(RuntimeException error) { done[0]=true; helper.fail(error.toString()); }
        });
    }
    @GameTest(templateNamespace=AbyssalCityMod.ID,template="probe",timeoutTicks=1200,batch="generation")
    public static void adjacentCityChunksMatchPlan(GameTestHelper helper) {
        if(!ModList.get().isLoaded("c2me")) { helper.fail("C2ME is required for native generation gate"); return; }
        var level=helper.getLevel().getServer().getLevel(HarnessCommands.DIMENSION);
        if(level==null) { helper.fail("Prototype dimension missing"); return; }
        CityPlanner planner=new CityPlanner(level.getSeed());
        var c=planner.center(0,0); int cx=Math.floorDiv(c.x(),16),cz=Math.floorDiv(c.z(),16);
        // Explicit fixture generation requests are allowed; runtime gameplay schedulers must not do this.
        var a=level.getChunkSource().getChunkFuture(cx,cz,ChunkStatus.FULL,true);
        var b=level.getChunkSource().getChunkFuture(cx+1,cz,ChunkStatus.FULL,true);
        byte[][] expected={planner.chunk(cx,cz).rasterize(cx,cz),planner.chunk(cx+1,cz).rasterize(cx+1,cz)};
        int[] cursor={0},arenaCursor={0},removed={0}; boolean[] finished={false};
        var arena=new java.util.ArrayDeque<java.util.concurrent.CompletableFuture<com.mojang.datafixers.util.Either<net.minecraft.world.level.chunk.ChunkAccess,net.minecraft.server.level.ChunkHolder.ChunkLoadingFailure>>>();
        helper.onEachTick(()->{
            if(finished[0]) return;
            try {
                // Prepare authored empty test terrain asynchronously, not via a long main-thread
                // BeforeBatch stall. Otherwise vanilla template clearing encounters village DUMMY NBT.
                while(arena.size()<2&&arenaCursor[0]<200) {
                    int index=arenaCursor[0]++;
                    arena.add(helper.getLevel().getChunkSource().getChunkFuture(index/5,index%5,ChunkStatus.FULL,true));
                }
                if(!arena.isEmpty()&&arena.peek().isDone()) {
                    var chunk=arena.remove().join().left().orElseThrow();
                    for(BlockPos pos:java.util.Set.copyOf(chunk.getBlockEntitiesPos())) {
                        FixturePlacement.set(helper.getLevel(),pos,net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()); removed[0]++;
                    }
                }
                if(arenaCursor[0]<200||!arena.isEmpty()||!a.isDone()||!b.isDone()) return;
                if(cursor[0]==0) com.mojang.logging.LogUtils.getLogger().info("Prepared empty native fixture arena asynchronously; generated container cells cleared={}",removed[0]);
                var chunks=new net.minecraft.world.level.chunk.ChunkAccess[]{a.join().left().orElseThrow(),b.join().left().orElseThrow()};
                for(int n=0;n<4096&&cursor[0]<2*expected[0].length;n++,cursor[0]++) {
                    int which=cursor[0]/expected[0].length,index=cursor[0]%expected[0].length;
                    int x=index%16,z=(index/16)%16,y=CityPlanner.MIN_Y+index/256;
                    byte m=expected[which][index];
                    var state=m<0?AbyssalChunkGenerator.background(y):CityPalette.state(CityPlanner.Material.values()[m]);
                    var pos=new BlockPos((cx+which)*16+x,y,cz*16+z);
                    if(!chunks[which].getBlockState(pos).equals(state)) throw new IllegalStateException("Native chunk differs from plan at "+pos+": expected "+state+", got "+chunks[which].getBlockState(pos));
                }
                if(cursor[0]==2*expected[0].length) { finished[0]=true; helper.succeed(); }
            } catch(RuntimeException error) { finished[0]=true; helper.fail(error.toString()); }
        });
    }
}
