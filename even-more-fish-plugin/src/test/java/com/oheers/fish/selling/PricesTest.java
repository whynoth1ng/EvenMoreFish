package com.oheers.fish.selling;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.File;
import static org.junit.jupiter.api.Assertions.*;

class PricesTest {
    @Test void actualPrices() throws Exception {
        var config = new YamlConfiguration();
        config.load(new File("src/main/resources/prices.yml"));
        var prices = Prices.parse(config);
        assertEquals(7, prices.size());
        var range = prices.get("legendary");
        assertEquals(100, range.price(50, 50, 60));
        assertEquals(175, range.price(55, 50, 60));
        assertEquals(250, range.price(60, 50, 60));
        assertEquals(175, range.price(2400, 800, 4000));
        assertEquals(0.5, prices.get("Junk").price(-1, -1, -1));
        assertEquals(3.55, prices.get("Common").price(16, 1, 30));
        assertEquals(8, prices.get("Rare").price(10, 20, 150));
        assertEquals(15, prices.get("Rare").price(200, 20, 150));
        assertEquals(25, prices.get("Epic").price(15, 15, 15));
        assertNull(prices.get("Other"));
        config.set("rarities.Common.max", 1);
        assertThrows(IllegalArgumentException.class, () -> Prices.parse(config));
    }
}
