package com.oheers.fish.tops;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.oheers.fish.EvenMoreFish;
import com.oheers.fish.database.DatabaseUtil;
import com.oheers.fish.database.data.FishRarityKey;
import com.oheers.fish.fishing.items.FishManager;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.scheduler.BukkitTask;
import uk.firedev.daisylib.command.CommandUtils;

import java.io.File;
import java.io.IOException;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

@SuppressWarnings("UnstableApiUsage")
public final class TopBoards implements Listener {
    private final EvenMoreFish plugin;
    private final Map<FishingTop, TextDisplay> displays = new EnumMap<>(FishingTop.class);
    private final Map<FishingTop, Component> lines = new EnumMap<>(FishingTop.class);
    private final Map<UUID, String> names = new HashMap<>();
    private final YamlConfiguration positions = new YamlConfiguration();
    private BukkitTask timer;
    private boolean loading;

    public TopBoards(EvenMoreFish plugin) {
        this.plugin = plugin;
    }

    private File file() {
        return new File(plugin.getDataFolder(), "tops.yml");
    }

    public void start() {
        if (plugin.isRunningOnFolia()) return;
        if (file().isFile()) {
            try {
                positions.load(file());
            } catch (Exception e) {
                plugin.getLogger().log(Level.SEVERE, "Cannot read tops.yml. Boards disabled to protect saved positions.", e);
                return;
            }
        }
        Bukkit.getPluginManager().registerEvents(this, plugin);
        timer = Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, 20L, 600L);
    }

    public void stop() {
        if (timer != null) timer.cancel();
        timer = null;
        displays.values().forEach(TextDisplay::remove);
        displays.clear();
        lines.clear();
        names.clear();
    }

    public LiteralArgumentBuilder<CommandSourceStack> command() {
        var root = Commands.literal("top").executes(ctx -> {
            var sender = ctx.getSource().getSender();
            sender.sendMessage("/emf admin top set|remove <caught|record|money> · /emf admin top refresh");
            for (var top : FishingTop.values()) {
                var point = positions.getConfigurationSection(top.key());
                sender.sendMessage(top.key() + " — " + (point == null ? "не установлен" :
                    point.getString("world") + " " + point.getInt("x") + " " + point.getInt("y") + " " + point.getInt("z")));
            }
            return 1;
        });
        var set = Commands.literal("set");
        var remove = Commands.literal("remove");
        for (var top : FishingTop.values()) {
            set.then(Commands.literal(top.key()).executes(ctx -> {
                var player = CommandUtils.requirePlayer(ctx);
                return change(player, top, player.getLocation().add(0, 1.8, 0));
            }));
            remove.then(Commands.literal(top.key()).executes(ctx -> change(ctx.getSource().getSender(), top, null)));
        }
        return root.then(set).then(remove).then(Commands.literal("refresh").executes(ctx -> {
            if (!available(ctx.getSource().getSender())) return 0;
            refresh();
            ctx.getSource().getSender().sendMessage("Запрошено обновление рейтингов.");
            return 1;
        }));
    }

    private boolean available(CommandSender sender) {
        if (timer == null) {
            sender.sendMessage("Голограммы недоступны. Проверьте платформу и журнал загрузки tops.yml.");
            return false;
        }
        if (!DatabaseUtil.isDatabaseOnline()) {
            sender.sendMessage("Нужна база EMF. Проверьте database.enabled и перезапустите сервер.");
            return false;
        }
        return true;
    }

    private int change(CommandSender sender, FishingTop top, Location point) {
        if (timer == null || point != null) {
            if (!available(sender)) return 0;
        }
        String key = top.key();
        Object old = positions.get(key);
        if (point == null) {
            positions.set(key, null);
        } else {
            var section = positions.createSection(key);
            section.set("world", point.getWorld().getName());
            section.set("x", point.getX());
            section.set("y", point.getY());
            section.set("z", point.getZ());
        }
        try {
            positions.save(file());
        } catch (IOException e) {
            positions.set(key, old);
            plugin.getLogger().log(Level.SEVERE, "Cannot save tops.yml", e);
            sender.sendMessage("Не удалось сохранить позицию.");
            return 0;
        }
        var previous = displays.remove(top);
        if (previous != null) previous.remove();
        if (point != null) {
            show(top);
            refresh();
        }
        sender.sendMessage(top.title + (point == null ? " — голограмма удалена." : " — позиция сохранена."));
        return 1;
    }

    public void refresh() {
        if (timer == null || loading || positions.getKeys(false).isEmpty() || !DatabaseUtil.isDatabaseOnline()) return;
        var active = java.util.Arrays.stream(FishingTop.values()).filter(t -> positions.isSet(t.key())).toList();
        var data = plugin.getPluginDataManager();
        loading = true;
        data.getDatabaseWorker().query(() -> {
            var rows = new EnumMap<FishingTop, List<FishingTop.Row>>(FishingTop.class);
            for (var top : active) rows.put(top, data.getDatabase().loadTop(top));
            return rows;
        }).whenComplete((rows, error) -> {
            if (!plugin.isEnabled()) return;
            Bukkit.getScheduler().runTask(plugin, () -> {
                loading = false;
                if (error != null) {
                    plugin.getLogger().log(Level.WARNING, "Cannot refresh fishing tops", error);
                    return;
                }
                rows.forEach((top, entries) -> {
                    lines.put(top, render(top, entries));
                    show(top);
                });
                if (java.util.Arrays.stream(FishingTop.values()).anyMatch(t -> positions.isSet(t.key()) && !active.contains(t))) refresh();
            });
        });
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        for (var top : lines.keySet()) {
            var section = positions.getConfigurationSection(top.key());
            if (section != null && event.getWorld().getName().equals(section.getString("world"))
                    && event.getChunk().getX() == (Location.locToBlock(section.getDouble("x")) >> 4)
                    && event.getChunk().getZ() == (Location.locToBlock(section.getDouble("z")) >> 4)) {
                Bukkit.getScheduler().runTask(plugin, () -> show(top));
            }
        }
    }

    // Non-persistent displays vanish on chunk unload. Never load a chunk to show a board.
    private void show(FishingTop top) {
        var section = positions.getConfigurationSection(top.key());
        if (section == null) return;
        var world = Bukkit.getWorld(section.getString("world", ""));
        if (world == null) return;
        var point = new Location(world, section.getDouble("x"), section.getDouble("y"), section.getDouble("z"));
        if (!world.isChunkLoaded(point.getBlockX() >> 4, point.getBlockZ() >> 4)) return;
        var display = displays.get(top);
        if (display == null || !display.isValid()) {
            display = world.spawn(point, TextDisplay.class, entity -> {
                entity.setPersistent(false);
                entity.setGravity(false);
                entity.setInvulnerable(true);
                entity.setBillboard(Display.Billboard.VERTICAL);
                entity.setBrightness(new Display.Brightness(15, 15));
                entity.setAlignment(TextDisplay.TextAlignment.CENTER);
                entity.setLineWidth(480);
                entity.setShadowed(true);
            });
            displays.put(top, display);
        }
        display.text(lines.getOrDefault(top, Component.text(top.title + "\nЗагрузка…")));
    }

    private Component render(FishingTop top, List<FishingTop.Row> rows) {
        var text = Component.text();
        for (int i = 0; i < top.title.length(); i++) {
            var shade = TextColor.lerp((float) i / (top.title.length() - 1), TextColor.color(0xD3C7E1), TextColor.color(0x9F84BE));
            text.append(Component.text(top.title.substring(i, i + 1), shade, TextDecoration.BOLD));
        }
        if (rows.isEmpty()) text.append(Component.text("\nПока нет результатов", TextColor.color(0xB6A2CE)));
        int rank = 0;
        for (var row : rows) {
            var color = TextColor.color(switch (++rank) {
                case 1 -> 0xFFE5A0;
                case 2 -> 0xDCE2ED;
                case 3 -> 0xE2A679;
                default -> 0xB6A2CE;
            });
            var online = Bukkit.getPlayer(row.player());
            if (online != null) names.put(row.player(), online.getName());
            String name = names.computeIfAbsent(row.player(), id -> Bukkit.getOfflinePlayer(id).getName());
            if (name == null) name = "#" + row.player().toString().substring(0, 8);
            text.append(Component.text("\n" + rank + ". " + name, color));
            if (top == FishingTop.RECORD) {
                var key = FishRarityKey.from(row.fish());
                var fish = FishManager.getInstance().getFish(key.fishRarity(), key.fishName());
                if (fish != null) text.append(Component.text(" · ")).append(fish.getDisplayName());
                else if (!key.fishName().isBlank()) text.append(Component.text(" · " + key.fishName()));
            }
            text.append(Component.text(" — " + top.format(row.score()), TextColor.color(0xE9DFF4)));
        }
        return text.build();
    }
}
