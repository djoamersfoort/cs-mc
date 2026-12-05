package nl.djoleden.mc.cs;

import nl.djoleden.mc.cs.game.CsTeam;
import nl.djoleden.mc.cs.game.GameManager;
import nl.djoleden.mc.cs.game.TeamMenu;
import nl.djoleden.mc.cs.map.ArenaMap;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.stream.Collectors;

public final class Commands implements TabExecutor {

    private final csmc plugin;

    public Commands(csmc plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        GameManager gm = plugin.game();
        String name = cmd.getName().toLowerCase();

        if (name.equals("cs")) return admin(sender, args);

        if (!(sender instanceof Player p)) {
            sender.sendMessage("Only players can use this command.");
            return true;
        }
        switch (name) {
            case "join" -> {
                if (args.length == 0) {
                    TeamMenu.open(p, gm);
                } else if (args[0].equalsIgnoreCase("auto")) {
                    gm.join(p, null);
                } else {
                    CsTeam team = CsTeam.parse(args[0]);
                    if (team == null) {
                        p.sendMessage(GameManager.prefix() + "Usage: /join [t|ct|auto]");
                    } else {
                        gm.join(p, team);
                    }
                }
            }
            case "leave" -> gm.leave(p, false);
            case "ready" -> gm.toggleReady(p);
            case "shop" -> plugin.shop().open(p);
            default -> {
                return false;
            }
        }
        return true;
    }

    private boolean admin(CommandSender sender, String[] args) {
        GameManager gm = plugin.game();
        String pre = GameManager.prefix();
        if (args.length == 0) {
            sender.sendMessage(pre + ChatColor.GOLD + "CS:MC commands");
            sender.sendMessage(ChatColor.YELLOW + "/join [t|ct|auto]" + ChatColor.GRAY + " - join a team");
            sender.sendMessage(ChatColor.YELLOW + "/ready" + ChatColor.GRAY + " - toggle ready");
            sender.sendMessage(ChatColor.YELLOW + "/shop" + ChatColor.GRAY + " - open the buy menu");
            sender.sendMessage(ChatColor.YELLOW + "/leave" + ChatColor.GRAY + " - leave the game");
            sender.sendMessage(ChatColor.YELLOW + "/cs pack" + ChatColor.GRAY + " - (re)load the weapon textures");
            sender.sendMessage(ChatColor.YELLOW + "/cs music" + ChatColor.GRAY + " - turn the soundtrack on/off");
            if (sender.hasPermission("csmc.admin")) {
                sender.sendMessage(ChatColor.YELLOW + "/cs start" + ChatColor.GRAY + " - force start the match");
                sender.sendMessage(ChatColor.YELLOW + "/cs stop" + ChatColor.GRAY + " - stop the match");
                sender.sendMessage(ChatColor.YELLOW + "/cs swap" + ChatColor.GRAY + " - swap the teams (lobby only)");
                sender.sendMessage(ChatColor.YELLOW + "/cs map [name]" + ChatColor.GRAY + " - show or change the map (lobby only)");
                sender.sendMessage(ChatColor.YELLOW + "/cs tp [map]" + ChatColor.GRAY + " - fly over a map");
                sender.sendMessage(ChatColor.YELLOW + "/cs regenerate [map]" + ChatColor.GRAY + " - rebuild a map");
                sender.sendMessage(ChatColor.YELLOW + "/cs money <player> <amount>" + ChatColor.GRAY + " - set money");
            }
            return true;
        }
        if (args[0].equalsIgnoreCase("music")) {
            if (!(sender instanceof Player p)) return true;
            if (!plugin.music().isEnabled()) {
                p.sendMessage(pre + "The soundtrack is turned off on this server.");
            } else if (plugin.music().toggle(p)) {
                p.sendMessage(pre + "Soundtrack " + ChatColor.GREEN + "on" + ChatColor.GRAY + " - " + plugin.music().credits()
                        + ChatColor.DARK_GRAY + " (volume: Jukebox/Note Blocks slider)");
            } else {
                p.sendMessage(pre + "Soundtrack " + ChatColor.RED + "off");
            }
            return true;
        }
        if (args[0].equalsIgnoreCase("pack")) {
            if (!(sender instanceof Player p)) return true;
            if (!plugin.resourcePack().isEnabled()) {
                p.sendMessage(pre + ChatColor.RED + "The weapon texture pack is disabled or failed to start - check the server log.");
            } else if (!gm.isInGame(p)) {
                p.sendMessage(pre + "The weapon textures are only used inside the game. Join with /join first.");
            } else {
                p.sendMessage(pre + "Sending the weapon textures... " + ChatColor.DARK_GRAY + plugin.resourcePack().urlForDisplay(p));
                plugin.resourcePack().apply(p, true);
            }
            return true;
        }
        if (!sender.hasPermission("csmc.admin")) {
            sender.sendMessage(pre + ChatColor.RED + "You don't have permission.");
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "start" -> sender.sendMessage(pre + (gm.forceStart() ? "Match force-started." : ChatColor.RED + "Can't start: no players or already running."));
            case "stop" -> {
                gm.stop();
                sender.sendMessage(pre + "Match stopped.");
            }
            case "tp" -> {
                World w = gm.world();
                ArenaMap target = args.length > 1 ? ArenaMap.byId(args[1]) : gm.map();
                if (target == null) target = gm.map();
                w = target.world();
                if (sender instanceof Player p && w != null) p.teleport(target.overview(w));
            }
            case "regenerate", "regen" -> {
                ArenaMap target = args.length > 1 ? ArenaMap.byId(args[1]) : gm.map();
                if (target == null) {
                    sender.sendMessage(pre + ChatColor.RED + "Unknown map. Maps: " + mapList());
                } else if (gm.isMatchRunning() && target == gm.map()) {
                    sender.sendMessage(pre + ChatColor.RED + "Stop the match first.");
                } else {
                    sender.sendMessage(pre + "Rebuilding " + target.displayName + "...");
                    plugin.buildMap(target, true);
                    sender.sendMessage(pre + ChatColor.GREEN + target.displayName + " rebuilt.");
                }
            }
            case "swap" -> sender.sendMessage(pre + (gm.swapTeamsNow()
                    ? "Teams swapped."
                    : ChatColor.RED + "Teams swap automatically at halftime; use this in the lobby."));
            case "map" -> {
                ArenaMap target = args.length > 1 ? ArenaMap.byId(args[1]) : null;
                if (target == null) {
                    sender.sendMessage(pre + "Current map: " + ChatColor.YELLOW + gm.map().displayName + ChatColor.GRAY + ". Maps: " + mapList());
                } else if (!gm.setMap(target)) {
                    sender.sendMessage(pre + ChatColor.RED + "Can't change the map during a match.");
                } else {
                    sender.sendMessage(pre + "Map set to " + target.displayName + ".");
                }
            }
            case "money" -> {
                if (args.length < 3) {
                    sender.sendMessage(pre + "Usage: /cs money <player> <amount>");
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null || !gm.isInGame(target)) {
                    sender.sendMessage(pre + ChatColor.RED + "That player is not in the game.");
                    return true;
                }
                try {
                    gm.setMoney(target, Integer.parseInt(args[2]));
                    sender.sendMessage(pre + "Set " + target.getName() + "'s money to $" + gm.money(target) + ".");
                } catch (NumberFormatException ex) {
                    sender.sendMessage(pre + ChatColor.RED + "Not a number: " + args[2]);
                }
            }
            default -> sender.sendMessage(pre + ChatColor.RED + "Unknown sub-command. Use /cs for help.");
        }
        return true;
    }

    private static String mapList() {
        return ArenaMap.ALL.stream().map(m -> m.id).collect(Collectors.joining(", "));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        String name = cmd.getName().toLowerCase();
        if (args.length == 1) {
            List<String> options = switch (name) {
                case "join" -> List.of("t", "ct", "auto");
                case "cs" -> sender.hasPermission("csmc.admin") ? List.of("pack", "music", "map", "swap", "start", "stop", "tp", "regenerate", "money") : List.of("pack", "music");
                default -> List.of();
            };
            return options.stream().filter(o -> o.startsWith(args[0].toLowerCase())).collect(Collectors.toList());
        }
        if (args.length == 2 && name.equals("cs") && List.of("map", "tp", "regenerate", "regen").contains(args[0].toLowerCase())) {
            return ArenaMap.ALL.stream().map(m -> m.id).filter(s -> s.startsWith(args[1].toLowerCase())).collect(Collectors.toList());
        }
        if (args.length == 2 && name.equals("cs") && args[0].equalsIgnoreCase("money")) {
            return plugin.game().players().stream().map(Player::getName).collect(Collectors.toList());
        }
        return List.of();
    }
}
