package com.oheers.fish.tops;

import org.jdbi.v3.core.Jdbi;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class FishingTopTest {
    @Test
    void ranksIndependentMetricsAndKeepsRecordFish(@TempDir Path temp) {
        var db = Jdbi.create("jdbc:sqlite:" + temp.resolve("tops.db"));
        db.useHandle(h -> {
            h.execute("CREATE TABLE custom_users(uuid TEXT, largest_fish TEXT, num_fish_caught INTEGER, largest_length REAL, money_earned REAL)");
            for (int i = 1; i <= 12; i++) {
                h.execute("INSERT INTO custom_users VALUES (?, ?, ?, ?, ?)",
                    new UUID(0, i).toString(), "Cod.Common", i, 13 - i, i == 5 ? 105.75 : 0);
            }
            h.execute("INSERT INTO custom_users VALUES (?, ?, ?, ?, ?)", new UUID(0, 0).toString(), ".", 0, -1, 0);
        });
        var catches = FishingTop.CAUGHT.load(db, "custom_users");
        assertEquals(10, catches.size());
        assertEquals(new UUID(0, 12), catches.getFirst().player());
        var record = FishingTop.RECORD.load(db, "custom_users").getFirst();
        assertEquals(new UUID(0, 1), record.player());
        assertEquals("Cod.Common", record.fish());
        var money = FishingTop.MONEY.load(db, "custom_users");
        assertEquals(1, money.size());
        assertEquals(105.75, money.getFirst().score());
        assertEquals(new UUID(0, 5), money.getFirst().player());
        db.useHandle(h -> h.execute("UPDATE custom_users SET money_earned = 1"));
        assertEquals(new UUID(0, 0), FishingTop.MONEY.load(db, "custom_users").getFirst().player());
        db.useHandle(h -> h.execute("DELETE FROM custom_users"));
        for (var top : FishingTop.values()) assertTrue(top.load(db, "custom_users").isEmpty());
    }
}
