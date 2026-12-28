package com.goodcontent.underwatercity;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Pure authored contract. No registry lookup, world access, or implicit profile downgrade. */
public final class AuthoredPaletteSpec {
    private AuthoredPaletteSpec() {}

    public enum Profile {
        VANILLA_CORE("vanilla_core"), AUTHORED_MODDED("authored_modded");
        private final String id;
        Profile(String id) { this.id = id; }
        public String id() { return id; }
        public static Profile parse(String id) {
            for (Profile profile : values()) if (profile.id.equals(id)) return profile;
            throw new IllegalArgumentException("Unknown abyssal palette profile '" + id
                + "'; explicitly choose vanilla_core or authored_modded. No automatic downgrade is permitted.");
        }
    }

    public record StateSpec(String candidate, String block, Map<String, String> properties,
                            boolean fullCubeRequired) {
        public StateSpec {
            if (candidate == null || candidate.isBlank()) throw new IllegalArgumentException("Missing candidate key");
            if (block == null || !block.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))
                throw new IllegalArgumentException("Invalid explicit block ID: " + block);
            properties = Map.copyOf(properties);
        }
    }

    /** Version strings from exact release metadata, not display-name approximations. */
    public static final Map<String, String> REQUIRED_VERSIONS = Map.of(
        "createdeco", "2.0.3-1.20.1-forge",
        "immersive_weathering", "1.20.1-2.0.5",
        "create", "6.0.8",
        "moonlight", "1.20-2.16.39");

    public static final Map<String, String> REQUIRED_PINS = Map.of(
        "createdeco", "curse:509285/6373226 sha1=54c8ad5686b846310bca9e69982a455e668dede3",
        "immersive_weathering", "curse:592449/6116941 sha1=d89ad3793ffb97df27f415ac6cc07c61460dd9f3",
        "create", "curse:328085/7178761 sha1=b13d912b9247a38d66d11598c121442585a1c1e9",
        "moonlight", "curse:499980/9493250 sha1=12405de298c0d6c8ba53effdc5c8f28edee3aadc");

    private static StateSpec cube(String key, String id) { return new StateSpec(key, id, Map.of(), true); }
    private static StateSpec state(String key, String id, String property, String value) {
        return new StateSpec(key, id, Map.of(property, value), true);
    }

    /** New planner roles only. Legacy furniture/rails retain their original CityPalette semantics. */
    public static Map<String, StateSpec> materials(Profile profile) {
        if (profile == null) throw new IllegalArgumentException("Explicit palette profile required");
        Map<String, StateSpec> map = new LinkedHashMap<>();
        map.put("FOUNDATION_CORE", cube("foundation_core", "minecraft:deepslate_bricks"));
        map.put("FRAME_CORE", cube("frame_core", "minecraft:iron_block"));
        map.put("SHELL_CORE", cube("shell_core", "minecraft:stone_bricks"));
        map.put("WALKWAY_CORE", cube("walkway_core", "minecraft:polished_deepslate"));
        // These are profile-specific material choices, never missing-ID fallback behavior.
        boolean authored = profile == Profile.AUTHORED_MODDED;
        map.put("INDUSTRIAL_CLADDING", authored
            ? state("industrial_frame_skin", "createdeco:industrial_iron_sheet_metal", "axis", "y")
            : cube("industrial_frame_skin", "minecraft:polished_deepslate"));
        map.put("PALE_INFILL", cube("pale_infill", authored ? "createdeco:pearl_bricks" : "minecraft:stone_bricks"));
        map.put("AGED_INFILL", cube("aged_infill", authored ? "createdeco:mossy_pearl_bricks" : "minecraft:mossy_stone_bricks"));
        map.put("INDUSTRIAL_GLAZING", cube("industrial_glazing_skin", authored ? "createdeco:industrial_iron_window" : "minecraft:glass"));
        map.put("RUSTED_TRIM", cube("waxed_rusted_plate", authored ? "immersive_weathering:waxed_rusted_plate_iron" : "minecraft:brown_terracotta"));
        map.put("MOSSY_INFILL", cube("mossy_infill", authored ? "immersive_weathering:mossy_bricks" : "minecraft:mossy_stone_bricks"));
        map.put("CRACKED_INFILL", cube("cracked_infill", authored ? "immersive_weathering:cracked_bricks" : "minecraft:cracked_stone_bricks"));
        map.put("SIGNAGE_YELLOW", cube("signage_yellow", "minecraft:yellow_concrete"));
        map.put("SIGNAGE_CYAN", cube("signage_cyan", "minecraft:cyan_concrete"));
        return Collections.unmodifiableMap(map);
    }

    /** Intentional thin/BE wayfinding group, separate from the thirteen full-cube roles.
     * Backing, readable SignText payload and persistence are mandatory generator contracts.
     */
    public static Map<String, StateSpec> signs(Profile profile) {
        if (profile == null) throw new IllegalArgumentException("Explicit palette profile required");
        Map<String, StateSpec> signs = new LinkedHashMap<>();
        for (String facing : new String[]{"north", "south", "east", "west"})
            signs.put("SIGN_" + facing.toUpperCase(java.util.Locale.ROOT),
                new StateSpec("wayfinding_sign_" + facing, "minecraft:oak_wall_sign",
                    Map.of("facing", facing, "waterlogged", "false"), false));
        return Collections.unmodifiableMap(signs);
    }

    public static boolean isWhitelistedSign(StateSpec spec) {
        return !spec.fullCubeRequired() && spec.block().equals("minecraft:oak_wall_sign")
            && spec.properties().keySet().equals(java.util.Set.of("facing", "waterlogged"))
            && "false".equals(spec.properties().get("waterlogged"))
            && java.util.Set.of("north", "south", "east", "west").contains(spec.properties().get("facing"));
    }

    public static String failure(Profile profile, StateSpec spec, String detail) {
        String namespace = spec.block().substring(0, spec.block().indexOf(':'));
        return "Abyssal palette preflight failed: profile=" + profile.id() + " candidate=" + spec.candidate()
            + " requested=" + spec.block() + spec.properties() + " pin="
            + REQUIRED_PINS.getOrDefault(namespace, namespace.equals("minecraft") ? "Minecraft 1.20.1" : "unpinned namespace " + namespace) + "; " + detail
            + ". Generation aborted before placement; repair the exact isolated dependency/state mapping"
            + " or explicitly select the separate vanilla_core profile. No substitution was performed.";
    }
}
