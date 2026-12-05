package nl.djoleden.mc.cs.map;

import nl.djoleden.mc.cs.map.Theme.Palette;
import nl.djoleden.mc.cs.map.Theme.Site;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Sign;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.MultipleFacing;
import org.bukkit.block.data.type.Door;
import org.bukkit.block.data.type.Lantern;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.block.sign.Side;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static nl.djoleden.mc.cs.map.ArenaMap.*;

/**
 * Builds a map block by block from its {@link ArenaMap} grid, styled by the map's {@link Theme}.
 */
public final class MapGenerator {

    /** Bump this whenever the generator changes so existing worlds get rebuilt. */
    public static final int VERSION = 5;

    private static final BlockFace[] SIDES = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};

    private static final String[] LETTER_A = {".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"};
    private static final String[] LETTER_B = {"####.", "#...#", "#...#", "####.", "#...#", "#...#", "####."};

    private final World world;
    private final ArenaMap map;
    private final Theme theme;
    private final boolean[] solidRow;
    private final boolean[] solidCol;
    private int placed;

    public MapGenerator(World world, ArenaMap map) {
        this.world = world;
        this.map = map;
        this.theme = map.theme;
        solidRow = new boolean[map.cellsZ];
        solidCol = new boolean[map.cellsX];
        for (int cz = 0; cz < map.cellsZ; cz++) {
            boolean all = true;
            for (int cx = 0; cx < map.cellsX; cx++) all &= map.cell(cx, cz) == '#';
            solidRow[cz] = all;
        }
        for (int cx = 0; cx < map.cellsX; cx++) {
            boolean all = true;
            for (int cz = 0; cz < map.cellsZ; cz++) all &= map.cell(cx, cz) == '#';
            solidCol[cx] = all;
        }
    }

    /** True when the map's floor exists in this world. */
    public static boolean isBuilt(World world, ArenaMap map) {
        List<Location> probes = new ArrayList<>();
        probes.add(map.lobby(world));
        probes.add(map.spawnPoints(world, nl.djoleden.mc.cs.game.CsTeam.T).get(0));
        probes.add(map.spawnPoints(world, nl.djoleden.mc.cs.game.CsTeam.CT).get(0));
        for (Location l : probes) {
            if (isAir(world.getBlockAt(l.getBlockX(), FLOOR_Y - 1, l.getBlockZ()).getType())) return false;
        }
        return true;
    }

    /** Builds the whole map. Returns the number of blocks placed. */
    public int build(boolean clearFirst) {
        placed = 0;
        if (clearFirst) clear();
        buildFloor();
        for (int cz = 0; cz < map.cellsZ; cz++) {
            for (int cx = 0; cx < map.cellsX; cx++) {
                switch (map.cell(cx, cz)) {
                    case '#' -> buildBuilding(cx, cz);
                    case 'x' -> buildCover(cx, cz);
                    case 'p' -> buildTree(cx, cz);
                    case 'm' -> buildStall(cx, cz);
                    case 'w' -> buildArch(cx, cz);
                    case '~' -> buildCanal(cx, cz);
                    case '=' -> buildBridge(cx, cz);
                    default -> {
                    }
                }
            }
        }
        buildPools();
        shapeRiverbanks();
        for (int cz = 0; cz < map.cellsZ; cz++) {
            for (int cx = 0; cx < map.cellsX; cx++) {
                if (map.cell(cx, cz) == '#') buildFacade(cx, cz);
            }
        }
        buildCanopies();
        for (Site s : theme.landmarks) buildLandmark(s);
        if (theme.vines) buildVines();
        if (theme.snow) buildSnow();
        buildSigns();
        paintLetter('A', LETTER_A, false);
        paintLetter('B', LETTER_B, true);
        return placed;
    }

    // ================================================================== helpers

    private static int hash(int a, int b, int c) {
        int h = a * 734287 + b * 912931 + c * 438289 + 1013904223;
        h ^= (h >>> 13);
        h *= 0x5bd1e995;
        h ^= (h >>> 15);
        return h & 0x7fffffff;
    }

    private void set(int x, int y, int z, Material m) {
        world.getBlockAt(x, y, z).setType(m, false);
        placed++;
    }

    private void set(int x, int y, int z, BlockData data) {
        world.getBlockAt(x, y, z).setBlockData(data, false);
        placed++;
    }

    private void setIfAir(int x, int y, int z, Material m) {
        if (isAir(x, y, z)) set(x, y, z, m);
    }

    private Material type(int x, int y, int z) {
        return world.getBlockAt(x, y, z).getType();
    }

    private boolean isAir(int x, int y, int z) {
        return isAir(type(x, y, z));
    }

    private static boolean isAir(Material m) {
        return m == Material.AIR || m == Material.CAVE_AIR || m == Material.VOID_AIR;
    }

    private Leaves leaves(Material m) {
        Leaves l = (Leaves) m.createBlockData();
        l.setPersistent(true);
        return l;
    }

    /** The outer city wall: the grid edge plus any row/column that is solid all the way across. */
    private boolean isBorder(int cx, int cz) {
        if (cx <= 0 || cz <= 0 || cx >= map.cellsX - 1 || cz >= map.cellsZ - 1) return true;
        return solidRow[cz] || solidCol[cx];
    }

    private Site siteAt(int cx, int cz) {
        for (Site s : theme.landmarks) if (s.contains(cx, cz)) return s;
        return null;
    }

    int heightOf(int cx, int cz) {
        if (isBorder(cx, cz)) return 11;
        Site s = siteAt(cx, cz);
        if (s != null) return s.height();
        int base = theme.roofStyle == Theme.RoofStyle.PITCHED ? 5 : 6;
        return base + hash(cx / 2, cz / 2, 1) % 4;
    }

    private Palette paletteOf(int cx, int cz) {
        if (isBorder(cx, cz)) return theme.cityWall;
        Site s = siteAt(cx, cz);
        if (s != null) return s.palette();
        return theme.palettes[hash(cx / 2 + 7, cz / 2 + 3, 2) % theme.palettes.length];
    }

    private MultipleFacing connected(Material m, BlockFace... faces) {
        MultipleFacing data = (MultipleFacing) m.createBlockData();
        for (BlockFace f : faces) {
            if (data.getAllowedFaces().contains(f)) data.setFace(f, true);
        }
        return data;
    }

    private void clear() {
        int top = GROUND + 45;
        for (int x = -4; x < map.sizeX + 4; x++) {
            for (int z = -4; z < map.sizeZ + 4; z++) {
                for (int y = FLOOR_Y - 4; y <= top; y++) {
                    Block b = world.getBlockAt(x, y, z);
                    if (!isAir(b.getType())) b.setType(Material.AIR, false);
                }
            }
        }
    }

    // ================================================================== floor

    private void buildFloor() {
        for (int x = 0; x < map.sizeX; x++) {
            for (int z = 0; z < map.sizeZ; z++) {
                set(x, FLOOR_Y - 1, z, theme.subFloor);
                set(x, FLOOR_Y, z, floorMaterial(x, z));
            }
        }
    }

    private static Material weighted(Material[] mats, int[] weights, int roll) {
        int total = 0;
        for (int w : weights) total += w;
        int r = roll % total;
        for (int i = 0; i < mats.length; i++) {
            r -= weights[i];
            if (r < 0) return mats[i];
        }
        return mats[0];
    }

    private Material floorMaterial(int x, int z) {
        char zone = map.zoneAtBlock(x, z);
        int r = hash(x, z, 7) % 100;
        boolean checker = ((x >> 1) + (z >> 1)) % 2 == 0;
        switch (zone) {
            case 'T' -> {
                if (r < 8) return theme.tFloorAccent;
                return checker ? theme.tFloorA : theme.tFloorB;
            }
            case 'C' -> {
                if (r < 8) return theme.ctFloorAccent;
                return checker ? theme.ctFloorA : theme.ctFloorB;
            }
            case 'A', 'B' -> {
                if (isSiteEdge(x, z, zone)) {
                    return ((x + z) & 3) < 2 ? Material.YELLOW_CONCRETE : Material.BLACK_CONCRETE;
                }
                if (r < 60) return theme.siteFloor[0];
                if (r < 85) return theme.siteFloor[1];
                return theme.siteFloor[2];
            }
            case '#' -> {
                return theme.subFloor;
            }
            default -> {
                int patch = hash(x / 5, z / 5, 9) % 100;
                if (patch < 18) return theme.streetPatch[r % theme.streetPatch.length];
                return weighted(theme.street, theme.streetWeights, r);
            }
        }
    }

    private boolean isSiteEdge(int x, int z, char site) {
        return map.zoneAtBlock(x + 1, z) != site || map.zoneAtBlock(x - 1, z) != site
                || map.zoneAtBlock(x, z + 1) != site || map.zoneAtBlock(x, z - 1) != site;
    }

    // ================================================================== buildings

    private boolean sameBuilding(int x, int z, int h) {
        int cx = Math.floorDiv(x, CELL), cz = Math.floorDiv(z, CELL);
        return map.cell(cx, cz) == '#' && !isBorder(cx, cz) && heightOf(cx, cz) == h;
    }

    /** Distance (in blocks, max 5) to the edge of this building, for hipped roofs. */
    private int roofDistance(int x, int z, int h) {
        for (int d = 1; d <= 5; d++) {
            for (int dx = -d; dx <= d; dx++) {
                for (int dz = -d; dz <= d; dz++) {
                    if (Math.abs(dx) + Math.abs(dz) > d) continue;
                    if (!sameBuilding(x + dx, z + dz, h)) return d;
                }
            }
        }
        return 6;
    }

    private void buildBuilding(int cx, int cz) {
        int h = heightOf(cx, cz);
        Palette pal = paletteOf(cx, cz);
        boolean border = isBorder(cx, cz);
        for (int lx = 0; lx < CELL; lx++) {
            for (int lz = 0; lz < CELL; lz++) {
                int x = cx * CELL + lx;
                int z = cz * CELL + lz;
                BlockFace face = null;
                int faces = 0;
                for (BlockFace f : SIDES) {
                    if (map.cellAtBlock(x + f.getModX(), z + f.getModZ()) != '#') {
                        face = f;
                        faces++;
                    }
                }
                int u = face == null ? 0 : (face == BlockFace.NORTH || face == BlockFace.SOUTH ? x : z);
                for (int rel = 0; rel < h; rel++) {
                    Material m = pal.body();
                    boolean window = false;
                    if (faces > 0) {
                        if (rel == 0) m = pal.base();
                        else if (rel == h - 1) m = pal.cornice();
                        else if (faces > 1 || Math.floorMod(u, 8) == 0) m = pal.base();
                        else if (!border && theme.window != null && h >= 5 && (rel == 2 || rel == 3)
                                && (Math.floorMod(u, 4) == 1 || Math.floorMod(u, 4) == 2)) {
                            window = true;
                        } else if (border && rel == h - 3) {
                            m = pal.cornice();
                        }
                    }
                    if (window) {
                        BlockFace[] connect = (face == BlockFace.NORTH || face == BlockFace.SOUTH)
                                ? new BlockFace[]{BlockFace.EAST, BlockFace.WEST, face.getOppositeFace()}
                                : new BlockFace[]{BlockFace.NORTH, BlockFace.SOUTH, face.getOppositeFace()};
                        set(x, GROUND + rel, z, connected(theme.window, connect));
                        set(x - face.getModX(), GROUND + rel, z - face.getModZ(), theme.windowBack);
                    } else {
                        set(x, GROUND + rel, z, m);
                    }
                }
                buildRoofColumn(x, z, h, pal, border, faces > 0);
            }
        }
    }

    private void buildRoofColumn(int x, int z, int h, Palette pal, boolean border, boolean exposed) {
        int top = GROUND + h;
        if (border || theme.roofStyle == Theme.RoofStyle.FLAT) {
            if (exposed) {
                if (((x + z) & 1) == 0) set(x, top, z, pal.cap());
            } else if (!border && hash(x, z, 31) % 23 == 0) {
                set(x, top, z, Material.BARREL);
            }
            return;
        }
        if (theme.roofStyle == Theme.RoofStyle.PITCHED) {
            int d = Math.min(4, roofDistance(x, z, h));
            for (int k = 0; k < d; k++) set(x, top + k, z, pal.roof());
            int cx = Math.floorDiv(x, CELL), cz = Math.floorDiv(z, CELL);
            if (d == 3 && Math.floorMod(x, CELL) == 1 && Math.floorMod(z, CELL) == 1 && hash(cx, cz, 61) % 3 == 0) {
                for (int k = d; k < d + 3; k++) set(x, top + k, z, Material.BRICKS);
                set(x, top + d + 3, z, Material.CAMPFIRE);
            }
            return;
        }
        // OVERGROWN: broken crenellations, moss and bushes on the roof
        int r = hash(x, z, 33) % 100;
        if (exposed) {
            if (((x + z) & 1) == 0 && r < 70) set(x, top, z, pal.cap());
            else if (r < 85) set(x, top, z, leaves(Material.JUNGLE_LEAVES));
        } else if (r < 30) {
            set(x, top, z, leaves(r < 15 ? Material.JUNGLE_LEAVES : Material.OAK_LEAVES));
            if (r < 6) set(x, top + 1, z, leaves(Material.JUNGLE_LEAVES));
        } else if (r < 55) {
            set(x, top, z, Material.MOSS_CARPET);
        }
    }

    private void buildFacade(int cx, int cz) {
        int h = heightOf(cx, cz);
        for (BlockFace dir : SIDES) {
            int ncx = cx + dir.getModX();
            int ncz = cz + dir.getModZ();
            char n = map.cell(ncx, ncz);
            if (n == '#' || n == '~') continue;
            boolean northSouth = dir == BlockFace.NORTH || dir == BlockFace.SOUTH;
            int roll = hash(cx, cz, dir.ordinal() + 40) % 6;
            for (int u = 0; u < CELL; u++) {
                int lx = northSouth ? u : (dir == BlockFace.EAST ? CELL - 1 : 0);
                int lz = northSouth ? (dir == BlockFace.SOUTH ? CELL - 1 : 0) : u;
                int fx = cx * CELL + lx;
                int fz = cz * CELL + lz;
                int ox = fx + dir.getModX();
                int oz = fz + dir.getModZ();

                if (roll <= 1 && theme.door != null) {
                    if (u == 1) placeDoor(fx, fz, dir);
                    if (theme.awnings.length > 0) {
                        Material[] colors = theme.awnings[hash(cx, cz, dir.ordinal()) % theme.awnings.length];
                        setIfAir(ox, GROUND + 3, oz, colors[u % 2]);
                        if (u == 2 && isAir(ox, GROUND + 2, oz)) {
                            Lantern lantern = (Lantern) Material.LANTERN.createBlockData();
                            lantern.setHanging(true);
                            set(ox, GROUND + 2, oz, lantern);
                        }
                    }
                } else if (roll == 2 && h >= 7 && u == 2) {
                    int y = GROUND + h - 3;
                    if (isAir(ox, y, oz)) {
                        Material banner = bannerFor(map.zone(ncx, ncz), hash(cx, cz, 77));
                        Directional d = (Directional) banner.createBlockData();
                        d.setFacing(dir);
                        set(ox, y, oz, d);
                    }
                } else if (roll == 3 && u == 1 && isAir(ox, GROUND, oz) && n != 'x' && n != '=') {
                    set(ox, GROUND, oz, hash(fx, fz, 5) % 2 == 0 ? Material.DECORATED_POT : Material.BARREL);
                }
            }
        }
    }

    private Material bannerFor(char zone, int roll) {
        if (zone == 'T') return Material.RED_WALL_BANNER;
        if (zone == 'C') return Material.CYAN_WALL_BANNER;
        Material[] options = switch (theme.tree) {
            case PALM -> new Material[]{Material.ORANGE_WALL_BANNER, Material.YELLOW_WALL_BANNER, Material.WHITE_WALL_BANNER, Material.BROWN_WALL_BANNER};
            case PINE -> new Material[]{Material.BLUE_WALL_BANNER, Material.WHITE_WALL_BANNER, Material.RED_WALL_BANNER, Material.LIGHT_GRAY_WALL_BANNER};
            case JUNGLE -> new Material[]{Material.GREEN_WALL_BANNER, Material.LIME_WALL_BANNER, Material.BROWN_WALL_BANNER, Material.ORANGE_WALL_BANNER};
        };
        return options[roll % options.length];
    }

    private void placeDoor(int x, int z, BlockFace facing) {
        Door lower = (Door) theme.door.createBlockData();
        lower.setFacing(facing);
        lower.setHalf(Bisected.Half.BOTTOM);
        Door upper = (Door) theme.door.createBlockData();
        upper.setFacing(facing);
        upper.setHalf(Bisected.Half.TOP);
        set(x, GROUND, z, lower);
        set(x, GROUND + 1, z, upper);
        set(x, GROUND + 2, z, theme.tree == Theme.Tree.PINE ? Material.STRIPPED_DARK_OAK_LOG : Material.STRIPPED_SPRUCE_LOG);
    }

    // ================================================================== props

    private void buildCover(int cx, int cz) {
        int x0 = cx * CELL;
        int z0 = cz * CELL;
        int variant = hash(cx, cz, 3) % 3;
        int bx = x0 + (variant == 2 ? 0 : 1);
        int bz = z0 + (variant == 1 ? 0 : 1);
        for (int dx = 0; dx < 2; dx++) {
            for (int dz = 0; dz < 2; dz++) {
                set(bx + dx, GROUND, bz + dz, theme.crateBig);
                set(bx + dx, GROUND + 1, bz + dz, (dx + dz) % 2 == 0 ? theme.crateBigAlt : theme.crateBig);
            }
        }
        int sx = variant == 2 ? x0 + 3 : x0;
        set(sx, GROUND, z0 + 3, theme.crateSmall);
    }

    private void buildTree(int cx, int cz) {
        int tx = cx * CELL + 1;
        int tz = cz * CELL + 1;
        switch (theme.tree) {
            case PALM -> buildPalm(cx, cz, tx, tz);
            case PINE -> buildPine(cx, cz, tx, tz);
            case JUNGLE -> buildJungleTree(cx, cz, tx, tz);
        }
    }

    private void buildPalm(int cx, int cz, int tx, int tz) {
        int height = 6 + hash(cx, cz, 4) % 2;
        set(tx, FLOOR_Y, tz, Material.COARSE_DIRT);
        for (int y = 0; y < height; y++) set(tx, GROUND + y, tz, Material.JUNGLE_LOG);
        int top = GROUND + height;
        Leaves leaves = leaves(Material.JUNGLE_LEAVES);
        set(tx, top, tz, leaves);
        set(tx, top - 1, tz, leaves);
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
        for (int[] d : dirs) {
            boolean diagonal = d[0] != 0 && d[1] != 0;
            int len = diagonal ? 2 : 3;
            for (int i = 1; i <= len; i++) {
                int y = i == len ? top - 1 : top;
                if (isAir(tx + d[0] * i, y, tz + d[1] * i)) set(tx + d[0] * i, y, tz + d[1] * i, leaves);
            }
        }
        Directional cocoa = (Directional) Material.COCOA.createBlockData();
        cocoa.setFacing(BlockFace.WEST);
        if (isAir(tx + 1, top - 2, tz)) set(tx + 1, top - 2, tz, cocoa);
    }

    private void buildPine(int cx, int cz, int tx, int tz) {
        int height = 8 + hash(cx, cz, 4) % 3;
        set(tx, FLOOR_Y, tz, Material.PODZOL);
        for (int y = 0; y < height; y++) set(tx, GROUND + y, tz, Material.SPRUCE_LOG);
        Leaves leaves = leaves(Material.SPRUCE_LEAVES);
        int top = GROUND + height;
        set(tx, top, tz, leaves);
        set(tx, top + 1, tz, leaves);
        // Layered cone, starting above head height so it doesn't block walking
        for (int y = GROUND + 3; y < top; y++) {
            int fromTop = top - y;
            int r = fromTop % 2 == 0 ? Math.min(3, fromTop / 2 + 1) : Math.max(1, Math.min(3, fromTop / 2));
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    if (Math.abs(dx) + Math.abs(dz) > r + (r > 1 ? 1 : 0)) continue;
                    if (isAir(tx + dx, y, tz + dz)) set(tx + dx, y, tz + dz, leaves);
                }
            }
        }
    }

    private void buildJungleTree(int cx, int cz, int tx, int tz) {
        int height = 8 + hash(cx, cz, 4) % 3;
        set(tx, FLOOR_Y, tz, Material.ROOTED_DIRT);
        for (int y = 0; y < height; y++) set(tx, GROUND + y, tz, Material.JUNGLE_LOG);
        Leaves leaves = leaves(Material.JUNGLE_LEAVES);
        int top = GROUND + height;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int dy = -1; dy <= 2; dy++) {
                    double d = Math.sqrt(dx * dx + dz * dz + dy * dy * 2.5);
                    if (d <= 3.2 && isAir(tx + dx, top + dy, tz + dz)) set(tx + dx, top + dy, tz + dz, leaves);
                }
            }
        }
        // Vines hanging from the crown (out of reach from the ground)
        for (BlockFace f : SIDES) {
            int vx = tx + f.getModX() * 4;
            int vz = tz + f.getModZ() * 4;
            for (int y = top; y >= GROUND + 4; y--) {
                if (!isAir(vx, y, vz)) break;
                set(vx, y, vz, connected(Material.VINE, f.getOppositeFace()));
            }
        }
    }

    private void buildStall(int cx, int cz) {
        int x0 = cx * CELL;
        int z0 = cz * CELL;
        if (theme.awnings.length == 0) {
            buildStatue(x0, z0);
            return;
        }
        Material[] colors = theme.awnings[hash(cx, cz, 8) % theme.awnings.length];
        for (int lx = 0; lx < CELL; lx++) {
            for (int lz = 0; lz < CELL; lz++) {
                boolean corner = (lx == 0 || lx == CELL - 1) && (lz == 0 || lz == CELL - 1);
                if (corner) {
                    set(x0 + lx, GROUND, z0 + lz, theme.stallPost);
                    set(x0 + lx, GROUND + 1, z0 + lz, theme.stallPost);
                }
                set(x0 + lx, GROUND + 2, z0 + lz, colors[lx % 2]);
            }
        }
        if (theme.tree == Theme.Tree.PINE) {
            set(x0 + 1, GROUND, z0 + 1, Material.BARREL); // fish market
            set(x0 + 2, GROUND, z0 + 1, Material.BLUE_ICE);
            set(x0 + 1, GROUND, z0 + 2, Material.SPRUCE_PLANKS);
        } else {
            set(x0 + 1, GROUND, z0 + 1, Material.BARREL);
            set(x0 + 2, GROUND, z0 + 1, Material.DECORATED_POT);
            set(x0 + 1, GROUND, z0 + 2, Material.HAY_BLOCK);
        }
    }

    /** A weathered stone guardian statue with emerald eyes. */
    private void buildStatue(int x0, int z0) {
        for (int dx = 1; dx <= 2; dx++) {
            for (int dz = 1; dz <= 2; dz++) set(x0 + dx, GROUND, z0 + dz, Material.CHISELED_STONE_BRICKS);
        }
        set(x0 + 1, GROUND + 1, z0 + 1, Material.MOSSY_STONE_BRICKS);
        set(x0 + 1, GROUND + 2, z0 + 1, Material.MOSSY_STONE_BRICKS);
        set(x0 + 1, GROUND + 3, z0 + 1, Material.CHISELED_STONE_BRICKS);
        set(x0 + 2, GROUND + 2, z0 + 1, Material.MOSSY_STONE_BRICK_WALL);
        set(x0 + 1, GROUND + 2, z0 + 2, Material.MOSSY_STONE_BRICK_WALL);
        set(x0 + 1, GROUND + 4, z0 + 1, Material.EMERALD_BLOCK);
        set(x0 + 2, GROUND + 1, z0 + 2, Material.MOSS_CARPET);
    }

    private void buildArch(int cx, int cz) {
        boolean spansX = map.isSolidCell(cx - 1, cz) && map.isSolidCell(cx + 1, cz);
        int h = spansX
                ? Math.min(heightOf(cx - 1, cz), heightOf(cx + 1, cz))
                : Math.min(heightOf(cx, cz - 1), heightOf(cx, cz + 1));
        Palette pal = spansX ? paletteOf(cx - 1, cz) : paletteOf(cx, cz - 1);
        for (int lx = 0; lx < CELL; lx++) {
            for (int lz = 0; lz < CELL; lz++) {
                int x = cx * CELL + lx;
                int z = cz * CELL + lz;
                int across = spansX ? lx : lz;
                int along = spansX ? lz : lx;
                boolean outer = along == 0 || along == CELL - 1;
                for (int rel = 3; rel < h; rel++) {
                    if (rel == 3 && (across == 1 || across == 2)) {
                        Slab slab = (Slab) archSlab().createBlockData();
                        slab.setType(Slab.Type.TOP);
                        set(x, GROUND + rel, z, slab);
                    } else {
                        set(x, GROUND + rel, z, outer && rel == h - 1 ? pal.cornice() : pal.body());
                    }
                }
                if (outer && ((x + z) & 1) == 0) set(x, GROUND + h, z, pal.cap());
            }
        }
    }

    private Material archSlab() {
        return switch (theme.tree) {
            case PALM -> Material.SMOOTH_SANDSTONE_SLAB;
            case PINE -> Material.STONE_BRICK_SLAB;
            case JUNGLE -> Material.MOSSY_STONE_BRICK_SLAB;
        };
    }

    private void buildCanal(int cx, int cz) {
        for (int lx = 0; lx < CELL; lx++) {
            for (int lz = 0; lz < CELL; lz++) {
                int x = cx * CELL + lx;
                int z = cz * CELL + lz;
                set(x, FLOOR_Y - 1, z, theme.canalBottom);
                boolean floe = theme.snow && hash(x / 2, z / 2, 17) % 7 == 0; // ice floes to hop across
                set(x, FLOOR_Y, z, floe ? Material.ICE : Material.WATER);
            }
        }
    }

    private boolean isWater(int cx, int cz) {
        return map.cell(cx, cz) == '~';
    }

    /**
     * A wooden bridge. The crossing direction is worked out from where the water is: water to the
     * east/west means you cross north-south, so the railings go on the east/west edges (and the
     * other way round). No railing between two halves of a wide bridge.
     */
    private void buildBridge(int cx, int cz) {
        int waterEW = (isWater(cx - 1, cz) ? 1 : 0) + (isWater(cx + 1, cz) ? 1 : 0);
        int waterNS = (isWater(cx, cz - 1) ? 1 : 0) + (isWater(cx, cz + 1) ? 1 : 0);
        boolean crossNorthSouth = waterEW >= waterNS;
        boolean railLow, railHigh; // west/north edge, east/south edge
        if (crossNorthSouth) {
            railLow = map.cell(cx - 1, cz) != '=';
            railHigh = map.cell(cx + 1, cz) != '=';
        } else {
            railLow = map.cell(cx, cz - 1) != '=';
            railHigh = map.cell(cx, cz + 1) != '=';
        }
        BlockFace a = crossNorthSouth ? BlockFace.NORTH : BlockFace.WEST;
        BlockFace b = crossNorthSouth ? BlockFace.SOUTH : BlockFace.EAST;
        for (int lx = 0; lx < CELL; lx++) {
            for (int lz = 0; lz < CELL; lz++) {
                int x = cx * CELL + lx;
                int z = cz * CELL + lz;
                set(x, FLOOR_Y - 1, z, theme.canalBottom);
                int across = crossNorthSouth ? lx : lz;
                // planks laid across the direction of travel, darker beams at the edges
                set(x, FLOOR_Y, z, across == 0 || across == CELL - 1 ? Material.STRIPPED_SPRUCE_LOG : theme.bridge);
                boolean rail = (across == 0 && railLow) || (across == CELL - 1 && railHigh);
                if (rail) {
                    set(x, GROUND, z, connected(theme.bridgeRail, a, b));
                    int along = crossNorthSouth ? lz : lx;
                    if (along == 0 && hash(cx, cz, 5) % 2 == 0) {
                        Lantern lantern = (Lantern) Material.LANTERN.createBlockData();
                        set(x, GROUND + 1, z, lantern);
                    }
                }
            }
        }
    }

    /**
     * Breaks up the blocky 4x4 outline of rivers: the shore bites into the land here and there and
     * snowy gravel banks poke out into the water.
     */
    private void shapeRiverbanks() {
        for (int x = 0; x < map.sizeX; x++) {
            for (int z = 0; z < map.sizeZ; z++) {
                int cx = Math.floorDiv(x, CELL), cz = Math.floorDiv(z, CELL);
                char c = map.cell(cx, cz);
                int lx = Math.floorMod(x, CELL), lz = Math.floorMod(z, CELL);
                if (c == '~') {
                    for (BlockFace f : SIDES) {
                        char n = map.cell(cx + f.getModX(), cz + f.getModZ());
                        if (n == '~' || n == '=' || n == '#') continue;
                        int d = edgeDistance(lx, lz, f);
                        int noise = hash(x / 2, z / 2, 41) % 10;
                        if ((d == 0 && noise < 6) || (d == 1 && noise < 2)) {
                            int r = hash(x, z, 47) % 4;
                            set(x, FLOOR_Y, z, r == 0 ? Material.GRAVEL : r == 1 ? Material.STONE : Material.SNOW_BLOCK);
                            break;
                        }
                    }
                } else if (c == '.' && map.zone(cx, cz) == '.' && !nextToBridge(cx, cz)) {
                    for (BlockFace f : SIDES) {
                        if (map.cell(cx + f.getModX(), cz + f.getModZ()) != '~') continue;
                        int d = edgeDistance(lx, lz, f);
                        int noise = hash(x / 2, z / 2, 53) % 10;
                        if (d == 0 && noise < 4 && isAir(x, GROUND, z)) {
                            set(x, FLOOR_Y - 1, z, theme.canalBottom);
                            set(x, FLOOR_Y, z, Material.WATER);
                            break;
                        }
                    }
                }
            }
        }
    }

    /** How many blocks (0-3) a block in a cell is from the given side of that cell. */
    private static int edgeDistance(int lx, int lz, BlockFace side) {
        return switch (side) {
            case NORTH -> lz;
            case SOUTH -> CELL - 1 - lz;
            case WEST -> lx;
            default -> CELL - 1 - lx;
        };
    }

    private boolean nextToBridge(int cx, int cz) {
        for (BlockFace f : SIDES) if (map.cell(cx + f.getModX(), cz + f.getModZ()) == '=') return true;
        return false;
    }

    /** Fountains / ponds / pools: every cluster of 'f' cells becomes one pool with a centrepiece. */
    private void buildPools() {
        boolean[][] seen = new boolean[map.cellsZ][map.cellsX];
        for (int cz = 0; cz < map.cellsZ; cz++) {
            for (int cx = 0; cx < map.cellsX; cx++) {
                if (map.cell(cx, cz) != 'f' || seen[cz][cx]) continue;
                List<int[]> cluster = new ArrayList<>();
                ArrayDeque<int[]> q = new ArrayDeque<>();
                q.add(new int[]{cx, cz});
                seen[cz][cx] = true;
                while (!q.isEmpty()) {
                    int[] c = q.poll();
                    cluster.add(c);
                    for (BlockFace f : SIDES) {
                        int nx = c[0] + f.getModX(), nz = c[1] + f.getModZ();
                        if (map.cell(nx, nz) == 'f' && !seen[nz][nx]) {
                            seen[nz][nx] = true;
                            q.add(new int[]{nx, nz});
                        }
                    }
                }
                buildPool(cluster);
            }
        }
    }

    private void buildPool(List<int[]> cells) {
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (int[] c : cells) {
            minX = Math.min(minX, c[0] * CELL);
            minZ = Math.min(minZ, c[1] * CELL);
            maxX = Math.max(maxX, c[0] * CELL + CELL - 1);
            maxZ = Math.max(maxZ, c[1] * CELL + CELL - 1);
        }
        int centreX = (minX + maxX + 1) / 2 - 1;
        int centreZ = (minZ + maxZ + 1) / 2 - 1;
        for (int[] c : cells) {
            for (int lx = 0; lx < CELL; lx++) {
                for (int lz = 0; lz < CELL; lz++) {
                    int x = c[0] * CELL + lx;
                    int z = c[1] * CELL + lz;
                    boolean rim = false;
                    for (BlockFace f : SIDES) {
                        if (map.cellAtBlock(x + f.getModX(), z + f.getModZ()) != 'f') rim = true;
                    }
                    boolean centre = x >= centreX && x <= centreX + 1 && z >= centreZ && z <= centreZ + 1;
                    if (rim) {
                        set(x, FLOOR_Y, z, theme.poolRim);
                        set(x, GROUND, z, theme.poolRimTop);
                    } else if (centre) {
                        set(x, FLOOR_Y, z, theme.poolCentre);
                        int hgt = theme.poolCentreHeight;
                        for (int rel = 0; rel < hgt; rel++) {
                            set(x, GROUND + rel, z, rel % 4 == 0 ? theme.poolRim : theme.poolCentre);
                        }
                        set(x, GROUND + hgt, z, theme.poolTop);
                    } else {
                        set(x, FLOOR_Y - 1, z, theme.poolBottom);
                        set(x, FLOOR_Y, z, theme.poolSurface);
                        if (theme.vines && theme.poolSurface == Material.WATER && hash(x, z, 23) % 6 == 0) {
                            set(x, GROUND, z, Material.LILY_PAD);
                        }
                    }
                }
            }
        }
    }

    /** Cloth (or leaves) stretched over the narrow alleys. */
    private void buildCanopies() {
        if (theme.canopies.length == 0) return;
        for (int cz = 0; cz < map.cellsZ; cz++) {
            for (int cx = 0; cx < map.cellsX; cx++) {
                if (map.cell(cx, cz) != '.') continue;
                boolean walledX = map.isSolidCell(cx - 1, cz) && map.isSolidCell(cx + 1, cz);
                boolean walledZ = map.isSolidCell(cx, cz - 1) && map.isSolidCell(cx, cz + 1);
                if (!walledX && !walledZ) continue;
                Material[] colors = theme.canopies[hash(walledX ? cx : 0, walledX ? 0 : cz, 12) % theme.canopies.length];
                boolean leafy = colors[0].name().endsWith("LEAVES");
                for (int along = 0; along < CELL; along += leafy ? 1 : 2) {
                    for (int across = 0; across < CELL; across++) {
                        int x = cx * CELL + (walledX ? across : along);
                        int z = cz * CELL + (walledX ? along : across);
                        int sag = (across == 1 || across == 2) ? 0 : 1;
                        if (leafy) {
                            if (hash(x, z, 13) % 3 != 0) set(x, GROUND + 4 + sag, z, leaves(colors[0]));
                        } else {
                            set(x, GROUND + 3 + sag, z, colors[(along / 2) % 2]);
                        }
                    }
                }
            }
        }
    }

    /** Vines creeping down the walls (kept out of reach so nobody can climb onto roofs). */
    private void buildVines() {
        for (int x = 0; x < map.sizeX; x++) {
            for (int z = 0; z < map.sizeZ; z++) {
                int cx = Math.floorDiv(x, CELL), cz = Math.floorDiv(z, CELL);
                if (map.cell(cx, cz) != '#' || hash(x, z, 51) % 4 != 0) continue;
                int h = heightOf(cx, cz);
                for (BlockFace f : SIDES) {
                    int ox = x + f.getModX(), oz = z + f.getModZ();
                    if (map.cellAtBlock(ox, oz) == '#') continue;
                    int len = 2 + hash(x, z, f.ordinal()) % Math.max(1, h - 4);
                    for (int rel = h - 1; rel >= Math.max(4, h - len); rel--) {
                        if (!isAir(ox, GROUND + rel, oz)) break;
                        set(ox, GROUND + rel, oz, connected(Material.VINE, f.getOppositeFace()));
                    }
                }
            }
        }
    }

    /** A blanket of snow on every roof and on parts of the streets. */
    private void buildSnow() {
        for (int x = 0; x < map.sizeX; x++) {
            for (int z = 0; z < map.sizeZ; z++) {
                char zone = map.zoneAtBlock(x, z);
                for (int y = GROUND + 44; y >= FLOOR_Y; y--) {
                    Material m = type(x, y, z);
                    if (isAir(m)) continue;
                    if (snowable(m)) {
                        boolean street = y == FLOOR_Y;
                        boolean skip = street && (zone == 'A' || zone == 'B' || hash(x, z, 71) % 100 >= 45);
                        if (!skip) set(x, y + 1, z, Material.SNOW);
                    }
                    break;
                }
            }
        }
    }

    private static boolean snowable(Material m) {
        String n = m.name();
        for (String bad : new String[]{"PANE", "FENCE", "WALL", "BARS", "LANTERN", "SLAB", "STAIRS", "DOOR", "SIGN",
                "BANNER", "WATER", "ROD", "POT", "CARPET", "SNOW", "TORCH", "VINE", "LILY", "CAMPFIRE", "CHAIN", "BELL",
                "ICE", "GLASS"}) {
            if (n.contains(bad)) return false;
        }
        return true;
    }

    // ================================================================== landmarks

    private void buildLandmark(Site s) {
        switch (s.landmark()) {
            case GRAND_DOME -> buildGrandDome(s);
            case WIND_TOWERS -> buildWindTowers(s);
            case MINARET -> buildMinaret(s);
            case WATER_TOWER -> buildWaterTower(s);
            case CHAPEL -> buildChapel(s);
            case LIGHTHOUSE -> buildLighthouse(s);
            case CRANE -> buildCrane(s);
            case ZIGGURAT -> buildZiggurat(s);
            case GIANT_TREE -> buildGiantTree(s);
            case RUINED_TOWER -> buildRuinedTower(s);
        }
    }

    private void dome(int cx, int y0, int cz, int r, Material m) {
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dy = 0; dy <= r; dy++) {
                    double d = Math.sqrt(dx * dx + dy * dy * 1.15 + dz * dz);
                    if (d <= r + 0.4 && d > r - 1.1) set(cx + dx, y0 + dy, cz + dz, m);
                }
            }
        }
    }

    private void cylinder(int cx, int y0, int y1, int cz, double r, Material m, Material window, int windowEvery) {
        for (int dx = (int) -Math.ceil(r); dx <= Math.ceil(r); dx++) {
            for (int dz = (int) -Math.ceil(r); dz <= Math.ceil(r); dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > r + 0.4 || d <= r - 0.9) continue;
                boolean isWindow = window != null && Math.floorMod(dx + dz * 3, windowEvery) == 0;
                for (int y = y0; y <= y1; y++) {
                    boolean mid = y > y0 && y < y1;
                    set(cx + dx, y, cz + dz, isWindow && mid ? window : m);
                }
            }
        }
    }

    private void disc(int cx, int y, int cz, double r, Material m) {
        for (int dx = (int) -Math.ceil(r); dx <= Math.ceil(r); dx++) {
            for (int dz = (int) -Math.ceil(r); dz <= Math.ceil(r); dz++) {
                if (Math.sqrt(dx * dx + dz * dz) <= r + 0.4) set(cx + dx, y, cz + dz, m);
            }
        }
    }

    private void box(int x0, int y0, int z0, int x1, int y1, int z1, Material m) {
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) set(x, y, z, m);
            }
        }
    }

    private void finial(int x, int y, int z) {
        set(x, y, z, Material.GOLD_BLOCK);
        set(x, y + 1, z, Material.LIGHTNING_ROD);
    }

    private static final Material DOME = Material.WAXED_OXIDIZED_CUT_COPPER;

    /** A big copper-green dome on a drum, with four little corner turrets. */
    private void buildGrandDome(Site r) {
        int cx = (r.x0() + r.x1() + 1) / 2;
        int cz = (r.z0() + r.z1() + 1) / 2;
        int roof = r.roof();
        cylinder(cx, roof, roof + 2, cz, 7, Material.CUT_SANDSTONE, Material.DARK_OAK_PLANKS, 3);
        disc(cx, roof + 3, cz, 7, Material.CHISELED_SANDSTONE);
        dome(cx, roof + 4, cz, 6, DOME);
        finial(cx, roof + 10, cz);
        int[][] corners = {{r.x0() + 1, r.z0() + 1}, {r.x1() - 1, r.z0() + 1}, {r.x0() + 1, r.z1() - 1}, {r.x1() - 1, r.z1() - 1}};
        for (int[] c : corners) {
            for (int y = roof; y < roof + 5; y++) set(c[0], y, c[1], y == roof + 4 ? Material.CHISELED_SANDSTONE : Material.SMOOTH_SANDSTONE);
            set(c[0], roof + 5, c[1], DOME);
            set(c[0], roof + 6, c[1], Material.LIGHTNING_ROD);
        }
    }

    /** Persian-style wind catchers: square towers with dark vents near the top. */
    private void buildWindTowers(Site r) {
        int roof = r.roof();
        int[][] towers = {{r.x0() + 3, r.z0() + 3, 9}, {r.x1() - 4, r.z0() + 5, 12}, {r.x0() + 8, r.z1() - 4, 7}};
        for (int[] t : towers) {
            int h = t[2];
            for (int dx = 0; dx < 3; dx++) {
                for (int dz = 0; dz < 3; dz++) {
                    boolean centreOfFace = (dx == 1) != (dz == 1);
                    for (int rel = 0; rel < h; rel++) {
                        Material m;
                        if (rel >= h - 4 && rel < h - 1 && centreOfFace) m = Material.DARK_OAK_PLANKS;
                        else if (rel == h - 1) m = Material.CUT_SANDSTONE;
                        else m = r.palette().body();
                        set(t[0] + dx, roof + rel, t[1] + dz, m);
                    }
                    set(t[0] + dx, roof + h, t[1] + dz, Material.SMOOTH_SANDSTONE_SLAB);
                }
            }
        }
    }

    /** A tall minaret with a balcony and a small green dome. */
    private void buildMinaret(Site r) {
        int x = r.x1() - 3;
        int z = r.z0() + 3;
        int roof = r.roof();
        int top = GROUND + 34;
        cylinder(x, roof, top, z, 1.6, r.palette().body(), Material.DARK_OAK_PLANKS, 4);
        for (int y = roof + 6; y < top; y += 7) cylinder(x, y, y, z, 1.6, Material.CHISELED_SANDSTONE, null, 1);
        int by = top - 6;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > 3.4) continue;
                if (d > 1.9) set(x + dx, by, z + dz, Material.CUT_SANDSTONE);
                if (d > 2.5) set(x + dx, by + 1, z + dz, Material.SANDSTONE_WALL);
            }
        }
        dome(x, top + 1, z, 2, DOME);
        finial(x, top + 3, z);
    }

    /** A wooden water tank on stilts. */
    private void buildWaterTower(Site r) {
        int cx = (r.x0() + r.x1() + 1) / 2;
        int cz = (r.z0() + r.z1() + 1) / 2;
        int roof = r.roof();
        int deck = roof + 7;
        for (int[] leg : new int[][]{{-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) {
            for (int y = roof; y < deck; y++) set(cx + leg[0], y, cz + leg[1], Material.STRIPPED_SPRUCE_LOG);
        }
        for (int i = -2; i <= 2; i++) {
            set(cx + i, roof + 3, cz - 3, connected(Material.SPRUCE_FENCE, BlockFace.EAST, BlockFace.WEST));
            set(cx + i, roof + 3, cz + 3, connected(Material.SPRUCE_FENCE, BlockFace.EAST, BlockFace.WEST));
            set(cx - 3, roof + 3, cz + i, connected(Material.SPRUCE_FENCE, BlockFace.NORTH, BlockFace.SOUTH));
            set(cx + 3, roof + 3, cz + i, connected(Material.SPRUCE_FENCE, BlockFace.NORTH, BlockFace.SOUTH));
        }
        box(cx - 4, deck, cz - 4, cx + 4, deck, cz + 4, Material.SPRUCE_PLANKS);
        cylinder(cx, deck + 1, deck + 6, cz, 3.6, Material.SPRUCE_PLANKS, null, 1);
        cylinder(cx, deck + 2, deck + 2, cz, 3.6, Material.STRIPPED_SPRUCE_WOOD, null, 1);
        cylinder(cx, deck + 5, deck + 5, cz, 3.6, Material.STRIPPED_SPRUCE_WOOD, null, 1);
        for (int layer = 0; layer < 4; layer++) disc(cx, deck + 7 + layer, cz, 3.6 - layer * 1.1, Material.DARK_OAK_PLANKS);
    }

    /** White chapel with a bell tower and a pointed slate spire. */
    private void buildChapel(Site r) {
        int roof = r.roof();
        int tx = r.x0() + 1;
        int tz = (r.z0() + r.z1()) / 2 - 1;
        int towerTop = roof + 9;
        for (int dx = 0; dx < 4; dx++) {
            for (int dz = 0; dz < 4; dz++) {
                boolean corner = (dx == 0 || dx == 3) && (dz == 0 || dz == 3);
                boolean edge = dx == 0 || dx == 3 || dz == 0 || dz == 3;
                for (int y = GROUND + 2; y <= towerTop; y++) {
                    if (!edge) {
                        if (y == towerTop - 3) set(tx + dx, y, tz + dz, Material.BELL);
                        else if (y < towerTop - 3) set(tx + dx, y, tz + dz, Material.WHITE_TERRACOTTA);
                        else set(tx + dx, y, tz + dz, Material.AIR);
                        continue;
                    }
                    boolean belfry = !corner && y >= towerTop - 4 && y <= towerTop - 2;
                    set(tx + dx, y, tz + dz, belfry ? Material.AIR : corner ? Material.STRIPPED_DARK_OAK_LOG : r.palette().body());
                }
            }
        }
        int y = towerTop + 1;
        for (int inset = 0; inset <= 1; inset++) {
            for (int k = 0; k < 3; k++, y++) {
                box(tx + inset, y, tz + inset, tx + 3 - inset, y, tz + 3 - inset, Material.DEEPSLATE_TILES);
            }
        }
        set(tx + 1, y, tz + 1, Material.DEEPSLATE_TILES);
        set(tx + 1, y + 1, tz + 1, Material.GOLD_BLOCK);
        set(tx + 1, y + 2, tz + 1, Material.LIGHTNING_ROD);
        // Round stained-glass window on the east gable
        int wz = (r.z0() + r.z1()) / 2;
        for (int dz = -1; dz <= 1; dz++) {
            for (int dy = -1; dy <= 1; dy++) {
                if (Math.abs(dz) + Math.abs(dy) <= 1) set(r.x1(), roof - 3 + dy, wz + dz, Material.YELLOW_STAINED_GLASS);
            }
        }
    }

    /** Red-and-white striped lighthouse by the canal, with a glowing lantern room. */
    private void buildLighthouse(Site r) {
        int cx = (r.x0() + r.x1() + 1) / 2;
        int cz = (r.z0() + r.z1() + 1) / 2;
        int roof = r.roof();
        int top = GROUND + 28;
        for (int y = roof; y < top; y++) {
            Material m = ((y - roof) / 3) % 2 == 0 ? Material.RED_CONCRETE : Material.WHITE_CONCRETE;
            disc(cx, y, cz, 2.6, m);
        }
        disc(cx, top, cz, 4, Material.STONE_BRICKS);
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > 3.5 && d <= 4.4) set(cx + dx, top + 1, cz + dz, Material.IRON_BARS);
            }
        }
        cylinder(cx, top + 1, top + 3, cz, 2.2, Material.WHITE_STAINED_GLASS, null, 1);
        disc(cx, top + 1, cz, 1.2, Material.SEA_LANTERN);
        set(cx, top + 2, cz, Material.SEA_LANTERN);
        set(cx, top + 3, cz, Material.SEA_LANTERN);
        dome(cx, top + 4, cz, 3, Material.RED_CONCRETE);
        set(cx, top + 8, cz, Material.LIGHTNING_ROD);
    }

    /** A harbour crane with its boom swung out over the canal and a container on the hook. */
    private void buildCrane(Site r) {
        int roof = r.roof();
        // Swing the boom towards the nearest canal
        int midCz = (r.cz0() + r.cz1()) / 2;
        int canalRow = -1;
        for (int d = 0; d < map.cellsZ && canalRow < 0; d++) {
            for (int sgn : new int[]{-1, 1}) {
                int cz = midCz + sgn * d;
                if (canalRow < 0 && map.cell((r.cx0() + r.cx1()) / 2, cz) == '~') canalRow = cz;
            }
        }
        int dir = canalRow >= 0 && canalRow < midCz ? -1 : 1;
        int bx = r.x0() + 2;
        int bz = dir < 0 ? r.z0() + 1 : r.z1() - 2;
        int top = roof + 14;
        for (int y = roof; y <= top; y++) {
            for (int dx = 0; dx < 2; dx++) {
                for (int dz = 0; dz < 2; dz++) {
                    set(bx + dx, y, bz + dz, (y - roof) % 4 == 0 ? Material.BLACK_CONCRETE : Material.YELLOW_CONCRETE);
                }
            }
        }
        box(bx - 1, top + 1, bz - 1, bx + 2, top + 2, bz + 2, Material.YELLOW_CONCRETE);
        set(bx - 1, top + 2, bz + (dir < 0 ? -1 : 2), Material.GLASS);
        set(bx + 2, top + 2, bz + (dir < 0 ? -1 : 2), Material.GLASS);
        int boomY = top + 3;
        int boomEnd = bz + dir * 18;
        for (int z = Math.min(bz - dir * 5, boomEnd); z <= Math.max(bz - dir * 5, boomEnd); z++) {
            set(bx, boomY, z, Material.YELLOW_CONCRETE);
            set(bx + 1, boomY, z, Material.YELLOW_CONCRETE);
        }
        int cw = bz - dir * 6;
        box(bx, boomY - 2, Math.min(cw, cw - dir), bx + 1, boomY + 1, Math.max(cw, cw - dir), Material.STONE);
        int hookZ = boomEnd - dir;
        int containerTop = GROUND + 8;
        for (int y = boomY - 1; y > containerTop; y--) set(bx, y, hookZ, Material.IRON_CHAIN);
        box(bx - 2, containerTop - 2, hookZ - 1, bx + 3, containerTop, hookZ + 1, Material.RED_CONCRETE);
        box(bx - 2, containerTop - 2, hookZ - 1, bx - 2, containerTop, hookZ + 1, Material.RED_TERRACOTTA);
    }

    /** A stepped temple pyramid with a stairway and a shrine on top. */
    private void buildZiggurat(Site r) {
        int roof = r.roof();
        Material[] tiers = {Material.MOSSY_STONE_BRICKS, Material.STONE_BRICKS, Material.MOSSY_STONE_BRICKS, Material.CRACKED_STONE_BRICKS, Material.MOSSY_STONE_BRICKS};
        int y = roof;
        int inset = 1;
        for (int t = 0; t < tiers.length; t++) {
            int x0 = r.x0() + inset, x1 = r.x1() - inset, z0 = r.z0() + inset, z1 = r.z1() - inset;
            if (x1 - x0 < 4 || z1 - z0 < 2) break;
            box(x0, y, z0, x1, y + 2, z1, tiers[t]);
            for (int x = x0; x <= x1; x++) {
                set(x, y + 2, z0, Material.CHISELED_STONE_BRICKS);
                set(x, y + 2, z1, Material.CHISELED_STONE_BRICKS);
            }
            y += 3;
            inset += 2;
        }
        // Stairway up the south face
        int sx = (r.x0() + r.x1()) / 2;
        for (int step = 0; step < y - roof; step++) {
            int z = r.z1() - step;
            for (int dx = 0; dx < 2; dx++) {
                Stairs st = (Stairs) Material.MOSSY_STONE_BRICK_STAIRS.createBlockData();
                st.setFacing(BlockFace.NORTH);
                set(sx + dx, roof + step, z, st);
            }
        }
        // Shrine: four pillars, a roof and a glowing gem
        int scx = (r.x0() + r.x1()) / 2;
        int scz = (r.z0() + r.z1()) / 2;
        for (int[] p : new int[][]{{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) {
            for (int k = 0; k < 3; k++) set(scx + p[0], y + k, scz + p[1], Material.CHISELED_STONE_BRICKS);
        }
        box(scx - 2, y + 3, scz - 2, scx + 2, y + 3, scz + 2, Material.MOSSY_STONE_BRICKS);
        box(scx - 1, y + 4, scz - 1, scx + 1, y + 4, scz + 1, Material.MOSSY_STONE_BRICKS);
        set(scx, y, scz, Material.EMERALD_BLOCK);
        set(scx, y + 5, scz, Material.EMERALD_BLOCK);
    }

    /** An enormous jungle tree growing out of the ruins. */
    private void buildGiantTree(Site r) {
        int cx = (r.x0() + r.x1()) / 2;
        int cz = (r.z0() + r.z1()) / 2;
        int roof = r.roof();
        int height = 20;
        box(cx - 1, roof, cz - 1, cx + 1, roof + height, cz + 1, Material.JUNGLE_WOOD);
        for (BlockFace f : SIDES) {
            for (int i = 2; i <= 5; i++) set(cx + f.getModX() * i, roof, cz + f.getModZ() * i, Material.JUNGLE_WOOD);
        }
        int[][] branches = {{1, 0, 12}, {-1, 0, 15}, {0, 1, 17}, {0, -1, 13}};
        for (int[] b : branches) {
            for (int i = 2; i <= 6; i++) set(cx + b[0] * i, roof + b[2] + i / 2, cz + b[1] * i, Material.JUNGLE_WOOD);
        }
        Leaves leaves = leaves(Material.JUNGLE_LEAVES);
        int ly = roof + height;
        for (int dx = -9; dx <= 9; dx++) {
            for (int dz = -9; dz <= 9; dz++) {
                for (int dy = -4; dy <= 4; dy++) {
                    double d = (dx * dx + dz * dz) / 81.0 + (dy * dy) / 16.0;
                    if (d <= 1 && hash(cx + dx, ly + dy, cz + dz) % 7 != 0 && isAir(cx + dx, ly + dy, cz + dz)) {
                        set(cx + dx, ly + dy, cz + dz, leaves);
                    }
                }
            }
        }
        // Vines hanging off the edge of the canopy
        for (int dx = -8; dx <= 8; dx += 2) {
            for (int dz = -8; dz <= 8; dz += 3) {
                double e = (dx * dx + dz * dz) / 81.0;
                if (e > 0.8 || e < 0.4) continue;
                int y = ly - 3;
                for (int k = 0; k < 6 && y - k >= GROUND + 4; k++) {
                    if (!isAir(cx + dx, y - k, cz + dz)) break;
                    set(cx + dx, y - k, cz + dz, connected(Material.VINE, BlockFace.NORTH));
                }
            }
        }
    }

    /** A crumbling watchtower with a broken, jagged top. */
    private void buildRuinedTower(Site r) {
        int roof = r.roof();
        int tx = (r.x0() + r.x1()) / 2 - 3;
        int tz = (r.z0() + r.z1()) / 2 - 3;
        for (int dx = 0; dx < 7; dx++) {
            for (int dz = 0; dz < 7; dz++) {
                boolean edge = dx == 0 || dx == 6 || dz == 0 || dz == 6;
                if (!edge) continue;
                int h = 12 + hash(tx + dx, tz + dz, 91) % 7;
                if ((dx == 0 || dx == 6) && (dz == 0 || dz == 6)) h += 2;
                for (int k = 0; k < h; k++) {
                    if ((dx == 3 || dz == 3) && k % 5 == 3) continue; // arrow slits
                    int roll = hash(tx + dx, k, tz + dz) % 10;
                    Material m = roll < 4 ? Material.MOSSY_STONE_BRICKS : roll < 7 ? Material.STONE_BRICKS : Material.CRACKED_STONE_BRICKS;
                    set(tx + dx, roof + k, tz + dz, m);
                }
                set(tx + dx, roof + h, tz + dz, leaves(Material.JUNGLE_LEAVES));
            }
        }
        for (int i = 0; i < 8; i++) {
            int fx = r.x0() + 1 + hash(i, 3, 5) % (r.x1() - r.x0() - 1);
            int fz = r.z0() + 1 + hash(i, 7, 5) % (r.z1() - r.z0() - 1);
            setIfAir(fx, roof, fz, Material.MOSSY_COBBLESTONE);
        }
    }

    // ================================================================== signposts

    private int[][] distanceField(char site) {
        int[][] dist = new int[map.cellsZ][map.cellsX];
        for (int[] row : dist) Arrays.fill(row, Integer.MAX_VALUE);
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        for (int cz = 0; cz < map.cellsZ; cz++) {
            for (int cx = 0; cx < map.cellsX; cx++) {
                if (map.zone(cx, cz) == site) {
                    dist[cz][cx] = 0;
                    queue.add(new int[]{cx, cz});
                }
            }
        }
        while (!queue.isEmpty()) {
            int[] c = queue.poll();
            for (BlockFace f : SIDES) {
                int nx = c[0] + f.getModX();
                int nz = c[1] + f.getModZ();
                if (map.isSolidCell(nx, nz) || dist[nz][nx] != Integer.MAX_VALUE) continue;
                dist[nz][nx] = dist[c[1]][c[0]] + 1;
                queue.add(new int[]{nx, nz});
            }
        }
        return dist;
    }

    private BlockFace nextStep(int[][] dist, int cx, int cz) {
        BlockFace best = null;
        int bestD = dist[cz][cx];
        for (BlockFace f : SIDES) {
            int nx = cx + f.getModX();
            int nz = cz + f.getModZ();
            if (map.isSolidCell(nx, nz)) continue;
            if (dist[nz][nx] < bestD) {
                bestD = dist[nz][nx];
                best = f;
            }
        }
        return best;
    }

    private static BlockFace clockwise(BlockFace f) {
        return switch (f) {
            case NORTH -> BlockFace.EAST;
            case EAST -> BlockFace.SOUTH;
            case SOUTH -> BlockFace.WEST;
            default -> BlockFace.NORTH;
        };
    }

    /** Arrow as seen by someone standing in front of a sign that faces {@code signFacing}. */
    private static String arrow(BlockFace signFacing, BlockFace step) {
        if (step == null) return "●";
        BlockFace forward = signFacing.getOppositeFace();
        if (step == forward) return "⬆";
        if (step == signFacing) return "⬇";
        return step == clockwise(forward) ? "➡" : "⬅";
    }

    /** Signposts at street junctions pointing the way to both bomb sites. */
    private void buildSigns() {
        int[][] distA = distanceField('A');
        int[][] distB = distanceField('B');
        List<int[]> chosen = new ArrayList<>();
        for (int cz = 0; cz < map.cellsZ; cz++) {
            for (int cx = 0; cx < map.cellsX; cx++) {
                if (map.cell(cx, cz) != '.' || map.zone(cx, cz) != '.') continue;
                int open = 0;
                BlockFace wall = null;
                for (BlockFace f : SIDES) {
                    if (map.isSolidCell(cx + f.getModX(), cz + f.getModZ())) {
                        if (wall == null) wall = f;
                    } else {
                        open++;
                    }
                }
                if (open < 3 || wall == null) continue;
                boolean tooClose = false;
                for (int[] c : chosen) {
                    if (Math.abs(c[0] - cx) <= 3 && Math.abs(c[1] - cz) <= 3) tooClose = true;
                }
                if (tooClose) continue;

                BlockFace facing = wall.getOppositeFace();
                boolean northSouth = wall == BlockFace.NORTH || wall == BlockFace.SOUTH;
                int lx = northSouth ? 1 : (wall == BlockFace.EAST ? CELL - 1 : 0);
                int lz = northSouth ? (wall == BlockFace.SOUTH ? CELL - 1 : 0) : 1;
                int x = cx * CELL + lx;
                int z = cz * CELL + lz;
                int y = GROUND + 1;
                if (!isAir(x, y, z)) continue;
                chosen.add(new int[]{cx, cz});

                Directional data = (Directional) theme.signWood.createBlockData();
                data.setFacing(facing);
                set(x, y, z, data);
                String a = "§c§lA  §f" + arrow(facing, nextStep(distA, cx, cz)) + "  §7" + distA[cz][cx] * CELL + "m";
                String b = "§c§lB  §f" + arrow(facing, nextStep(distB, cx, cz)) + "  §7" + distB[cz][cx] * CELL + "m";
                if (world.getBlockAt(x, y, z).getState() instanceof Sign sign) {
                    var side = sign.getSide(Side.FRONT);
                    side.setLine(0, "§6§lBOMB SITES");
                    side.setLine(1, a);
                    side.setLine(2, b);
                    side.setGlowingText(true);
                    sign.setWaxed(true);
                    sign.update(true, false);
                }
            }
        }
    }

    // ================================================================== floating site markers

    private static final String MARKER_TAG = "csmc_site_marker";

    /** Big floating "A" / "B" letters above the bomb sites, visible through walls. */
    public static void spawnMarkers(World world, ArenaMap map) {
        for (Entity e : world.getEntities()) {
            if (e.getScoreboardTags().contains(MARKER_TAG)) e.remove();
        }
        for (char site : new char[]{'A', 'B'}) {
            double[] c = map.siteCenter(site);
            world.getChunkAt((int) c[0] >> 4, (int) c[1] >> 4).setForceLoaded(true);
            marker(world, c, GROUND + 16, "§c§l" + site, 9f);
            marker(world, c, GROUND + 14.2, "§f§lBOMB SITE", 2.2f);
        }
    }

    private static void marker(World world, double[] c, double y, String text, float scale) {
        world.spawn(new Location(world, c[0], y, c[1]), TextDisplay.class, td -> {
            td.setText(text);
            td.setBillboard(Display.Billboard.CENTER);
            td.setSeeThrough(true);
            td.setShadowed(true);
            td.setDefaultBackground(false);
            td.setBackgroundColor(org.bukkit.Color.fromARGB(0, 0, 0, 0));
            td.setViewRange(4f);
            td.setPersistent(false);
            td.addScoreboardTag(MARKER_TAG);
            td.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                    new Vector3f(scale, scale, scale), new AxisAngle4f()));
        });
    }

    // ================================================================== site letters

    private void paintLetter(char site, String[] pattern, boolean rotate) {
        for (int scale = 2; scale >= 1; scale--) {
            if (tryPaintLetter(site, pattern, rotate, scale)) return;
        }
    }

    private boolean tryPaintLetter(char site, String[] pattern, boolean rotate, int scale) {
        double[] c = map.siteCenter(site);
        int w = pattern[0].length() * scale;
        int d = pattern.length * scale;
        int cx0 = (int) Math.round(c[0] - w / 2.0);
        int cz0 = (int) Math.round(c[1] - d / 2.0);
        int x0 = cx0, z0 = cz0;
        int bestMiss = Integer.MAX_VALUE, bestDist = Integer.MAX_VALUE;
        for (int ox = -12; ox <= 12; ox++) {
            for (int oz = -12; oz <= 12; oz++) {
                int miss = 0;
                for (int i = 0; i < w; i++) {
                    for (int j = 0; j < d; j++) {
                        if (map.cellAtBlock(cx0 + ox + i, cz0 + oz + j) != site) miss++;
                    }
                }
                int dist = ox * ox + oz * oz;
                if (miss < bestMiss || (miss == bestMiss && dist < bestDist)) {
                    bestMiss = miss;
                    bestDist = dist;
                    x0 = cx0 + ox;
                    z0 = cz0 + oz;
                }
            }
        }
        if (bestMiss > 0 && scale > 1) return false;
        for (int row = 0; row < pattern.length; row++) {
            for (int col = 0; col < pattern[0].length(); col++) {
                String line = rotate ? pattern[pattern.length - 1 - row] : pattern[row];
                char px = rotate ? line.charAt(line.length() - 1 - col) : line.charAt(col);
                if (px != '#') continue;
                for (int i = 0; i < scale; i++) {
                    for (int j = 0; j < scale; j++) {
                        int x = x0 + col * scale + i;
                        int z = z0 + row * scale + j;
                        if (map.cellAtBlock(x, z) == site) set(x, FLOOR_Y, z, Material.RED_CONCRETE);
                    }
                }
            }
        }
        return true;
    }
}
