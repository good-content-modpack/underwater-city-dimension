package com.goodcontent.underwatercity;

import java.util.Map;
import java.util.Set;

/** Bounded JDK-only contract main. Native registry/shape checks live in AuthoredPaletteNativeContracts. */
public final class AuthoredPaletteContracts {
    private static int checks;
    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
    private static void rejected(Runnable action) {
        checks++;
        try { action.run(); } catch (IllegalArgumentException | UnsupportedOperationException expected) { return; }
        throw new AssertionError("Expected strict validation failure");
    }
    public static void main(String[] args) {
        var vanilla = AuthoredPaletteSpec.Profile.VANILLA_CORE;
        var authored = AuthoredPaletteSpec.Profile.AUTHORED_MODDED;
        check(AuthoredPaletteSpec.Profile.parse("vanilla_core") == vanilla, "explicit core parsing");
        check(AuthoredPaletteSpec.Profile.parse("authored_modded") == authored, "explicit authored parsing");
        for (String bad : new String[]{"", "core", "authored", "VANILLA_CORE", " authored_modded", "unknown"})
            rejected(() -> AuthoredPaletteSpec.Profile.parse(bad));
        rejected(() -> AuthoredPaletteSpec.Profile.parse(null));
        rejected(() -> AuthoredPaletteSpec.materials(null));
        var core = AuthoredPaletteSpec.materials(vanilla);
        var art = AuthoredPaletteSpec.materials(authored);
        check(core.size() == 13 && art.size() == 13, "all thirteen root-approved roles");
        check(core.keySet().equals(art.keySet()), "profile-independent planner geometry/roles");
        for (String role : core.keySet()) {
            check(core.get(role).block().startsWith("minecraft:"), "vanilla-only explicit profile: " + role);
            check(core.get(role).fullCubeRequired() && art.get(role).fullCubeRequired(), "full collision required: " + role);
            check(core.get(role).candidate().equals(art.get(role).candidate()), "stable semantic key: " + role);
            check(core.get(role).properties().isEmpty(), "no mod property copied into vanilla core: " + role);
        }
        for (String role : Set.of("FOUNDATION_CORE", "FRAME_CORE", "SHELL_CORE", "WALKWAY_CORE", "SIGNAGE_YELLOW", "SIGNAGE_CYAN"))
            check(core.get(role).equals(art.get(role)), "critical core and landmark identity: " + role);
        check(core.get("FRAME_CORE").block().equals("minecraft:iron_block"), "finite baseline iron frame invariant");
        check(art.get("INDUSTRIAL_CLADDING").properties().equals(Map.of("axis", "y")), "verified sheet metal axis");
        check(art.get("RUSTED_TRIM").block().equals("immersive_weathering:waxed_rusted_plate_iron"), "waxed full plate exact name");
        check(art.get("INDUSTRIAL_GLAZING").block().equals("createdeco:industrial_iron_window"), "full window not pane");
        Set<String> expected = Set.of("createdeco:industrial_iron_sheet_metal", "createdeco:pearl_bricks",
            "createdeco:mossy_pearl_bricks", "createdeco:industrial_iron_window",
            "immersive_weathering:waxed_rusted_plate_iron", "immersive_weathering:mossy_bricks", "immersive_weathering:cracked_bricks");
        check(art.values().stream().map(AuthoredPaletteSpec.StateSpec::block).filter(id -> !id.startsWith("minecraft:")).collect(java.util.stream.Collectors.toSet()).equals(expected), "only audited full-block decorative subset");
        check(AuthoredPaletteSpec.REQUIRED_VERSIONS.keySet().equals(Set.of("createdeco", "immersive_weathering", "create", "moonlight")), "four exact top-level providers");
        check(AuthoredPaletteSpec.REQUIRED_PINS.keySet().equals(AuthoredPaletteSpec.REQUIRED_VERSIONS.keySet()), "actionable pins for providers");
        rejected(() -> art.clear());
        rejected(() -> art.get("INDUSTRIAL_CLADDING").properties().put("axis", "x"));
        rejected(() -> new AuthoredPaletteSpec.StateSpec("x", "iron", Map.of(), true));
        rejected(() -> new AuthoredPaletteSpec.StateSpec("x", "minecraft:IRON", Map.of(), true));
        rejected(() -> new AuthoredPaletteSpec.StateSpec("", "minecraft:stone", Map.of(), true));
        String message = AuthoredPaletteSpec.failure(authored, art.get("INDUSTRIAL_CLADDING"), "unknown property; allowed=[axis]");
        for (String part : new String[]{"authored_modded", "industrial_frame_skin", "createdeco:industrial_iron_sheet_metal", "509285/6373226", "allowed=[axis]", "before placement", "No substitution"})
            check(message.contains(part), "actionable failure field " + part);
        String unpinned = AuthoredPaletteSpec.failure(authored,
                new AuthoredPaletteSpec.StateSpec("probe", "underwater_city:deliberately_absent_palette_probe", Map.of(), true),
                "not registered");
        check(unpinned.contains("pin=unpinned namespace underwater_city") && !unpinned.contains("Minecraft 1.20.1"),
                "unknown mod namespace never points to the Minecraft pin");
        check(AuthoredPaletteSpec.failure(vanilla, core.get("FRAME_CORE"), "not registered").contains("pin=Minecraft 1.20.1"),
                "known vanilla namespace retains Minecraft pin guidance");
        var signs = AuthoredPaletteSpec.signs(vanilla);
        check(signs.size() == 4, "separate four-sign group");
        check(signs.equals(AuthoredPaletteSpec.signs(authored)), "identical vanilla signs in both profiles");
        check(signs.keySet().equals(Set.of("SIGN_NORTH", "SIGN_SOUTH", "SIGN_EAST", "SIGN_WEST")), "explicit sign material names");
        for (String facing : new String[]{"north", "south", "east", "west"}) {
            var spec = signs.get("SIGN_" + facing.toUpperCase(java.util.Locale.ROOT));
            check(spec.block().equals("minecraft:oak_wall_sign"), "vanilla oak wall sign only");
            check(spec.properties().equals(Map.of("facing", facing, "waterlogged", "false")), "exact dry sign facing " + facing);
            check(!spec.fullCubeRequired() && AuthoredPaletteSpec.isWhitelistedSign(spec), "intentional thin BE exception " + facing);
        }
        check(!AuthoredPaletteSpec.isWhitelistedSign(new AuthoredPaletteSpec.StateSpec("bad-be", "minecraft:chest", Map.of(), false)), "no arbitrary BE exemption");
        check(!AuthoredPaletteSpec.isWhitelistedSign(new AuthoredPaletteSpec.StateSpec("wet", "minecraft:oak_wall_sign", Map.of("facing", "north", "waterlogged", "true"), false)), "no wet sign exemption");
        check(!AuthoredPaletteSpec.isWhitelistedSign(new AuthoredPaletteSpec.StateSpec("up", "minecraft:oak_wall_sign", Map.of("facing", "up", "waterlogged", "false"), false)), "no unsupported sign facing");
        check(!AuthoredPaletteSpec.isWhitelistedSign(new AuthoredPaletteSpec.StateSpec("default", "minecraft:oak_wall_sign", Map.of(), false)), "no implicit sign defaults");
        rejected(() -> signs.clear());
        rejected(() -> signs.get("SIGN_NORTH").properties().put("waterlogged", "true"));
        rejected(() -> AuthoredPaletteSpec.signs(null));
        System.out.println("PASS AuthoredPaletteContracts: " + checks + " pure checks; native registry/physics NOT RUN");
    }
}
