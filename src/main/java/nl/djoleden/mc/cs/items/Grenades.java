package nl.djoleden.mc.cs.items;

import nl.djoleden.mc.cs.game.GameManager;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;

/** HE grenades, flashbangs and smokes. */
public final class Grenades {

    private final Plugin plugin;
    private final GameManager gm;
    private final NamespacedKey key;
    private final List<BukkitTask> smokes = new ArrayList<>();

    public Grenades(Plugin plugin, GameManager gm) {
        this.plugin = plugin;
        this.gm = gm;
        this.key = new NamespacedKey(plugin, "grenade");
    }

    public void throwGrenade(Player p, ItemStack hand, String type) {
        if (p.hasCooldown(hand)) return;
        p.setCooldown(hand, 10);
        Snowball ball = p.launchProjectile(Snowball.class, p.getEyeLocation().getDirection().multiply(1.25));
        ItemStack display = hand.clone();
        display.setAmount(1);
        ball.setItem(display);
        ball.getPersistentDataContainer().set(key, PersistentDataType.STRING, type);
        hand.setAmount(hand.getAmount() - 1);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_SNOWBALL_THROW, 1, 0.6f);
    }

    /** Returns the grenade type of a projectile or null. */
    public String typeOf(org.bukkit.entity.Projectile proj) {
        return proj.getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }

    public void detonate(String type, Location loc, Player thrower) {
        switch (type) {
            case Items.HE -> explodeHe(loc, thrower);
            case Items.FLASH -> flash(loc);
            case Items.SMOKE -> smoke(loc);
            default -> {
            }
        }
    }

    private void explodeHe(Location loc, Player thrower) {
        World w = loc.getWorld();
        w.spawnParticle(Particle.EXPLOSION, loc, 4, 0.8, 0.5, 0.8, 0, null, true);
        w.spawnParticle(Particle.FLAME, loc, 40, 1, 0.5, 1, 0.08);
        w.playSound(loc, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 2f, 1.1f);
        double radius = 6;
        for (Player p : w.getPlayers()) {
            if (p.getGameMode() == GameMode.SPECTATOR || p.isDead()) continue;
            if (thrower != null && p != thrower && gm.areTeammates(p, thrower)) continue;
            double d = p.getLocation().add(0, 1, 0).distance(loc);
            if (d > radius) continue;
            p.setNoDamageTicks(0);
            double dmg = 20 * (1 - d / radius);
            if (thrower != null) p.damage(dmg, thrower);
            else p.damage(dmg);
        }
    }

    private void flash(Location loc) {
        World w = loc.getWorld();
        w.spawnParticle(Particle.END_ROD, loc, 80, 0.3, 0.3, 0.3, 0.4, null, true);
        w.playSound(loc, Sound.ENTITY_FIREWORK_ROCKET_BLAST, SoundCategory.PLAYERS, 2f, 1.8f);
        for (Player p : w.getPlayers()) {
            if (p.getGameMode() == GameMode.SPECTATOR) continue;
            Location eye = p.getEyeLocation();
            Vector toFlash = loc.toVector().subtract(eye.toVector());
            double dist = toFlash.length();
            if (dist > 20 || dist < 0.01) continue;
            RayTraceResult hit = w.rayTraceBlocks(eye, toFlash.clone().normalize(), dist, FluidCollisionMode.NEVER, true);
            if (hit != null) continue; // a wall is in the way
            double angle = eye.getDirection().angle(toFlash);
            int ticks = (int) ((angle < Math.toRadians(70) ? 70 : 25) * (1 - dist / 25));
            if (ticks <= 0) continue;
            p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, ticks, 0, false, false, false));
            p.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, ticks, 0, false, false, false));
            p.playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, SoundCategory.PLAYERS, 1, 2f);
        }
    }

    private void smoke(Location loc) {
        World w = loc.getWorld();
        Location center = loc.clone().add(0, 1.2, 0);
        w.playSound(loc, Sound.BLOCK_FIRE_EXTINGUISH, SoundCategory.PLAYERS, 1.5f, 0.6f);
        BukkitTask task = new BukkitRunnable() {
            int ticks = 0;

            @Override
            public void run() {
                if (ticks++ > 15 * 4) {
                    cancel();
                    return;
                }
                double grow = Math.min(1, ticks / 6.0);
                w.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, center, 45, 2.0 * grow, 1.1 * grow, 2.0 * grow, 0.003, null, true);
                w.spawnParticle(Particle.CLOUD, center, 15, 2.2 * grow, 1.0 * grow, 2.2 * grow, 0.0, null, true);
                for (Player p : w.getPlayers()) {
                    if (p.getGameMode() == GameMode.SPECTATOR) continue;
                    if (p.getEyeLocation().distanceSquared(center) < 16 * grow) {
                        p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 30, 0, false, false, false));
                    }
                }
            }
        }.runTaskTimer(plugin, 0, 5);
        smokes.add(task);
    }

    public void clearAll() {
        smokes.forEach(BukkitTask::cancel);
        smokes.clear();
    }
}
