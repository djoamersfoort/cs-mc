package nl.djoleden.mc.cs.game;

import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Plays the note-block soundtrack (src/main/resources/music/*.txt) to players in the game.
 * Sounds go through the "Jukebox/Note Blocks" volume slider, so every player can turn it down.
 */
public final class MusicPlayer {

    private record Note(Sound sound, float pitch, float volume) {
    }

    private final JavaPlugin plugin;
    private final GameManager gm;
    private final Map<Integer, List<Note>> notes = new HashMap<>();
    private final Set<UUID> muted = new HashSet<>();
    private String title = "Soundtrack", artist = "";
    private int length, loopStart, loopEnd;
    private int position;
    private float masterVolume;
    private float liveVolume;
    private boolean enabled;
    private BukkitTask task;

    public MusicPlayer(JavaPlugin plugin, GameManager gm) {
        this.plugin = plugin;
        this.gm = gm;
    }

    public void enable() {
        enabled = plugin.getConfig().getBoolean("music.enabled", true);
        masterVolume = (float) plugin.getConfig().getDouble("music.volume", 0.7);
        liveVolume = (float) plugin.getConfig().getDouble("music.live-volume", 0.6);
        if (!enabled) return;
        if (!load("music/rising_of_the_phoenix.txt")) {
            enabled = false;
            return;
        }
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
    }

    public void disable() {
        if (task != null) task.cancel();
    }

    public String credits() {
        return title + (artist.isEmpty() ? "" : " by " + artist);
    }

    public boolean toggle(Player p) {
        if (!muted.remove(p.getUniqueId())) {
            muted.add(p.getUniqueId());
            return false;
        }
        return true;
    }

    public boolean isEnabled() {
        return enabled;
    }

    private boolean load(String resource) {
        try (InputStream in = plugin.getResource(resource)) {
            if (in == null) {
                plugin.getLogger().warning("Soundtrack " + resource + " not found in the jar");
                return false;
            }
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] p = line.split("\\s+");
                switch (p[0]) {
                    case "title" -> title = line.substring(6).trim();
                    case "artist" -> artist = line.substring(7).trim();
                    case "loop" -> {
                        loopStart = Integer.parseInt(p[1]);
                        loopEnd = Integer.parseInt(p[2]);
                    }
                    default -> {
                        int tick = Integer.parseInt(p[0]);
                        Sound sound = sound(p[1]);
                        if (sound == null) continue;
                        int key = Integer.parseInt(p[2]);
                        float pitch = (float) Math.pow(2, (key - 12) / 12.0);
                        notes.computeIfAbsent(tick, k -> new ArrayList<>()).add(new Note(sound, pitch, Float.parseFloat(p[3])));
                        length = Math.max(length, tick + 1);
                    }
                }
            }
            if (loopEnd <= loopStart || loopEnd > length) {
                loopStart = 0;
                loopEnd = length;
            }
            plugin.getLogger().info("Loaded soundtrack '" + credits() + "' (" + notes.values().stream().mapToInt(List::size).sum() + " notes)");
            return true;
        } catch (Exception ex) {
            plugin.getLogger().warning("Could not load the soundtrack: " + ex);
            return false;
        }
    }

    private static Sound sound(String instrument) {
        return switch (instrument) {
            case "BIT" -> Sound.BLOCK_NOTE_BLOCK_BIT;
            case "BASS" -> Sound.BLOCK_NOTE_BLOCK_BASS;
            case "PLING" -> Sound.BLOCK_NOTE_BLOCK_PLING;
            case "FLUTE" -> Sound.BLOCK_NOTE_BLOCK_FLUTE;
            case "HARP" -> Sound.BLOCK_NOTE_BLOCK_HARP;
            case "BELL" -> Sound.BLOCK_NOTE_BLOCK_BELL;
            case "GUITAR" -> Sound.BLOCK_NOTE_BLOCK_GUITAR;
            case "CHIME" -> Sound.BLOCK_NOTE_BLOCK_CHIME;
            case "BASEDRUM" -> Sound.BLOCK_NOTE_BLOCK_BASEDRUM;
            case "SNARE" -> Sound.BLOCK_NOTE_BLOCK_SNARE;
            case "HAT" -> Sound.BLOCK_NOTE_BLOCK_HAT;
            default -> null;
        };
    }

    /** The soundtrack plays during matches only: full volume while buying, a bit softer while fighting. */
    private float stateVolume() {
        return switch (gm.state()) {
            case WAITING, STARTING -> 0f;
            case FREEZE, ROUND_END -> 1f;
            case LIVE -> liveVolume;
        };
    }

    private void tick() {
        float vol = stateVolume() * masterVolume;
        List<Player> listeners = new ArrayList<>();
        if (vol > 0) {
            for (Player p : gm.players()) {
                if (!muted.contains(p.getUniqueId())) listeners.add(p);
            }
        }
        if (listeners.isEmpty()) {
            // Back in the lobby: start from the top at the next match
            if (gm.players().isEmpty() || vol == 0) position = 0;
            return;
        }
        List<Note> now = notes.get(position);
        if (now != null) {
            for (Player p : listeners) {
                for (Note n : now) {
                    p.playSound(p.getLocation(), n.sound(), SoundCategory.RECORDS, n.volume() * vol, n.pitch());
                }
            }
        }
        position++;
        if (position >= loopEnd) position = loopStart;
    }
}
