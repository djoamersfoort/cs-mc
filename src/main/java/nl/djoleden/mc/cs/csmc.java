package nl.djoleden.mc.cs;

import nl.djoleden.mc.cs.game.GameManager;
import nl.djoleden.mc.cs.items.Grenades;
import nl.djoleden.mc.cs.items.Guns;
import nl.djoleden.mc.cs.items.Items;
import nl.djoleden.mc.cs.map.ArenaMap;
import nl.djoleden.mc.cs.map.MapGenerator;
import nl.djoleden.mc.cs.map.VoidGenerator;
import nl.djoleden.mc.cs.pack.ResourcePack;
import nl.djoleden.mc.cs.shop.Shop;
import org.bukkit.*;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;


public final class csmc extends JavaPlugin {

    private GameManager game;
    private Shop shop;
    private Guns guns;
    private Grenades grenades;
    private ResourcePack resourcePack;
    private nl.djoleden.mc.cs.game.MusicPlayer music;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        Items.init(this);

        game = new GameManager(this);
        shop = new Shop(game);
        guns = new Guns(game);
        grenades = new Grenades(this, game);
        resourcePack = new ResourcePack(this);
        resourcePack.enable();
        music = new nl.djoleden.mc.cs.game.MusicPlayer(this, game);
        music.enable();

        getServer().getPluginManager().registerEvents(new GameListener(this), this);
        // Paper/Purpur tell us the address a player connected with; plain Spigot only via the login event
        if (!ResourcePack.hasVirtualHost()) {
            getServer().getPluginManager().registerEvents(new org.bukkit.event.Listener() {
                @org.bukkit.event.EventHandler
                @SuppressWarnings("deprecation")
                public void onLogin(org.bukkit.event.player.PlayerLoginEvent e) {
                    resourcePack.recordHost(e.getPlayer(), e.getHostname());
                }
            }, this);
        }
        Commands commands = new Commands(this);
        for (String name : new String[]{"cs", "join", "leave", "ready", "shop"}) {
            PluginCommand cmd = getCommand(name);
            if (cmd != null) {
                cmd.setExecutor(commands);
                cmd.setTabCompleter(commands);
            }
        }

        // Create (or load) the arena once the server has finished starting
        Bukkit.getScheduler().runTask(this, this::setupWorld);
        getLogger().info("Started DJO CS:MC");
    }

    @Override
    public void onDisable() {
        if (game != null) game.shutdown();
        if (grenades != null) grenades.clearAll();
        if (resourcePack != null) resourcePack.disable();
        if (music != null) music.disable();
        getLogger().info("Stopped DJO CS:MC");
    }

    public GameManager game() {
        return game;
    }

    public Shop shop() {
        return shop;
    }

    public Guns guns() {
        return guns;
    }

    public nl.djoleden.mc.cs.game.MusicPlayer music() {
        return music;
    }

    public ResourcePack resourcePack() {
        return resourcePack;
    }

    public Grenades grenades() {
        return grenades;
    }

    private void setupWorld() {
        for (ArenaMap map : ArenaMap.ALL) {
            try {
                setupMap(map);
            } catch (Throwable ex) {
                getLogger().severe("Could not set up map '" + map.displayName + "': " + ex);
                ex.printStackTrace();
            }
        }
    }

    private void setupMap(ArenaMap map) {
        World world = new WorldCreator(map.worldName)
                .generator(new VoidGenerator(map))
                .generateStructures(false)
                .environment(World.Environment.NORMAL)
                .createWorld();
        if (world == null) {
            getLogger().severe("Could not create the world '" + map.worldName + "' for " + map.displayName);
            return;
        }

        // Build the map first, so a problem with world settings can never leave an empty void
        boolean built = MapGenerator.isBuilt(world, map);
        int builtVersion = getConfig().getInt("map-versions." + map.id, 0);
        if (!built || builtVersion != MapGenerator.VERSION) {
            getLogger().info(built ? map.displayName + " is outdated, rebuilding..." : "Building " + map.displayName + "...");
            buildMap(map, built);
        } else {
            getLogger().info("Map '" + map.displayName + "' found in world '" + map.worldName + "'.");
            try {
                MapGenerator.spawnMarkers(world, map);
            } catch (RuntimeException ex) {
                getLogger().warning("Could not spawn the bomb site markers: " + ex);
            }
        }

        // Game rule names differ between server versions, so look them up by any of their names
        rule(world, false, "ADVANCE_TIME", "DO_DAYLIGHT_CYCLE", "advance_time", "doDaylightCycle");
        rule(world, false, "ADVANCE_WEATHER", "DO_WEATHER_CYCLE", "advance_weather", "doWeatherCycle");
        rule(world, false, "SPAWN_MOBS", "DO_MOB_SPAWNING", "spawn_mobs", "doMobSpawning");
        rule(world, false, "SPAWN_MONSTERS", "spawn_monsters");
        rule(world, false, "SPAWN_PHANTOMS", "DO_INSOMNIA", "spawn_phantoms", "doInsomnia");
        rule(world, false, "SPAWN_PATROLS", "DO_PATROL_SPAWNING", "spawn_patrols", "doPatrolSpawning");
        rule(world, false, "SPAWN_WANDERING_TRADERS", "DO_TRADER_SPAWNING", "spawn_wandering_traders", "doTraderSpawning");
        rule(world, false, "NATURAL_HEALTH_REGENERATION", "NATURAL_REGENERATION", "natural_health_regeneration", "naturalRegeneration");
        rule(world, true, "IMMEDIATE_RESPAWN", "DO_IMMEDIATE_RESPAWN", "immediate_respawn", "doImmediateRespawn");
        rule(world, false, "SHOW_DEATH_MESSAGES", "show_death_messages", "showDeathMessages");
        rule(world, false, "SHOW_ADVANCEMENT_MESSAGES", "ANNOUNCE_ADVANCEMENTS", "show_advancement_messages", "announceAdvancements");
        rule(world, false, "KEEP_INVENTORY", "keep_inventory", "keepInventory");
        rule(world, false, "MOB_GRIEFING", "mob_griefing", "mobGriefing");
        rule(world, false, "TNT_EXPLODES", "tnt_explodes", "tntExplodes");
        rule(world, false, "BLOCK_DROPS", "DO_TILE_DROPS", "block_drops", "doTileDrops");
        rule(world, false, "PROJECTILES_CAN_BREAK_BLOCKS", "projectiles_can_break_blocks", "projectilesCanBreakBlocks");
        rule(world, 0, "RANDOM_TICK_SPEED", "random_tick_speed", "randomTickSpeed");
        rule(world, false, "LOCATOR_BAR", "locator_bar", "locatorBar");
        try {
            world.setDifficulty(Difficulty.EASY);
            world.setTime(map.time);
            world.setStorm(map.snowing); // Frosthaven gets permanent gentle snowfall
            world.setThundering(false);
            world.setSpawnLocation(map.lobby(world));
        } catch (RuntimeException ex) {
            getLogger().warning("Could not apply world settings: " + ex);
        }
    }

    /**
     * Sets a game rule looked up by name (field name, key or legacy name), so that renamed rules on
     * newer or older servers never break the plugin.
     */
    @SuppressWarnings("unchecked")
    private void rule(World world, Object value, String... names) {
        for (String name : names) {
            GameRule<?> rule = null;
            try {
                rule = (GameRule<?>) GameRule.class.getField(name).get(null);
            } catch (Throwable ignored) {
            }
            if (rule == null) {
                try {
                    rule = GameRule.getByName(name);
                } catch (Throwable ignored) {
                }
            }
            if (rule == null) continue;
            try {
                world.setGameRule((GameRule<Object>) rule, value);
                return;
            } catch (Throwable ex) {
                getLogger().warning("Could not set game rule " + name + ": " + ex);
                return;
            }
        }
        getLogger().fine("Game rule not available on this server: " + names[0]);
    }

    public void buildMap(ArenaMap map, boolean clearFirst) {
        World world = map.world();
        if (world == null) {
            getLogger().severe("Can't build " + map.displayName + ": its world is not loaded");
            return;
        }
        long start = System.currentTimeMillis();
        int blocks = new MapGenerator(world, map).build(clearFirst);
        MapGenerator.spawnMarkers(world, map);
        getConfig().set("map-versions." + map.id, MapGenerator.VERSION);
        saveConfig();
        getLogger().info("Generated map '" + map.displayName + "' (" + blocks + " blocks) in " + (System.currentTimeMillis() - start) + " ms");
    }
}
