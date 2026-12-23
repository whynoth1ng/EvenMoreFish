package com.oheers.fish.economy;

import com.oheers.fish.api.economy.EconomyType;
import net.kyori.adventure.text.Component;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.UUID;
import java.util.logging.Level;

/** Optional WhyLandLobby bridge. No shared plugin classes or Vault are needed. */
public final class LobbyCoins implements EconomyType {
    private final Plugin lobby;
    private final Method ready, deposit, withdraw, balance, format;

    public LobbyCoins(Plugin lobby) throws NoSuchMethodException {
        this.lobby = lobby;
        var api = lobby.getClass();
        ready = api.getMethod("coinsReady");
        deposit = api.getMethod("depositCoins", UUID.class, double.class);
        withdraw = api.getMethod("withdrawCoins", UUID.class, double.class);
        balance = api.getMethod("getCoins", UUID.class);
        format = api.getMethod("formatCoins", double.class);
    }

    private Object call(Method method, Object... args) {
        try {
            return method.invoke(lobby, args);
        } catch (ReflectiveOperationException | RuntimeException e) {
            lobby.getLogger().log(Level.SEVERE, "EMF coin operation failed: " + method.getName(), e);
            return null;
        }
    }

    @Override public String getIdentifier() { return "WhyLandLobby"; }
    @Override public void load() {}
    @Override public boolean isExclusive() { return true; }
    @Override public boolean isAvailable() { return lobby.isEnabled() && Boolean.TRUE.equals(call(ready)); }
    @Override public double getMultiplier() { return 1.0; }
    @Override public double prepareValue(double value, boolean applyMultiplier) { return value; }

    @Override public boolean deposit(OfflinePlayer player, double amount, boolean applyMultiplier) {
        return isAvailable() && Boolean.TRUE.equals(call(deposit, player.getUniqueId(), amount));
    }

    @Override public boolean withdraw(OfflinePlayer player, double amount, boolean applyMultiplier) {
        return isAvailable() && Boolean.TRUE.equals(call(withdraw, player.getUniqueId(), amount));
    }

    @Override public double get(OfflinePlayer player) {
        return isAvailable() && call(balance, player.getUniqueId()) instanceof Double value ? value : 0;
    }

    @Override public boolean has(OfflinePlayer player, double amount) {
        return isAvailable() && amount >= 0 && get(player) >= amount;
    }

    @Override public Component formatWorth(double value, boolean applyMultiplier) {
        return isAvailable() && call(format, value) instanceof String text ? Component.text(text) : null;
    }
}
