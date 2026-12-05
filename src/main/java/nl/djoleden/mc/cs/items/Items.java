package nl.djoleden.mc.cs.items;

import nl.djoleden.mc.cs.game.CsTeam;
import nl.djoleden.mc.cs.pack.ResourcePack;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Factory and lookup for every custom item used by the game. */
public final class Items {

    public static final String C4 = "c4";
    public static final String KNIFE = "knife";
    public static final String BUY_MENU = "buy_menu";
    public static final String HE = "he_grenade";
    public static final String FLASH = "flashbang";
    public static final String SMOKE = "smoke_grenade";
    public static final String DEFUSE_KIT = "defuse_kit";
    public static final String KEVLAR = "kevlar";
    public static final String HELMET = "helmet";
    public static final String TEAM_ARMOR = "team_armor";
    public static final String LOBBY_READY = "lobby_ready";
    public static final String LOBBY_TEAM = "lobby_team";
    public static final String LOBBY_LEAVE = "lobby_leave";
    public static final String LOBBY_MAP = "lobby_map";
    public static final String SCOPE = "scope";

    public static final int SLOT_PRIMARY = 0;
    public static final int SLOT_SECONDARY = 1;
    public static final int SLOT_KNIFE = 2;
    public static final int SLOT_HE = 3;
    public static final int SLOT_FLASH = 4;
    public static final int SLOT_SMOKE = 5;
    public static final int SLOT_C4 = 6;
    public static final int SLOT_KIT = 7;
    public static final int SLOT_BUY = 8;

    private static NamespacedKey key;

    private Items() {
    }

    public static void init(Plugin plugin) {
        key = new NamespacedKey(plugin, "csmc_item");
    }

    public static String idOf(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }

    public static boolean is(ItemStack item, String id) {
        return id.equals(idOf(item));
    }

    private static ItemStack make(Material m, String id, String name, String... lore) {
        ItemStack item = new ItemStack(m);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.RESET + name);
        if (lore.length > 0) meta.setLore(new ArrayList<>(Arrays.asList(lore)));
        meta.setUnbreakable(true);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE, ItemFlag.HIDE_ENCHANTS);
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, id);
        // Lets the CS:MC resource pack swap in the weapon texture (vanilla look without the pack)
        String sprite = id.startsWith("weapon_") ? id.substring("weapon_".length()) : id;
        if (ResourcePack.hasSprite(sprite)) {
            CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
            cmd.setStrings(List.of(ResourcePack.modelKey(sprite)));
            meta.setCustomModelDataComponent(cmd);
        }
        item.setItemMeta(meta);
        return item;
    }

    public static ItemStack weapon(Weapon w) {
        String type = w.slot == Weapon.Slot.PRIMARY ? "Primary" : "Pistol";
        return make(w.material, "weapon_" + w.name().toLowerCase(), ChatColor.YELLOW + w.displayName,
                ChatColor.GRAY + type,
                ChatColor.GRAY + "Damage: " + ChatColor.WHITE + w.damage,
                ChatColor.GRAY + "Fire rate: " + ChatColor.WHITE + String.format("%.1f/s", 20.0 / Math.max(1, w.fireRate)),
                ChatColor.GRAY + "Range: " + ChatColor.WHITE + w.range + "m",
                "",
                ChatColor.DARK_GRAY + "Right-click to fire");
    }

    public static ItemStack knife() {
        return make(Material.IRON_SWORD, KNIFE, ChatColor.WHITE + "Knife", ChatColor.GRAY + "Melee");
    }

    public static ItemStack c4() {
        return make(Material.TNT, C4, ChatColor.RED + "" + ChatColor.BOLD + "C4 Explosive",
                ChatColor.GRAY + "Stand on bomb site A or B,",
                ChatColor.GRAY + "hold " + ChatColor.WHITE + "SHIFT" + ChatColor.GRAY + " (or right-click)",
                ChatColor.GRAY + "and stand still to plant.");
    }

    public static ItemStack buyMenu() {
        return make(Material.EMERALD, BUY_MENU, ChatColor.GREEN + "" + ChatColor.BOLD + "Buy Menu",
                ChatColor.GRAY + "Right-click in your spawn",
                ChatColor.GRAY + "during the buy period.");
    }

    public static ItemStack heGrenade() {
        return make(Material.FIRE_CHARGE, HE, ChatColor.RED + "HE Grenade", ChatColor.GRAY + "Right-click to throw");
    }

    public static ItemStack flashbang() {
        return make(Material.SNOWBALL, FLASH, ChatColor.WHITE + "Flashbang", ChatColor.GRAY + "Right-click to throw");
    }

    public static ItemStack smokeGrenade() {
        return make(Material.FIREWORK_STAR, SMOKE, ChatColor.GRAY + "Smoke Grenade", ChatColor.GRAY + "Right-click to throw");
    }

    public static ItemStack defuseKit() {
        return make(Material.SHEARS, DEFUSE_KIT, ChatColor.AQUA + "Defuse Kit", ChatColor.GRAY + "Halves the defuse time");
    }

    public static ItemStack kevlar() {
        return make(Material.IRON_CHESTPLATE, KEVLAR, ChatColor.WHITE + "Kevlar Vest");
    }

    public static ItemStack helmet() {
        return make(Material.IRON_HELMET, HELMET, ChatColor.WHITE + "Helmet");
    }

    public static ItemStack teamArmor(Material m, CsTeam team) {
        ItemStack item = make(m, TEAM_ARMOR, team.color + team.displayName);
        LeatherArmorMeta meta = (LeatherArmorMeta) item.getItemMeta();
        meta.setColor(team.armorColor);
        meta.addItemFlags(ItemFlag.HIDE_DYE);
        item.setItemMeta(meta);
        return item;
    }

    public static ItemStack lobbyReady(boolean ready) {
        return ready
                ? make(Material.LIME_DYE, LOBBY_READY, ChatColor.GREEN + "" + ChatColor.BOLD + "Ready!", ChatColor.GRAY + "Click to un-ready")
                : make(Material.GRAY_DYE, LOBBY_READY, ChatColor.RED + "" + ChatColor.BOLD + "Not ready", ChatColor.GRAY + "Click when you are ready");
    }

    public static ItemStack lobbyTeam() {
        return make(Material.COMPASS, LOBBY_TEAM, ChatColor.YELLOW + "Choose team");
    }

    /**
     * The sniper scope, worn on the head while aiming. With the texture pack loaded it shows the
     * CS:MC scope overlay, otherwise the normal carved pumpkin view.
     */
    public static ItemStack scope(boolean customOverlay) {
        ItemStack item = make(Material.CARVED_PUMPKIN, SCOPE, ChatColor.GRAY + "Scope");
        if (customOverlay) {
            ItemMeta meta = item.getItemMeta();
            var eq = meta.getEquippable();
            eq.setSlot(org.bukkit.inventory.EquipmentSlot.HEAD);
            eq.setCameraOverlay(new NamespacedKey("csmc", ResourcePack.SCOPE_OVERLAY));
            meta.setEquippable(eq);
            item.setItemMeta(meta);
        }
        return item;
    }

    public static ItemStack lobbyMap() {
        return make(Material.FILLED_MAP, LOBBY_MAP, ChatColor.AQUA + "Vote for a map");
    }

    public static ItemStack lobbyLeave() {
        return make(Material.RED_BED, LOBBY_LEAVE, ChatColor.RED + "Leave game");
    }

    public static ItemStack icon(Material m, String name, List<String> lore) {
        ItemStack item = new ItemStack(m);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.RESET + name);
        meta.setLore(lore);
        meta.addItemFlags(ItemFlag.values());
        item.setItemMeta(meta);
        return item;
    }
}
