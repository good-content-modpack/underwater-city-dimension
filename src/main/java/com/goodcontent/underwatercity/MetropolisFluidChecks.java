package com.goodcontent.underwatercity;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

/** Bounded vanilla-flow control, not a new fluid system or pressure model. */
public final class MetropolisFluidChecks {
    private static final Set<ServerLevel> started=Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Set<ServerLevel> verified=Collections.newSetFromMap(new IdentityHashMap<>());
    private MetropolisFluidChecks() {}
    /** Call after an explicitly requested fixture chunk is FULL. Never requests or forces a chunk. */
    public static void start(GameTestHelper helper,ServerLevel world,int chunkX,int chunkZ) {
        if(!started.add(world))return;
        if(world.getChunkSource().getChunkNow(chunkX,chunkZ)==null)throw new IllegalStateException("Fluid control requires already-loaded fixture chunk");
        BlockPos base=new BlockPos(chunkX*16+4,240,chunkZ*16+4);
        Map<BlockPos,BlockState> before=new LinkedHashMap<>();
        for(int y=0;y<2;y++)for(int z=0;z<3;z++)for(int x=0;x<7;x++) {
            BlockPos p=base.offset(x,y,z);var old=world.getBlockState(p);
            if(!old.isAir())throw new IllegalStateException("Fluid control overlaps authored city at "+p);
            before.put(p,old);
            boolean wall=y==0||x==0||x==6||z==0||z==2;
            FixturePlacement.set(world,p,wall?Blocks.BEDROCK.defaultBlockState():Blocks.AIR.defaultBlockState());
        }
        BlockPos source=base.offset(1,1,1),flowing=base.offset(2,1,1),glass=base.offset(3,1,1),dry=base.offset(4,1,1);
        FixturePlacement.set(world,glass,CityPalette.state(com.goodcontent.underwatercity.planning.CityPlanner.Material.GLASS));
        FixturePlacement.set(world,source,Blocks.WATER.defaultBlockState());
        world.scheduleTick(source,Fluids.WATER,1);
        helper.runAtTickTime(helper.getTick()+20,()->{
            try {
                if(!world.getFluidState(flowing).is(FluidTags.WATER)||world.getFluidState(flowing).isSource())
                    throw new IllegalStateException("Real scheduled vanilla source failed to flow into open control cell");
                if(!world.getFluidState(dry).isEmpty())throw new IllegalStateException("Real generated glass failed fluid seal control");
                verified.add(world);
                com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_METROPOLIS_FLUID seed={} source_flow=true glass_seal=true fixture_restored=true generated_source_interfaces={}",world.getSeed(),MetropolisChunkGenerator.postprocessedSources());
            } catch(RuntimeException error) {helper.fail(error.toString());}
            finally {before.forEach((p,s)->FixturePlacement.set(world,p,s));}
        });
    }
    public static void requireVerified(ServerLevel world) {
        if(!verified.contains(world)||MetropolisChunkGenerator.postprocessedSources()<=0)
            throw new IllegalStateException("Native fluid control / generated source-interface activation missing");
    }
}
