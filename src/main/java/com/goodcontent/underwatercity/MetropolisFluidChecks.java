package com.goodcontent.underwatercity;

import com.goodcontent.underwatercity.planning.CityPlanner;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

/** One bounded vanilla-flow control per scenario. The owner calls tick and closes it before releasing chunks. */
final class MetropolisFluidChecks implements AutoCloseable {
    private final ServerLevel world;
    private FixtureCells<BlockPos, BlockState> active;
    private BlockPos flowing, dry;
    private long verifyAt;
    private boolean verified;

    MetropolisFluidChecks(ServerLevel world) { this.world = world; }

    static FixtureCells<BlockPos, BlockState> snapshotVacant(ServerLevel world, List<BlockPos> cells) {
        // Do not appropriate any existing block entity or erase a pending tag from a retained cell.
        for (BlockPos pos : cells) {
            var chunk = world.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk == null || chunk.getBlockEntitiesPos().contains(pos))
                throw new IllegalStateException("Fixture cell not loaded or contains block-entity data: " + pos);
        }
        return new FixtureCells<>(cells, pos -> {
            var chunk = world.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk == null) throw new IllegalStateException("Fixture chunk no longer resident at " + pos);
            return chunk.getBlockState(pos);
        }, (pos, state) -> world.setBlock(pos, state, 2), BlockState::isAir);
    }

    void start(long now, int chunkX, int chunkZ) {
        if (active != null || verified) throw new IllegalStateException("Native fluid control already started");
        BlockPos base = new BlockPos(chunkX * 16 + 4, 240, chunkZ * 16 + 4);
        List<BlockPos> cells = new ArrayList<>();
        for (int y = 0; y < 2; y++) for (int z = 0; z < 3; z++) for (int x = 0; x < 7; x++)
            cells.add(base.offset(x, y, z));
        var fixture = snapshotVacant(world, cells);
        try {
            for (BlockPos pos : cells) {
                int x = pos.getX() - base.getX(), z = pos.getZ() - base.getZ();
                if (pos.getY() == base.getY() || x == 0 || x == 6 || z == 0 || z == 2)
                    fixture.set(pos, Blocks.BEDROCK.defaultBlockState());
            }
            BlockPos source = base.offset(1, 1, 1), glass = base.offset(3, 1, 1);
            flowing = base.offset(2, 1, 1);
            dry = base.offset(4, 1, 1);
            fixture.set(glass, CityPalette.state(CityPlanner.Material.GLASS));
            fixture.set(source, Blocks.WATER.defaultBlockState());
            world.scheduleTick(source, Fluids.WATER, 1);
            verifyAt = now + 20;
            active = fixture;
        } catch (RuntimeException | Error failure) {
            try { fixture.close(); }
            catch (RuntimeException cleanup) { if (failure != cleanup) failure.addSuppressed(cleanup); }
            throw failure;
        }
    }

    void tick(long now) {
        if (active == null || now < verifyAt) return;
        try (var fixture = active) {
            if (!world.getFluidState(flowing).is(FluidTags.WATER) || world.getFluidState(flowing).isSource())
                throw new IllegalStateException("Real scheduled vanilla source failed to flow into open control cell");
            if (!world.getFluidState(dry).isEmpty())
                throw new IllegalStateException("Real generated glass failed fluid seal control");
        } finally {
            active = null;
        }
        verified = true;
        com.mojang.logging.LogUtils.getLogger().info("ABYSSAL_METROPOLIS_FLUID seed={} source_flow=true glass_seal=true fixture_restored=true generated_source_interfaces={}",
                world.getSeed(), MetropolisChunkGenerator.postprocessedSources(world));
    }

    void requireVerified() {
        if (!verified || MetropolisChunkGenerator.postprocessedSources(world) <= 0)
            throw new IllegalStateException("Native fluid control / generated source-interface activation missing");
    }

    @Override public void close() {
        var fixture = active;
        active = null;
        if (fixture != null) fixture.close();
    }
}
