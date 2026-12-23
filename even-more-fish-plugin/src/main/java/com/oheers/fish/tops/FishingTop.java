package com.oheers.fish.tops;

import org.jdbi.v3.core.Jdbi;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

public enum FishingTop {
    CAUGHT("num_fish_caught", "Лучшие рыбаки", "рыб"),
    RECORD("largest_length", "Рекордные уловы", "см"),
    MONEY("money_earned", "Заработок на рыбалке", "монет");

    public record Row(UUID player, double score, String fish) {}

    private final String column;
    final String title;
    private final String unit;

    FishingTop(String column, String title, String unit) {
        this.column = column;
        this.title = title;
        this.unit = unit;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public List<Row> load(Jdbi db, String usersTable) {
        // Only the configured EMF table and fixed enum columns enter the query.
        String sql = "SELECT uuid, " + column + " AS score, largest_fish FROM " + usersTable
            + " WHERE " + column + " > 0 ORDER BY " + column + " DESC, uuid ASC LIMIT 10";
        return db.withHandle(handle -> handle.createQuery(sql)
            .map((rs, ctx) -> new Row(UUID.fromString(rs.getString("uuid")),
                rs.getDouble("score"), rs.getString("largest_fish"))).list());
    }

    String format(double value) {
        var formatter = java.text.NumberFormat.getNumberInstance(Locale.forLanguageTag("ru-RU"));
        formatter.setMaximumFractionDigits(this == MONEY ? 2 : this == RECORD ? 1 : 0);
        return formatter.format(value) + " " + unit;
    }
}
