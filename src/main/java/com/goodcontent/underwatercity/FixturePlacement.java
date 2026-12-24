package com.goodcontent.underwatercity;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** Harness-only placement: clearing a cell must clear pending block-entity NBT too.
 * Vanilla's equal-state early return can leave a pending DUMMY tag on an already-air cell.
 * This is not a production data-repair sweep or a runtime-log exemption.
 */
final class FixturePlacement {
    private FixturePlacement() {}
    static void set(ServerLevel level,BlockPos pos,BlockState state) {
        if(!state.hasBlockEntity()) {
            var chunk=level.getChunkAt(pos);
            chunk.pendingBlockEntities.remove(pos);
            chunk.removeBlockEntity(pos);
        }
        level.setBlock(pos,state,2);
    }
    static int cleanEmptyTemplate(ServerLevel level,BlockPos min,BlockPos max) {
        int removed=0;
        for(int cx=min.getX()>>4;cx<=max.getX()>>4;cx++)
            for(int cz=min.getZ()>>4;cz<=max.getZ()>>4;cz++) {
                if(!level.hasChunk(cx,cz)) throw new IllegalStateException("Fixture chunk unavailable");
                var chunk=level.getChunk(cx,cz);
                for(BlockPos pos:java.util.Set.copyOf(chunk.getBlockEntitiesPos())) {
                    if(pos.getX()<min.getX()||pos.getX()>max.getX()||pos.getY()<min.getY()||pos.getY()>max.getY()||pos.getZ()<min.getZ()||pos.getZ()>max.getZ()) continue;
                    if(!chunk.getBlockState(pos).hasBlockEntity()) {
                        chunk.pendingBlockEntities.remove(pos);
                        chunk.removeBlockEntity(pos); removed++;
                    }
                }
            }
        return removed;
    }
}
