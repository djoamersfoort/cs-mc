package nl.djoleden.mc.cs.items;

import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;

/** All guns. Stats of the original four guns are unchanged. */
public enum Weapon {
    //            name              material                slot       price  particle               range dmg  cd  sound                                pitch fire expl reward
    SIDEARM("Sidearm", Material.WOODEN_HOE, Slot.SECONDARY, 200, Particle.CRIT, 60, 5, 8, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1.6F, 0, 0, 300),
    DESERT_HAWK("Desert Hawk", Material.STONE_HOE, Slot.SECONDARY, 700, Particle.CRIT, 90, 10, 16, Sound.ENTITY_GENERIC_EXPLODE, 2F, 0, 0, 300),
    SCATTERGUN("Scattergun", Material.STONE_SHOVEL, Slot.PRIMARY, 1200, Particle.LARGE_SMOKE, 80, 18, 40, Sound.ENTITY_ALLAY_HURT, 0.75F, 0, 0, 900),
    DRAGONS_BREATH("Dragon's Breath", Material.GOLDEN_HOE, Slot.PRIMARY, 1800, Particle.FLAME, 150, 2, 2, Sound.ENTITY_ARROW_HIT_PLAYER, 2F, 80, 0, 600),
    CARBINE("Carbine", Material.IRON_HOE, Slot.PRIMARY, 2700, Particle.END_ROD, 100, 12, 12, Sound.ENTITY_PLAYER_HURT, 0.5F, 0, 0, 300),
    VANGUARD("Vanguard AR", Material.DIAMOND_HOE, Slot.PRIMARY, 3100, Particle.END_ROD, 200, 14, 5, Sound.ENTITY_PLAYER_HURT, 0.5F, 0, 0, 300),
    LONGSHOT("Longshot", Material.NETHERITE_HOE, Slot.PRIMARY, 4750, Particle.ELECTRIC_SPARK, 250, 30, 35, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 2F, 0, 0, 100);

    public enum Slot {PRIMARY, SECONDARY}

    public final String displayName;
    public final Material material;
    public final Slot slot;
    public final int price;
    public final Particle particle;
    public final int range;
    public final int damage;
    public final int fireRate;
    public final Sound sound;
    public final float pitch;
    public final int fireTicks;
    public final float explosionSize;
    public final int killReward;

    Weapon(String displayName, Material material, Slot slot, int price, Particle particle, int range, int damage,
           int fireRate, Sound sound, float pitch, int fireTicks, float explosionSize, int killReward) {
        this.displayName = displayName;
        this.material = material;
        this.slot = slot;
        this.price = price;
        this.particle = particle;
        this.range = range;
        this.damage = damage;
        this.fireRate = fireRate;
        this.sound = sound;
        this.pitch = pitch;
        this.fireTicks = fireTicks;
        this.explosionSize = explosionSize;
        this.killReward = killReward;
    }

    public static Weapon byMaterial(Material m) {
        for (Weapon w : values()) {
            if (w.material == m) return w;
        }
        return null;
    }
}
