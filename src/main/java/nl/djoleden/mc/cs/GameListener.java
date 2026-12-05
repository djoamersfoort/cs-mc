package nl.djoleden.mc.cs;

import nl.djoleden.mc.cs.game.CsTeam;
import nl.djoleden.mc.cs.game.GameManager;
import nl.djoleden.mc.cs.game.TeamMenu;
import nl.djoleden.mc.cs.items.Items;
import nl.djoleden.mc.cs.items.Weapon;
import nl.djoleden.mc.cs.map.ArenaMap;
import nl.djoleden.mc.cs.shop.Shop;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.TNTPrimeEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

public final class GameListener implements Listener {

    private final csmc plugin;

    public GameListener(csmc plugin) {
        this.plugin = plugin;
    }

    private GameManager gm() {
        return plugin.game();
    }

    private static boolean inArena(Entity e) {
        return ArenaMap.isArenaWorld(e.getWorld());
    }

    // ------------------------------------------------------------------ interaction

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        GameManager gm = gm();
        boolean right = e.getAction() == Action.RIGHT_CLICK_AIR || e.getAction() == Action.RIGHT_CLICK_BLOCK;
        boolean inGame = gm.isInGame(p);

        if (!inArena(p) && !inGame) return;

        // Defusing: right-click the bomb with anything
        if (right && e.getClickedBlock() != null && gm.isBombBlock(e.getClickedBlock())) {
            e.setCancelled(true);
            gm.tryDefuse(p);
            return;
        }

        ItemStack item = e.getItem();
        String id = Items.idOf(item);

        if (right && item != null) {
            if (Items.LOBBY_READY.equals(id)) {
                e.setCancelled(true);
                gm.toggleReady(p);
                return;
            }
            if (Items.LOBBY_MAP.equals(id)) {
                e.setCancelled(true);
                nl.djoleden.mc.cs.game.MapMenu.open(p, gm);
                return;
            }
            if (Items.LOBBY_TEAM.equals(id)) {
                e.setCancelled(true);
                TeamMenu.open(p, gm);
                return;
            }
            if (Items.LOBBY_LEAVE.equals(id)) {
                e.setCancelled(true);
                gm.leave(p, false);
                return;
            }
            if (Items.BUY_MENU.equals(id)) {
                e.setCancelled(true);
                plugin.shop().open(p);
                return;
            }
            if (Items.C4.equals(id)) {
                e.setCancelled(true);
                gm.tryPlant(p);
                return;
            }
            if (Items.HE.equals(id) || Items.FLASH.equals(id) || Items.SMOKE.equals(id)) {
                e.setCancelled(true);
                if (!inGame || (gm.combatAllowed() && gm.isAlive(p))) plugin.grenades().throwGrenade(p, item, id);
                return;
            }
            Weapon w = Weapon.byMaterial(item.getType());
            if (w != null) {
                e.setCancelled(true);
                if (!inGame || (gm.combatAllowed() && gm.isAlive(p))) plugin.guns().fire(p, item, w);
                return;
            }
        }

        // Don't let players open barrels, doors, pots, ... on the map
        if (inGame && p.getGameMode() != GameMode.CREATIVE && e.getClickedBlock() != null) {
            e.setUseInteractedBlock(Event.Result.DENY);
            if (e.getAction() == Action.PHYSICAL) e.setCancelled(true);
        }
    }

    @EventHandler
    public void onSwapHands(PlayerSwapHandItemsEvent e) {
        if (gm().isInGame(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        InventoryHolder holder = e.getView().getTopInventory().getHolder();
        if (holder instanceof Shop.ShopHolder) {
            e.setCancelled(true);
            if (e.getClickedInventory() == e.getView().getTopInventory()) {
                plugin.shop().click(p, e.getView().getTopInventory(), e.getSlot());
            }
            return;
        }
        if (holder instanceof nl.djoleden.mc.cs.game.MapMenu.Holder) {
            e.setCancelled(true);
            if (e.getClickedInventory() != e.getView().getTopInventory()) return;
            ArenaMap picked = nl.djoleden.mc.cs.game.MapMenu.mapAt(e.getSlot());
            if (picked == null) return;
            p.closeInventory();
            gm().vote(p, picked);
            return;
        }
        if (holder instanceof TeamMenu.Holder) {
            e.setCancelled(true);
            if (e.getClickedInventory() != e.getView().getTopInventory()) return;
            CsTeam pick = switch (e.getSlot()) {
                case TeamMenu.SLOT_T -> CsTeam.T;
                case TeamMenu.SLOT_CT -> CsTeam.CT;
                default -> null;
            };
            if (pick == null && e.getSlot() != TeamMenu.SLOT_AUTO) return;
            p.closeInventory();
            gm().join(p, pick);
            return;
        }
        if (gm().isInGame(p) && p.getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent e) {
        InventoryHolder holder = e.getView().getTopInventory().getHolder();
        if (holder instanceof Shop.ShopHolder || holder instanceof TeamMenu.Holder
                || holder instanceof nl.djoleden.mc.cs.game.MapMenu.Holder) e.setCancelled(true);
        else if (e.getWhoClicked() instanceof Player p && gm().isInGame(p) && p.getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
    }

    // ------------------------------------------------------------------ items

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        Player p = e.getPlayer();
        if (!gm().isInGame(p)) return;
        Item item = e.getItemDrop();
        if (Items.is(item.getItemStack(), Items.C4) && gm().state() == GameManager.State.LIVE && gm().isAlive(p)) {
            gm().trackDroppedBomb(item);
            return;
        }
        e.setCancelled(true);
    }

    @EventHandler
    public void onPickup(EntityPickupItemEvent e) {
        if (!inArena(e.getEntity())) return;
        if (!(e.getEntity() instanceof Player p)) {
            e.setCancelled(true);
            return;
        }
        if (Items.is(e.getItem().getItemStack(), Items.C4)) {
            if (gm().canPickUpBomb(p)) {
                e.setCancelled(true);
                e.getItem().remove();
                p.getInventory().setItem(Items.SLOT_C4, Items.c4());
                gm().onBombPickedUp(p);
            } else {
                e.setCancelled(true);
            }
            return;
        }
        if (gm().isInGame(p)) e.setCancelled(true);
    }

    // ------------------------------------------------------------------ combat

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        if (e.getCause() == EntityDamageEvent.DamageCause.VOID && inArena(p)) {
            e.setCancelled(true);
            p.setFallDistance(0);
            p.teleport(gm().safeLocation(p));
            return;
        }
        if (!gm().isInGame(p)) return;
        if (!gm().combatAllowed() || !gm().isAlive(p)) {
            e.setCancelled(true);
            return;
        }
        if (e instanceof EntityDamageByEntityEvent byEntity) {
            Player attacker = null;
            if (byEntity.getDamager() instanceof Player a) attacker = a;
            else if (byEntity.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player a) attacker = a;
            if (attacker != null && attacker != p && gm().areTeammates(attacker, p)) e.setCancelled(true);
            if (attacker != null && gm().isInGame(attacker) && !gm().isAlive(attacker)) e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent e) {
        Player victim = e.getEntity();
        if (!gm().isInGame(victim)) return;
        e.getDrops().clear();
        e.setDroppedExp(0);
        e.setKeepInventory(false);
        e.setDeathMessage(null);
        gm().handleDeath(victim, victim.getKiller());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        if (!gm().isInGame(p)) return;
        e.setRespawnLocation(gm().respawnLocation(p));
        Bukkit.getScheduler().runTask(plugin, () -> gm().afterRespawn(p));
    }

    @EventHandler
    public void onProjectileHit(ProjectileHitEvent e) {
        String type = plugin.grenades().typeOf(e.getEntity());
        if (type == null) return;
        Location loc = e.getEntity().getLocation();
        Player thrower = e.getEntity().getShooter() instanceof Player p ? p : null;
        e.getEntity().remove();
        plugin.grenades().detonate(type, loc, thrower);
    }

    // ------------------------------------------------------------------ world protection

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        // Safety net: nobody should ever fall out of the map
        if (e.getTo() != null && e.getTo().getY() < ArenaMap.FLOOR_Y - 10 && inArena(p) && p.getGameMode() != GameMode.SPECTATOR) {
            Location safe = gm().safeLocation(p);
            p.setFallDistance(0);
            p.setVelocity(new org.bukkit.util.Vector());
            e.setTo(safe);
            return;
        }
        if (!gm().isFrozen(p)) return;
        Location from = e.getFrom();
        Location to = e.getTo();
        if (to == null) return;
        if (from.getX() != to.getX() || from.getZ() != to.getZ() || to.getY() > from.getY()) {
            Location fixed = from.clone();
            fixed.setYaw(to.getYaw());
            fixed.setPitch(to.getPitch());
            e.setTo(fixed);
        }
    }

    @EventHandler
    public void onFood(FoodLevelChangeEvent e) {
        if (inArena(e.getEntity())) e.setCancelled(true);
    }

    @EventHandler
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if ((inArena(p) || gm().isInGame(p)) && !(p.getGameMode() == GameMode.CREATIVE && !gm().isInGame(p))) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        if ((inArena(p) || gm().isInGame(p)) && !(p.getGameMode() == GameMode.CREATIVE && !gm().isInGame(p))) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onTntPrime(TNTPrimeEvent e) {
        if (ArenaMap.isArenaWorld(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler
    public void onExplode(EntityExplodeEvent e) {
        if (inArena(e.getEntity())) e.blockList().clear();
    }

    @EventHandler
    public void onSpawn(CreatureSpawnEvent e) {
        if (inArena(e.getEntity()) && e.getSpawnReason() != CreatureSpawnEvent.SpawnReason.CUSTOM) e.setCancelled(true);
    }

    // ------------------------------------------------------------------ join / quit

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        gm().leave(e.getPlayer(), true);
        plugin.resourcePack().forget(e.getPlayer());
    }

    // ------------------------------------------------------------------ resource pack

    /** The weapon textures are only active on the CS:MC map. */
    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        if (gm().isInGame(p) && inArena(p)) plugin.resourcePack().applyLater(p, () -> gm().isInGame(p) && inArena(p));
        else plugin.resourcePack().remove(p);
    }

    @EventHandler
    public void onPackStatus(PlayerResourcePackStatusEvent e) {
        if (!nl.djoleden.mc.cs.pack.ResourcePack.PACK_ID.equals(e.getID())) return;
        plugin.resourcePack().status(e.getPlayer(), e.getStatus());
        switch (e.getStatus()) {
            case DECLINED -> e.getPlayer().sendMessage(GameManager.prefix()
                    + "Weapon textures were declined - weapons will look like normal items. Type "
                    + org.bukkit.ChatColor.YELLOW + "/cs pack" + org.bukkit.ChatColor.GRAY + " to get them. (If you never saw a prompt, set "
                    + "Server Resource Packs to Enabled/Prompt in the server list.)");
            case SUCCESSFULLY_LOADED -> e.getPlayer().sendMessage(GameManager.prefix() + "Weapon textures loaded.");
            case FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD -> {
                e.getPlayer().sendMessage(GameManager.prefix()
                        + "The weapon textures could not be downloaded - weapons will look like normal items.");
                plugin.getLogger().warning(e.getPlayer().getName() + " could not load the weapon resource pack ("
                        + e.getStatus() + "). Check resource-pack.host / port in config.yml and that the port is reachable.");
            }
            default -> {
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        // Somebody who logged out on the map (e.g. after a crash) goes back to the main world
        if (inArena(p) && !gm().isInGame(p) && p.getGameMode() != GameMode.CREATIVE) {
            Bukkit.getScheduler().runTask(plugin, () -> p.teleport(Bukkit.getWorlds().get(0).getSpawnLocation()));
        }
    }
}
