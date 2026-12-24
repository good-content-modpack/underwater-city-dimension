package com.goodcontent.underwatercity;

import com.goodcontent.underwatercity.planning.MetropolisPlanner;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Structural envelope adapter called ONLY by RBP's PhysicsHelper coremod call site.
 * Player/body collision is never transformed. No RBP classes are linked here, so
 * minimal profiles without the optional provider can load this mod unchanged.
 */
public final class MetropolisSignPhysicsBounds {
    private MetropolisSignPhysicsBounds() {}

    public static VoxelShape shapeForPhysics(BlockState state, BlockGetter getter, BlockPos pos) {
        if (MetropolisPlanner.GENERATOR_VERSION == 12
                && getter instanceof ServerLevel level
                && level.getChunkSource().getGenerator() instanceof MetropolisChunkGenerator
                && state.is(Blocks.OAK_WALL_SIGN)
                && state.hasProperty(BlockStateProperties.WATERLOGGED)
                && !state.getValue(BlockStateProperties.WATERLOGGED)
                && state.getFluidState().isEmpty()) {
            // Exact facing-derived thin board, not a full cube or stable-result override.
            // PhysicsHelper still applies its original bounds definition/extensions.
            return state.getShape(getter, pos);
        }
        return state.getCollisionShape(getter, pos);
    }
}
