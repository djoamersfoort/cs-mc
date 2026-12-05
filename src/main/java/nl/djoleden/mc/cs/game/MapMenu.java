package nl.djoleden.mc.cs.game;

import nl.djoleden.mc.cs.items.Items;
import nl.djoleden.mc.cs.map.ArenaMap;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Lobby GUI to vote for the next map. */
public final class MapMenu {

    private static final int[] SLOTS = {11, 13, 15};

    public static final class Holder implements InventoryHolder {
        private Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private MapMenu() {
    }

    public static void open(Player p, GameManager gm) {
        Holder holder = new Holder();
        Inventory inv = Bukkit.createInventory(holder, 27, ChatColor.DARK_GRAY + "Vote for the next map");
        holder.inventory = inv;
        ItemStack filler = Items.icon(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < 27; i++) inv.setItem(i, filler);
        for (int i = 0; i < ArenaMap.ALL.size() && i < SLOTS.length; i++) {
            inv.setItem(SLOTS[i], icon(ArenaMap.ALL.get(i), gm, p));
        }
        p.openInventory(inv);
    }

    /** The map behind a clicked slot, or null. */
    public static ArenaMap mapAt(int slot) {
        for (int i = 0; i < SLOTS.length && i < ArenaMap.ALL.size(); i++) {
            if (SLOTS[i] == slot) return ArenaMap.ALL.get(i);
        }
        return null;
    }

    private static ItemStack icon(ArenaMap map, GameManager gm, Player viewer) {
        Material m = switch (map.id) {
            case "frosthaven" -> Material.SNOW_BLOCK;
            case "temple" -> Material.MOSSY_STONE_BRICKS;
            default -> Material.SANDSTONE;
        };
        List<String> lore = new ArrayList<>();
        lore.add(ChatColor.GRAY + map.description);
        lore.add("");
        lore.add(ChatColor.GRAY + "Votes: " + ChatColor.WHITE + gm.votes(map));
        if (gm.map() == map) lore.add(ChatColor.AQUA + "Current map");
        if (map.world() == null) lore.add(ChatColor.RED + "Still being built...");
        lore.add("");
        lore.add(gm.voteOf(viewer) == map ? ChatColor.GREEN + "✔ Your vote" : ChatColor.YELLOW + "Click to vote");
        return Items.icon(m, ChatColor.GOLD + "" + ChatColor.BOLD + map.displayName, lore);
    }
}
