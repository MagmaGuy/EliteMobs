package com.magmaguy.elitemobs.commands;

import com.magmaguy.elitemobs.config.CommandMessagesConfig;
import com.magmaguy.elitemobs.config.EconomySettingsConfig;
import com.magmaguy.elitemobs.economy.EconomyHandler;
import com.magmaguy.elitemobs.economy.VaultCompatibility;
import com.magmaguy.magmacore.util.Logger;
import com.magmaguy.magmacore.util.Round;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * Created by MagmaGuy on 17/06/2017.
 */
public class CurrencyCommandsHandler {

    public static void payCommand(Player sender, String recipientName, double amount) {

        //CASE: Negative amount
        if (amount <= 0) {
            sender.sendMessage(CommandMessagesConfig.getPayNiceTryMessage());
            return;
        }

        //CASE: Offline player
        Player recipient = Bukkit.getPlayer(recipientName);
        if (recipient == null) {
            sender.sendMessage(CommandMessagesConfig.getPayPlayerNotOnlineMessage().replace("$player", recipientName));
            return;
        }

        if (!ready(sender, sender) || !ready(sender, recipient)) return;

        //CASE: Insufficient funds
        double senderCurrency = EconomyHandler.checkCurrency(sender.getUniqueId());
        if (senderCurrency - amount < 0) {
            sender.sendMessage(
                            EconomySettingsConfig.getEconomyPaymentInsufficientCurrency()
                                    .replace("$currency_name", EconomySettingsConfig.getCurrencyName()));
            return;
        }

        double actuallyReceivedAmount = Round.twoDecimalPlaces(amount - amount * EconomySettingsConfig.getPlayerToPlayerTaxes());
        double taxes = Round.twoDecimalPlaces(amount * EconomySettingsConfig.getPlayerToPlayerTaxes());

        //Take the payment first, credit only what was taken, and give it back if the credit is rejected.
        if (!EconomyHandler.tryWithdraw(sender.getUniqueId(), amount)) {
            sender.sendMessage(
                            EconomySettingsConfig.getEconomyPaymentInsufficientCurrency()
                                    .replace("$currency_name", EconomySettingsConfig.getCurrencyName()));
            return;
        }
        if (!EconomyHandler.tryCredit(recipient.getUniqueId(), actuallyReceivedAmount)) {
            if (!EconomyHandler.refundPayment(sender.getUniqueId(), amount))
                Logger.warn("Payment of " + amount + " from " + sender.getUniqueId() + " to " + recipient.getUniqueId()
                        + " was taken, the credit was rejected and the refund failed; reconcile it manually.");
            sender.sendMessage(EconomySettingsConfig.getShopTransactionFailedMessage());
            return;
        }

        //CASE: Successful payment
        sender.sendMessage(
                        EconomySettingsConfig.getEconomyPayMessage()
                                .replace("$amount_sent", EconomyHandler.formatCurrency(amount))
                                .replace("$amount_received", EconomyHandler.formatCurrency(actuallyReceivedAmount))
                                .replace("$taxes", EconomyHandler.formatCurrency(taxes))
                                .replace("$currency_name", EconomySettingsConfig.getCurrencyName())
                                .replace("$receiver", recipient.getDisplayName()));

        sender.sendMessage(
                        EconomySettingsConfig.getEconomyCurrencyLeftMessage()
                                .replace("$amount_left", EconomyHandler.formatCurrency(EconomyHandler.checkCurrency(sender.getUniqueId())))
                                .replace("$currency_name", EconomySettingsConfig.getCurrencyName()));

        recipient.sendMessage(
                        EconomySettingsConfig.getEconomyPaymentReceivedMessage()
                                .replace("$amount_sent", EconomyHandler.formatCurrency(amount))
                                .replace("$amount_received", EconomyHandler.formatCurrency(actuallyReceivedAmount))
                                .replace("$taxes", EconomyHandler.formatCurrency(taxes))
                                .replace("$sender", sender.getDisplayName())
                                .replace("$currency_name", EconomySettingsConfig.getCurrencyName()));

        recipient.sendMessage(
                        EconomySettingsConfig.getEconomyCurrencyLeftMessage()
                                .replace("$amount_left", EconomyHandler.formatCurrency(EconomyHandler.checkCurrency(recipient.getUniqueId())))
                                .replace("$currency_name", EconomySettingsConfig.getCurrencyName()));

    }

    public static void addCommand(Player player, double amount) {
        EconomyHandler.addCurrency(player.getUniqueId(), amount);
    }

    public static void addCommand(CommandSender commandSender, String onlinePlayer, double amount) {
        Player player = Bukkit.getPlayer(onlinePlayer);
        if (player == null) {
            commandSender.sendMessage(CommandMessagesConfig.getCurrencyPlayerNotValidMessage().replace("$player", onlinePlayer));
            return;
        }
        if (!ready(commandSender, player)) return;
        addCommand(player, amount);
        commandSender.sendMessage(CommandMessagesConfig.getCurrencyAddedMessage().replace("$amount", EconomyHandler.formatCurrency(amount)).replace("$player", onlinePlayer));
        commandSender.sendMessage(CommandMessagesConfig.getCurrencyNowHasMessage().replace("$amount", EconomyHandler.formatCurrency(EconomyHandler.checkCurrency(player.getUniqueId()))));
    }

    public static void addAllCommand(CommandSender commandSender, double amount) {
        var players = java.util.List.copyOf(Bukkit.getOnlinePlayers());
        for (Player player : players)
            if (!ready(commandSender, player)) return;
        for (Player player : players) addCommand(player, amount);
        commandSender.sendMessage(CommandMessagesConfig.getCurrencyAddedAllMessage().replace("$amount", EconomyHandler.formatCurrency(amount)));
    }

    public static void subtractCommand(String playerName, double amount) {
        EconomyHandler.subtractCurrency(Bukkit.getPlayer(playerName).getUniqueId(), amount);
    }

    public static void subtractCommand(CommandSender commandSender, String onlinePlayer, int amount) {
        subtractCommand(commandSender, onlinePlayer, (double) amount);
    }

    /** /em money remove: the validated counterpart of {@link #addCommand(CommandSender, String, double)}. */
    public static void subtractCommand(CommandSender commandSender, String onlinePlayer, double amount) {
        Player player = Bukkit.getPlayer(onlinePlayer);
        if (player == null) {
            commandSender.sendMessage(CommandMessagesConfig.getCurrencyPlayerNotValidMessage().replace("$player", onlinePlayer));
            return;
        }
        if (!ready(commandSender, player)) return;
        if (VaultCompatibility.VAULT_ENABLED) {
            if (!EconomyHandler.tryWithdraw(player.getUniqueId(), amount)) {
                commandSender.sendMessage(CommandMessagesConfig.getCurrencyWithdrawalRejectedMessage().replace("$amount", EconomyHandler.formatCurrency(amount)).replace("$player", onlinePlayer));
                return;
            }
        } else EconomyHandler.subtractCurrency(player.getUniqueId(), amount);
        commandSender.sendMessage(CommandMessagesConfig.getCurrencySubtractedMessage().replace("$amount", EconomyHandler.formatCurrency(amount)).replace("$player", onlinePlayer));
        commandSender.sendMessage(CommandMessagesConfig.getCurrencyNowHasMessage().replace("$amount", EconomyHandler.formatCurrency(EconomyHandler.checkCurrency(player.getUniqueId()))));
    }

    public static void setCommand(CommandSender commandSender, String onlinePlayer, double amount) {
        Player player = Bukkit.getPlayer(onlinePlayer);
        if (player == null) {
            commandSender.sendMessage(CommandMessagesConfig.getCurrencyPlayerNotValidMessage().replace("$player", onlinePlayer));
            return;
        }
        if (!ready(commandSender, player)) return;
        if (VaultCompatibility.VAULT_ENABLED) {
            commandSender.sendMessage(CommandMessagesConfig.getCurrencySetUnavailableMessage());
            return;
        }
        EconomyHandler.setCurrency(player.getUniqueId(), amount);
        commandSender.sendMessage(CommandMessagesConfig.getCurrencySetMessage().replace("$player", onlinePlayer).replace("$currencyName", EconomySettingsConfig.getCurrencyName()).replace("$amount", EconomyHandler.formatCurrency(amount)));
    }


    public static void checkCommand(CommandSender commandSender, String playerName) {
        Player player = Bukkit.getPlayer(playerName);
        if (player == null) {
            commandSender.sendMessage(CommandMessagesConfig.getCurrencyPlayerNotValidMessage().replace("$player", playerName));
            return;
        }
        if (!ready(commandSender, player)) return;
        double money = EconomyHandler.checkCurrency(player.getUniqueId());
        commandSender.sendMessage(CommandMessagesConfig.getCurrencyCheckMessage().replace("$player", playerName).replace("$amount", EconomyHandler.formatCurrency(money)).replace("$currencyName", EconomySettingsConfig.getCurrencyName()));
    }

    public static void walletCommand(Player player) {
        if (!ready(player, player)) return;
        player.sendMessage(
                        EconomySettingsConfig.getEconomyWalletCommand()
                                .replace("$balance", EconomyHandler.formatCurrency(EconomyHandler.checkCurrency(player.getUniqueId())))
                                .replace("$currency_name", EconomySettingsConfig.getCurrencyName()));
    }

    private static boolean ready(CommandSender sender, Player target) {
        if (EconomyHandler.isReady(target.getUniqueId())) return true;
        sender.sendMessage(CommandMessagesConfig.getCurrencyDataNotReadyMessage().replace("$player", target.getName()));
        return false;
    }

}
