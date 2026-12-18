package com.magmaguy.elitemobs.menus.gambling;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.config.GamblingConfig;
import com.magmaguy.elitemobs.economy.GamblingEconomyHandler;
import com.magmaguy.magmacore.util.ChatColorConverter;
import com.magmaguy.magmacore.util.ItemStackGenerator;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Higher or Lower card game.
 * Player guesses if the next card is higher or lower than the current card.
 * Correct guesses multiply winnings, wrong guess loses everything.
 * SAFETY: Outcome is determined and processed BEFORE card reveal animation.
 */
public class HigherLowerGame {

    private static final Map<UUID, HigherLowerSession> activeSessions = new HashMap<>();

    // Slot constants
    private static final int CURRENT_CARD_SLOT = 11;
    private static final int NEXT_CARD_SLOT = 15;
    private static final int HIGHER_SLOT = 19;
    private static final int CASH_OUT_SLOT = 22;
    private static final int LOWER_SLOT = 25;
    private static final int STREAK_SLOT = 4;
    private static final int BET_INFO_SLOT = 13;

    // Safety cap to prevent integer overflow / absurd payouts
    // 1.5^12 = ~129.7x, first time over 100k at max bet (1000)
    private static final int MAX_STREAK = 12;

    // Card values (2-14, where 11=J, 12=Q, 13=K, 14=A)
    private static final Material[] CARD_MATERIALS = {
            Material.WHITE_BANNER, // 2
            Material.WHITE_BANNER, // 3
            Material.WHITE_BANNER, // 4
            Material.WHITE_BANNER, // 5
            Material.ORANGE_BANNER, // 6
            Material.ORANGE_BANNER, // 7
            Material.ORANGE_BANNER, // 8
            Material.ORANGE_BANNER, // 9
            Material.RED_BANNER, // 10
            Material.PURPLE_BANNER, // Jack
            Material.PURPLE_BANNER, // Queen
            Material.YELLOW_BANNER, // King
            Material.GOLD_BLOCK // Ace
    };

    /**
     * Starts a higher/lower game for a player.
     * NOTE: The bet has already been processed in BettingMenu.startGame()
     *
     * @param player    The player
     * @param betAmount The amount bet
     */
    public static void startGame(Player player, int betAmount) {
        HigherLowerSession session = new HigherLowerSession(player.getUniqueId(), betAmount);
        try {
            // Draw initial card
            session.currentCard = drawCard();

            String title = GamblingConfig.getHigherLowerMenuTitle();
            Inventory inventory = Bukkit.createInventory(player, 27, title);
            session.inventory = inventory;
            activeSessions.put(player.getUniqueId(), session);

            updateDisplay(inventory, session);
            HigherLowerMenuEvents.menus.add(inventory);
            try {
                player.openInventory(inventory);
            } finally {
                if (player.getOpenInventory().getTopInventory() != inventory)
                    throw new IllegalStateException("Gambling inventory opening was cancelled");
            }
        } catch (RuntimeException failure) {
            activeSessions.remove(session.playerUUID, session);
            HigherLowerMenuEvents.menus.remove(session.inventory);
            try {
                // Setup never reached a playable game. Preserve an already selected outcome if one exists.
                GamblingEconomyHandler.resolveOutcome(session.playerUUID, session.betAmount);
            } catch (RuntimeException settlementFailure) {
                failure.addSuppressed(settlementFailure);
            }
            com.magmaguy.magmacore.util.Logger.warn("Could not open gambling game for " + session.playerUUID + ": " + failure);
            player.sendMessage(com.magmaguy.elitemobs.config.EconomySettingsConfig.getShopTransactionFailedMessage());
        }
    }

    /**
     * Draws a random card (2-14).
     */
    private static int drawCard() {
        return ThreadLocalRandom.current().nextInt(2, 15); // 2 through 14 (Ace high)
    }

    /**
     * Gets the display name for a card value.
     */
    static String getCardName(int value) {
        if (value < 2 || value > 14) return "?";
        return switch (value) {
            case 11 -> GamblingConfig.getHigherLowerCardJack();
            case 12 -> GamblingConfig.getHigherLowerCardQueen();
            case 13 -> GamblingConfig.getHigherLowerCardKing();
            case 14 -> GamblingConfig.getHigherLowerCardAce();
            default -> String.valueOf(value);
        };
    }

    /**
     * Gets the material for displaying a card.
     */
    private static Material getCardMaterial(int value) {
        if (value < 2 || value > 14) return Material.GRAY_BANNER;
        return CARD_MATERIALS[value - 2];
    }

    /**
     * Updates the game display.
     */
    private static void updateDisplay(Inventory inventory, HigherLowerSession session) {
        // Current card
        ItemStack currentCard = ItemStackGenerator.generateItemStack(
                getCardMaterial(session.currentCard),
                ChatColorConverter.convert("&6&l" + getCardName(session.currentCard)),
                List.of(
                        "",
                        GamblingConfig.getHigherLowerCardValueLabel() + session.currentCard,
                        GamblingConfig.getHigherLowerNextCardPrompt()
                ),
                1
        );
        inventory.setItem(CURRENT_CARD_SLOT, currentCard);

        // Next card (hidden)
        ItemStack nextCard = ItemStackGenerator.generateItemStack(
                Material.GRAY_BANNER,
                GamblingConfig.getHigherLowerHiddenCardText(),
                List.of(
                        "",
                        GamblingConfig.getHigherLowerMakeGuessLore()
                ),
                1
        );
        inventory.setItem(NEXT_CARD_SLOT, nextCard);

        // Higher button
        ItemStack higherButton = ItemStackGenerator.generateItemStack(
                Material.LIME_CONCRETE,
                GamblingConfig.getHigherLowerHigherButtonText(),
                List.of(
                        "",
                        GamblingConfig.getHigherLowerHigherLore1(),
                        GamblingConfig.getHigherLowerHigherLore2() + getCardName(session.currentCard)
                ),
                1
        );
        inventory.setItem(HIGHER_SLOT, higherButton);

        // Cash out button
        double currentPayout = session.betAmount * session.multiplier;
        ItemStack cashOutButton;
        if (session.streak > 0) {
            cashOutButton = ItemStackGenerator.generateItemStack(
                    Material.GOLD_INGOT,
                    GamblingConfig.getHigherLowerCashOutButtonText(),
                    List.of(
                            "",
                            GamblingConfig.getHigherLowerCurrentWinningsLabel() + String.format("%.2f", currentPayout),
                            GamblingConfig.getHigherLowerCashOutClickLore()
                    ),
                    1
            );
        } else {
            cashOutButton = ItemStackGenerator.generateItemStack(
                    Material.GRAY_STAINED_GLASS_PANE,
                    GamblingConfig.getHigherLowerCashOutDisabledText(),
                    List.of(
                            "",
                            GamblingConfig.getHigherLowerCashOutWinOnceLore()
                    ),
                    1
            );
        }
        inventory.setItem(CASH_OUT_SLOT, cashOutButton);

        // Lower button
        ItemStack lowerButton = ItemStackGenerator.generateItemStack(
                Material.RED_CONCRETE,
                GamblingConfig.getHigherLowerLowerButtonText(),
                List.of(
                        "",
                        GamblingConfig.getHigherLowerLowerLore1(),
                        GamblingConfig.getHigherLowerLowerLore2() + getCardName(session.currentCard)
                ),
                1
        );
        inventory.setItem(LOWER_SLOT, lowerButton);

        // Streak display
        ItemStack streakDisplay = ItemStackGenerator.generateItemStack(
                Material.BLAZE_POWDER,
                GamblingConfig.getHigherLowerStreakLabel() + session.streak + "/" + MAX_STREAK,
                List.of(
                        "",
                        GamblingConfig.getHigherLowerMultiplierLabel() + String.format("%.2f", session.multiplier) + "x",
                        GamblingConfig.getHigherLowerPotentialWinLabel() + String.format("%.2f", currentPayout),
                        ChatColorConverter.convert(GamblingConfig.getHigherLowerMaxStreakLabel() + MAX_STREAK + GamblingConfig.getHigherLowerAutoCashoutSuffix())
                ),
                1
        );
        inventory.setItem(STREAK_SLOT, streakDisplay);

        // Bet info
        ItemStack betInfo = ItemStackGenerator.generateItemStack(
                Material.EMERALD,
                GamblingConfig.getHigherLowerBetLabel() + session.betAmount,
                List.of(
                        "",
                        GamblingConfig.getHigherLowerEachGuessLore() + GamblingConfig.getHigherLowerMultiplier() + "x"
                ),
                1
        );
        inventory.setItem(BET_INFO_SLOT, betInfo);
    }

    /**
     * Process the player's guess.
     * SAFETY-FIRST: Outcome determined BEFORE animation.
     *
     * @param player      The player
     * @param session     The game session
     * @param guessHigher True if player guessed higher
     * @param inventory   The game inventory
     */
    private static void processGuess(Player player, HigherLowerSession session, boolean guessHigher, Inventory inventory) {
        if (session.isProcessing || session.gameOver) return;
        session.isProcessing = true;

        // STEP 1: BACKEND FIRST - Draw next card and determine outcome
        int nextCard = drawCard();
        boolean isHigher = nextCard > session.currentCard;
        boolean isEqual = nextCard == session.currentCard;
        boolean playerWins = !isEqual && (guessHigher == isHigher);

        // Store for animation
        session.nextCard = nextCard;

        // STEP 2: Process outcome BEFORE animation
        if (playerWins) {
            session.streak++;
            session.multiplier *= GamblingConfig.getHigherLowerMultiplier();

            // Force cash-out at max streak to prevent infinite multiplier exploit
            if (session.streak >= MAX_STREAK) {
                session.gameOver = true;
                session.forcedCashOut = true;
                double payout = session.betAmount * session.multiplier;
                session.winAmount = GamblingEconomyHandler.resolveOutcome(player.getUniqueId(), payout);
            }
            // Otherwise don't award yet - player might continue
        } else {
            session.gameOver = true;
            // Player loses - resolve with 0 payout (house keeps the bet)
            GamblingEconomyHandler.resolveOutcome(player.getUniqueId(), 0);
        }

        // STEP 3: Disable buttons
        disableButtons(inventory);

        // STEP 4: Show card reveal animation
        revealCardAnimation(player, session, inventory, nextCard, playerWins);
    }

    /**
     * Handles player cashing out.
     */
    private static void cashOut(Player player, HigherLowerSession session, Inventory inventory) {
        if (session.streak < 1 || session.gameOver) return;

        session.gameOver = true;
        double payout = session.betAmount * session.multiplier;

        // Resolve outcome through central handler
        payout = GamblingEconomyHandler.resolveOutcome(player.getUniqueId(), payout);

        // Update display
        disableButtons(inventory);
        showCashOutResult(inventory, session, payout);

        GamblingDisplay.playWinSound(player);
        GamblingDisplay.sendWinMessage(player, payout, GamblingConfig.getBettingHigherLowerName());
    }

    /**
     * Disables all action buttons.
     */
    private static void disableButtons(Inventory inventory) {
        ItemStack disabled = ItemStackGenerator.generateItemStack(
                Material.GRAY_STAINED_GLASS_PANE,
                GamblingConfig.getHigherLowerWait(),
                List.of(),
                1
        );
        inventory.setItem(HIGHER_SLOT, disabled);
        inventory.setItem(LOWER_SLOT, disabled);
        inventory.setItem(CASH_OUT_SLOT, disabled);
    }

    /**
     * Plays the card reveal animation.
     */
    private static void revealCardAnimation(Player player, HigherLowerSession session, Inventory inventory, int nextCard, boolean playerWins) {
        new BukkitRunnable() {
            int ticks = 0;

            @Override
            public void run() {
                if (!player.isOnline() || !HigherLowerMenuEvents.menus.contains(inventory)) {
                    cancel();
                    return;
                }

                ticks++;

                if (ticks <= 10) {
                    // Shuffle animation
                    int randomValue = ThreadLocalRandom.current().nextInt(2, 15);
                    ItemStack shuffledCard = ItemStackGenerator.generateItemStack(
                            getCardMaterial(randomValue),
                            ChatColorConverter.convert("&8" + getCardName(randomValue)),
                            List.of(GamblingConfig.getHigherLowerRevealing()),
                            1
                    );
                    inventory.setItem(NEXT_CARD_SLOT, shuffledCard);
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.5f, 1.0f);
                } else if (ticks == 12) {
                    // Show actual card
                    ItemStack revealedCard = ItemStackGenerator.generateItemStack(
                            getCardMaterial(nextCard),
                            ChatColorConverter.convert("&6&l" + getCardName(nextCard)),
                            List.of(
                                    "",
                                    GamblingConfig.getHigherLowerCardValueLabel() + nextCard
                            ),
                            1
                    );
                    inventory.setItem(NEXT_CARD_SLOT, revealedCard);
                } else if (ticks == 20) {
                    // Show result
                    if (playerWins) {
                        showWinResult(player, session, inventory);
                    } else {
                        showLoseResult(player, session, inventory);
                    }
                    cancel();
                }
            }
        }.runTaskTimer(MetadataHandler.PLUGIN, 0L, 2L);
    }

    /**
     * Shows win result and allows player to continue or cash out.
     */
    private static void showWinResult(Player player, HigherLowerSession session, Inventory inventory) {
        session.currentCard = session.nextCard;
        session.isProcessing = false;

        // Check if max streak was reached (forced cash-out)
        if (session.forcedCashOut) {
            GamblingDisplay.playBigWinSound(player);
            player.sendMessage(
                    GamblingConfig.getHigherLowerMaxStreakChat()
                            .replace("%streak%", String.valueOf(MAX_STREAK))
                            .replace("%amount%", String.format("%.2f", session.winAmount)));
            showCashOutResult(inventory, session, session.winAmount);
            return;
        }

        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.5f);
        player.sendMessage(
                GamblingConfig.getHigherLowerCorrectChat()
                        .replace("%streak%", String.valueOf(session.streak))
                        .replace("%multiplier%", String.format("%.2f", session.multiplier)));

        // Update display for next round
        updateDisplay(inventory, session);
    }

    /**
     * Shows lose result.
     */
    private static void showLoseResult(Player player, HigherLowerSession session, Inventory inventory) {
        // Update center card to show GAME OVER
        ItemStack gameOver = ItemStackGenerator.generateItemStack(
                Material.REDSTONE_BLOCK,
                GamblingConfig.getHigherLowerGameOverTitle(),
                List.of(
                        "",
                        GamblingConfig.getHigherLowerLostCardLore() + getCardName(session.nextCard),
                        GamblingConfig.getHigherLowerLostCoinsLore() + session.betAmount + " " + GamblingConfig.getGamblingCurrencyWord(),
                        "",
                        GamblingConfig.getHigherLowerCloseToContinue()
                ),
                1
        );
        inventory.setItem(BET_INFO_SLOT, gameOver);

        GamblingDisplay.playLoseSound(player);
        GamblingDisplay.sendLoseMessage(player, session.betAmount, GamblingConfig.getBettingHigherLowerName());
    }

    /**
     * Shows cash out result.
     */
    private static void showCashOutResult(Inventory inventory, HigherLowerSession session, double payout) {
        ItemStack cashOutResult = ItemStackGenerator.generateItemStack(
                Material.EMERALD_BLOCK,
                GamblingConfig.getHigherLowerCashedOutTitle(),
                List.of(
                        "",
                        GamblingConfig.getHigherLowerCashedOutLore() + String.format("%.2f", payout) + " " + GamblingConfig.getGamblingCurrencyWord() + "!",
                        GamblingConfig.getHigherLowerCashedOutStreakLore() + session.streak,
                        "",
                        GamblingConfig.getHigherLowerCloseToContinue()
                ),
                1
        );
        inventory.setItem(BET_INFO_SLOT, cashOutResult);
    }

    public static void shutdown() {
        for (HigherLowerSession session : List.copyOf(activeSessions.values())) {
            closeSession(session);
            Player player = Bukkit.getPlayer(session.playerUUID);
            if (player != null && player.getOpenInventory().getTopInventory() == session.inventory)
                player.closeInventory();
        }
    }

    private static void closeSession(HigherLowerSession session) {
        if (!activeSessions.remove(session.playerUUID, session)) return;
        HigherLowerMenuEvents.menus.remove(session.inventory);
        double payout = 0;
        if (session.streak > 0 && !session.gameOver)
            payout = GamblingEconomyHandler.calculatePayout(session.betAmount, session.multiplier);
        try {
            // An already-selected payout is retained by the economy owner, including rejected credits.
            double awarded = GamblingEconomyHandler.resolveOutcome(session.playerUUID, payout);
            Player player = Bukkit.getPlayer(session.playerUUID);
            if (awarded > 0 && player != null && player.isOnline())
                player.sendMessage(GamblingConfig.getHigherLowerAutoCashOutChat()
                        .replace("%amount%", String.format("%.2f", awarded))
                        .replace("%streak%", String.valueOf(session.streak)));
        } catch (RuntimeException failure) {
            com.magmaguy.magmacore.util.Logger.warn("Gambling close could not settle " + session.playerUUID + ": " + failure);
        }
    }

    /**
     * Stores game session data.
     */
    private static class HigherLowerSession extends GamblingSession {
        int currentCard;
        int nextCard;
        int streak = 0;
        double multiplier = 1.0;
        boolean isProcessing = false;
        boolean gameOver = false;
        boolean forcedCashOut = false;
        double winAmount = 0;

        HigherLowerSession(UUID playerUUID, int betAmount) {
            super(playerUUID, betAmount);
        }
    }

    /**
     * Event handler for the higher/lower menu.
     */
    public static class HigherLowerMenuEvents implements Listener {
        static final Set<Inventory> menus = new HashSet<>();

        @EventHandler
        public void onClick(InventoryClickEvent event) {
            Player player = GamblingDisplay.validateClick(event, menus);
            if (player == null) return;

            HigherLowerSession session = activeSessions.get(player.getUniqueId());
            if (session == null || session.inventory != event.getInventory()) return;

            int slot = event.getSlot();

            if (slot == HIGHER_SLOT && !session.isProcessing && !session.gameOver) {
                processGuess(player, session, true, event.getInventory());
            } else if (slot == LOWER_SLOT && !session.isProcessing && !session.gameOver) {
                processGuess(player, session, false, event.getInventory());
            } else if (slot == CASH_OUT_SLOT && session.streak > 0 && !session.gameOver) {
                cashOut(player, session, event.getInventory());
            }
        }

        @EventHandler
        public void onClose(InventoryCloseEvent event) {
            if (!menus.contains(event.getInventory())) return;
            HigherLowerSession session = activeSessions.get(event.getPlayer().getUniqueId());
            if (session != null && session.inventory == event.getInventory()) closeSession(session);
        }
    }
}
