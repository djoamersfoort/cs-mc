package nl.djoleden.mc.cs.game;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** What a player looked like before joining, so we can put them back afterwards. */
record SavedState(ItemStack[] contents, Location location, GameMode gameMode, double health, int food,
                  float saturation, int level, float exp) {

    static SavedState of(Player p, Location fallback) {
        ItemStack[] contents = p.getInventory().getContents();
        ItemStack[] copy = new ItemStack[contents.length];
        for (int i = 0; i < contents.length; i++) {
            copy[i] = contents[i] == null ? null : contents[i].clone();
        }
        Location loc = p.getLocation();
        if (nl.djoleden.mc.cs.map.ArenaMap.isArenaWorld(p.getWorld())) loc = fallback;
        return new SavedState(copy, loc, p.getGameMode(), p.getHealth(), p.getFoodLevel(),
                p.getSaturation(), p.getLevel(), p.getExp());
    }

    void restore(Player p) {
        p.getInventory().clear();
        p.getInventory().setContents(contents);
        p.setGameMode(gameMode);
        var max = p.getAttribute(Attribute.MAX_HEALTH);
        p.setHealth(Math.min(health <= 0 ? 20 : health, max == null ? 20 : max.getValue()));
        p.setFoodLevel(food);
        p.setSaturation(saturation);
        p.setLevel(level);
        p.setExp(exp);
        p.setFireTicks(0);
        p.getActivePotionEffects().forEach(e -> p.removePotionEffect(e.getType()));
        if (location.getWorld() != null) p.teleport(location);
    }
}
