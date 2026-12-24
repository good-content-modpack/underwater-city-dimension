package com.goodcontent.underwatercity;

import java.util.Map;

/** Invoked by the owned native harness; not evidence of a run merely by being compiled. */
public final class AuthoredPaletteNativeContracts {
    private AuthoredPaletteNativeContracts() {}

    public static void verify(AuthoredPaletteSpec.Profile profile) {
        Map<String, net.minecraft.world.level.block.state.BlockState> palette = CityPalette.preflight(profile);
        if (palette.size() != 17) throw new IllegalStateException("Expected 13 full-cube roles plus 4 intentional wall-sign states, got " + palette.keySet());
        for (var spec : AuthoredPaletteSpec.materials(profile).entrySet()) {
            var state = palette.get(spec.getKey());
            String actual = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
            if (!actual.equals(spec.getValue().block()))
                throw new IllegalStateException("Native palette substitution: role=" + spec.getKey() + " requested=" + spec.getValue().block() + " actual=" + actual);
        }
        for (var sign : AuthoredPaletteSpec.signs(profile).entrySet()) {
            var state = palette.get(sign.getKey());
            if (state.getBlock() != net.minecraft.world.level.block.Blocks.OAK_WALL_SIGN || !state.hasBlockEntity()
                    || !state.getValue(net.minecraft.world.level.block.WallSignBlock.FACING).toString().equals(sign.getValue().properties().get("facing"))
                    || state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED))
                throw new IllegalStateException("Invalid native wall-sign facing/dry BE contract: " + sign.getKey() + " " + state);
        }
        var seaWater = CityPalette.state(com.goodcontent.underwatercity.planning.CityPlanner.Material.SEA_WATER, profile);
        if (seaWater.getBlock() != net.minecraft.world.level.block.Blocks.WATER || !seaWater.getFluidState().isSource()
                || !seaWater.getFluidState().is(net.minecraft.tags.FluidTags.WATER)
                || seaWater != net.minecraft.world.level.block.Blocks.WATER.defaultBlockState())
            throw new IllegalStateException("SEA_WATER must be explicit ordinary vanilla source water, not a core material or simulation substitute");
        reject(profile, new AuthoredPaletteSpec.StateSpec("not-whitelisted-be", "minecraft:chest", Map.of(), false), "exception is restricted");
        reject(profile, new AuthoredPaletteSpec.StateSpec("wet-sign", "minecraft:oak_wall_sign", Map.of("facing", "north", "waterlogged", "true"), false), "exception is restricted");
        reject(profile, new AuthoredPaletteSpec.StateSpec("missing-block", "underwater_city:deliberately_absent_palette_probe", Map.of(), true), "absent");
        reject(profile, new AuthoredPaletteSpec.StateSpec("bad-property", "minecraft:stone", Map.of("invalid_axis", "y"), true), "unknown property");
        reject(profile, new AuthoredPaletteSpec.StateSpec("bad-value", "minecraft:oak_log", Map.of("axis", "diagonal"), true), "allowed=");
        reject(profile, new AuthoredPaletteSpec.StateSpec("thin-shape", "minecraft:oak_slab", Map.of(), true), "collision shape");
        reject(profile, new AuthoredPaletteSpec.StateSpec("block-entity", "minecraft:chest", Map.of(), true), "block entity");
        reject(profile, new AuthoredPaletteSpec.StateSpec("fluid", "minecraft:water", Map.of(), true), "fluid-bearing");
    }

    private static void reject(AuthoredPaletteSpec.Profile profile, AuthoredPaletteSpec.StateSpec spec, String expected) {
        try {
            AuthoredPalette.resolve(profile, spec);
        } catch (IllegalStateException failure) {
            if (!failure.getMessage().contains(expected) || !failure.getMessage().contains(spec.candidate())
                    || !failure.getMessage().contains(profile.id()) || !failure.getMessage().contains("No substitution"))
                throw new IllegalStateException("Native palette error is not actionable: " + failure.getMessage(), failure);
            return;
        }
        throw new IllegalStateException("Invalid palette state unexpectedly accepted: " + spec);
    }
}
