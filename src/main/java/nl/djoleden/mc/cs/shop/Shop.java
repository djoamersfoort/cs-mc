package nl.djoleden.mc.cs.shop;

import nl.djoleden.mc.cs.game.CsTeam;
import nl.djoleden.mc.cs.game.GameManager;
import nl.djoleden.mc.cs.items.Items;
import nl.djoleden.mc.cs.items.Weapon;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Chest-GUI buy menu. */
public final class Shop {

    public static final class ShopHolder implements InventoryHolder {
        private Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private enum Entry {
        // Pistols
        SIDEARM(11, Weapon.SIDEARM),
        DESERT_HAWK(12, Weapon.DESERT_HAWK),
        // Heavy
        SCATTERGUN(20, Weapon.SCATTERGUN),
        DRAGONS_BREATH(21, Weapon.DRAGONS_BREATH),
        // Rifles
        CARBINE(29, Weapon.CARBINE),
        VANGUARD(30, Weapon.VANGUARD),
        LONGSHOT(31, Weapon.LONGSHOT),
        // Gear
        KEVLAR(38, 650, null, Items::kevlar, "Kevlar Vest", "Iron chest armour"),
        KEVLAR_HELMET(39, 1000, null, Items::helmet, "Kevlar + Helmet", "Iron chest armour and helmet"),
        DEFUSE_KIT(40, 400, CsTeam.CT, Items::defuseKit, "Defuse Kit", "Defuse the bomb twice as fast"),
        // Grenades
        HE(47, 300, null, Items::heGrenade, "HE Grenade", "Explodes on impact. Max 1"),
        FLASH(48, 200, null, Items::flashbang, "Flashbang", "Blinds everyone looking at it. Max 2"),
        SMOKE(49, 300, null, Items::smokeGrenade, "Smoke Grenade", "Blocks vision for 15 seconds. Max 1");

        final int slot;
        final int price;
        final CsTeam team;
        final Weapon weapon;
        final Supplier<ItemStack> item;
        final String name;
        final String description;

        Entry(int slot, Weapon w) {
            this(slot, w.price, null, () -> Items.weapon(w), w.displayName,
                    "Damage " + w.damage + " · " + String.format("%.1f", 20.0 / Math.max(1, w.fireRate)) + " shots/s", w);
        }

        Entry(int slot, int price, CsTeam team, Supplier<ItemStack> item, String name, String description) {
            this(slot, price, team, item, name, description, null);
        }

        Entry(int slot, int price, CsTeam team, Supplier<ItemStack> item, String name, String description, Weapon weapon) {
            this.slot = slot;
            this.price = price;
            this.team = team;
            this.item = item;
            this.name = name;
            this.description = description;
            this.weapon = weapon;
        }

        static Entry bySlot(int slot) {
            for (Entry e : values()) if (e.slot == slot) return e;
            return null;
        }
    }

    private final GameManager gm;

    public Shop(GameManager gm) {
        this.gm = gm;
    }

    public void open(Player p) {
        String reason = gm.buyBlockedReason(p);
        if (reason != null) {
            p.sendMessage(GameManager.prefix() + ChatColor.RED + reason);
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1, 1);
            return;
        }
        ShopHolder holder = new ShopHolder();
        Inventory inv = Bukkit.createInventory(holder, 54, ChatColor.DARK_GRAY + "Buy Menu  " + ChatColor.DARK_GREEN + "$" + String.format("%,d", gm.money(p)));
        holder.inventory = inv;
        render(p, inv);
        p.openInventory(inv);
    }

    private void render(Player p, Inventory inv) {
        CsTeam team = gm.teamOf(p);
        ItemStack filler = Items.icon(Material.BLACK_STAINED_GLASS_PANE, " ", List.of());
        ItemStack teamPane = Items.icon(team == CsTeam.T ? Material.ORANGE_STAINED_GLASS_PANE : Material.LIGHT_BLUE_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < 54; i++) inv.setItem(i, (i < 9 || i % 9 == 8) ? teamPane : filler);

        inv.setItem(4, Items.icon(Material.GOLD_INGOT, ChatColor.GOLD + "" + ChatColor.BOLD + "$" + String.format("%,d", gm.money(p)),
                List.of(ChatColor.GRAY + "Earn money by killing enemies,", ChatColor.GRAY + "winning rounds and planting/defusing.")));
        inv.setItem(9, Items.icon(Material.WOODEN_HOE, ChatColor.YELLOW + "" + ChatColor.BOLD + "Pistols", List.of()));
        inv.setItem(18, Items.icon(Material.STONE_SHOVEL, ChatColor.YELLOW + "" + ChatColor.BOLD + "Heavy", List.of()));
        inv.setItem(27, Items.icon(Material.IRON_HOE, ChatColor.YELLOW + "" + ChatColor.BOLD + "Rifles", List.of()));
        inv.setItem(36, Items.icon(Material.IRON_CHESTPLATE, ChatColor.YELLOW + "" + ChatColor.BOLD + "Gear", List.of()));
        inv.setItem(45, Items.icon(Material.FIRE_CHARGE, ChatColor.YELLOW + "" + ChatColor.BOLD + "Grenades", List.of()));

        for (Entry e : Entry.values()) {
            ItemStack icon = e.item.get();
            var meta = icon.getItemMeta();
            int price = priceFor(p, e);
            boolean owned = owned(p, e);
            boolean wrongTeam = e.team != null && e.team != team;
            boolean affordable = gm.money(p) >= price;
            List<String> lore = new ArrayList<>();
            lore.add(ChatColor.GRAY + e.description);
            lore.add("");
            if (wrongTeam) {
                lore.add(ChatColor.DARK_RED + e.team.displayName + " only");
            } else if (owned) {
                lore.add(ChatColor.GREEN + "✔ Owned");
            } else {
                lore.add((affordable ? ChatColor.GREEN : ChatColor.RED) + "$" + String.format("%,d", price));
                lore.add(affordable ? ChatColor.YELLOW + "Click to buy" : ChatColor.RED + "Not enough money");
            }
            meta.setLore(lore);
            meta.setDisplayName((wrongTeam || (!affordable && !owned) ? ChatColor.DARK_GRAY : ChatColor.WHITE) + e.name);
            icon.setItemMeta(meta);
            inv.setItem(e.slot, icon);
        }
    }

    private int priceFor(Player p, Entry e) {
        if (e == Entry.KEVLAR_HELMET && Items.is(p.getInventory().getChestplate(), Items.KEVLAR)) return 350;
        return e.price;
    }

    private boolean owned(Player p, Entry e) {
        PlayerInventory inv = p.getInventory();
        if (e.weapon != null) {
            int slot = e.weapon.slot == Weapon.Slot.PRIMARY ? Items.SLOT_PRIMARY : Items.SLOT_SECONDARY;
            ItemStack it = inv.getItem(slot);
            return it != null && it.getType() == e.weapon.material;
        }
        return switch (e) {
            case KEVLAR -> Items.is(inv.getChestplate(), Items.KEVLAR);
            case KEVLAR_HELMET -> Items.is(inv.getChestplate(), Items.KEVLAR) && Items.is(inv.getHelmet(), Items.HELMET);
            case DEFUSE_KIT -> Items.is(inv.getItem(Items.SLOT_KIT), Items.DEFUSE_KIT);
            case HE -> Items.is(inv.getItem(Items.SLOT_HE), Items.HE);
            case FLASH -> {
                ItemStack it = inv.getItem(Items.SLOT_FLASH);
                yield Items.is(it, Items.FLASH) && it.getAmount() >= 2;
            }
            case SMOKE -> Items.is(inv.getItem(Items.SLOT_SMOKE), Items.SMOKE);
            default -> false;
        };
    }

    /** Called when a player clicks a slot in the shop GUI. */
    public void click(Player p, Inventory inv, int slot) {
        Entry e = Entry.bySlot(slot);
        if (e == null) return;
        String reason = gm.buyBlockedReason(p);
        if (reason != null) {
            deny(p, reason);
            p.closeInventory();
            return;
        }
        if (e.team != null && e.team != gm.teamOf(p)) {
            deny(p, "Only " + e.team.displayName + " can buy that.");
            return;
        }
        if (owned(p, e)) {
            deny(p, "You already have that.");
            return;
        }
        int price = priceFor(p, e);
        if (gm.money(p) < price) {
            deny(p, "You need $" + String.format("%,d", price) + " for that.");
            return;
        }

        PlayerInventory pi = p.getInventory();
        if (e.weapon != null) {
            int target = e.weapon.slot == Weapon.Slot.PRIMARY ? Items.SLOT_PRIMARY : Items.SLOT_SECONDARY;
            pi.setItem(target, Items.weapon(e.weapon));
            pi.setHeldItemSlot(target);
        } else {
            switch (e) {
                case KEVLAR -> pi.setChestplate(Items.kevlar());
                case KEVLAR_HELMET -> {
                    pi.setChestplate(Items.kevlar());
                    pi.setHelmet(Items.helmet());
                }
                case DEFUSE_KIT -> pi.setItem(Items.SLOT_KIT, Items.defuseKit());
                case HE -> pi.setItem(Items.SLOT_HE, Items.heGrenade());
                case FLASH -> {
                    ItemStack current = pi.getItem(Items.SLOT_FLASH);
                    if (Items.is(current, Items.FLASH)) current.setAmount(current.getAmount() + 1);
                    else pi.setItem(Items.SLOT_FLASH, Items.flashbang());
                }
                case SMOKE -> pi.setItem(Items.SLOT_SMOKE, Items.smokeGrenade());
                default -> {
                }
            }
        }
        gm.addMoney(p, -price, null);
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1, 1.3f);
        p.sendMessage(GameManager.prefix() + "Bought " + ChatColor.WHITE + e.name + ChatColor.GRAY + " for "
                + ChatColor.GREEN + "$" + String.format("%,d", price) + ChatColor.GRAY + ".");
        render(p, inv);
    }

    private void deny(Player p, String msg) {
        p.sendMessage(GameManager.prefix() + ChatColor.RED + msg);
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1, 1);
    }
}
