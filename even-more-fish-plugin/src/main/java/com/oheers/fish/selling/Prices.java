package com.oheers.fish.selling;

import com.oheers.fish.EvenMoreFish;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import java.util.TreeMap;
import java.util.logging.Level;

public final class Prices {
    private static volatile Map<String, Range> prices = Map.of();

    private Prices() {}

    public record Range(double min, double max) {
        public Range {
            if (!Double.isFinite(min) || !Double.isFinite(max) || min <= 0 || max < min) {
                throw new IllegalArgumentException("Expected 0 < min <= max");
            }
        }

        public double price(double length, double low, double high) {
            double ratio = low < 0 || high <= low ? 0 : (length - low) / (high - low);
            double quality = Double.isFinite(ratio) ? Math.clamp(ratio, 0, 1) : 0;
            return BigDecimal.valueOf(min + (max - min) * quality).setScale(2, RoundingMode.HALF_UP).doubleValue();
        }
    }

    public static Range find(String rarity) {
        return prices.get(rarity);
    }

    static Map<String, Range> parse(YamlConfiguration yaml) {
        var section = yaml.getConfigurationSection("rarities");
        if (section == null || section.getKeys(false).isEmpty()) throw new IllegalArgumentException("Missing rarities");
        var result = new TreeMap<String, Range>(String.CASE_INSENSITIVE_ORDER);
        for (String id : section.getKeys(false)) {
            var range = new Range(section.getDouble(id + ".min", Double.NaN), section.getDouble(id + ".max", Double.NaN));
            if (result.put(id, range) != null) throw new IllegalArgumentException("Duplicate rarity: " + id);
        }
        return result;
    }

    public static boolean reload(EvenMoreFish plugin) {
        try {
            var file = new File(plugin.getDataFolder(), "prices.yml");
            if (!file.exists()) plugin.saveResource("prices.yml", false);
            var yaml = new YamlConfiguration();
            yaml.load(file);
            prices = parse(yaml);
            return true;
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Invalid prices.yml. Keeping previous prices.", e);
            return false;
        }
    }
}
