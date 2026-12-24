package com.goodcontent.underwatercity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraftforge.fml.ModList;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Native state-definition preflight: resolves the entire palette before returning any states.
 * No world writes, default-air lookup, fallback, property removal, or contraption creation.
 * Full collision is a placement contract, NOT fluid/structural-mod stability acceptance.
 */
public final class AuthoredPalette {
    private AuthoredPalette() {}

    public static Map<String, BlockState> preflight(AuthoredPaletteSpec.Profile profile) {
        if (profile == AuthoredPaletteSpec.Profile.AUTHORED_MODDED) validateRequiredVersions(profile);
        Map<String, BlockState> resolved = new LinkedHashMap<>();
        for (var entry : AuthoredPaletteSpec.materials(profile).entrySet())
            resolved.put(entry.getKey(), resolve(profile, entry.getValue()));
        for (var entry : AuthoredPaletteSpec.signs(profile).entrySet())
            resolved.put(entry.getKey(), resolve(profile, entry.getValue()));
        return Collections.unmodifiableMap(resolved);
    }

    private static void validateRequiredVersions(AuthoredPaletteSpec.Profile profile) {
        for (var required : AuthoredPaletteSpec.REQUIRED_VERSIONS.entrySet()) {
            String actual = ModList.get().getModContainerById(required.getKey())
                .map(container -> container.getModInfo().getVersion().toString()).orElse("<absent>");
            if (!required.getValue().equals(actual))
                throw new IllegalStateException("Abyssal palette preflight failed: profile=" + profile.id()
                    + " mod=" + required.getKey() + " expected_version=" + required.getValue()
                    + " actual_version=" + actual + " pin=" + AuthoredPaletteSpec.REQUIRED_PINS.get(required.getKey())
                    + "; install the exact isolated authored dependency closure or explicitly select vanilla_core."
                    + " Generation aborted before placement; no automatic downgrade or fallback.");
        }
    }

    /** Public for native negative contracts as well as additional explicitly authored mappings. */
    public static BlockState resolve(AuthoredPaletteSpec.Profile profile, AuthoredPaletteSpec.StateSpec spec) {
        if (!spec.fullCubeRequired() && !AuthoredPaletteSpec.isWhitelistedSign(spec))
            throw failure(profile, spec, "non-full-cube/BE exception is restricted to explicit dry vanilla oak wall-sign states");
        ResourceLocation id = ResourceLocation.tryParse(spec.block());
        if (id == null || !BuiltInRegistries.BLOCK.containsKey(id))
            throw failure(profile, spec, "block is absent from loaded block registry");
        Block block = BuiltInRegistries.BLOCK.get(id);
        BlockState state = block.defaultBlockState();
        for (var requested : spec.properties().entrySet()) {
            Property<?> property = block.getStateDefinition().getProperty(requested.getKey());
            if (property == null)
                throw failure(profile, spec, "unknown property '" + requested.getKey()
                    + "'; actual properties=" + block.getStateDefinition().getProperties());
            state = apply(profile, spec, state, property, requested.getValue());
        }
        if (spec.fullCubeRequired()) {
            if (state.hasBlockEntity()) throw failure(profile, spec, "block entity is forbidden for full-block palette roles");
            if (!state.getFluidState().isEmpty()) throw failure(profile, spec, "fluid-bearing state is forbidden for this role");
            if (!Block.isShapeFullBlock(state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)))
                throw failure(profile, spec, "collision shape is not a complete unit cube; no geometry substitution allowed");
        } else {
            if (!(block instanceof net.minecraft.world.level.block.WallSignBlock) || !state.hasBlockEntity())
                throw failure(profile, spec, "whitelisted wayfinding sign must be an actual wall-sign block entity state");
            if (!state.getFluidState().isEmpty()) throw failure(profile, spec, "wayfinding sign must be dry");
        }
        return state;
    }

    private static <T extends Comparable<T>> BlockState apply(AuthoredPaletteSpec.Profile profile,
            AuthoredPaletteSpec.StateSpec spec, BlockState state, Property<T> property, String value) {
        T parsed = property.getValue(value).orElseThrow(() -> failure(profile, spec,
            "invalid value '" + value + "' for property '" + property.getName()
                + "'; allowed=" + property.getPossibleValues()));
        return state.setValue(property, parsed);
    }

    private static IllegalStateException failure(AuthoredPaletteSpec.Profile profile,
            AuthoredPaletteSpec.StateSpec spec, String detail) {
        return new IllegalStateException(AuthoredPaletteSpec.failure(profile, spec, detail));
    }
}
