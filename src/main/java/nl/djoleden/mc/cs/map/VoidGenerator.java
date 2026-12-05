package nl.djoleden.mc.cs.map;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;

import java.util.List;
import java.util.Random;

/** Empty desert-biome world; the map itself is placed by {@link MapGenerator}. */
public final class VoidGenerator extends ChunkGenerator {

    private final ArenaMap map;

    public VoidGenerator(ArenaMap map) {
        this.map = map;
    }

    @Override
    public BiomeProvider getDefaultBiomeProvider(WorldInfo worldInfo) {
        return new BiomeProvider() {
            @Override
            public Biome getBiome(WorldInfo info, int x, int y, int z) {
                return map.biome;
            }

            @Override
            public List<Biome> getBiomes(WorldInfo info) {
                return List.of(map.biome);
            }
        };
    }

    @Override
    public Location getFixedSpawnLocation(World world, Random random) {
        return map.lobby(world);
    }
}
