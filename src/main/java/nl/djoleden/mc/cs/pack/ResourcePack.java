package nl.djoleden.mc.cs.pack;

import com.sun.net.httpserver.HttpServer;
import nl.djoleden.mc.cs.items.Weapon;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Builds the weapon texture pack in memory, serves it over a tiny built-in HTTP server and
 * sends it to players only while they are in the CS:MC game.
 * <p>
 * The pack re-skins the vanilla items the weapons are made of, but only when the item carries the
 * matching custom model data string. Anything else (and anyone who declines the pack) simply sees
 * the vanilla item.
 */
public final class ResourcePack {

    public static final UUID PACK_ID = UUID.nameUUIDFromBytes("csmc-weapon-pack".getBytes(StandardCharsets.UTF_8));

    private enum Kind {GUN, HANDHELD, FLAT}

    private record Entry(String sprite, Material material, String vanillaModel, Kind kind) {
    }

    private static final List<Entry> ENTRIES = new ArrayList<>();

    static {
        for (Weapon w : Weapon.values()) {
            ENTRIES.add(new Entry(w.name().toLowerCase(Locale.ROOT), w.material,
                    "minecraft:item/" + w.material.name().toLowerCase(Locale.ROOT), Kind.GUN));
        }
        ENTRIES.add(new Entry("knife", Material.IRON_SWORD, "minecraft:item/iron_sword", Kind.HANDHELD));
        ENTRIES.add(new Entry("c4", Material.TNT, "minecraft:block/tnt", Kind.FLAT));
        ENTRIES.add(new Entry("he_grenade", Material.FIRE_CHARGE, "minecraft:item/fire_charge", Kind.FLAT));
        ENTRIES.add(new Entry("flashbang", Material.SNOWBALL, "minecraft:item/snowball", Kind.FLAT));
        ENTRIES.add(new Entry("smoke_grenade", Material.FIREWORK_STAR, "minecraft:item/firework_star", Kind.FLAT));
        ENTRIES.add(new Entry("defuse_kit", Material.SHEARS, "minecraft:item/shears", Kind.FLAT));
    }

    /** Custom model data string that selects the CS:MC texture for an item. */
    public static String modelKey(String sprite) {
        return "csmc_" + sprite;
    }

    public static boolean hasSprite(String sprite) {
        return PackArt.SPRITES.containsKey(sprite);
    }

    private final JavaPlugin plugin;
    private final Map<UUID, String> loginHosts = new ConcurrentHashMap<>();
    /** Players we have sent the pack to (and not removed it from). */
    private final Set<UUID> sent = ConcurrentHashMap.newKeySet();
    /** Players whose client reported the pack as loaded. */
    private final Set<UUID> loaded = ConcurrentHashMap.newKeySet();
    /** Players who declined it this session - we don't keep nagging them. */
    private final Set<UUID> declined = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> lastSent = new ConcurrentHashMap<>();
    private boolean enabled;
    private int port;
    private String hostOverride;
    private String urlOverride;
    private String prompt;
    private byte[] zip;
    private byte[] sha1;
    private String fileName;
    private HttpServer server;

    public ResourcePack(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void enable() {
        FileConfiguration c = plugin.getConfig();
        enabled = c.getBoolean("resource-pack.enabled", true);
        port = c.getInt("resource-pack.port", 8765);
        hostOverride = c.getString("resource-pack.host", "").trim();
        urlOverride = c.getString("resource-pack.url", "").trim();
        prompt = c.getString("resource-pack.prompt", "CS:MC weapon textures");
        firstPersonRotation = rotation(c, "resource-pack.gun-rotation.first-person", firstPersonRotation);
        thirdPersonRotation = rotation(c, "resource-pack.gun-rotation.third-person", thirdPersonRotation);
        if (!enabled) return;

        try {
            zip = buildZip();
            sha1 = MessageDigest.getInstance("SHA-1").digest(zip);
            fileName = "csmc-weapons-" + HexFormat.of().formatHex(sha1).substring(0, 10) + ".zip";
            File out = new File(plugin.getDataFolder(), "csmc-weapons.zip");
            plugin.getDataFolder().mkdirs();
            Files.write(out.toPath(), zip);
        } catch (Exception ex) {
            plugin.getLogger().severe("Could not build the weapon resource pack: " + ex);
            enabled = false;
            return;
        }

        if (!urlOverride.isEmpty()) {
            plugin.getLogger().info("Weapon resource pack will be downloaded from " + urlOverride);
            return;
        }
        try {
            server = HttpServer.create(new InetSocketAddress(port), 0);
            server.createContext("/", exchange -> {
                try (exchange) {
                    if (!exchange.getRequestURI().getPath().equals("/" + fileName)) {
                        exchange.sendResponseHeaders(404, -1);
                        return;
                    }
                    exchange.getResponseHeaders().set("Content-Type", "application/zip");
                    exchange.sendResponseHeaders(200, zip.length);
                    try (OutputStream os = exchange.getResponseBody()) {
                        os.write(zip);
                    }
                }
            });
            server.setExecutor(Executors.newFixedThreadPool(2));
            server.start();
            plugin.getLogger().info("Serving the weapon resource pack (" + zip.length / 1024 + " KB) on port " + port);
        } catch (IOException ex) {
            plugin.getLogger().severe("Could not start the resource pack web server on port " + port + ": " + ex
                    + " - change resource-pack.port in config.yml");
            enabled = false;
        }
    }

    public void disable() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
    }

    /** Remember the address a player typed to connect, so we can send them a URL that works for them. */
    public void recordHost(Player p, String hostname) {
        if (hostname == null || hostname.isEmpty()) return;
        String host = hostname;
        if (host.startsWith("[")) {
            int end = host.indexOf(']');
            if (end > 0) host = host.substring(0, end + 1);
        } else {
            int colon = host.lastIndexOf(':');
            if (colon > 0) host = host.substring(0, colon);
        }
        // Strip things like Forge markers ("host\0FML\0")
        int nul = host.indexOf('\0');
        if (nul >= 0) host = host.substring(0, nul);
        loginHosts.put(p.getUniqueId(), host);
    }

    public void forget(Player p) {
        UUID id = p.getUniqueId();
        loginHosts.remove(id);
        sent.remove(id);
        loaded.remove(id);
        declined.remove(id);
        lastSent.remove(id);
    }

    private static final java.lang.reflect.Method VIRTUAL_HOST = findVirtualHost();

    private static java.lang.reflect.Method findVirtualHost() {
        try {
            return Player.class.getMethod("getVirtualHost");
        } catch (Throwable ex) {
            return null;
        }
    }

    /** True on Paper-based servers, which expose the address a player typed to connect. */
    public static boolean hasVirtualHost() {
        return VIRTUAL_HOST != null;
    }

    private static String virtualHost(Player p) {
        if (VIRTUAL_HOST == null) return "";
        try {
            Object addr = VIRTUAL_HOST.invoke(p);
            if (addr instanceof InetSocketAddress isa) return isa.getHostString();
        } catch (Throwable ignored) {
        }
        return "";
    }

    private String urlFor(Player p) {
        if (!urlOverride.isEmpty()) return urlOverride;
        String host = hostOverride;
        if (host.isEmpty()) host = virtualHost(p);
        if (host.isEmpty()) host = loginHosts.getOrDefault(p.getUniqueId(), "");
        if (host.isEmpty()) host = Bukkit.getIp();
        if (host == null || host.isEmpty()) host = "localhost";
        return "http://" + host + ":" + port + "/" + fileName;
    }

    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Sends the pack unless it is already loaded (or was just sent / declined).
     * {@code force} ignores those checks, for the manual /cs pack command.
     */
    public void apply(Player p, boolean force) {
        if (!enabled || !p.isOnline()) return;
        UUID id = p.getUniqueId();
        if (!force) {
            if (loaded.contains(id) || declined.contains(id)) return;
            Long last = lastSent.get(id);
            if (last != null && System.currentTimeMillis() - last < 5000) return;
        }
        declined.remove(id);
        sent.add(id);
        lastSent.put(id, System.currentTimeMillis());
        String url = urlFor(p);
        byte[] hash = urlOverride.isEmpty() ? sha1 : null;
        plugin.getLogger().info("Sending weapon textures to " + p.getName() + " (" + url + ")");
        p.addResourcePack(PACK_ID, url, hash, ChatColor.GOLD + prompt, false);
    }

    /** Sends the pack a moment from now, after teleports/loading screens have finished. */
    public void applyLater(Player p, java.util.function.BooleanSupplier stillWanted) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (stillWanted.getAsBoolean()) apply(p, false);
        }, 30L);
    }

    public void remove(Player p) {
        UUID id = p.getUniqueId();
        boolean had = sent.remove(id) | loaded.remove(id);
        lastSent.remove(id);
        if (had && p.isOnline()) p.removeResourcePack(PACK_ID);
    }

    /** Called with the client's answer. */
    public void status(Player p, org.bukkit.event.player.PlayerResourcePackStatusEvent.Status status) {
        UUID id = p.getUniqueId();
        switch (status) {
            case SUCCESSFULLY_LOADED -> loaded.add(id);
            case DECLINED -> declined.add(id);
            case FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD, DISCARDED -> {
                loaded.remove(id);
                lastSent.remove(id);
            }
            default -> {
            }
        }
    }

    /** True once the player's client reported the pack as loaded. */
    public boolean isLoaded(Player p) {
        return loaded.contains(p.getUniqueId());
    }

    public String urlForDisplay(Player p) {
        return enabled ? urlFor(p) : "(disabled)";
    }

    // ================================================================== pack contents

    private byte[] buildZip() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(bytes)) {
            put(zos, "pack.mcmeta", """
                    {
                      "pack": {
                        "description": "\\u00a76CS\\u00a7f:MC \\u00a77weapon textures",
                        "pack_format": 46,
                        "supported_formats": { "min_inclusive": 46, "max_inclusive": 999 },
                        "min_format": 46,
                        "max_format": 999
                      }
                    }
                    """);
            put(zos, "pack.png", icon());
            put(zos, "assets/csmc/textures/misc/scope.png", scopeOverlay());
            for (Entry e : ENTRIES) {
                String mat = e.material().name().toLowerCase(Locale.ROOT);
                put(zos, "assets/minecraft/items/" + mat + ".json", itemDefinition(e));
                put(zos, "assets/csmc/models/item/" + e.sprite() + ".json", model(e));
                put(zos, "assets/csmc/textures/item/" + e.sprite() + ".png", png(PackArt.SPRITES.get(e.sprite()), 1));
            }
        }
        return bytes.toByteArray();
    }

    private static String vanillaModelJson(Entry e) {
        if (e.material() == Material.FIREWORK_STAR) {
            return "{ \"type\": \"minecraft:model\", \"model\": \"" + e.vanillaModel() + "\", \"tints\": ["
                    + "{ \"type\": \"minecraft:constant\", \"value\": -1 },"
                    + "{ \"type\": \"minecraft:firework\", \"default\": -7697782 } ] }";
        }
        return "{ \"type\": \"minecraft:model\", \"model\": \"" + e.vanillaModel() + "\" }";
    }

    private static String itemDefinition(Entry e) {
        return "{\n  \"model\": {\n    \"type\": \"minecraft:select\",\n    \"property\": \"minecraft:custom_model_data\",\n"
                + "    \"cases\": [ { \"when\": \"" + modelKey(e.sprite()) + "\", \"model\": { \"type\": \"minecraft:model\", \"model\": \"csmc:item/" + e.sprite() + "\" } } ],\n"
                + "    \"fallback\": " + vanillaModelJson(e) + "\n  }\n}\n";
    }

    // How the gun sprites (drawn with the barrel pointing right) are turned when held in the right hand.
    // The left hand uses the mirror image.
    private double[] firstPersonRotation = {0, 90, 0};
    private double[] thirdPersonRotation = {0, 90, 0};

    private static double[] rotation(FileConfiguration c, String path, double[] def) {
        List<Double> list = c.getDoubleList(path);
        if (list.size() != 3) return def;
        return new double[]{list.get(0), list.get(1), list.get(2)};
    }

    private static String vec(double[] v) {
        return "[" + fmt(v[0]) + ", " + fmt(v[1]) + ", " + fmt(v[2]) + "]";
    }

    private static String mirror(double[] v) {
        return vec(new double[]{v[0], -v[1], -v[2]});
    }

    private static String fmt(double d) {
        return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d);
    }

    private String model(Entry e) {
        String texture = "\"textures\": { \"layer0\": \"csmc:item/" + e.sprite() + "\" }";
        return switch (e.kind()) {
            case HANDHELD -> "{ \"parent\": \"minecraft:item/handheld\", " + texture + " }\n";
            case FLAT -> "{ \"parent\": \"minecraft:item/generated\", " + texture + " }\n";
            // Guns are drawn pointing right; turn them so the barrel points forward when held
            case GUN -> "{\n  \"parent\": \"minecraft:item/generated\",\n  " + texture + ",\n  \"display\": {\n"
                    + "    \"thirdperson_righthand\": { \"rotation\": " + vec(thirdPersonRotation) + ", \"translation\": [0, 2.5, 1.5], \"scale\": [0.85, 0.85, 0.85] },\n"
                    + "    \"thirdperson_lefthand\":  { \"rotation\": " + mirror(thirdPersonRotation) + ", \"translation\": [0, 2.5, 1.5], \"scale\": [0.85, 0.85, 0.85] },\n"
                    + "    \"firstperson_righthand\": { \"rotation\": " + vec(firstPersonRotation) + ", \"translation\": [1.13, 3.2, 1.13], \"scale\": [0.9, 0.9, 0.9] },\n"
                    + "    \"firstperson_lefthand\":  { \"rotation\": " + mirror(firstPersonRotation) + ", \"translation\": [1.13, 3.2, 1.13], \"scale\": [0.9, 0.9, 0.9] },\n"
                    + "    \"ground\": { \"rotation\": [0, 0, 0], \"translation\": [0, 2, 0], \"scale\": [0.5, 0.5, 0.5] }\n"
                    + "  }\n}\n";
        };
    }

    private static byte[] png(String[] sprite, int scale) throws IOException {
        BufferedImage img = new BufferedImage(16 * scale, 16 * scale, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                char c = sprite[y].charAt(x);
                Integer rgb = PackArt.PALETTE.get(c);
                if (rgb == null) continue;
                for (int i = 0; i < scale; i++) {
                    for (int j = 0; j < scale; j++) img.setRGB(x * scale + i, y * scale + j, 0xFF000000 | rgb);
                }
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    /** Overlay key used by the sniper scope item (assets/csmc/textures/misc/scope.png). */
    public static final String SCOPE_OVERLAY = "misc/scope";

    /**
     * Sniper scope overlay. The game stretches it over the whole screen, so it is drawn at 16:9
     * to keep the lens round on normal monitors.
     */
    private static byte[] scopeOverlay() throws IOException {
        int w = 1024, h = 576;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        double cx = w / 2.0, cy = h / 2.0;
        double r = h * 0.47;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double dx = x + 0.5 - cx, dy = y + 0.5 - cy;
                double d = Math.sqrt(dx * dx + dy * dy);
                int alpha;
                int rgb = 0x000000;
                if (d >= r) {
                    alpha = 255; // outside the lens: black
                } else {
                    // Dark rim fading into the clear glass
                    double rim = (d - r * 0.86) / (r * 0.14);
                    alpha = rim > 0 ? (int) Math.min(255, Math.pow(rim, 1.6) * 235) : 0;
                    // Thin crosshair through the middle, thick posts towards the edge
                    double ax = Math.abs(dx), ay = Math.abs(dy);
                    boolean thick = (ax <= 3 && ay > r * 0.42) || (ay <= 3 && ax > r * 0.42);
                    boolean thin = (ax <= 0.8 && ay <= r * 0.42) || (ay <= 0.8 && ax <= r * 0.42);
                    if (thick) alpha = 255;
                    else if (thin) alpha = Math.max(alpha, 235);
                    // Mil-dots along both lines
                    for (int i = 1; i <= 4; i++) {
                        double step = r * 0.09 * i;
                        if ((Math.hypot(ax - step, ay) <= 2.6) || (Math.hypot(ax, ay - step) <= 2.6)) alpha = 255;
                    }
                    // Small red centre dot
                    if (d <= 2.2) {
                        alpha = 255;
                        rgb = 0xD02020;
                    }
                }
                img.setRGB(x, y, (alpha << 24) | rgb);
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private static byte[] icon() throws IOException {
        String[] sprite = PackArt.SPRITES.get("vanguard");
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < 64; x++) {
            for (int y = 0; y < 64; y++) img.setRGB(x, y, 0xFF2A2420);
        }
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                Integer rgb = PackArt.PALETTE.get(sprite[y].charAt(x));
                if (rgb == null) continue;
                for (int i = 0; i < 4; i++) {
                    for (int j = 0; j < 4; j++) img.setRGB(x * 4 + i, y * 4 + j, 0xFF000000 | rgb);
                }
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private static void put(ZipOutputStream zos, String name, String text) throws IOException {
        put(zos, name, text.getBytes(StandardCharsets.UTF_8));
    }

    private static void put(ZipOutputStream zos, String name, byte[] data) throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(data);
        zos.closeEntry();
    }
}
