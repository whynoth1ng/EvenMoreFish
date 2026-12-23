package com.oheers.fish.economy;

import com.oheers.fish.api.economy.Economy;
import com.oheers.fish.api.economy.EconomyType;
import net.kyori.adventure.text.Component;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LobbyCoinsTest {
    public interface Lobby extends Plugin {
        boolean coinsReady();
        boolean depositCoins(UUID player, double amount);
        boolean withdrawCoins(UUID player, double amount);
        double getCoins(UUID player);
        String formatCoins(double amount);
    }

    @Test void onlyCreditsLobbyEvenAfterReloadOrFailure() throws Exception {
        var player = mock(OfflinePlayer.class);
        var id = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(id);
        var plugin = mock(Lobby.class);
        when(plugin.isEnabled()).thenReturn(true);
        when(plugin.coinsReady()).thenReturn(true);
        when(plugin.depositCoins(id, 5.25)).thenReturn(true, false);
        when(plugin.formatCoins(5.25)).thenReturn("5,25 монет");
        when(plugin.getCoins(id)).thenReturn(5.25);
        when(plugin.withdrawCoins(id, 5.25)).thenReturn(true);
        var coins = new LobbyCoins(plugin);
        var other = mock(EconomyType.class);
        when(other.isAvailable()).thenReturn(true);
        var economy = Economy.economy(List.of(other, coins));
        assertEquals(List.of(coins), economy.getEconomyTypes());
        assertEquals(Economy.DepositResult.SUCCESS, economy.depositForSale(player, 5.25, true));
        assertEquals(Component.text("5,25 монет"), coins.formatWorth(5.25, true));
        assertTrue(economy.has(player, 5.25));
        assertTrue(coins.withdraw(player, 5.25, true));
        economy.setEconomyTypes(List.of(coins, other));
        assertEquals(Economy.DepositResult.FAILED, economy.depositForSale(player, 5.25, true));
        when(plugin.coinsReady()).thenReturn(false);
        assertFalse(economy.isEnabled());
        assertFalse(economy.has(player, 1));
        assertEquals(Economy.DepositResult.FAILED, economy.depositForSale(player, 5.25, true));
        verify(plugin, times(2)).depositCoins(id, 5.25);
        verify(other, never()).deposit(any(), anyDouble(), anyBoolean());
    }
}
