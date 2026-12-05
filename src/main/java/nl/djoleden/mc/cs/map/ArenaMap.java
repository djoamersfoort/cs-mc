package nl.djoleden.mc.cs.map;

import nl.djoleden.mc.cs.game.CsTeam;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Biome;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * One playable map, described as a grid of 4x4 block cells. Every character is one cell:
 * <pre>
 *   #  building / city wall        .  street
 *   T  terrorist spawn (buy zone)  C  counter-terrorist spawn (buy zone)
 *   A  bomb site A                 B  bomb site B
 *   x  cover (crates / rubble)     p  tree
 *   m  market stall / statue       w  archway between two buildings
 *   f  fountain / pond / pool      ~  canal (shallow water)
 *   =  bridge over a canal
 * </pre>
 * North is the top of the grid (negative Z), east is the right (positive X).
 */
public final class ArenaMap {

    public static final int CELL = 4;
    /** Y level of the floor blocks. Players stand at FLOOR_Y + 1. */
    public static final int FLOOR_Y = 64;
    public static final int GROUND = FLOOR_Y + 1;

    // ------------------------------------------------------------------ the maps

    public static final ArenaMap BAZAAR = new ArenaMap("bazaar", "Sandstone Bazaar", "cs_bazaar",
            "A sun-baked desert market town", Theme.DESERT, Biome.DESERT, 9000, false, new String[]{
            "########################################",
            "#######.######.##############.##########",
            "##......p..m..p.....AAAAAAAAAA##########",
            "##...x..............AxAAAAAAxA##########",
            "##..####....########AAAAAAAAAA.......###",
            "##..######....w..##.AAxAAAAxAA......x###",
            "##..######.#####.###AAAAxAAAAA#.###..###",
            "##.mw....x..w.##.###AAAAAAAAAA#.###..###",
            "#...#########.##w#....####.####.###..###",
            "##..#########.##.#.#######w####.###...##",
            "##..##########.........###....w.###..###",
            "#TTTTT########.x.....x.###.#######CCCCC#",
            "#TTTTT########....f....###.#######CCCCC#",
            "#TTTTT.....x.....fff............p.CCCCC#",
            "#TTTTT..........p.f..........x....CCCCC#",
            "#TTTTT########.........###.#######CCCCC#",
            "#TTTTT########.x.....x.###.#######CCCCC#",
            "##..##########.........###.w....###..###",
            "##..#########.##.#.#######.####w###...##",
            "#...#########.##.#.w..####.####.###..###",
            "##.m..w..x....##w###BBBBBBBBBB#.###..###",
            "##..######.#####.###BBBBxBBBBB#.###..###",
            "##..######...w...##.BBxBBBBxBB......x###",
            "##..####....########BBBBBBBBBB.......###",
            "##...x..............BxBBBBBBxB##########",
            "##......p..m..p.....BBBBBBBBBB##########",
            "#######.######.##############.##########",
            "########################################",
    });

    public static final ArenaMap FROSTHAVEN = new ArenaMap("frosthaven", "Frosthaven", "cs_frosthaven",
            "A snowed-in harbour town split by a winding river", Theme.FROST, Biome.SNOWY_TAIGA, 4500, true, new String[]{
            "########################################",
            "################CCCCCCCC################",
            "##............x.CCCCCCCC.x............##",
            "##.x............CCCCCCCC............x.##",
            "##..###.########CCCCCCCC########.###..##",
            "#...############.##..##.############...#",
            "##p.####.w.....w.##..##...w.....####.p##",
            "##..####.##########..##########.####..##",
            "##AAAAAAAAA..w.####..####....BBBBBBBBB##",
            "##AxAAAAAxA..#.####..####.#..BxBBBBBxB##",
            "##AAAAAAAAA#.##m........m##.#BBBBBBBBB##",
            "##AAAAAAAAA#.##.x..ff..x.##w#BBBBBBBBB##",
            "##AAAAAAAAA........ff........BBBBBBBBB##",
            "##AxAAxAAAA......p....p......BBBBxBBxB##",
            "##AAAAAAAAA####.x......x.####BBBBBBBBB##",
            "###.#..###..~=~~~........#.#..~~~==~~.##",
            "####......~~~=~~~~~~...###..~~~~~==~~~~#",
            "#~..~==~~~~~...~~~~~~~~....~~~~~~==..~~#",
            "#~~~~==~~~..#.#..~~~~~~~~~=~.......##.##",
            "#~~~~.....###.###......~~~=.#####..#####",
            "##~~.....xw.....w.............xw...#####",
            "#...#..######.#####..#####.######..#####",
            "#####.x######.#####..#####.######..#####",
            "#####..############x.############..#####",
            "#####.p############..############.p#####",
            "#####..########TTTTTTTTTT########..#####",
            "#####.....x....TTTTTTTTTT....x.....#####",
            "#####..........TTTTmTTTTT..........#####",
            "###############TTTTTTTTTT###############",
            "########################################",
    });

    public static final ArenaMap TEMPLE = new ArenaMap("temple", "Overgrown Temple", "cs_temple",
            "Jungle ruins around a sunken sacred pool", Theme.TEMPLE, Biome.JUNGLE, 2500, false, new String[]{
            "################################################",
            "###########################CCCCCCCC#############",
            "##AAAAAAAAAAAA...........x.CCCCCCCC#############",
            "##AxAAAAAxAAxA..p..........CCCCCCCC#############",
            "##AAAAAAAAAAAA#############CCCCCCCC..###########",
            "##AAAAAffAAAAA#########.....#######..###########",
            "##AAAAAffAAAAA#########..##########..###########",
            "##AAAAAAAAAAAA#########..##########...##########",
            "##AAAAAAAAAAAA#########..##########.x###########",
            "##AAxAAAAAAxAA#########..w.......w...#....p..###",
            "##AAAAAAAAAAAA#########x.#####..###.....x....###",
            "##...#######..#########..######.###..#.....m.###",
            "##..########..##.######..######w###..####.######",
            "##..########...w......w..######.###..####.######",
            "##..####.###..#####.###..######.####BBBBBBBBBB##",
            "##...w.....w..#########..######.####BxBBBBBBxB##",
            "##..########..####...m......p##...w.BBBBBBBBBB##",
            "##...#######..####.x......x..#######BBBBBBxBBB.#",
            "##..########..####...........#######BBBBxBBBBB##",
            "##.x########...........x............BBBBBBBBBB##",
            "#...########.x..................x...BBBBBBBBBB##",
            "##..###########.##..x........####.##BxBBBBBBxB##",
            "##..##############.........x.#######BBBBBBBBBB##",
            "##..#############.p......m....#############..###",
            "##..######.######.#####..####.#############..###",
            "##p.w.x......w....#####..####.#############..###",
            "##..#####.##.##########...###.w.....w...x....###",
            "##..#...#.#############..############.#...#x..##",
            "##....p.#w#############..############.#.p....###",
            "##..#...#.#########TTTTTTTTTT########.#...#..###",
            "##..#####.#########TTTTTTTTTT########w#####.p###",
            "##.................TTTTTTTTTT.....x..........###",
            "##..........x......TTTTTTTTTT................###",
            "#####.#############TTTTmTTTTT#############.#####",
            "################################################",
            "################################################",
    });

    public static final List<ArenaMap> ALL = List.of(BAZAAR, FROSTHAVEN, TEMPLE);

    public static ArenaMap byId(String id) {
        if (id == null) return null;
        String s = id.toLowerCase(Locale.ROOT);
        for (ArenaMap m : ALL) {
            if (m.id.equals(s) || m.worldName.equals(s)) return m;
        }
        return null;
    }

    public static ArenaMap byWorld(World w) {
        return w == null ? null : byId(w.getName());
    }

    public static boolean isArenaWorld(World w) {
        return byWorld(w) != null;
    }

    // ------------------------------------------------------------------ instance

    public final String id;
    public final String displayName;
    public final String worldName;
    public final String description;
    public final Theme theme;
    public final Biome biome;
    public final long time;
    public final boolean snowing;

    final String[] grid;
    public final int cellsX;
    public final int cellsZ;
    public final int sizeX;
    public final int sizeZ;
    private final char[][] zones;

    private ArenaMap(String id, String displayName, String worldName, String description, Theme theme,
                     Biome biome, long time, boolean snowing, String[] grid) {
        this.id = id;
        this.displayName = displayName;
        this.worldName = worldName;
        this.description = description;
        this.theme = theme;
        this.biome = biome;
        this.time = time;
        this.snowing = snowing;
        this.grid = grid;
        this.cellsX = grid[0].length();
        this.cellsZ = grid.length;
        this.sizeX = cellsX * CELL;
        this.sizeZ = cellsZ * CELL;
        this.zones = new char[cellsZ][cellsX];
        for (int cz = 0; cz < cellsZ; cz++) {
            for (int cx = 0; cx < cellsX; cx++) zones[cz][cx] = resolveZone(cx, cz);
        }
    }

    public World world() {
        return Bukkit.getWorld(worldName);
    }

    public char cell(int cx, int cz) {
        if (cx < 0 || cz < 0 || cx >= cellsX || cz >= cellsZ) return '#';
        return grid[cz].charAt(cx);
    }

    public char cellAtBlock(int x, int z) {
        return cell(Math.floorDiv(x, CELL), Math.floorDiv(z, CELL));
    }

    /**
     * The "floor zone" of a cell: decorative cells (crates, trees, ...) take over the zone of the
     * area they stand in, so a crate on bomb site A still counts as site A.
     */
    public char zone(int cx, int cz) {
        if (cx < 0 || cz < 0 || cx >= cellsX || cz >= cellsZ) return '#';
        return zones[cz][cx];
    }

    public char zoneAtBlock(int x, int z) {
        return zone(Math.floorDiv(x, CELL), Math.floorDiv(z, CELL));
    }

    public boolean isSolidCell(int cx, int cz) {
        return cell(cx, cz) == '#';
    }

    private char resolveZone(int cx, int cz) {
        char c = cell(cx, cz);
        if ("#.TCAB".indexOf(c) >= 0) return c;
        if (c == '~' || c == '=') return '.';
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] d : dirs) {
            char n = cell(cx + d[0], cz + d[1]);
            if ("TCAB".indexOf(n) >= 0) return n;
        }
        return '.';
    }

    /** Returns 'A' or 'B' when the location is on a bomb site, otherwise 0. */
    public char siteAt(Location loc) {
        char z = zoneAtBlock(loc.getBlockX(), loc.getBlockZ());
        return (z == 'A' || z == 'B') ? z : 0;
    }

    public boolean inBuyZone(Location loc, CsTeam team) {
        char z = zoneAtBlock(loc.getBlockX(), loc.getBlockZ());
        return z == (team == CsTeam.T ? 'T' : 'C');
    }

    private double[] centroid(char want) {
        double sx = 0, sz = 0;
        int n = 0;
        for (int cz = 0; cz < cellsZ; cz++) {
            for (int cx = 0; cx < cellsX; cx++) {
                if (cell(cx, cz) == want) {
                    sx += cx * CELL + CELL / 2.0;
                    sz += cz * CELL + CELL / 2.0;
                    n++;
                }
            }
        }
        return n == 0 ? new double[]{sizeX / 2.0, sizeZ / 2.0} : new double[]{sx / n, sz / n};
    }

    public List<Location> spawnPoints(World world, CsTeam team) {
        char want = team == CsTeam.T ? 'T' : 'C';
        double[] c = centroid(want);
        // Face the middle of the map
        float yaw = (float) Math.toDegrees(Math.atan2(-(sizeX / 2.0 - c[0]), sizeZ / 2.0 - c[1]));
        List<Location> list = new ArrayList<>();
        for (int cz = 0; cz < cellsZ; cz++) {
            for (int cx = 0; cx < cellsX; cx++) {
                if (cell(cx, cz) != want) continue;
                list.add(new Location(world, cx * CELL + 1.5, GROUND, cz * CELL + 1.5, yaw, 0));
                list.add(new Location(world, cx * CELL + 2.5, GROUND, cz * CELL + 2.5, yaw, 0));
            }
        }
        return list;
    }

    /** Center of all pure site cells for 'A' or 'B', in block coordinates. */
    public double[] siteCenter(char site) {
        return centroid(site);
    }

    public Location overview(World world) {
        return new Location(world, sizeX / 2.0, GROUND + 30, sizeZ / 2.0 + 20, 180, 50);
    }

    /** A street cell close to the middle of the map. */
    public Location lobby(World world) {
        double best = Double.MAX_VALUE;
        int bx = cellsX / 2, bz = cellsZ / 2;
        for (int cz = 0; cz < cellsZ; cz++) {
            for (int cx = 0; cx < cellsX; cx++) {
                if (cell(cx, cz) != '.') continue;
                double d = Math.pow(cx - cellsX / 2.0, 2) + Math.pow(cz - cellsZ / 2.0, 2);
                if (d < best) {
                    best = d;
                    bx = cx;
                    bz = cz;
                }
            }
        }
        return new Location(world, bx * CELL + 2, GROUND, bz * CELL + 2);
    }
}
