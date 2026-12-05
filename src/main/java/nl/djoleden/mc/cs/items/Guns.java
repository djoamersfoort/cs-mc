package nl.djoleden.mc.cs.items;

import nl.djoleden.mc.cs.game.GameManager;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

/** Hitscan gunfire. */
public final class Guns {

    private final GameManager gm;

    public Guns(GameManager gm) {
        this.gm = gm;
    }

    public void fire(Player p, ItemStack gun, Weapon w) {
        if (p.hasCooldown(gun)) return;
        p.setCooldown(gun, w.fireRate);

        World world = p.getWorld();
        world.playSound(p.getLocation(), w.sound, SoundCategory.PLAYERS, 1, w.pitch);
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        if (w == Weapon.LONGSHOT && !gm.isScoped(p)) {
            // No-scoping is a gamble: big random spread unless you hold SHIFT to aim
            java.util.concurrent.ThreadLocalRandom rnd = java.util.concurrent.ThreadLocalRandom.current();
            dir.add(new Vector(rnd.nextGaussian(), rnd.nextGaussian(), rnd.nextGaussian()).multiply(0.06)).normalize();
        }
        double step = 0.5;

        for (double d = 1; d < w.range; d += step) {
            Location l = eye.clone().add(dir.clone().multiply(d));
            Block b = l.getBlock();
            if (b.getType().toString().contains("GLASS") && !nl.djoleden.mc.cs.map.ArenaMap.isArenaWorld(world)) {
                b.setType(Material.AIR);
                world.playSound(l, Sound.BLOCK_GLASS_BREAK, SoundCategory.BLOCKS, 1, 1.5F);
            }
            if (!b.isPassable() && b.getBoundingBox().contains(l.toVector())) {
                world.spawnParticle(Particle.SMOKE, l, 3, 0.05, 0.05, 0.05, 0.01);
                if (w.explosionSize > 0) world.createExplosion(l, w.explosionSize, false, false, p);
                return;
            }

            if (((int) (d * 2)) % 2 == 0) {
                world.spawnParticle(w.particle, l, 2, 0, 0, 0, 0, null, true);
            }
            for (Entity e : world.getNearbyEntities(l, 1, 1.2, 1)) {
                if (!(e instanceof LivingEntity target) || e.equals(p) || target.isDead()) continue;
                if (!target.getBoundingBox().expand(0.1).contains(l.toVector())) continue;
                if (target instanceof Player tp) {
                    if (tp.getGameMode() == GameMode.SPECTATOR) continue;
                    if (gm.areTeammates(p, tp)) continue; // bullets pass through teammates
                }
                boolean headshot = target instanceof Player && l.getY() > target.getEyeLocation().getY() - 0.25;
                double damage = w.damage * (headshot ? 2 : 1);
                if (w.fireTicks > 0) target.setFireTicks(w.fireTicks);
                target.setNoDamageTicks(0);
                target.damage(damage, p);
                if (headshot) {
                    p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, SoundCategory.PLAYERS, 0.8f, 2f);
                    world.spawnParticle(Particle.CRIT, l, 8, 0.1, 0.1, 0.1, 0.2);
                }
                return;
            }
        }
    }
}
