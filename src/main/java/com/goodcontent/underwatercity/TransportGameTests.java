package com.goodcontent.underwatercity;

import com.goodcontent.underwatercity.planning.CityPlanner;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import com.mojang.datafixers.util.Either;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Explicit fixture loading and ticket ownership; never used by gameplay actors. */
@PrefixGameTestTemplate(false)
public final class TransportGameTests {
    private TransportGameTests() {}
    @GameTest(templateNamespace=AbyssalCityMod.ID,template="probe",timeoutTicks=8000,batch="rail-journey")
    public static void vanillaMinecartTravelsBetweenOceanSeparatedCities(GameTestHelper helper) {
        var world=helper.getLevel().getServer().getLevel(HarnessCommands.DIMENSION);
        if(world==null) { helper.fail("Abyssal world missing"); return; }
        var planner=new CityPlanner(world.getSeed()); var a=planner.center(20,20); var b=planner.center(21,20);
        if(a.z()!=b.z()||b.x()-a.x()<800) { helper.fail("East transport must cross actual ocean separation"); return; }
        List<ChunkPos> path=new ArrayList<>();
        for(int cx=Math.floorDiv(a.x()-16,16);cx<=Math.floorDiv(b.x()+16,16);cx++)
            for(int cz=Math.floorDiv(a.z()-4,16);cz<=Math.floorDiv(a.z()+4,16);cz++) path.add(new ChunkPos(cx,cz));
        var pending=new ArrayDeque<CompletableFuture<Either<ChunkAccess,ChunkHolder.ChunkLoadingFailure>>>();
        int[] requested={0},loaded={0}; boolean[] done={false}; Minecart[] cart={null}; double[] lastX={a.x()+.5};
        Set<ChunkPos> ownedTickets=new HashSet<>();
        Runnable close=()->{ if(cart[0]!=null) cart[0].discard(); for(var p:ownedTickets) world.setChunkForced(p.x,p.z,false); ownedTickets.clear(); };
        helper.onEachTick(()->{
            if(done[0]) return;
            try {
                while(cart[0]==null&&pending.size()<2&&requested[0]<path.size()) {
                    var p=path.get(requested[0]++); pending.add(world.getChunkSource().getChunkFuture(p.x,p.z,ChunkStatus.FULL,true));
                }
                if(!pending.isEmpty()&&pending.peek().isDone()) {
                    pending.remove().join().left().orElseThrow(); var p=path.get(loaded[0]++);
                    if(!world.getForcedChunks().contains(p.toLong())) { world.setChunkForced(p.x,p.z,true); ownedTickets.add(p); }
                }
                if(loaded[0]<path.size()) return;
                if(cart[0]==null) {
                    for(int x=a.x();x<=b.x();x++) {
                        var rail=new BlockPos(x,-31,a.z());
                        if(!world.getBlockState(rail).is(Blocks.POWERED_RAIL)||!world.getBlockState(rail.below()).is(Blocks.REDSTONE_BLOCK))
                            throw new IllegalStateException("Native sealed route lacks powered rail/support at "+rail);
                        if(!world.getBlockState(rail.above()).isAir()) throw new IllegalStateException("Native rail headroom obstructed at "+rail);
                    }
                    cart[0]=new Minecart(world,a.x()+.5,-30.9375,a.z()+.5);
                    cart[0].setDeltaMovement(new Vec3(.2,0,0));
                    if(!world.addFreshEntity(cart[0])) throw new IllegalStateException("Native cart spawn rejected");
                    return;
                }
                double x=cart[0].getX(),delta=x-lastX[0]; lastX[0]=x;
                if(cart[0].isRemoved()||cart[0].isInWater()||cart[0].getY()<-32||Math.abs(cart[0].getZ()-(a.z()+.5))>.8)
                    throw new IllegalStateException("Cart left dry physical rail route");
                if(delta<-.01||delta>.55) throw new IllegalStateException("Cart reversed or skipped physical travel: "+delta);
                if(x>=b.x()-.5) { done[0]=true; close.run(); helper.succeed(); }
            } catch(RuntimeException error) { done[0]=true; close.run(); helper.fail(error.toString()); }
        });
        helper.runAtTickTime(7999,()->{ if(!done[0]) { done[0]=true; close.run(); helper.fail("Physical two-city rail journey timed out"); } });
    }
}
