package com.bettercontent.abyssal;

import com.bettercontent.abyssal.planning.CityPlanner.Material;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.block.state.properties.BedPart;

public final class CityPalette {
    private CityPalette() {}
    public static BlockState state(Material m) {
        return switch(m) {
            case AIR -> Blocks.AIR.defaultBlockState();
            case STONE -> Blocks.STONE.defaultBlockState();
            case FRAME -> Blocks.IRON_BLOCK.defaultBlockState();
            case WALL -> Blocks.STONE_BRICKS.defaultBlockState();
            case INDUSTRIAL_WALL -> Blocks.DEEPSLATE_BRICKS.defaultBlockState();
            case POWER -> Blocks.REDSTONE_BLOCK.defaultBlockState();
            case CRAFTING_TABLE -> Blocks.CRAFTING_TABLE.defaultBlockState();
            case BOOKSHELF -> Blocks.BOOKSHELF.defaultBlockState();
            case SMITHING_TABLE -> Blocks.SMITHING_TABLE.defaultBlockState();
            case STONECUTTER -> Blocks.STONECUTTER.defaultBlockState();
            case BED_HEAD_NORTH -> Blocks.RED_BED.defaultBlockState().setValue(BedBlock.PART,BedPart.HEAD).setValue(BedBlock.FACING,Direction.NORTH);
            case BED_FOOT_NORTH -> Blocks.RED_BED.defaultBlockState().setValue(BedBlock.PART,BedPart.FOOT).setValue(BedBlock.FACING,Direction.NORTH);
            case GLASS -> Blocks.GLASS.defaultBlockState();
            case LIGHT -> Blocks.SEA_LANTERN.defaultBlockState();
            case STEP_EAST -> Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,Direction.EAST);
            case STEP_WEST -> Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,Direction.WEST);
            case RAIL_EAST -> Blocks.POWERED_RAIL.defaultBlockState().setValue(PoweredRailBlock.SHAPE,RailShape.EAST_WEST).setValue(PoweredRailBlock.POWERED,true);
            case RAIL_SOUTH -> Blocks.POWERED_RAIL.defaultBlockState().setValue(PoweredRailBlock.SHAPE,RailShape.NORTH_SOUTH).setValue(PoweredRailBlock.POWERED,true);
        };
    }
}
