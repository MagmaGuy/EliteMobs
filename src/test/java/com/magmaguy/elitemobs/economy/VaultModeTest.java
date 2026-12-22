package com.magmaguy.elitemobs.economy;

import com.magmaguy.elitemobs.commands.CurrencyCommandsHandler;
import com.magmaguy.elitemobs.config.CommandMessagesConfig;
import com.magmaguy.elitemobs.config.EconomySettingsConfig;
import com.magmaguy.elitemobs.playerdata.database.PlayerData;
import com.magmaguy.magmacore.util.Logger;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.plugin.ServicePriority;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Vault mode is on only while an economy plugin can hold the balances, and commands report what really happened. */
class VaultModeTest {
    private ServerMock server;
    private PlayerMock player;
    private MockedStatic<EconomySettingsConfig> settings;
    private MockedStatic<CommandMessagesConfig> messages;
    private MockedStatic<PlayerData> playerData;
    private MockedStatic<Logger> logger;

    @BeforeEach void open() {
        server = MockBukkit.mock();
        MockBukkit.createMockPlugin("Vault");
        player = server.addPlayer("Rich");
        settings = mockStatic(EconomySettingsConfig.class);
        settings.when(EconomySettingsConfig::isUseVault).thenReturn(true);
        settings.when(EconomySettingsConfig::getCurrencyName).thenReturn("coins");
        messages = mockStatic(CommandMessagesConfig.class, answer -> answer.getMethod().getReturnType() == String.class
                ? answer.getMethod().getName() : null);
        playerData = mockStatic(PlayerData.class);
        playerData.when(() -> PlayerData.isDataLoaded(player.getUniqueId())).thenReturn(true);
        logger = mockStatic(Logger.class);
    }

    @AfterEach void close() {
        VaultCompatibility.VAULT_ENABLED = false;
        logger.close();
        playerData.close();
        messages.close();
        settings.close();
        MockBukkit.unmock();
    }

    private Economy provider() {
        var economy = mock(Economy.class);
        server.getServicesManager().register(Economy.class, economy, MockBukkit.createMockPlugin("Bank"), ServicePriority.Normal);
        return economy;
    }

    @Test void withoutAnEconomyPluginCoinsGoToTheBuiltInWallet() {
        VaultCompatibility.vaultSetup();
        assertFalse(VaultCompatibility.VAULT_ENABLED);

        EconomyHandler.addCurrency(player.getUniqueId(), 25);

        playerData.verify(() -> PlayerData.setCurrencyAndGamblingDebt(player.getUniqueId(), 25, 0));
        logger.verify(() -> Logger.warn(contains("no economy plugin")));
    }

    @Test void turningTheSettingOffAppliesOnReload() {
        provider();
        VaultCompatibility.vaultSetup();
        assertTrue(VaultCompatibility.VAULT_ENABLED);

        settings.when(EconomySettingsConfig::isUseVault).thenReturn(false);
        VaultCompatibility.vaultSetup();
        assertFalse(VaultCompatibility.VAULT_ENABLED);
        assertNull(VaultCompatibility.getEconomy());
    }

    @Test void settingABalanceOfAnotherPluginIsNotReportedAsDone() {
        var economy = provider();
        VaultCompatibility.vaultSetup();

        CurrencyCommandsHandler.setCommand(player, "Rich", 500);

        assertEquals("getCurrencySetUnavailableMessage", player.nextMessage());
        assertNull(player.nextMessage());
        verifyNoInteractions(economy);
    }

    @Test void aRefusedWithdrawalIsAMessageAndAnAcceptedOneIsReported() {
        var economy = provider();
        VaultCompatibility.vaultSetup();
        when(economy.withdrawPlayer(any(org.bukkit.OfflinePlayer.class), eq(500D)))
                .thenReturn(new EconomyResponse(0, 10, EconomyResponse.ResponseType.FAILURE, "too poor"));
        when(economy.withdrawPlayer(any(org.bukkit.OfflinePlayer.class), eq(5D)))
                .thenReturn(new EconomyResponse(5, 5, EconomyResponse.ResponseType.SUCCESS, null));

        CurrencyCommandsHandler.subtractCommand(player, "Rich", 500D);
        assertEquals("getCurrencyWithdrawalRejectedMessage", player.nextMessage());
        assertNull(player.nextMessage());

        CurrencyCommandsHandler.subtractCommand(player, "Rich", 5D);
        assertEquals("getCurrencySubtractedMessage", player.nextMessage());
    }

    @Test void theBuiltInWalletIsStillSetByCommand() {
        CurrencyCommandsHandler.setCommand(player, "Rich", 500);
        playerData.verify(() -> PlayerData.setCurrency(player.getUniqueId(), 500));
        assertEquals("getCurrencySetMessage", player.nextMessage());
    }
}
