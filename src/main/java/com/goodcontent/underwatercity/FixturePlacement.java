package com.goodcontent.underwatercity;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/** Harness-only placement: clearing a cell must clear pending block-entity NBT too.
 * Vanilla's equal-state early return can leave a pending DUMMY tag on an already-air cell.
 * This is not a production data-repair sweep or a runtime-log exemption.
 */
final class FixturePlacement {
    private FixturePlacement() {}
    static void set(ServerLevel level,BlockPos pos,BlockState state) {
        if(!state.hasBlockEntity()) {
            removeBlockEntity(level.getChunkAt(pos),pos);
        }
        level.setBlock(pos,state,2);
    }
    record TemplateBounds(BlockPos min,BlockPos max) {
        static TemplateBounds fromCorners(BlockPos a,BlockPos b) {
            return new TemplateBounds(new BlockPos(Math.min(a.getX(),b.getX()),Math.min(a.getY(),b.getY()),Math.min(a.getZ(),b.getZ())),
                    new BlockPos(Math.max(a.getX(),b.getX()),Math.max(a.getY(),b.getY()),Math.max(a.getZ(),b.getZ())));
        }
        boolean contains(BlockPos pos) {
            return pos.getX()>=min.getX()&&pos.getX()<=max.getX()&&pos.getY()>=min.getY()&&pos.getY()<=max.getY()
                    &&pos.getZ()>=min.getZ()&&pos.getZ()<=max.getZ();
        }
    }
    static int cleanEmptyTemplate(ServerLevel level,BlockPos a,BlockPos b) {
        var bounds=TemplateBounds.fromCorners(a,b);
        BlockPos min=bounds.min(),max=bounds.max();
        int removed=0;
        for(int cx=min.getX()>>4;cx<=max.getX()>>4;cx++)
            for(int cz=min.getZ()>>4;cz<=max.getZ()>>4;cz++) {
                if(!level.hasChunk(cx,cz)) throw new IllegalStateException("Fixture chunk unavailable");
                var chunk=level.getChunk(cx,cz);
                for(BlockPos pos:java.util.Set.copyOf(chunk.getBlockEntitiesPos())) {
                    if(!bounds.contains(pos)) continue;
                    if(!chunk.getBlockState(pos).hasBlockEntity()&&removeBlockEntity(chunk,pos)) removed++;
                }
            }
        return removed;
    }
    private static boolean removeBlockEntity(LevelChunk chunk,BlockPos pos) {
        boolean pending=chunk.pendingBlockEntities.remove(pos)!=null;
        boolean live=chunk.getBlockEntities().containsKey(pos);
        if(live) chunk.removeBlockEntity(pos);
        boolean removed=pending||live&&!chunk.getBlockEntities().containsKey(pos);
        if(removed) chunk.setUnsaved(true);
        return removed;
    }
}
