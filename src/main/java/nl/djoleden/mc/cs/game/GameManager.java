package nl.djoleden.mc.cs.game;

import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import nl.djoleden.mc.cs.csmc;
import nl.djoleden.mc.cs.items.Items;
import nl.djoleden.mc.cs.items.Weapon;
import nl.djoleden.mc.cs.map.ArenaMap;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.stream.Collectors;

/** Teams, ready-up, rounds, economy and the bomb. */
public final class GameManager {

    public enum State {WAITING, STARTING, FREEZE, LIVE, ROUND_END}


    private final csmc plugin;
    private final Hud hud;
    private final BossBar bar;

    // config
    private final int roundsToWin, freezeTime, roundTime, buyTime, bombTime, plantTime, defuseTime,
            defuseTimeKit, startMoney, maxMoney, minPerTeam, startCountdown, roundEndTime;
    private final boolean teamBalance;
    private final boolean halftime;
    private final int halftimeRound;
    private boolean pendingHalftime;
    private boolean swapped;

    // players
    private final Map<UUID, CsTeam> teams = new LinkedHashMap<>();
    private final Set<UUID> ready = new HashSet<>();
    private final Set<UUID> alive = new HashSet<>();
    private final Map<UUID, Integer> money = new HashMap<>();
    private final Map<UUID, SavedState> saved = new HashMap<>();
    private final Map<UUID, Location> deathLocations = new HashMap<>();

    // match
    private State state = State.WAITING;
    private final EnumMap<CsTeam, Integer> score = new EnumMap<>(CsTeam.class);
    private final EnumMap<CsTeam, Integer> lossStreak = new EnumMap<>(CsTeam.class);
    private int round;
    private int timeLeft;
    private BukkitTask ticker;
    private CsTeam pendingMatchWinner;

    // bomb
    private Location bombLoc;
    private char bombSite;
    private int bombTicks;
    private boolean plantedThisRound;
    private BukkitTask bombTask, fastTicker;
    private final Map<UUID, Long> lastUse = new HashMap<>();
    private UUID planter;
    private int plantProgress;
    private Location plantStart;
    private int defuseProgress;
    private Location defuseStart;
    private int fastTicks;
    private TextDisplay bombText;
    private Item droppedBomb;
    private UUID defuser;

    public GameManager(csmc plugin) {
        this.plugin = plugin;
        FileConfiguration c = plugin.getConfig();
        ArenaMap configured = ArenaMap.byId(c.getString("default-map", "bazaar"));
        map = configured != null ? configured : ArenaMap.BAZAAR;
        roundsToWin = c.getInt("rounds-to-win", 8);
        freezeTime = c.getInt("freeze-time", 10);
        roundTime = c.getInt("round-time", 115);
        buyTime = c.getInt("buy-time", 20);
        bombTime = c.getInt("bomb-timer", 40);
        plantTime = c.getInt("plant-time", 3);
        defuseTime = c.getInt("defuse-time", 10);
        defuseTimeKit = c.getInt("defuse-time-kit", 5);
        startMoney = c.getInt("start-money", 800);
        maxMoney = c.getInt("max-money", 16000);
        minPerTeam = c.getInt("min-players-per-team", 1);
        startCountdown = c.getInt("start-countdown", 10);
        roundEndTime = c.getInt("round-end-time", 6);
        teamBalance = c.getBoolean("team-balance", true);
        halftime = c.getBoolean("halftime.enabled", true);
        int halftimeSetting = c.getInt("halftime.after-round", 0);
        halftimeRound = halftimeSetting > 0 ? halftimeSetting : Math.max(1, roundsToWin - 1);

        hud = new Hud(this);
        bar = Bukkit.createBossBar("", BarColor.YELLOW, BarStyle.SOLID);
        for (CsTeam t : CsTeam.values()) {
            score.put(t, 0);
            lossStreak.put(t, 0);
        }
        ticker = Bukkit.getScheduler().runTaskTimer(plugin, this::tickSecond, 20, 20);
        fastTicker = Bukkit.getScheduler().runTaskTimer(plugin, this::tickFast, 1, 1);
    }

    // ================================================================== queries

    private ArenaMap map;
    private final Map<UUID, ArenaMap> votes = new HashMap<>();

    public ArenaMap map() {
        return map;
    }

    public World world() {
        return map.world();
    }

    public int votes(ArenaMap m) {
        return (int) votes.entrySet().stream().filter(e -> teams.containsKey(e.getKey()) && e.getValue() == m).count();
    }

    public ArenaMap voteOf(Player p) {
        return votes.get(p.getUniqueId());
    }

    public void vote(Player p, ArenaMap m) {
        if (!isInGame(p)) {
            p.sendMessage(prefix() + "Join a team first with " + ChatColor.YELLOW + "/join");
            return;
        }
        if (isMatchRunning()) {
            p.sendMessage(prefix() + "You can vote for the next map once this match is over.");
            return;
        }
        if (m.world() == null) {
            p.sendMessage(prefix() + ChatColor.RED + m.displayName + " is not ready yet.");
            return;
        }
        votes.put(p.getUniqueId(), m);
        broadcast(p.getName() + " voted for " + ChatColor.YELLOW + m.displayName + ChatColor.GRAY + " (" + votes(m) + " vote" + (votes(m) == 1 ? "" : "s") + ")");
        hud.updateAll();
    }

    /** The map with the most votes; the current map wins ties. */
    private ArenaMap votedMap() {
        ArenaMap best = map;
        int bestVotes = votes(map);
        for (ArenaMap m : ArenaMap.ALL) {
            int v = votes(m);
            if (v > bestVotes && m.world() != null) {
                best = m;
                bestVotes = v;
            }
        }
        return best;
    }

    /** Switches the map while in the lobby and moves everyone over. */
    public boolean setMap(ArenaMap m) {
        if (isMatchRunning() || m.world() == null) return false;
        if (m == map) return true;
        map = m;
        for (Player p : players()) {
            p.teleport(randomSpawn(teamOf(p)));
        }
        broadcast("Map changed to " + ChatColor.YELLOW + m.displayName + ChatColor.GRAY + " - " + m.description + ".");
        hud.updateAll();
        return true;
    }

    public State state() {
        return state;
    }

    public int round() {
        return round;
    }

    public int roundsToWin() {
        return roundsToWin;
    }

    public int score(CsTeam t) {
        return score.get(t);
    }

    public int timeLeft() {
        return timeLeft;
    }

    public boolean isInGame(Player p) {
        return teams.containsKey(p.getUniqueId());
    }

    public CsTeam teamOf(Player p) {
        return teams.get(p.getUniqueId());
    }

    public boolean isAlive(Player p) {
        return alive.contains(p.getUniqueId());
    }

    public boolean isReady(Player p) {
        return ready.contains(p.getUniqueId());
    }

    public boolean areTeammates(Player a, Player b) {
        CsTeam ta = teamOf(a);
        return ta != null && ta == teamOf(b);
    }

    public boolean isFrozen(Player p) {
        return state == State.FREEZE && isAlive(p);
    }

    public boolean isMatchRunning() {
        return state == State.FREEZE || state == State.LIVE || state == State.ROUND_END;
    }

    public boolean combatAllowed() {
        return state == State.LIVE || state == State.ROUND_END;
    }

    public boolean isBombPlanted() {
        return bombLoc != null;
    }

    public int bombSecondsLeft() {
        return (bombTicks + 19) / 20;
    }

    public boolean isBombDropped() {
        return droppedBomb != null && droppedBomb.isValid();
    }

    public List<Player> players() {
        List<Player> list = new ArrayList<>();
        for (UUID id : teams.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) list.add(p);
        }
        return list;
    }

    public List<Player> players(CsTeam team) {
        return players().stream().filter(p -> teamOf(p) == team).collect(Collectors.toList());
    }

    public int teamSize(CsTeam team) {
        return (int) teams.values().stream().filter(t -> t == team).count();
    }

    public int aliveCount(CsTeam team) {
        return (int) alive.stream().filter(id -> teams.get(id) == team).count();
    }

    public int readyCount() {
        return ready.size();
    }

    public int money(Player p) {
        return money.getOrDefault(p.getUniqueId(), 0);
    }

    public void addMoney(Player p, int amount, String reason) {
        int before = money(p);
        int after = Math.max(0, Math.min(maxMoney, before + amount));
        money.put(p.getUniqueId(), after);
        if (reason != null && after != before) {
            String sign = amount >= 0 ? ChatColor.GREEN + "+$" + amount : ChatColor.RED + "-$" + (-amount);
            p.sendMessage(sign + ChatColor.GRAY + " " + reason);
        }
        hud.update(p);
    }

    public void setMoney(Player p, int amount) {
        money.put(p.getUniqueId(), Math.max(0, Math.min(maxMoney, amount)));
        hud.update(p);
    }

    /** Null when buying is allowed, otherwise the reason why not. */
    public String buyBlockedReason(Player p) {
        if (!isInGame(p)) return "You are not in a game. Use /join first.";
        if (!isMatchRunning()) return "The shop opens when the match starts.";
        if (!isAlive(p)) return "You can't buy while dead.";
        boolean inTime = state == State.FREEZE || (state == State.LIVE && roundTime - timeLeft < buyTime && bombLoc == null);
        if (!inTime) return "The buy period is over.";
        if (!map.inBuyZone(p.getLocation(), teamOf(p))) return "You can only buy inside your spawn.";
        return null;
    }

    // ================================================================== messaging

    public static String prefix() {
        return ChatColor.DARK_GRAY + "[" + ChatColor.GOLD + "CS" + ChatColor.WHITE + ":MC" + ChatColor.DARK_GRAY + "] " + ChatColor.GRAY;
    }

    public void broadcast(String msg) {
        for (Player p : players()) p.sendMessage(prefix() + msg);
    }

    private void titleAll(String title, String sub) {
        for (Player p : players()) p.sendTitle(title, sub, 5, 40, 10);
    }

    private void soundAll(Sound s, float pitch) {
        for (Player p : players()) p.playSound(p.getLocation(), s, SoundCategory.MASTER, 1, pitch);
    }

    public static void actionBar(Player p, String text) {
        p.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacyText(text));
    }

    private static String progressBar(double fraction, ChatColor color) {
        int filled = (int) Math.round(fraction * 20);
        StringBuilder sb = new StringBuilder();
        sb.append(color);
        for (int i = 0; i < 20; i++) {
            if (i == filled) sb.append(ChatColor.DARK_GRAY);
            sb.append('|');
        }
        return sb.toString();
    }

    // ================================================================== joining

    public void join(Player p, CsTeam requested) {
        World w = world();
        if (w == null) {
            p.sendMessage(prefix() + ChatColor.RED + "The map is still being generated, try again in a moment.");
            return;
        }
        CsTeam current = teamOf(p);
        CsTeam team = requested == null ? autoTeam(current) : requested;

        if (current == team) {
            p.sendMessage(prefix() + "You are already in " + team.colored() + ChatColor.GRAY + ".");
            return;
        }
        if (current != null && isMatchRunning()) {
            p.sendMessage(prefix() + ChatColor.RED + "You can't switch teams during a match.");
            return;
        }
        if (teamBalance && requested != null) {
            int target = teamSize(team) - (current == team ? 1 : 0);
            int other = teamSize(team.opposite()) - (current == team.opposite() ? 1 : 0);
            if (target > other) {
                p.sendMessage(prefix() + ChatColor.RED + team.displayName + " already has more players. Join "
                        + team.opposite().colored() + ChatColor.RED + " or use /join auto.");
                return;
            }
        }

        boolean fresh = current == null;
        if (fresh) {
            saved.put(p.getUniqueId(), SavedState.of(p, Bukkit.getWorlds().get(0).getSpawnLocation()));
            money.put(p.getUniqueId(), startMoney);
            bar.addPlayer(p);
        }
        teams.put(p.getUniqueId(), team);
        ready.remove(p.getUniqueId());
        if (fresh) {
            hud.attach(p);
            hideFromLocatorBar(p, true);
            // Sent after the teleport below - a loading screen would otherwise swallow the prompt
            plugin.resourcePack().applyLater(p, () -> isInGame(p));
        }

        broadcast(p.getName() + " joined the " + team.colored() + ChatColor.GRAY + ".");
        if (!fresh) p.sendMessage(prefix() + "You switched to " + team.colored() + ChatColor.GRAY + ".");

        if (state == State.WAITING || state == State.STARTING) {
            preparePlayer(p, GameMode.ADVENTURE);
            p.teleport(randomSpawn(team));
            giveLobbyKit(p);
            p.sendTitle(team.color + "" + ChatColor.BOLD + team.displayName, ChatColor.GRAY + "Type " + ChatColor.YELLOW + "/ready" + ChatColor.GRAY + " when you're ready", 5, 50, 10);
            if (state == State.STARTING) cancelCountdown("a new player joined");
        } else if (state == State.FREEZE) {
            spawnForRound(p, true);
        } else {
            preparePlayer(p, GameMode.SPECTATOR);
            p.teleport(randomSpawn(team));
            p.sendMessage(prefix() + "A round is in progress. You will spawn next round.");
        }
        hud.updateAll();
    }

    private CsTeam autoTeam(CsTeam current) {
        int t = teamSize(CsTeam.T) - (current == CsTeam.T ? 1 : 0);
        int ct = teamSize(CsTeam.CT) - (current == CsTeam.CT ? 1 : 0);
        if (t == ct) return current != null ? current : (Math.random() < 0.5 ? CsTeam.T : CsTeam.CT);
        return t < ct ? CsTeam.T : CsTeam.CT;
    }

    public void leave(Player p, boolean quitting) {
        UUID id = p.getUniqueId();
        if (!teams.containsKey(id)) {
            if (!quitting) p.sendMessage(prefix() + "You are not in a game.");
            return;
        }
        if (hasC4(p)) {
            cancelPlant();
            if (state == State.LIVE && isAlive(p)) dropBomb(p.getLocation());
        }
        if (id.equals(defuser)) cancelDefuse(null);

        if (isScoped(p)) scopeOut(p);
        CsTeam team = teams.remove(id);
        ready.remove(id);
        alive.remove(id);
        money.remove(id);
        deathLocations.remove(id);
        hud.detach(p);
        bar.removePlayer(p);
        hideFromLocatorBar(p, false);
        plugin.resourcePack().remove(p);
        SavedState s = saved.remove(id);
        if (s != null) s.restore(p);

        broadcast(p.getName() + " left the " + team.colored() + ChatColor.GRAY + ".");
        if (!quitting) p.sendMessage(prefix() + "You left the game.");

        if (teams.isEmpty() && state != State.WAITING) {
            resetToLobby(null);
            return;
        }
        if (state == State.STARTING && !canStart()) cancelCountdown("not enough players");
        if (state == State.LIVE) checkElimination();
        if (isMatchRunning() && (teamSize(CsTeam.T) == 0 || teamSize(CsTeam.CT) == 0) && minPerTeam > 0) {
            CsTeam remaining = teamSize(CsTeam.T) > 0 ? CsTeam.T : CsTeam.CT;
            broadcast(ChatColor.RED + "Not enough players left, the match is over.");
            resetToLobby(remaining);
            return;
        }
        if (state == State.WAITING) checkStart();
        hud.updateAll();
    }

    public void toggleReady(Player p) {
        if (!isInGame(p)) {
            p.sendMessage(prefix() + "Join a team first with " + ChatColor.YELLOW + "/join");
            return;
        }
        if (isMatchRunning()) {
            p.sendMessage(prefix() + "The match is already running.");
            return;
        }
        UUID id = p.getUniqueId();
        boolean nowReady = !ready.remove(id);
        if (nowReady) ready.add(id);
        p.getInventory().setItem(0, Items.lobbyReady(nowReady));
        p.playSound(p.getLocation(), nowReady ? Sound.BLOCK_NOTE_BLOCK_PLING : Sound.BLOCK_NOTE_BLOCK_BASS, 1, nowReady ? 2f : 0.8f);
        broadcast(p.getName() + (nowReady ? ChatColor.GREEN + " is ready" : ChatColor.RED + " is no longer ready")
                + ChatColor.GRAY + " (" + ready.size() + "/" + teams.size() + ")");
        if (nowReady) checkStart();
        else if (state == State.STARTING) cancelCountdown(p.getName() + " is no longer ready");
        hud.updateAll();
    }

    private boolean canStart() {
        return !teams.isEmpty()
                && teamSize(CsTeam.T) >= minPerTeam
                && teamSize(CsTeam.CT) >= minPerTeam
                && ready.containsAll(teams.keySet());
    }

    private void checkStart() {
        if (state != State.WAITING) return;
        if (canStart()) {
            state = State.STARTING;
            timeLeft = startCountdown;
            broadcast(ChatColor.GREEN + "Everyone is ready! The match starts in " + startCountdown + " seconds.");
        } else if (!teams.isEmpty() && ready.containsAll(teams.keySet())) {
            broadcast(ChatColor.YELLOW + "Everyone is ready, but each team needs at least " + minPerTeam + " player(s).");
        }
    }

    private void cancelCountdown(String reason) {
        if (state != State.STARTING) return;
        state = State.WAITING;
        broadcast(ChatColor.RED + "Countdown cancelled: " + reason + ".");
        bar.setVisible(false);
    }

    public boolean forceStart() {
        if (isMatchRunning() || teams.isEmpty()) return false;
        startMatch();
        return true;
    }

    public void stop() {
        if (state == State.WAITING) return;
        broadcast(ChatColor.RED + "The match was stopped by an admin.");
        resetToLobby(null);
    }

    // ================================================================== match flow

    private void tickSecond() {
        switch (state) {
            case WAITING -> bar.setVisible(false);
            case STARTING -> {
                if (!canStart()) {
                    cancelCountdown("not everyone is ready");
                    break;
                }
                bar.setVisible(true);
                bar.setColor(BarColor.GREEN);
                bar.setTitle(ChatColor.GREEN + "Match starting in " + ChatColor.WHITE + timeLeft + "s");
                bar.setProgress(clamp((double) timeLeft / startCountdown));
                if (timeLeft <= 5 && timeLeft > 0) {
                    titleAll(ChatColor.GOLD + "" + timeLeft, ChatColor.GRAY + "Get ready...");
                    soundAll(Sound.BLOCK_NOTE_BLOCK_HAT, 1.5f);
                }
                if (timeLeft-- <= 0) startMatch();
            }
            case FREEZE -> {
                bar.setVisible(true);
                bar.setColor(BarColor.BLUE);
                bar.setTitle(ChatColor.AQUA + "Buy phase " + ChatColor.WHITE + timeLeft + "s" + ChatColor.GRAY + "  ·  open the shop with the emerald or /shop");
                bar.setProgress(clamp((double) timeLeft / freezeTime));
                if (timeLeft <= 3 && timeLeft > 0) soundAll(Sound.BLOCK_NOTE_BLOCK_HAT, 1.2f);
                if (timeLeft-- <= 0) goLive();
            }
            case LIVE -> {
                if (bombLoc == null) {
                    bar.setColor(timeLeft <= 15 ? BarColor.RED : BarColor.WHITE);
                    bar.setTitle(ChatColor.WHITE + "Round " + round + ChatColor.GRAY + "  ·  " + ChatColor.WHITE + formatTime(timeLeft)
                            + (roundTime - timeLeft < buyTime ? ChatColor.GREEN + "  ·  buy time " + (buyTime - (roundTime - timeLeft)) + "s" : ""));
                    bar.setProgress(clamp((double) timeLeft / roundTime));
                    if (timeLeft-- <= 0) endRound(CsTeam.CT, "Time ran out - the bomb was not planted");
                }
            }
            case ROUND_END -> {
                if (timeLeft-- <= 0) {
                    if (pendingMatchWinner != null) resetToLobby(pendingMatchWinner);
                    else if (pendingHalftime) {
                        doHalftime();
                        startRound();
                    }
                    else startRound();
                }
            }
        }
        hud.updateAll();
    }

    private static double clamp(double d) {
        return Math.max(0, Math.min(1, d));
    }

    private static String formatTime(int seconds) {
        seconds = Math.max(0, seconds);
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    private void startMatch() {
        round = 0;
        pendingMatchWinner = null;
        pendingHalftime = false;
        swapped = false;
        for (CsTeam t : CsTeam.values()) {
            score.put(t, 0);
            lossStreak.put(t, 0);
        }
        for (Player p : players()) {
            money.put(p.getUniqueId(), startMoney);
            p.getInventory().clear(); // everybody starts with a fresh kit
        }
        ready.clear();
        ArenaMap chosen = votedMap();
        if (chosen != map) map = chosen; // players are moved over by startRound()
        votes.clear();
        broadcast(ChatColor.GREEN + "" + ChatColor.BOLD + "The match has started on " + ChatColor.YELLOW + map.displayName + "! " + ChatColor.GRAY + "First team to " + roundsToWin + " rounds wins.");
        startRound();
    }

    private void startRound() {
        round++;
        state = State.FREEZE;
        timeLeft = freezeTime;
        plantedThisRound = false;
        unscopeAll();
        cleanupBomb();
        plugin.grenades().clearAll();
        World w = world();
        if (w != null) {
            for (Item item : w.getEntitiesByClass(Item.class)) item.remove();
        }

        alive.clear();
        deathLocations.clear();
        Map<CsTeam, List<Location>> spawns = new EnumMap<>(CsTeam.class);
        for (CsTeam t : CsTeam.values()) {
            List<Location> list = map.spawnPoints(w, t);
            Collections.shuffle(list);
            spawns.put(t, list);
        }
        Map<CsTeam, Integer> index = new EnumMap<>(CsTeam.class);
        for (Player p : players()) {
            CsTeam team = teamOf(p);
            List<Location> list = spawns.get(team);
            int i = index.merge(team, 1, Integer::sum) - 1;
            spawnForRound(p, false);
            p.teleport(list.get(i % list.size()));
        }

        // Hand the bomb to a random terrorist
        List<Player> ts = players(CsTeam.T);
        if (!ts.isEmpty()) {
            Player carrier = ts.get(new Random().nextInt(ts.size()));
            carrier.getInventory().setItem(Items.SLOT_C4, Items.c4());
            carrier.sendMessage(prefix() + ChatColor.RED + "You are carrying the bomb! Go to site A or B, press " + ChatColor.WHITE + (Items.SLOT_C4 + 1) + ChatColor.RED + " to hold it and hold SHIFT to plant.");
            for (Player t : ts) {
                if (t != carrier) t.sendMessage(prefix() + carrier.getName() + " is carrying the bomb.");
            }
        }

        String scoreLine = CsTeam.T.color + "" + score(CsTeam.T) + ChatColor.GRAY + " - " + CsTeam.CT.color + score(CsTeam.CT);
        for (Player p : players()) {
            p.sendTitle(ChatColor.WHITE + "Round " + round, scoreLine + ChatColor.GRAY + "  ·  Buy phase", 5, 40, 10);
        }
        soundAll(Sound.BLOCK_BELL_USE, 1f);
        hud.updateAll();
    }

    /** Puts the player in their spawn with their kit for this round. */
    private void spawnForRound(Player p, boolean teleport) {
        preparePlayer(p, GameMode.ADVENTURE);
        alive.add(p.getUniqueId());
        giveRoundKit(p);
        if (teleport) p.teleport(randomSpawn(teamOf(p)));
    }

    private void goLive() {
        state = State.LIVE;
        timeLeft = roundTime;
        titleAll(ChatColor.GREEN + "" + ChatColor.BOLD + "GO GO GO!", "");
        soundAll(Sound.EVENT_RAID_HORN, 1.4f);
        for (Player p : players()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof nl.djoleden.mc.cs.shop.Shop.ShopHolder
                    && !map.inBuyZone(p.getLocation(), teamOf(p))) {
                p.closeInventory();
            }
        }
    }

    private void checkElimination() {
        if (state != State.LIVE) return;
        if (teamSize(CsTeam.CT) > 0 && aliveCount(CsTeam.CT) == 0) {
            endRound(CsTeam.T, "All Counter-Terrorists were eliminated");
        } else if (teamSize(CsTeam.T) > 0 && aliveCount(CsTeam.T) == 0 && bombLoc == null) {
            endRound(CsTeam.CT, "All Terrorists were eliminated");
        }
    }

    private void endRound(CsTeam winner, String reason) {
        if (state != State.LIVE) return;
        state = State.ROUND_END;
        timeLeft = roundEndTime;
        cancelPlant();
        cancelDefuse(null);

        CsTeam loser = winner.opposite();
        score.merge(winner, 1, Integer::sum);
        lossStreak.put(winner, 0);
        int streak = lossStreak.merge(loser, 1, Integer::sum);
        int lossBonus = 1400 + 500 * (Math.min(streak, 5) - 1);

        for (Player p : players(winner)) addMoney(p, 3250, "round won");
        for (Player p : players(loser)) {
            addMoney(p, lossBonus, "round lost");
            if (loser == CsTeam.T && plantedThisRound) addMoney(p, 800, "bomb planted");
        }

        String title = winner.color + "" + ChatColor.BOLD + winner.displayName + " win";
        for (Player p : players()) {
            p.sendTitle(title, ChatColor.GRAY + reason, 5, 60, 15);
            boolean won = teamOf(p) == winner;
            p.playSound(p.getLocation(), won ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.ENTITY_WITHER_SPAWN, SoundCategory.MASTER, 0.6f, won ? 1.2f : 1.6f);
        }
        broadcast(title + ChatColor.GRAY + " - " + reason + ". " + CsTeam.T.color + score(CsTeam.T)
                + ChatColor.GRAY + " : " + CsTeam.CT.color + score(CsTeam.CT));
        bar.setColor(winner == CsTeam.T ? BarColor.YELLOW : BarColor.BLUE);
        bar.setTitle(title);
        bar.setProgress(1);

        if (score(winner) >= roundsToWin) {
            pendingMatchWinner = winner;
            timeLeft = roundEndTime + 4;
            Bukkit.getScheduler().runTaskLater(plugin, () -> celebrate(winner), 30);
        } else if (halftime && !swapped && round == halftimeRound) {
            pendingHalftime = true;
            timeLeft = roundEndTime + 4;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                for (Player p : players()) {
                    p.sendTitle(ChatColor.GOLD + "" + ChatColor.BOLD + "HALFTIME",
                            ChatColor.GRAY + "Teams switch sides after this round", 5, 60, 10);
                }
                broadcast(ChatColor.GOLD + "" + ChatColor.BOLD + "Halftime! " + ChatColor.GRAY + "Score: "
                        + CsTeam.T.color + score(CsTeam.T) + ChatColor.GRAY + " - " + CsTeam.CT.color + score(CsTeam.CT)
                        + ChatColor.GRAY + ". Teams switch sides and money resets.");
            }, 40);
        }
        hud.updateAll();
    }

    private void celebrate(CsTeam winner) {
        for (Player p : players()) {
            p.sendTitle(winner.color + "" + ChatColor.BOLD + winner.displayName.toUpperCase(),
                    ChatColor.GOLD + "win the match " + score(CsTeam.T) + " - " + score(CsTeam.CT) + "!", 10, 80, 20);
        }
        broadcast(ChatColor.GOLD + "" + ChatColor.BOLD + winner.displayName + " win the match!");
        for (Player p : players(winner)) {
            if (p.getGameMode() == GameMode.SPECTATOR) continue;
            Firework fw = p.getWorld().spawn(p.getLocation().add(0, 1, 0), Firework.class);
            FireworkMeta meta = fw.getFireworkMeta();
            meta.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.BALL_LARGE)
                    .withColor(winner.armorColor, Color.WHITE).withFade(Color.ORANGE).flicker(true).build());
            meta.setPower(1);
            fw.setFireworkMeta(meta);
        }
    }

    private void resetToLobby(CsTeam winner) {
        unscopeAll();
        state = State.WAITING;
        pendingHalftime = false;
        swapped = false;
        round = 0;
        pendingMatchWinner = null;
        cleanupBomb();
        plugin.grenades().clearAll();
        alive.clear();
        ready.clear();
        bar.setVisible(false);
        for (CsTeam t : CsTeam.values()) score.put(t, 0);
        for (Player p : players()) {
            preparePlayer(p, GameMode.ADVENTURE);
            p.teleport(randomSpawn(teamOf(p)));
            giveLobbyKit(p);
            money.put(p.getUniqueId(), startMoney);
        }
        if (winner != null) {
            broadcast("Back in the lobby. Type " + ChatColor.YELLOW + "/ready" + ChatColor.GRAY + " to play again.");
        }
        hud.updateAll();
    }

    // ================================================================== team swap

    /** Everyone switches sides; scores move with the players, money and kits reset (pistol round). */
    private void doHalftime() {
        pendingHalftime = false;
        swapped = true;
        swapTeams();
        int t = score(CsTeam.T);
        score.put(CsTeam.T, score(CsTeam.CT));
        score.put(CsTeam.CT, t);
        for (CsTeam team : CsTeam.values()) lossStreak.put(team, 0);
        unscopeAll();
        for (Player p : players()) {
            money.put(p.getUniqueId(), startMoney);
            p.getInventory().clear(); // fresh pistol-round kit
        }
        for (Player p : players()) {
            CsTeam now = teamOf(p);
            p.sendMessage(prefix() + "You are now a " + now.colored() + ChatColor.GRAY + ". Money reset to $" + startMoney + ".");
        }
        soundAll(Sound.ITEM_GOAT_HORN_SOUND_0, 1f);
    }

    private void swapTeams() {
        for (Map.Entry<UUID, CsTeam> e : teams.entrySet()) e.setValue(e.getValue().opposite());
        hud.updateAll();
    }

    /** Admin command: swap the teams while in the lobby. */
    public boolean swapTeamsNow() {
        if (isMatchRunning()) return false;
        swapTeams();
        ready.clear();
        if (state == State.STARTING) cancelCountdown("teams were swapped");
        for (Player p : players()) {
            p.teleport(randomSpawn(teamOf(p)));
            giveLobbyKit(p);
            p.sendTitle(teamOf(p).color + "" + ChatColor.BOLD + teamOf(p).displayName, ChatColor.GRAY + "Teams were swapped", 5, 40, 10);
        }
        broadcast("Teams were swapped. Ready up again with " + ChatColor.YELLOW + "/ready" + ChatColor.GRAY + ".");
        hud.updateAll();
        return true;
    }

    public boolean isSecondHalf() {
        return swapped;
    }

    // ================================================================== deaths

    /** Called from the death event. Returns true if the player is part of the game. */
    public boolean handleDeath(Player victim, Player killer) {
        if (!isInGame(victim)) return false;
        UUID id = victim.getUniqueId();
        boolean hadBomb = hasC4(victim);
        if (id.equals(planter)) cancelPlant();
        scopedHelmets.remove(id);
        if (id.equals(defuser)) cancelDefuse(null);
        alive.remove(id);
        deathLocations.put(id, victim.getLocation());
        victim.getInventory().clear();

        if (hadBomb && state == State.LIVE) dropBomb(victim.getLocation());

        CsTeam vt = teamOf(victim);
        String feed;
        if (killer != null && killer != victim && isInGame(killer)) {
            ItemStack hand = killer.getInventory().getItemInMainHand();
            Weapon weapon = Weapon.byMaterial(hand.getType());
            String weaponName = weapon != null ? weapon.displayName : Items.is(hand, Items.KNIFE) ? "Knife" : "Grenade";
            feed = teamOf(killer).color + killer.getName() + ChatColor.DARK_GRAY + " [" + ChatColor.WHITE + weaponName
                    + ChatColor.DARK_GRAY + "] " + vt.color + victim.getName();
            if (state == State.LIVE) {
                if (areTeammates(killer, victim)) {
                    addMoney(killer, -300, "team kill");
                } else {
                    int reward = weapon != null ? weapon.killReward : Items.is(hand, Items.KNIFE) ? 1500 : 300;
                    addMoney(killer, reward, "kill on " + victim.getName());
                    killer.playSound(killer.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1, 0.7f);
                }
            }
        } else {
            feed = vt.color + victim.getName() + ChatColor.GRAY + " died";
        }
        broadcast(feed);
        victim.sendTitle(ChatColor.RED + "You died", ChatColor.GRAY + "Spectating until next round", 5, 40, 10);

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (victim.isDead()) victim.spigot().respawn();
        });
        checkElimination();
        hud.updateAll();
        return true;
    }

    /** A spot on the map to put someone who fell out of it. */
    public Location safeLocation(Player p) {
        CsTeam team = teamOf(p);
        return team != null ? randomSpawn(team) : map.lobby(world());
    }

    /** Where a dead game player respawns (as a spectator). */
    public Location respawnLocation(Player p) {
        Location l = deathLocations.get(p.getUniqueId());
        return l != null ? l.clone().add(0, 1, 0) : randomSpawn(teamOf(p));
    }

    public void afterRespawn(Player p) {
        if (!isInGame(p)) return;
        if (isAlive(p)) return;
        p.setGameMode(isMatchRunning() ? GameMode.SPECTATOR : GameMode.ADVENTURE);
        if (!isMatchRunning()) giveLobbyKit(p);
    }

    // ================================================================== kits

    private void preparePlayer(Player p, GameMode mode) {
        p.setGameMode(mode);
        var max = p.getAttribute(Attribute.MAX_HEALTH);
        p.setHealth(max == null ? 20 : max.getValue());
        p.setFoodLevel(20);
        p.setSaturation(20);
        p.setFireTicks(0);
        p.setFallDistance(0);
        p.setLevel(0);
        p.setExp(0);
        p.getActivePotionEffects().forEach(e -> p.removePotionEffect(e.getType()));
    }

    private final Map<UUID, double[]> waypointRanges = new HashMap<>();

    /** Removes the player from everyone's locator bar (and the locator bar from them) while playing. */
    private void hideFromLocatorBar(Player p, boolean hide) {
        var transmit = p.getAttribute(Attribute.WAYPOINT_TRANSMIT_RANGE);
        var receive = p.getAttribute(Attribute.WAYPOINT_RECEIVE_RANGE);
        if (transmit == null || receive == null) return;
        if (hide) {
            waypointRanges.putIfAbsent(p.getUniqueId(), new double[]{transmit.getBaseValue(), receive.getBaseValue()});
            transmit.setBaseValue(0);
            receive.setBaseValue(0);
        } else {
            double[] old = waypointRanges.remove(p.getUniqueId());
            if (old != null) {
                transmit.setBaseValue(old[0]);
                receive.setBaseValue(old[1]);
            }
        }
    }

    private void giveLobbyKit(Player p) {
        PlayerInventory inv = p.getInventory();
        inv.clear();
        inv.setItem(0, Items.lobbyReady(isReady(p)));
        inv.setItem(2, Items.lobbyMap());
        inv.setItem(4, Items.lobbyTeam());
        inv.setItem(8, Items.lobbyLeave());
        giveTeamArmor(p, true);
        inv.setHeldItemSlot(0);
    }

    private void giveRoundKit(Player p) {
        PlayerInventory inv = p.getInventory();
        // Remove things that don't carry over between rounds
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            String id = Items.idOf(it);
            if (id == null || id.equals(Items.C4) || id.startsWith("lobby_")) {
                if (it != null) inv.setItem(i, null);
            }
        }
        if (inv.getItem(Items.SLOT_KNIFE) == null) inv.setItem(Items.SLOT_KNIFE, Items.knife());
        if (inv.getItem(Items.SLOT_SECONDARY) == null) inv.setItem(Items.SLOT_SECONDARY, Items.weapon(Weapon.SIDEARM));
        if (teamOf(p) != CsTeam.CT) inv.setItem(Items.SLOT_KIT, null);
        inv.setItem(Items.SLOT_BUY, Items.buyMenu());
        giveTeamArmor(p, false);
        inv.setHeldItemSlot(inv.getItem(Items.SLOT_PRIMARY) != null ? Items.SLOT_PRIMARY : Items.SLOT_SECONDARY);
    }

    private void giveTeamArmor(Player p, boolean reset) {
        PlayerInventory inv = p.getInventory();
        CsTeam team = teamOf(p);
        if (reset || !Items.is(inv.getHelmet(), Items.HELMET)) inv.setHelmet(Items.teamArmor(Material.LEATHER_HELMET, team));
        if (reset || !Items.is(inv.getChestplate(), Items.KEVLAR)) inv.setChestplate(Items.teamArmor(Material.LEATHER_CHESTPLATE, team));
        inv.setLeggings(Items.teamArmor(Material.LEATHER_LEGGINGS, team));
        inv.setBoots(Items.teamArmor(Material.LEATHER_BOOTS, team));
    }

    private Location randomSpawn(CsTeam team) {
        List<Location> list = map.spawnPoints(world(), team);
        return list.get(new Random().nextInt(list.size()));
    }

    // ================================================================== bomb

    private static boolean hasC4(Player p) {
        for (ItemStack it : p.getInventory().getContents()) {
            if (Items.is(it, Items.C4)) return true;
        }
        return false;
    }

    // Planting and defusing are "hold" actions: hold SHIFT, or keep right-clicking, for the whole duration.
    // They are driven by tickFast() instead of by one interaction, so they work no matter how the client
    // sends clicks.

    private boolean holdingAction(Player p) {
        Long t = lastUse.get(p.getUniqueId());
        return p.isSneaking() || (t != null && System.currentTimeMillis() - t < 350);
    }

    /** Right-clicking with the C4 counts as holding the plant button for a moment. */
    public void tryPlant(Player p) {
        lastUse.put(p.getUniqueId(), System.currentTimeMillis());
        if (state == State.LIVE && teamOf(p) == CsTeam.T && isAlive(p) && bombLoc == null
                && map.siteAt(p.getLocation()) == 0) {
            actionBar(p, ChatColor.RED + "You must be on bomb site A or B to plant the bomb.");
        }
    }

    /** Right-clicking the planted bomb counts as holding the defuse button for a moment. */
    public void tryDefuse(Player p) {
        lastUse.put(p.getUniqueId(), System.currentTimeMillis());
    }

    // ------------------------------------------------------------------ sniper scope

    private final Map<UUID, ItemStack> scopedHelmets = new HashMap<>();

    public boolean isScoped(Player p) {
        return scopedHelmets.containsKey(p.getUniqueId());
    }

    /** Hold SHIFT with the Longshot to look through the scope (pumpkin overlay + zoom). */
    private void tickScopes() {
        for (Player p : players()) {
            boolean want = isMatchRunning() && isAlive(p) && p.isSneaking()
                    && p.getInventory().getItemInMainHand().getType() == Weapon.LONGSHOT.material;
            if (want && !isScoped(p)) scopeIn(p);
            else if (!want && isScoped(p)) scopeOut(p);
        }
    }

    private void scopeIn(Player p) {
        ItemStack helmet = p.getInventory().getHelmet();
        scopedHelmets.put(p.getUniqueId(), helmet == null ? new ItemStack(Material.AIR) : helmet.clone());
        p.getInventory().setHelmet(Items.scope(plugin.resourcePack().isLoaded(p)));
        p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS,
                1_000_000, 4, false, false, false));
        p.playSound(p.getLocation(), Sound.BLOCK_IRON_TRAPDOOR_CLOSE, 0.6f, 2f);
    }

    private void scopeOut(Player p) {
        ItemStack saved = scopedHelmets.remove(p.getUniqueId());
        if (Items.is(p.getInventory().getHelmet(), Items.SCOPE)) {
            p.getInventory().setHelmet(saved == null || saved.getType() == Material.AIR ? null : saved);
        }
        p.removePotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS);
    }

    private void unscopeAll() {
        for (Player p : players()) {
            if (isScoped(p)) scopeOut(p);
        }
        scopedHelmets.clear();
    }

    private void tickFast() {
        fastTicks++;
        tickScopes();
        if (state == State.LIVE) {
            if (bombLoc == null) tickPlant();
            else tickDefuse();
        } else {
            planter = null;
            plantProgress = 0;
            defuser = null;
            defuseProgress = 0;
        }
        if (fastTicks % 10 == 0 && (state == State.LIVE || state == State.FREEZE)) showNavigation();
    }

    private boolean canKeepPlanting(Player p) {
        return isAlive(p) && teamOf(p) == CsTeam.T
                && Items.is(p.getInventory().getItemInMainHand(), Items.C4)
                && holdingAction(p)
                && map.siteAt(p.getLocation()) != 0
                && (plantStart == null || p.getLocation().distanceSquared(plantStart) < 0.6);
    }

    private void tickPlant() {
        Player current = planter == null ? null : Bukkit.getPlayer(planter);
        if (current == null || !canKeepPlanting(current)) {
            if (current != null && plantProgress > 0) {
                actionBar(current, ChatColor.RED + "Planting cancelled - keep holding SHIFT and stand still!");
            }
            planter = null;
            plantProgress = 0;
            plantStart = null;
            current = null;
            for (Player p : players(CsTeam.T)) {
                if (canKeepPlanting(p)) {
                    current = p;
                    planter = p.getUniqueId();
                    plantStart = p.getLocation();
                    broadcastTeam(CsTeam.T, p.getName() + " is planting the bomb on site "
                            + ChatColor.RED + map.siteAt(p.getLocation()) + ChatColor.GRAY + ".");
                    break;
                }
            }
        }
        if (current == null) return;
        int total = Math.max(1, plantTime * 20);
        plantProgress++;
        actionBar(current, ChatColor.RED + "" + ChatColor.BOLD + "PLANTING  " + progressBar((double) plantProgress / total, ChatColor.RED)
                + ChatColor.GRAY + "  " + String.format("%.1fs", (total - plantProgress) / 20.0));
        if (plantProgress % 5 == 0) current.getWorld().playSound(current.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1, 1.8f);
        if (plantProgress >= total) {
            char site = map.siteAt(current.getLocation());
            planter = null;
            plantProgress = 0;
            plantStart = null;
            plantBomb(current, site);
        }
    }

    private void cancelPlant() {
        planter = null;
        plantProgress = 0;
        plantStart = null;
    }

    private void plantBomb(Player p, char site) {
        p.getInventory().remove(Material.TNT);
        Block block = p.getLocation().getBlock();
        if (!block.getType().isAir() && !block.isPassable()) block = block.getRelative(0, 1, 0);
        block.setType(Material.TNT, false);
        bombLoc = block.getLocation();
        bombSite = site;
        bombTicks = bombTime * 20;
        plantedThisRound = true;
        addMoney(p, 300, "bomb planted");

        bombText = bombLoc.getWorld().spawn(bombLoc.clone().add(0.5, 1.4, 0.5), TextDisplay.class, td -> {
            td.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
            td.setSeeThrough(true);
            td.setText(ChatColor.RED + "" + ChatColor.BOLD + "BOMB");
        });

        for (Player pl : players()) {
            pl.sendTitle(ChatColor.RED + "" + ChatColor.BOLD + "Bomb planted", ChatColor.GRAY + "on site " + site + " - " + bombTime + " seconds", 5, 40, 10);
            pl.playSound(pl.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_CURSE, SoundCategory.MASTER, 0.6f, 1.6f);
        }
        broadcast(ChatColor.RED + "The bomb has been planted on site " + site + "! " + ChatColor.AQUA
                + "CTs: stand next to it and hold SHIFT to defuse.");

        bombTask = new org.bukkit.scheduler.BukkitRunnable() {
            int sinceBeep = 0;

            @Override
            public void run() {
                bombTicks--;
                sinceBeep++;
                double secs = bombTicks / 20.0;
                int interval = (int) Math.max(2, Math.min(20, secs * 0.5 + 2));
                if (sinceBeep >= interval) {
                    sinceBeep = 0;
                    bombLoc.getWorld().playSound(bombLoc, Sound.BLOCK_NOTE_BLOCK_PLING, SoundCategory.BLOCKS, 1.5f, 1.9f);
                    bombLoc.getWorld().spawnParticle(Particle.DUST, bombLoc.clone().add(0.5, 1.05, 0.5), 6, 0.2, 0.05, 0.2,
                            new Particle.DustOptions(Color.RED, 1.2f));
                }
                if (bombTicks % 10 == 0 && bombText != null) {
                    ChatColor c = secs <= 10 ? ChatColor.RED : secs <= 20 ? ChatColor.GOLD : ChatColor.YELLOW;
                    bombText.setText(ChatColor.RED + "" + ChatColor.BOLD + "BOMB\n" + c + bombSecondsLeft() + "s");
                }
                if (bombTicks % 20 == 0) {
                    bar.setColor(BarColor.RED);
                    bar.setTitle(ChatColor.RED + "" + ChatColor.BOLD + "BOMB PLANTED " + ChatColor.WHITE + "site " + bombSite
                            + ChatColor.GRAY + "  ·  " + ChatColor.RED + bombSecondsLeft() + "s");
                    bar.setProgress(clamp(bombTicks / (bombTime * 20.0)));
                }
                if (bombTicks <= 0) {
                    cancel();
                    bombTask = null;
                    explode();
                }
            }
        }.runTaskTimer(plugin, 1, 1);
        hud.updateAll();
    }

    public boolean isBombBlock(Block b) {
        return bombLoc != null && b.getLocation().equals(bombLoc);
    }

    private boolean canKeepDefusing(Player p, Location center) {
        return isAlive(p) && teamOf(p) == CsTeam.CT && holdingAction(p)
                && p.getLocation().distanceSquared(center) <= 6.25
                && (defuseStart == null || p.getLocation().distanceSquared(defuseStart) < 0.6);
    }

    private void tickDefuse() {
        Location center = bombLoc.clone().add(0.5, 0.5, 0.5);
        Player current = defuser == null ? null : Bukkit.getPlayer(defuser);
        if (current == null || !canKeepDefusing(current, center)) {
            if (current != null && defuseProgress > 0) {
                actionBar(current, ChatColor.RED + "Defuse cancelled - keep holding SHIFT and stand still!");
            }
            defuser = null;
            defuseProgress = 0;
            defuseStart = null;
            current = null;
            for (Player p : players(CsTeam.CT)) {
                if (canKeepDefusing(p, center)) {
                    current = p;
                    defuser = p.getUniqueId();
                    defuseStart = p.getLocation();
                    p.getWorld().playSound(bombLoc, Sound.BLOCK_IRON_TRAPDOOR_OPEN, 1, 1.2f);
                    break;
                }
            }
        }
        if (current == null) return;
        boolean kit = Items.is(current.getInventory().getItem(Items.SLOT_KIT), Items.DEFUSE_KIT);
        int total = Math.max(1, (kit ? defuseTimeKit : defuseTime) * 20);
        defuseProgress++;
        actionBar(current, ChatColor.AQUA + "" + ChatColor.BOLD + "DEFUSING" + (kit ? " (kit)" : "") + "  "
                + progressBar((double) defuseProgress / total, ChatColor.AQUA)
                + ChatColor.GRAY + "  " + String.format("%.1fs", (total - defuseProgress) / 20.0));
        if (defuseProgress % 10 == 0) current.getWorld().playSound(bombLoc, Sound.BLOCK_TRIPWIRE_CLICK_ON, 1, 1.5f);
        if (defuseProgress >= total) {
            defuser = null;
            defuseProgress = 0;
            defuseStart = null;
            defused(current);
        }
    }

    private void cancelDefuse(Player p) {
        defuser = null;
        defuseProgress = 0;
        defuseStart = null;
        if (p != null && p.isOnline()) actionBar(p, ChatColor.RED + "Defuse cancelled!");
    }

    // ------------------------------------------------------------------ navigation

    private static final String[] ARROWS = {"⬆", "⬈", "➡", "⬊", "⬇", "⬋", "⬅", "⬉"};

    private static String arrowTo(Player p, double x, double z) {
        Location l = p.getLocation();
        double dx = x - l.getX();
        double dz = z - l.getZ();
        double target = Math.toDegrees(Math.atan2(-dx, dz));
        double rel = ((target - l.getYaw()) % 360 + 540) % 360 - 180;
        int idx = (int) Math.floorMod(Math.round(rel / 45.0), 8);
        return ARROWS[idx] + " " + (int) Math.round(Math.sqrt(dx * dx + dz * dz)) + "m";
    }

    /** Action-bar compass pointing to the bomb sites (or the planted bomb). */
    private void showNavigation() {
        double[] a = map.siteCenter('A');
        double[] b = map.siteCenter('B');
        for (Player p : players()) {
            if (!isAlive(p)) continue;
            UUID id = p.getUniqueId();
            if (id.equals(planter) || id.equals(defuser)) continue;
            CsTeam team = teamOf(p);
            String text;
            if (bombLoc != null) {
                String arrow = arrowTo(p, bombLoc.getX() + 0.5, bombLoc.getZ() + 0.5);
                text = team == CsTeam.CT
                        ? ChatColor.RED + "" + ChatColor.BOLD + "BOMB " + ChatColor.WHITE + arrow + ChatColor.GRAY + "  ·  hold " + ChatColor.WHITE + "SHIFT" + ChatColor.GRAY + " next to it to defuse"
                        : ChatColor.RED + "" + ChatColor.BOLD + "BOMB " + ChatColor.WHITE + arrow + ChatColor.GRAY + "  ·  defend it!";
            } else {
                char site = map.siteAt(p.getLocation());
                boolean holding = Items.is(p.getInventory().getItemInMainHand(), Items.C4);
                ChatColor c = team.color;
                String nav = c + "" + ChatColor.BOLD + "A " + ChatColor.WHITE + arrowTo(p, a[0], a[1])
                        + ChatColor.DARK_GRAY + "   |   " + c + ChatColor.BOLD + "B " + ChatColor.WHITE + arrowTo(p, b[0], b[1]);
                if (team == CsTeam.T && hasC4(p) && state == State.LIVE) {
                    if (site != 0 && holding) {
                        text = ChatColor.GREEN + "" + ChatColor.BOLD + "On site " + site + ChatColor.GRAY + "  ·  hold " + ChatColor.WHITE + "SHIFT" + ChatColor.GRAY + " to plant";
                    } else if (site != 0) {
                        text = ChatColor.GREEN + "" + ChatColor.BOLD + "On site " + site + ChatColor.GRAY + "  ·  press " + ChatColor.WHITE + (Items.SLOT_C4 + 1) + ChatColor.GRAY + " to hold the C4";
                    } else {
                        text = ChatColor.RED + "C4  " + nav;
                    }
                } else {
                    text = nav;
                }
            }
            actionBar(p, text);
        }
    }

    private void defused(Player p) {
        Location loc = bombLoc;
        cleanupBomb();
        addMoney(p, 300, "bomb defused");
        loc.getWorld().playSound(loc, Sound.BLOCK_BEACON_DEACTIVATE, SoundCategory.MASTER, 2, 1.2f);
        endRound(CsTeam.CT, p.getName() + " defused the bomb");
    }

    private void explode() {
        Location loc = bombLoc.clone().add(0.5, 0.5, 0.5);
        cleanupBomb();
        endRound(CsTeam.T, "The bomb exploded");
        World w = loc.getWorld();
        w.createExplosion(loc, 4f, false, false);
        w.spawnParticle(Particle.EXPLOSION_EMITTER, loc, 6, 3, 2, 3, 0, null, true);
        w.spawnParticle(Particle.FLAME, loc, 300, 4, 2, 4, 0.15, null, true);
        w.spawnParticle(Particle.LARGE_SMOKE, loc, 200, 5, 3, 5, 0.05, null, true);
        for (Player p : players()) {
            p.playSound(p.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.MASTER, 2f, 0.5f);
            if (!isAlive(p) || !p.getWorld().equals(w)) continue;
            double d = p.getLocation().distance(loc);
            if (d < 22) {
                p.setNoDamageTicks(0);
                p.damage(70 * (1 - d / 22));
            }
        }
    }

    private void dropBomb(Location at) {
        if (isBombDropped()) droppedBomb.remove();
        droppedBomb = at.getWorld().dropItem(at, Items.c4());
        droppedBomb.setUnlimitedLifetime(true);
        droppedBomb.setGlowing(true);
        droppedBomb.setPickupDelay(10);
        broadcastTeam(CsTeam.T, ChatColor.RED + "The bomb has been dropped!");
    }

    /** Called when a C4 item entity is dropped manually by a terrorist. */
    public void trackDroppedBomb(Item item) {
        droppedBomb = item;
        item.setUnlimitedLifetime(true);
        item.setGlowing(true);
        broadcastTeam(CsTeam.T, ChatColor.RED + "The bomb has been dropped!");
        hud.updateAll();
    }

    public boolean canPickUpBomb(Player p) {
        return state == State.LIVE && teamOf(p) == CsTeam.T && isAlive(p) && bombLoc == null;
    }

    public void onBombPickedUp(Player p) {
        droppedBomb = null;
        broadcastTeam(CsTeam.T, p.getName() + " picked up the bomb.");
        hud.updateAll();
    }

    private void cleanupBomb() {
        cancelPlant();
        cancelDefuse(null);
        if (bombTask != null) {
            bombTask.cancel();
            bombTask = null;
        }
        if (bombLoc != null && bombLoc.getBlock().getType() == Material.TNT) bombLoc.getBlock().setType(Material.AIR, false);
        bombLoc = null;
        if (bombText != null) {
            bombText.remove();
            bombText = null;
        }
        if (droppedBomb != null) {
            droppedBomb.remove();
            droppedBomb = null;
        }
    }

    private void broadcastTeam(CsTeam team, String msg) {
        for (Player p : players(team)) p.sendMessage(prefix() + msg);
    }

    // ================================================================== lifecycle

    public Hud hud() {
        return hud;
    }

    public void shutdown() {
        cleanupBomb();
        if (ticker != null) ticker.cancel();
        if (fastTicker != null) fastTicker.cancel();
        for (Player p : players()) {
            hud.detach(p);
            hideFromLocatorBar(p, false);
            plugin.resourcePack().remove(p);
            SavedState s = saved.remove(p.getUniqueId());
            if (s != null) s.restore(p);
        }
        teams.clear();
        bar.removeAll();
    }
}
