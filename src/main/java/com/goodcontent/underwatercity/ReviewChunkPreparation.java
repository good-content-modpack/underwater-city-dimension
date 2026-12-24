package com.goodcontent.underwatercity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkStatus;

/** Explicit, bounded fixture-only loading before camera relocation; no actor discovery. */
public final class ReviewChunkPreparation {
    private static final TicketType<ChunkPos> TICKET=TicketType.create("abyssal_review",Comparator.<ChunkPos>comparingLong(pos->pos.toLong()));
    private static final Set<ChunkPos> owned=new LinkedHashSet<>();
    private ReviewChunkPreparation() {}
    public static void place(ServerPlayer player,int scene) {
        if(!Boolean.getBoolean("abyssal.harness")||!Boolean.getBoolean("abyssal.review")) throw new IllegalStateException("Review preparation requires harness properties");
        var world=player.server.getLevel(HarnessCommands.DIMENSION);
        if(world==null) throw new IllegalStateException("Missing review world");
        var camera=ReviewScenes.camera(world.getSeed(),scene);
        var center=new ChunkPos(Math.floorDiv((int)Math.floor(camera.x()),16),Math.floorDiv((int)Math.floor(camera.z()),16));
        if(owned.add(center)) world.getChunkSource().addRegionTicket(TICKET,center,2,center);
        var pending=new ArrayList<ChunkPos>();
        for(int z=-1;z<=1;z++) for(int x=-1;x<=1;x++) pending.add(new ChunkPos(center.x+x,center.z+z));
        poll(world,player.getUUID(),scene,pending,new ArrayList<>(),0);
    }
    private static void poll(ServerLevel world,UUID player,int scene,ArrayList<ChunkPos> pending,ArrayList<CompletableFuture<?>> flights,int ticks) {
        if(ticks>=600) throw new IllegalStateException("Bounded native review preparation timed out");
        flights.removeIf(future->{ if(!future.isDone()) return false; future.join(); return true; });
        while(flights.size()<2&&!pending.isEmpty()) {
            var pos=pending.remove(0);
            flights.add(world.getChunkSource().getChunkFuture(pos.x,pos.z,ChunkStatus.FULL,true));
        }
        if(!pending.isEmpty()||!flights.isEmpty()) {
            world.getServer().tell(new TickTask(world.getServer().getTickCount()+1,()->poll(world,player,scene,pending,flights,ticks+1)));
            return;
        }
        var camera=ReviewScenes.camera(world.getSeed(),scene);
        int cx=Math.floorDiv((int)Math.floor(camera.x()),16),cz=Math.floorDiv((int)Math.floor(camera.z()),16);
        for(int z=-1;z<=1;z++) for(int x=-1;x<=1;x++)
            if(world.getChunkSource().getChunkNow(cx+x,cz+z)==null) {
                world.getServer().tell(new TickTask(world.getServer().getTickCount()+1,()->poll(world,player,scene,pending,flights,ticks+1)));
                return;
            }
        var actual=world.getServer().getPlayerList().getPlayer(player);
        if(actual==null) throw new IllegalStateException("Review player unavailable after preparation");
        ReviewScenes.place(actual,scene);
        com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_REVIEW_PREPARED scene={} explicit_full_chunks=9 max_in_flight=2",scene);
    }
    public static void release(ServerLevel world) {
        for(var center:owned) world.getChunkSource().removeRegionTicket(TICKET,center,2,center);
        com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_REVIEW_TICKETS_RELEASED centers={}",owned.size());
        owned.clear();
    }
}
