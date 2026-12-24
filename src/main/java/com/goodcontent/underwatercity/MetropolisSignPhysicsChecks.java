package com.goodcontent.underwatercity;

import com.goodcontent.underwatercity.planning.MetropolisPlanner;
import com.mojang.datafixers.util.Either;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.material.Fluids;
import xbigellx.rbp.internal.level.RBPLevel;
import xbigellx.rbp.internal.physics.*;
import xbigellx.realisticphysics.RealisticPhysics;

/** Mandatory finite native controls. Explicit disposable fixture, never ordinary-loading proof. */
public final class MetropolisSignPhysicsChecks implements AutoCloseable {
    public record Receipt(int orientations,int mounted,int detached,int unsupported,int scopeNegatives,int crush,int fixtureCells,int restoredCells) {
        public void requireVerified() {
            if(orientations!=4||mounted!=4||detached!=4||unsupported!=4||scopeNegatives!=5||crush!=0||fixtureCells<=0||restoredCells!=fixtureCells)
                throw new IllegalStateException("Incomplete native sign controls: "+this);
        }
        public String logFields() {
            requireVerified();
            return "sign_shape_control=true sign_orientations="+orientations+" sign_mounted="+mounted+" sign_detached="+detached
                +" sign_unsupported="+unsupported+" sign_scope_negatives="+scopeNegatives+" sign_crush="+crush
                +" sign_fixture_restored=true sign_fixture_cells="+fixtureCells+" sign_fixture_restored_cells="+restoredCells+" sign_owned_tickets=0";
        }
    }
    private record Site(ServerLevel world,BlockPos pos) {}
    private final ServerLevel world,legacy,other;
    private final RBPLevel level;
    private final ChunkPos previewChunk;
    private final Map<ServerLevel,CompletableFuture<Either<ChunkAccess,ChunkHolder.ChunkLoadingFailure>>> pending=new LinkedHashMap<>();
    private final Set<ServerLevel> tickets=Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<Site,BlockState> before=new LinkedHashMap<>();
    private int orientations,mounted,detached,unsupported,scope,crush;
    private Receipt receipt;
    public MetropolisSignPhysicsChecks(GameTestHelper helper,ServerLevel world,RBPLevel level,int cx,int cz) {
        this(helper.getLevel(),world,level,cx,cz);
    }
    /** Same strict controls for a nonshipping production-loader probe using actual worlds. */
    public MetropolisSignPhysicsChecks(ServerLevel actualOther,ServerLevel world,RBPLevel level,int cx,int cz) {
        this.world=world;this.level=level;previewChunk=new ChunkPos(cx,cz);
        legacy=Objects.requireNonNull(world.getServer().getLevel(net.minecraft.resources.ResourceKey.create(
            net.minecraft.core.registries.Registries.DIMENSION,
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("abyssal_harness","control"))),"Harness-only vanilla control dimension missing");
        other=Objects.requireNonNull(actualOther,"Actual unrelated world missing");
        require(world.getChunkSource().getGenerator() instanceof MetropolisChunkGenerator,"Sign controls require actual v12 world");
        require(!(legacy.getChunkSource().getGenerator() instanceof AbyssalChunkGenerator),"Sign scope requires vanilla control generator");
        require(legacy!=world,"Sign control must be distinct from canonical Metropolis");
        require(other!=world&&other!=legacy&&!(other.getChunkSource().getGenerator() instanceof MetropolisChunkGenerator),"Sign scope requires actual unrelated helper world");
        for(ServerLevel target:List.of(legacy,other)) pending.put(target,target.getChunkSource().getChunkFuture(0,0,ChunkStatus.FULL,true));
    }
    private static void require(boolean ok,String reason) {if(!ok)throw new IllegalStateException(reason);}
    private static RBPLevel nativeLevel(ServerLevel world) {
        return (RBPLevel)RealisticPhysics.physicsManager().findPhysicsHandler(BlockPhysicsHandler.class,world).orElseThrow().getLevel();
    }
    private static LevelChunk loaded(ServerLevel w,BlockPos p) {
        LevelChunk chunk=w.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4);
        if(chunk==null)throw new IllegalStateException("Sign fixture requires already FULL chunk: "+w.dimension()+" "+p);
        return chunk;
    }
    private static void noQueued(ServerLevel w,RBPLevel rp,BlockPos p) {
        require(!rp.blockOperationScheduler().isAnyOperationScheduled(p),"Sign fixture has queued native operation "+p);
        loaded(w,p);
        for(var block:net.minecraft.core.registries.BuiltInRegistries.BLOCK)
            require(!w.getBlockTicks().hasScheduledTick(p,block)&&!w.getBlockTicks().willTickThisTick(p,block),"Sign fixture has scheduled/current block tick "+p);
        for(var fluid:net.minecraft.core.registries.BuiltInRegistries.FLUID)
            require(!w.getFluidTicks().hasScheduledTick(p,fluid)&&!w.getFluidTicks().willTickThisTick(p,fluid),"Sign fixture has scheduled/current fluid tick "+p);
    }
    private void reserve(ServerLevel w,BlockPos p) {
        var chunk=loaded(w,p);var state=chunk.getBlockState(p);
        require(state.isAir()&&state.getFluidState().isEmpty()&&!chunk.getBlockEntities().containsKey(p)&&!chunk.pendingBlockEntities.containsKey(p),"Sign fixture overlaps existing state/fluid/BE "+p);
        if(w==world) {
            var planner=(MetropolisPlanner)((MetropolisChunkGenerator)w.getChunkSource().getGenerator()).planner();
            require(planner.blueprint(0,0).materialAt(p.getX(),p.getY(),p.getZ()).isEmpty(),"Sign fixture overlaps authored raster "+p);
        }
        noQueued(w,nativeLevel(w),p);before.putIfAbsent(new Site(w,p.immutable()),state);
    }
    private void set(ServerLevel w,BlockPos p,BlockState state) {
        require(before.containsKey(new Site(w,p)),"Unreserved sign fixture mutation "+p);var chunk=loaded(w,p);
        if(!state.hasBlockEntity()) {chunk.pendingBlockEntities.remove(p);chunk.removeBlockEntity(p);}
        // Fixture-only KNOWN_SHAPE suppresses vanilla auto-drop on backing detach;
        // the real sign remains for the unchanged RBP NORMAL negative control.
        w.setBlock(p,state,18);
        require(chunk.getBlockState(p).equals(state),"Sign fixture placement failed "+p);
    }
    private static BlockState sign(Direction facing,boolean wet) {return Blocks.OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING,facing).setValue(SignBlock.WATERLOGGED,wet);}
    private void operation(BlockPos p,ProcessedBlockOperation expected) {
        var context=level.getBlockContext(p);require(context.hasBlockDefinition(),"Unmanaged native sign control");
        var physics=context.blockDefinition().physics();
        require(physics.supportStrength()==5000&&physics.strength()==5000&&physics.mass()==10&&physics.canAttach()&&!physics.canHang()&&!physics.canAttachDiagonally(),"Finite sign definition changed");
        var bounds=physics.extendedCollisionBounds();
        require(!bounds.up()&&!bounds.down()&&!bounds.north()&&!bounds.south()&&!bounds.east()&&!bounds.west(),"Sign collision-extension flags changed");
        var result=level.physics().physicsEngine().processBlock(level,context,new BlockProcessingOptions(BlockProcessingDetail.NORMAL),processed->{
            if(processed.operation()==ProcessedBlockOperation.CRUSH){crush++;throw new IllegalStateException("Sign control CRUSH at "+processed.blockContext().pos());}
        });
        require(result==expected,"Native finite sign expected "+expected+" got "+result+" at "+p);
    }
    private static void collisionUnchanged(ServerLevel w,RBPLevel rp,BlockPos p) {
        var state=loaded(w,p).getBlockState(p);
        var context=rp.getBlockContext(p);var expected=state.getCollisionShape(w,p).toAabbs();
        // Compare with the ORIGINAL collision-envelope/extension pipeline, not
        // raw shape alone: pre-existing provider extensions remain authoritative.
        if(context.hasBlockDefinition()) {
            var ext=context.blockDefinition().physics().extendedCollisionBounds();
            if(ext.isFullUnitCube()) expected=List.of(new net.minecraft.world.phys.AABB(0,0,0,1,1,1));
            else {
                Direction front=xbigellx.realisticphysics.internal.util.DirectionHelper.getRelativeDirection(
                    xbigellx.realisticphysics.internal.util.LevelUtil.getBlockOrientationOrDefault(state,Direction.NORTH),Direction.NORTH);
                expected=xbigellx.rbp.internal.util.BlockBoundsExtender.extendBounds(expected,Direction.DOWN,front,ext.up(),ext.down(),ext.north(),ext.east(),ext.south(),ext.west());
            }
        }
        require(rp.physicsHelper().getBlockCollisionBounds(context).equals(expected),"Sign adapter escaped original collision/extension scope "+w.dimension()+" "+state);
    }
    public Receipt step() {
        if(receipt!=null)return receipt;
        for(var e:pending.entrySet())if(!e.getValue().isDone())return null;
        for(var e:pending.entrySet()) {
            e.getValue().join().left().orElseThrow();
            if(!e.getKey().getForcedChunks().contains(new ChunkPos(0,0).toLong())){e.getKey().setChunkForced(0,0,true);tickets.add(e.getKey());}
        }
        RuntimeException failure=null;int restored=0;
        try {
            BlockPos base=new BlockPos(previewChunk.x*16,244,previewChunk.z*16);
            Direction[] facings={Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST};
            int[][] offsets={{4,4},{11,4},{4,11},{11,11}};
            for(int i=0;i<4;i++) {
                BlockPos root=base.offset(offsets[i][0],0,offsets[i][1]),back=root.relative(facings[i].getOpposite());
                for(BlockPos p:List.of(root,back,back.below(),back.below(2),root.above(6)))reserve(world,p);
                for(int dy=-1;dy<=1;dy++)for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++) {
                    BlockPos p=root.offset(dx,dy,dz);require(loaded(world,p).getBlockState(p).isAir()&&world.getFluidState(p).isEmpty(),"Sign fixture not isolated "+p);
                }
            }
            BlockPos scopePos=base.offset(7,3,7),scopeOther=new BlockPos(8,244,8);
            reserve(world,scopePos);reserve(legacy,scopeOther);reserve(other,scopeOther);
            for(int i=0;i<4;i++) {
                Direction facing=facings[i];BlockPos root=base.offset(offsets[i][0],0,offsets[i][1]),back=root.relative(facing.getOpposite());
                set(world,back.below(2),Blocks.BEDROCK.defaultBlockState());set(world,back.below(),Blocks.IRON_BLOCK.defaultBlockState());set(world,back,Blocks.IRON_BLOCK.defaultBlockState());
                BlockState state=sign(facing,false);set(world,root,state);
                var entity=loaded(world,root).getBlockEntity(root);require(entity instanceof SignBlockEntity,"Missing actual SignBlockEntity");var text=(SignBlockEntity)entity;
                SignText front=new SignText().setColor(DyeColor.BLACK).setHasGlowingText(false),rear=new SignText();
                for(int line=0;line<4;line++){front=front.setMessage(line,Component.literal("SIGN "+i+" LINE "+line));rear=rear.setMessage(line,Component.literal("BACK "+i+" LINE "+line));}
                text.setText(front,true);text.setText(rear,false);text.setWaxed(true);
                var nbt=text.saveWithFullMetadata();text.load(nbt.copy());require(text.saveWithFullMetadata().equals(nbt),"Sign NBT round trip changed");
                for(int line=0;line<4;line++)require(text.getText(true).getMessage(line,false).getString().equals("SIGN "+i+" LINE "+line)&&text.getText(false).getMessage(line,false).getString().equals("BACK "+i+" LINE "+line),"Actual sign text changed");
                var outline=state.getShape(world,root).toAabbs();
                var expectedBoard=switch(facing) {
                    case NORTH -> new net.minecraft.world.phys.AABB(0,4.5/16,14.0/16,1,12.5/16,1);
                    case SOUTH -> new net.minecraft.world.phys.AABB(0,4.5/16,0,1,12.5/16,2.0/16);
                    case EAST -> new net.minecraft.world.phys.AABB(0,4.5/16,0,2.0/16,12.5/16,1);
                    case WEST -> new net.minecraft.world.phys.AABB(14.0/16,4.5/16,0,1,12.5/16,1);
                    default -> throw new IllegalStateException("Nonhorizontal sign control");
                };
                require(outline.equals(List.of(expectedBoard)),"Native sign outline is not exact facing-specific 2/16 board");
                require(state.getCollisionShape(world,root).isEmpty(),"Player sign collision changed");
                require(level.physicsHelper().getBlockCollisionBounds(level.getBlockContext(root)).equals(outline),"Actual RBP transformed sign bounds differ from native outline");orientations++;
                operation(root,ProcessedBlockOperation.NONE);mounted++;
                set(world,back,Blocks.AIR.defaultBlockState());
                require(loaded(world,root).getBlockState(root).equals(state)&&text.saveWithFullMetadata().equals(nbt),"Vanilla removed/changed sign before detached native control");
                operation(root,ProcessedBlockOperation.FALL);detached++;
                BlockPos unsupportedPos=root.above(6);set(world,unsupportedPos,state);operation(unsupportedPos,ProcessedBlockOperation.FALL);unsupported++;
            }
            set(world,scopePos,Blocks.IRON_BLOCK.defaultBlockState());collisionUnchanged(world,level,scopePos);scope++;
            set(world,scopePos,Blocks.STONE_SLAB.defaultBlockState());collisionUnchanged(world,level,scopePos);scope++;
            set(world,scopePos,sign(Direction.WEST,true));collisionUnchanged(world,level,scopePos);require(world.getBlockState(scopePos).getCollisionShape(world,scopePos).isEmpty(),"Wet sign player collision changed");scope++;
            for(ServerLevel target:List.of(legacy,other)) {set(target,scopeOther,sign(Direction.WEST,false));collisionUnchanged(target,nativeLevel(target),scopeOther);require(target.getBlockState(scopeOther).getCollisionShape(target,scopeOther).isEmpty(),"Out-of-scope sign player collision changed");scope++;}
        } catch(RuntimeException ex) {failure=ex;}
        finally {
            for(var entry:before.entrySet()) {
                Site site=entry.getKey();
                try {set(site.world(),site.pos(),entry.getValue());var chunk=loaded(site.world(),site.pos());require(chunk.getBlockState(site.pos()).equals(entry.getValue())&&chunk.getFluidState(site.pos()).isEmpty()&&!chunk.getBlockEntities().containsKey(site.pos())&&!chunk.pendingBlockEntities.containsKey(site.pos()),"Sign fixture restoration mismatch");noQueued(site.world(),nativeLevel(site.world()),site.pos());restored++;}
                catch(RuntimeException ex){if(failure==null)failure=ex;else failure.addSuppressed(ex);}
            }
            try {close();}catch(RuntimeException ex){if(failure==null)failure=ex;else failure.addSuppressed(ex);}
        }
        if(failure!=null)throw failure;
        receipt=new Receipt(orientations,mounted,detached,unsupported,scope,crush,before.size(),restored);receipt.requireVerified();return receipt;
    }
    @Override public void close() {
        for(ServerLevel target:List.copyOf(tickets)){target.setChunkForced(0,0,false);require(!target.getForcedChunks().contains(new ChunkPos(0,0).toLong()),"Sign fixture ticket leaked");tickets.remove(target);}
    }
}
