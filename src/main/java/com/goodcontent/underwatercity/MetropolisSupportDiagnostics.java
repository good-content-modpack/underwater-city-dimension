package com.goodcontent.underwatercity;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import xbigellx.rbp.internal.level.RBPLevel;
import xbigellx.rbp.internal.physics.ProcessedBlockOperation;
import xbigellx.realisticphysics.internal.util.ExtendedDirection;
import xbigellx.realisticphysics.internal.level.block.RPBlockContext;

/** Bounded, failed-run observations only. Never scans, requests chunks or changes acceptance. */
public final class MetropolisSupportDiagnostics {
    private MetropolisSupportDiagnostics() {}
    private static String field(Supplier<?> getter) {
        try {return String.valueOf(getter.get());}
        catch(RuntimeException|LinkageError unavailable) {return "UNAVAILABLE("+unavailable.getClass().getSimpleName()+")";}
    }
    private static void log(String text) {
        com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_SUPPORT_DIAGNOSTIC {}",text);
    }
    private static boolean loaded(ServerLevel world,BlockPos pos) {
        return world.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)!=null;
    }
    public static void emitCallback(ServerLevel world,RBPLevel level,BlockPos caller,RPBlockContext crushed,int phase) {
        try {
            BlockPos actual=crushed.pos();
            log("operation=CRUSH phase="+phase+" caller="+caller.toShortString()
                +" actual_crushed="+actual.toShortString()+" callback_state="+field(crushed::blockState)
                +" observation=during_original_processBlock_callback second_scan=false chunk_requests=false"
                +" neighborhood_center=actual_crushed");
            // The callback context belongs to a traversed node, not necessarily
            // the caller. Observe exactly that node and its 26 neighbors, using
            // the existing non-requesting FULL guard for every native read.
            observe(world,level,actual,actual,null);
            for(ExtendedDirection direction:ExtendedDirection.values())
                observe(world,level,actual,actual.offset(direction.getNormal()),direction);
        } catch(RuntimeException|LinkageError unavailable) {
            // Even logging failure must not replace the caller's original CRUSH throw.
            try {log("caller="+caller.toShortString()+" observation=during_original_processBlock_callback"
                +" diagnostic=UNAVAILABLE("+unavailable.getClass().getSimpleName()+")");}
            catch(RuntimeException|LinkageError ignored) { /* Preserve the original acceptance failure. */ }
        }
    }
    public static void emit(ServerLevel world,RBPLevel level,BlockPos root,ProcessedBlockOperation operation,int phase) {
        try {
            log("operation="+operation+" phase="+phase+" root="+root.toShortString()
                +" observation=after_unchanged_processBlock second_scan=false chunk_requests=false");
            observe(world,level,root,root,null);
            for(ExtendedDirection direction:ExtendedDirection.values()) {
                BlockPos pos=root.offset(direction.getNormal());
                observe(world,level,root,pos,direction);
            }
        } catch(RuntimeException|LinkageError unavailable) {
            // Diagnostic failure must not replace or catch the caller's original FALL/CRUSH throw.
            try {log("root="+root.toShortString()+" diagnostic=UNAVAILABLE("+unavailable.getClass().getSimpleName()+")");}
            catch(RuntimeException|LinkageError ignored) { /* Preserve the caller's original acceptance failure. */ }
        }
    }
    private static void observe(ServerLevel world,RBPLevel level,BlockPos root,BlockPos pos,ExtendedDirection direction) {
        try {observeFields(world,level,root,pos,direction);}
        catch(RuntimeException|LinkageError unavailable) {
            log("root="+root.toShortString()+" at="+pos.toShortString()+" direction="+(direction==null?"ROOT":direction)
                +" fields=UNAVAILABLE("+unavailable.getClass().getSimpleName()+")");
        }
    }
    private static void observeFields(ServerLevel world,RBPLevel level,BlockPos root,BlockPos pos,ExtendedDirection direction) {
        String head="root="+root.toShortString()+" at="+pos.toShortString()+" direction="+(direction==null?"ROOT":direction);
        if(!loaded(world,pos)) {log(head+" fields=UNAVAILABLE(server_FULL_not_loaded)");return;}
        var chunk=world.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        String state=field(()->chunk.getBlockState(pos));
        // All native context reads are preceded by a non-requesting server FULL check.
        var context=level.getBlockContext(pos);
        var definition=context.blockDefinition();
        String properties=definition==null?" definition=NONE support=UNAVAILABLE(no_definition) beam=UNAVAILABLE(no_definition) mass=UNAVAILABLE(no_definition) strength=UNAVAILABLE(no_definition) attach=UNAVAILABLE(no_definition) diagonal=UNAVAILABLE(no_definition) hang=UNAVAILABLE(no_definition)":
            " definition=PRESENT support="+field(()->definition.physics().supportStrength())
            +" beam="+field(()->definition.physics().beamStrength())+" mass="+field(()->definition.physics().mass())
            +" strength="+field(()->definition.physics().strength())+" attach="+field(()->definition.physics().canAttach())
            +" diagonal="+field(()->definition.physics().canAttachDiagonally())+" hang="+field(()->definition.physics().canHang());
        String touching=direction==null?"NOT_APPLICABLE":!loaded(world,root)?"UNAVAILABLE(root_FULL_not_loaded)":
            field(()->level.physicsHelper().isBlockFaceTouchingNeighbour(level.getBlockContext(root),direction,
                level.getBlockContext(root).hasBlockDefinition()&&level.getBlockContext(root).blockDefinition().physics().canAttachDiagonally()));
        BlockPos below=pos.below();
        String fallable=loaded(world,below)?field(()->level.physicsHelper().canBlockBeFallenInto(below)):"UNAVAILABLE(below_FULL_not_loaded)";
        log(head+" state="+state+properties+" effective_weight="+field(()->level.physics().getBlockWeight(context))
            +" scheduled="+field(()->level.blockOperationScheduler().isAnyOperationScheduled(pos))
            // The public isBlockUnstable getter removes expired entries. Calling it would
            // violate this observer's no-stability-mutation contract; no private-field fallback.
            +" unstable=UNAVAILABLE(public_getter_mutates_expired_flags)"
            +" below_fallable="+fallable+" root_face_touch="+touching);
    }
}
