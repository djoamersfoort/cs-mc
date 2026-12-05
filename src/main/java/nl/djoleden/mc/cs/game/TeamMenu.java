package nl.djoleden.mc.cs.game;

import nl.djoleden.mc.cs.items.Items;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Small GUI to pick a team. */
public final class TeamMenu {

    public static final int SLOT_T = 11;
    public static final int SLOT_AUTO = 13;
    public static final int SLOT_CT = 15;

    public static final class Holder implements InventoryHolder {
        private Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private TeamMenu() {
    }

    public static void open(Player p, GameManager gm) {
        Holder holder = new Holder();
        Inventory inv = Bukkit.createInventory(holder, 27, ChatColor.DARK_GRAY + "Choose your team");
        holder.inventory = inv;
        ItemStack filler = Items.icon(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < 27; i++) inv.setItem(i, filler);
        inv.setItem(SLOT_T, teamIcon(CsTeam.T, gm, p));
        inv.setItem(SLOT_CT, teamIcon(CsTeam.CT, gm, p));
        inv.setItem(SLOT_AUTO, Items.icon(Material.NETHER_STAR, ChatColor.WHITE + "" + ChatColor.BOLD + "Auto-assign",
                List.of(ChatColor.GRAY + "Join the team with fewer players")));
        p.openInventory(inv);
    }

    private static ItemStack teamIcon(CsTeam team, GameManager gm, Player viewer) {
        List<String> lore = new ArrayList<>();
        lore.add(ChatColor.GRAY + (team == CsTeam.T ? "Plant the bomb on site A or B" : "Stop the bomb from exploding"));
        lore.add("");
        lore.add(ChatColor.GRAY + "Players: " + ChatColor.WHITE + gm.teamSize(team));
        for (Player p : gm.players(team)) {
            lore.add(ChatColor.DARK_GRAY + " - " + team.color + p.getName() + (gm.isReady(p) ? ChatColor.GREEN + " ✔" : ""));
        }
        lore.add("");
        lore.add(gm.teamOf(viewer) == team ? ChatColor.GREEN + "You are in this team" : ChatColor.YELLOW + "Click to join");
        return Items.icon(team.icon, team.color + "" + ChatColor.BOLD + team.displayName, lore);
    }
}
