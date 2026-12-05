package nl.djoleden.mc.cs.game;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.*;

import java.util.*;

/** Per-player sidebar plus team-coloured name tags (enemy names hidden). */
public final class Hud {

    private static final String BAR = ChatColor.DARK_GRAY + "" + ChatColor.STRIKETHROUGH + "                    ";
    private static final ChatColor[] KEYS = ChatColor.values();

    private final GameManager gm;
    private final Map<UUID, Scoreboard> boards = new HashMap<>();

    Hud(GameManager gm) {
        this.gm = gm;
    }

    void attach(Player p) {
        Scoreboard board = Bukkit.getScoreboardManager().getNewScoreboard();
        for (CsTeam t : CsTeam.values()) {
            Team team = board.registerNewTeam("cs_" + t.shortName);
            team.setColor(t.color);
            team.setPrefix(t.color + "[" + t.shortName + "] ");
            team.setAllowFriendlyFire(false);
            team.setCanSeeFriendlyInvisibles(true);
            team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.NEVER);
            team.setOption(Team.Option.COLLISION_RULE, Team.OptionStatus.FOR_OTHER_TEAMS);
        }
        Objective obj = board.registerNewObjective("csmc", Criteria.DUMMY,
                ChatColor.GOLD + "" + ChatColor.BOLD + "CS" + ChatColor.WHITE + ChatColor.BOLD + ":MC");
        obj.setDisplaySlot(DisplaySlot.SIDEBAR);
        boards.put(p.getUniqueId(), board);
        p.setScoreboard(board);
        update(p);
    }

    void detach(Player p) {
        boards.remove(p.getUniqueId());
        p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
    }

    public void updateAll() {
        for (Player p : gm.players()) update(p);
    }

    public void update(Player p) {
        Scoreboard board = boards.get(p.getUniqueId());
        if (board == null || gm.teamOf(p) == null) return;

        // Keep name tag teams in sync
        for (Player other : gm.players()) {
            CsTeam t = gm.teamOf(other);
            if (t == null) continue;
            Team team = board.getTeam("cs_" + t.shortName);
            if (team != null && !team.hasEntry(other.getName())) team.addEntry(other.getName());
        }
        for (Team team : board.getTeams()) {
            if (!team.getName().startsWith("cs_")) continue;
            for (String entry : new ArrayList<>(team.getEntries())) {
                Player other = Bukkit.getPlayerExact(entry);
                if (other == null || !gm.isInGame(other) || !("cs_" + gm.teamOf(other).shortName).equals(team.getName())) {
                    team.removeEntry(entry);
                }
            }
        }

        setLines(board, buildLines(p));
    }

    private List<String> buildLines(Player p) {
        List<String> l = new ArrayList<>();
        CsTeam team = gm.teamOf(p);
        l.add(BAR);
        if (!gm.isMatchRunning()) {
            l.add(ChatColor.WHITE + "Map: " + ChatColor.YELLOW + gm.map().displayName);
            l.add(ChatColor.WHITE + "Team: " + team.colored());
            l.add(ChatColor.WHITE + "Ready: " + ChatColor.GREEN + gm.readyCount() + ChatColor.GRAY + "/" + ChatColor.WHITE + gm.players().size());
            l.add(" ");
            l.add(CsTeam.T.color + "Terrorists: " + ChatColor.WHITE + gm.teamSize(CsTeam.T));
            l.add(CsTeam.CT.color + "Counter-T: " + ChatColor.WHITE + gm.teamSize(CsTeam.CT));
            l.add("  ");
            if (gm.state() == GameManager.State.STARTING) {
                l.add(ChatColor.GREEN + "Starting in " + ChatColor.WHITE + Math.max(0, gm.timeLeft() + 1) + "s");
            } else {
                l.add(gm.isReady(p) ? ChatColor.GREEN + "You are ready!" : ChatColor.YELLOW + "/ready" + ChatColor.GRAY + " to ready up");
            }
        } else {
            l.add(ChatColor.GRAY + "Round " + ChatColor.WHITE + gm.round() + ChatColor.DARK_GRAY + "  (first to " + gm.roundsToWin() + ")"
                    + (gm.isSecondHalf() ? ChatColor.GOLD + " 2nd half" : ""));
            l.add(" ");
            l.add(CsTeam.T.color + "" + ChatColor.BOLD + "T " + ChatColor.WHITE + ChatColor.BOLD + gm.score(CsTeam.T)
                    + ChatColor.DARK_GRAY + "  -  " + ChatColor.WHITE + ChatColor.BOLD + gm.score(CsTeam.CT) + " " + CsTeam.CT.color + ChatColor.BOLD + "CT");
            l.add("  ");
            l.add(ChatColor.WHITE + "Money: " + ChatColor.GREEN + "$" + String.format("%,d", gm.money(p)));
            l.add(ChatColor.WHITE + "Team: " + team.colored());
            l.add("   ");
            l.add(ChatColor.WHITE + "Alive: " + CsTeam.T.color + gm.aliveCount(CsTeam.T) + ChatColor.GRAY + " vs " + CsTeam.CT.color + gm.aliveCount(CsTeam.CT));
            String bomb;
            if (gm.isBombPlanted()) bomb = ChatColor.RED + "" + ChatColor.BOLD + "PLANTED " + gm.bombSecondsLeft() + "s";
            else if (gm.isBombDropped()) bomb = ChatColor.YELLOW + "Dropped";
            else bomb = ChatColor.GRAY + "Not planted";
            l.add(ChatColor.WHITE + "Bomb: " + bomb);
        }
        l.add(BAR + " ");
        l.add(ChatColor.YELLOW + gm.map().displayName);
        return l;
    }

    private void setLines(Scoreboard board, List<String> lines) {
        Objective obj = board.getObjective("csmc");
        if (obj == null) return;
        int n = Math.min(lines.size(), 15);
        for (int i = 0; i < 15; i++) {
            String entry = KEYS[i].toString() + ChatColor.RESET;
            Team line = board.getTeam("line_" + i);
            if (i < n) {
                if (line == null) {
                    line = board.registerNewTeam("line_" + i);
                    line.addEntry(entry);
                }
                line.setPrefix(lines.get(i));
                obj.getScore(entry).setScore(n - i);
            } else if (line != null) {
                board.resetScores(entry);
            }
        }
    }
}
