package nl.djoleden.mc.cs.map;

import org.bukkit.Material;

import java.util.List;

/** Everything that makes a map look different: materials, roof style, trees and landmarks. */
public final class Theme {

    /** Building colours: walls, the band at the bottom, the band at the top, the roof edge and the roof. */
    public record Palette(Material body, Material base, Material cornice, Material cap, Material roof) {
    }

    public enum RoofStyle {FLAT, PITCHED, OVERGROWN}

    public enum Tree {PALM, PINE, JUNGLE}

    public enum Landmark {
        GRAND_DOME, WIND_TOWERS, MINARET, WATER_TOWER,
        CHAPEL, LIGHTHOUSE, CRANE,
        ZIGGURAT, GIANT_TREE, RUINED_TOWER
    }

    /** A landmark built on top of a block of building cells (inclusive cell coordinates). */
    public record Site(Landmark landmark, int cx0, int cz0, int cx1, int cz1, int height, Palette palette) {
        boolean contains(int cx, int cz) {
            return cx >= cx0 && cx <= cx1 && cz >= cz0 && cz <= cz1;
        }

        int x0() { return cx0 * ArenaMap.CELL; }
        int z0() { return cz0 * ArenaMap.CELL; }
        int x1() { return (cx1 + 1) * ArenaMap.CELL - 1; }
        int z1() { return (cz1 + 1) * ArenaMap.CELL - 1; }
        int roof() { return ArenaMap.GROUND + height; }
    }

    // floors: weighted street materials, then spawn and site floors
    public final Material[] street;
    public final int[] streetWeights;
    public final Material[] streetPatch;
    public final Material tFloorA, tFloorB, tFloorAccent;
    public final Material ctFloorA, ctFloorB, ctFloorAccent;
    public final Material[] siteFloor;
    public final Material subFloor;

    // buildings
    public final Palette[] palettes;
    public final Palette cityWall;
    public final RoofStyle roofStyle;
    public final Material window;
    public final Material windowBack;
    public final Material door;
    public final Material[][] awnings;
    public final Material signWood;

    // props
    public final Tree tree;
    public final Material crateBig, crateBigAlt, crateSmall;
    public final Material stallPost;
    public final Material poolRim, poolSurface, poolBottom, poolCentre, poolTop, poolRimTop;
    public final int poolCentreHeight;
    public final Material bridge, bridgeRail, canalBottom;
    public final Material[][] canopies;
    public final boolean snow;
    public final boolean vines;
    public final List<Site> landmarks;

    private Theme(Builder b) {
        street = b.street;
        streetWeights = b.streetWeights;
        streetPatch = b.streetPatch;
        tFloorA = b.tFloor[0];
        tFloorB = b.tFloor[1];
        tFloorAccent = b.tFloor[2];
        ctFloorA = b.ctFloor[0];
        ctFloorB = b.ctFloor[1];
        ctFloorAccent = b.ctFloor[2];
        siteFloor = b.siteFloor;
        subFloor = b.subFloor;
        palettes = b.palettes;
        cityWall = b.cityWall;
        roofStyle = b.roofStyle;
        window = b.window;
        windowBack = b.windowBack;
        door = b.door;
        awnings = b.awnings;
        signWood = b.signWood;
        tree = b.tree;
        crateBig = b.crate[0];
        crateBigAlt = b.crate[1];
        crateSmall = b.crate[2];
        stallPost = b.stallPost;
        poolRim = b.pool[0];
        poolSurface = b.pool[1];
        poolBottom = b.pool[2];
        poolCentre = b.pool[3];
        poolTop = b.pool[4];
        poolRimTop = b.pool[5];
        poolCentreHeight = b.poolCentreHeight;
        bridge = b.bridge;
        bridgeRail = b.bridgeRail;
        canalBottom = b.canalBottom;
        canopies = b.canopies;
        snow = b.snow;
        vines = b.vines;
        landmarks = b.landmarks;
    }

    private static final class Builder {
        Material[] street;
        int[] streetWeights;
        Material[] streetPatch;
        Material[] tFloor, ctFloor, siteFloor;
        Material subFloor;
        Palette[] palettes;
        Palette cityWall;
        RoofStyle roofStyle = RoofStyle.FLAT;
        Material window = Material.IRON_BARS, windowBack = Material.DARK_OAK_PLANKS, door = Material.SPRUCE_DOOR;
        Material[][] awnings = new Material[0][];
        Material signWood = Material.SPRUCE_WALL_SIGN;
        Tree tree = Tree.PALM;
        Material[] crate;
        Material stallPost = Material.SPRUCE_FENCE;
        Material[] pool;
        int poolCentreHeight = 12;
        Material bridge = Material.SPRUCE_PLANKS, bridgeRail = Material.SPRUCE_FENCE, canalBottom = Material.GRAVEL;
        Material[][] canopies = new Material[0][];
        boolean snow, vines;
        List<Site> landmarks = List.of();

        Theme build() {
            return new Theme(this);
        }
    }

    private static Material[][] wool(Material... pairs) {
        Material[][] out = new Material[pairs.length / 2][];
        for (int i = 0; i < out.length; i++) out[i] = new Material[]{pairs[i * 2], pairs[i * 2 + 1]};
        return out;
    }

    // ================================================================== desert

    private static final Palette[] DESERT_PALETTES = {
            new Palette(Material.SANDSTONE, Material.CUT_SANDSTONE, Material.CHISELED_SANDSTONE, Material.SANDSTONE_WALL, Material.SMOOTH_SANDSTONE),
            new Palette(Material.SMOOTH_SANDSTONE, Material.SANDSTONE, Material.CUT_SANDSTONE, Material.SANDSTONE_WALL, Material.SMOOTH_SANDSTONE),
            new Palette(Material.WHITE_TERRACOTTA, Material.SMOOTH_SANDSTONE, Material.CUT_SANDSTONE, Material.SANDSTONE_WALL, Material.SMOOTH_SANDSTONE),
            new Palette(Material.TERRACOTTA, Material.CUT_RED_SANDSTONE, Material.SMOOTH_SANDSTONE, Material.RED_SANDSTONE_WALL, Material.SMOOTH_SANDSTONE),
    };
    private static final Palette DESERT_PALACE =
            new Palette(Material.SMOOTH_SANDSTONE, Material.CUT_SANDSTONE, Material.CHISELED_SANDSTONE, Material.SANDSTONE_WALL, Material.SMOOTH_SANDSTONE);

    public static final Theme DESERT;

    static {
        Builder b = new Builder();
        b.street = new Material[]{Material.SMOOTH_SANDSTONE, Material.SANDSTONE, Material.CUT_SANDSTONE, Material.SAND, Material.MUD_BRICKS};
        b.streetWeights = new int[]{50, 22, 14, 8, 6};
        b.streetPatch = new Material[]{Material.SAND, Material.SMOOTH_SANDSTONE, Material.PACKED_MUD};
        b.tFloor = new Material[]{Material.CUT_RED_SANDSTONE, Material.SMOOTH_RED_SANDSTONE, Material.RED_SANDSTONE};
        b.ctFloor = new Material[]{Material.CYAN_TERRACOTTA, Material.SMOOTH_SANDSTONE, Material.LIGHT_BLUE_TERRACOTTA};
        b.siteFloor = new Material[]{Material.SMOOTH_SANDSTONE, Material.CUT_SANDSTONE, Material.SANDSTONE};
        b.subFloor = Material.SANDSTONE;
        b.palettes = DESERT_PALETTES;
        b.cityWall = new Palette(Material.CUT_SANDSTONE, Material.SANDSTONE, Material.CHISELED_SANDSTONE, Material.SANDSTONE_WALL, Material.SANDSTONE);
        b.awnings = wool(Material.RED_WOOL, Material.WHITE_WOOL, Material.CYAN_WOOL, Material.WHITE_WOOL,
                Material.ORANGE_WOOL, Material.YELLOW_WOOL, Material.GREEN_WOOL, Material.LIME_WOOL,
                Material.BLUE_WOOL, Material.LIGHT_BLUE_WOOL);
        b.canopies = b.awnings;
        b.crate = new Material[]{Material.SPRUCE_PLANKS, Material.STRIPPED_SPRUCE_WOOD, Material.BARREL};
        b.pool = new Material[]{Material.CUT_SANDSTONE, Material.WATER, Material.PRISMARINE_BRICKS, Material.CHISELED_SANDSTONE, Material.GOLD_BLOCK, Material.SMOOTH_SANDSTONE_SLAB};
        b.landmarks = List.of(
                new Site(Landmark.GRAND_DOME, 6, 8, 12, 12, 9, DESERT_PALACE),
                new Site(Landmark.WIND_TOWERS, 4, 4, 7, 6, 7, DESERT_PALETTES[1]),
                new Site(Landmark.MINARET, 6, 15, 12, 19, 8, DESERT_PALETTES[0]),
                new Site(Landmark.WATER_TOWER, 4, 21, 7, 23, 7, DESERT_PALETTES[3]));
        DESERT = b.build();
    }

    // ================================================================== frost

    private static final Palette[] FROST_PALETTES = {
            new Palette(Material.SPRUCE_PLANKS, Material.COBBLESTONE, Material.STRIPPED_SPRUCE_LOG, Material.COBBLESTONE_WALL, Material.DEEPSLATE_TILES),
            new Palette(Material.RED_TERRACOTTA, Material.STONE_BRICKS, Material.STRIPPED_DARK_OAK_LOG, Material.STONE_BRICK_WALL, Material.DARK_OAK_PLANKS),
            new Palette(Material.YELLOW_TERRACOTTA, Material.STONE_BRICKS, Material.STRIPPED_SPRUCE_LOG, Material.STONE_BRICK_WALL, Material.DEEPSLATE_TILES),
            new Palette(Material.WHITE_TERRACOTTA, Material.COBBLESTONE, Material.STRIPPED_DARK_OAK_LOG, Material.COBBLESTONE_WALL, Material.SPRUCE_PLANKS),
            new Palette(Material.STONE_BRICKS, Material.COBBLESTONE, Material.CHISELED_STONE_BRICKS, Material.STONE_BRICK_WALL, Material.DEEPSLATE_TILES),
    };
    private static final Palette FROST_CHAPEL =
            new Palette(Material.WHITE_TERRACOTTA, Material.STONE_BRICKS, Material.STRIPPED_DARK_OAK_LOG, Material.STONE_BRICK_WALL, Material.DEEPSLATE_TILES);

    public static final Theme FROST;

    static {
        Builder b = new Builder();
        b.street = new Material[]{Material.STONE_BRICKS, Material.COBBLESTONE, Material.ANDESITE, Material.SNOW_BLOCK, Material.CRACKED_STONE_BRICKS};
        b.streetWeights = new int[]{38, 22, 14, 18, 8};
        b.streetPatch = new Material[]{Material.SNOW_BLOCK, Material.SNOW_BLOCK, Material.PACKED_ICE};
        b.tFloor = new Material[]{Material.BRICKS, Material.GRANITE, Material.POLISHED_GRANITE};
        b.ctFloor = new Material[]{Material.PRISMARINE_BRICKS, Material.POLISHED_DIORITE, Material.DARK_PRISMARINE};
        b.siteFloor = new Material[]{Material.POLISHED_ANDESITE, Material.STONE_BRICKS, Material.SMOOTH_STONE};
        b.subFloor = Material.STONE;
        b.palettes = FROST_PALETTES;
        b.cityWall = new Palette(Material.STONE_BRICKS, Material.COBBLESTONE, Material.CHISELED_STONE_BRICKS, Material.STONE_BRICK_WALL, Material.STONE_BRICKS);
        b.roofStyle = RoofStyle.PITCHED;
        b.window = Material.LIGHT_GRAY_STAINED_GLASS_PANE;
        b.windowBack = Material.SHROOMLIGHT; // warm glowing windows
        b.door = Material.DARK_OAK_DOOR;
        b.awnings = wool(Material.RED_WOOL, Material.WHITE_WOOL, Material.BLUE_WOOL, Material.WHITE_WOOL);
        b.signWood = Material.DARK_OAK_WALL_SIGN;
        b.tree = Tree.PINE;
        b.crate = new Material[]{Material.SPRUCE_PLANKS, Material.BLUE_CONCRETE, Material.BARREL};
        b.stallPost = Material.DARK_OAK_FENCE;
        b.pool = new Material[]{Material.STONE_BRICKS, Material.ICE, Material.STONE, Material.PACKED_ICE, Material.BLUE_ICE, Material.STONE_BRICK_SLAB};
        b.poolCentreHeight = 8;
        b.bridge = Material.SPRUCE_PLANKS;
        b.bridgeRail = Material.SPRUCE_FENCE;
        b.canalBottom = Material.GRAVEL;
        b.snow = true;
        b.landmarks = List.of(
                new Site(Landmark.CHAPEL, 15, 7, 18, 9, 7, FROST_CHAPEL),
                new Site(Landmark.LIGHTHOUSE, 27, 21, 32, 25, 6, FROST_PALETTES[4]),
                new Site(Landmark.CRANE, 7, 21, 12, 25, 6, FROST_PALETTES[0]));
        FROST = b.build();
    }

    // ================================================================== temple

    private static final Palette[] TEMPLE_PALETTES = {
            new Palette(Material.MOSSY_STONE_BRICKS, Material.MOSSY_COBBLESTONE, Material.CHISELED_STONE_BRICKS, Material.MOSSY_STONE_BRICK_WALL, Material.MOSSY_STONE_BRICKS),
            new Palette(Material.STONE_BRICKS, Material.MOSSY_COBBLESTONE, Material.CRACKED_STONE_BRICKS, Material.MOSSY_STONE_BRICK_WALL, Material.STONE_BRICKS),
            new Palette(Material.CRACKED_STONE_BRICKS, Material.MOSSY_STONE_BRICKS, Material.CHISELED_STONE_BRICKS, Material.STONE_BRICK_WALL, Material.MOSSY_STONE_BRICKS),
            new Palette(Material.MUD_BRICKS, Material.PACKED_MUD, Material.CHISELED_STONE_BRICKS, Material.MUD_BRICK_WALL, Material.MOSS_BLOCK),
    };

    public static final Theme TEMPLE;

    static {
        Builder b = new Builder();
        b.street = new Material[]{Material.MOSSY_STONE_BRICKS, Material.STONE_BRICKS, Material.CRACKED_STONE_BRICKS, Material.MOSS_BLOCK, Material.COARSE_DIRT};
        b.streetWeights = new int[]{30, 24, 16, 18, 12};
        b.streetPatch = new Material[]{Material.MOSS_BLOCK, Material.GRASS_BLOCK, Material.ROOTED_DIRT};
        b.tFloor = new Material[]{Material.MUD_BRICKS, Material.PACKED_MUD, Material.TERRACOTTA};
        b.ctFloor = new Material[]{Material.POLISHED_ANDESITE, Material.CHISELED_STONE_BRICKS, Material.ANDESITE};
        b.siteFloor = new Material[]{Material.SMOOTH_STONE, Material.STONE_BRICKS, Material.POLISHED_ANDESITE};
        b.subFloor = Material.STONE;
        b.palettes = TEMPLE_PALETTES;
        b.cityWall = new Palette(Material.MOSSY_STONE_BRICKS, Material.MOSSY_COBBLESTONE, Material.CHISELED_STONE_BRICKS, Material.MOSSY_STONE_BRICK_WALL, Material.MOSSY_STONE_BRICKS);
        b.roofStyle = RoofStyle.OVERGROWN;
        b.window = null; // no windows, just vines
        b.door = null;
        b.signWood = Material.JUNGLE_WALL_SIGN;
        b.tree = Tree.JUNGLE;
        b.crate = new Material[]{Material.MOSSY_COBBLESTONE, Material.CRACKED_STONE_BRICKS, Material.MOSSY_STONE_BRICK_SLAB};
        b.stallPost = Material.MOSSY_STONE_BRICK_WALL;
        b.pool = new Material[]{Material.CHISELED_STONE_BRICKS, Material.WATER, Material.DARK_PRISMARINE, Material.MOSSY_STONE_BRICKS, Material.EMERALD_BLOCK, Material.MOSSY_STONE_BRICK_SLAB};
        b.poolCentreHeight = 5;
        b.canopies = new Material[][]{{Material.JUNGLE_LEAVES, Material.JUNGLE_LEAVES}};
        b.vines = true;
        b.landmarks = List.of(
                new Site(Landmark.ZIGGURAT, 14, 4, 22, 11, 6, TEMPLE_PALETTES[0]),
                new Site(Landmark.GIANT_TREE, 5, 16, 11, 23, 6, TEMPLE_PALETTES[2]),
                new Site(Landmark.RUINED_TOWER, 38, 2, 45, 8, 7, TEMPLE_PALETTES[1]));
        TEMPLE = b.build();
    }
}
