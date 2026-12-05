package nl.djoleden.mc.cs.game;

import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.Material;

public enum CsTeam {
    T("Terrorists", "T", ChatColor.GOLD, Color.fromRGB(0xB0472B), Material.RED_CONCRETE),
    CT("Counter-Terrorists", "CT", ChatColor.AQUA, Color.fromRGB(0x2B5DB0), Material.BLUE_CONCRETE);

    public final String displayName;
    public final String shortName;
    public final ChatColor color;
    public final Color armorColor;
    public final Material icon;

    CsTeam(String displayName, String shortName, ChatColor color, Color armorColor, Material icon) {
        this.displayName = displayName;
        this.shortName = shortName;
        this.color = color;
        this.armorColor = armorColor;
        this.icon = icon;
    }

    public String colored() {
        return color + displayName;
    }

    public CsTeam opposite() {
        return this == T ? CT : T;
    }

    public static CsTeam parse(String s) {
        if (s == null) return null;
        return switch (s.toLowerCase()) {
            case "t", "terrorist", "terrorists", "tt" -> T;
            case "ct", "counter", "counterterrorist", "counter-terrorists", "counterterrorists" -> CT;
            default -> null;
        };
    }
}
