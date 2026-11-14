package com.magmaguy.elitemobs.items;

import com.magmaguy.easyminecraftgoals.NMSManager;
import com.magmaguy.easyminecraftgoals.internal.FakeItem;
import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.config.EconomySettingsConfig;
import com.magmaguy.elitemobs.config.ItemSettingsConfig;
import com.magmaguy.elitemobs.economy.EconomyHandler;
import com.magmaguy.elitemobs.items.customenchantments.SoulbindEnchantment;
import com.magmaguy.elitemobs.playerdata.ElitePlayerInventory;
import com.magmaguy.elitemobs.presentation.actionbar.ActionBarCompositor;
import com.magmaguy.elitemobs.skills.bonuses.skills.hoes.HarvesterSkill;
import com.magmaguy.elitemobs.utils.CustomModelAdder;
import com.magmaguy.elitemobs.utils.MessageThrottler;
import com.magmaguy.magmacore.util.ChatColorConverter;
import com.magmaguy.magmacore.util.ItemStackGenerator;
import com.magmaguy.magmacore.util.Logger;
import com.magmaguy.magmacore.util.Round;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Handles the visual coin shower effect when players defeat elite mobs.
 * Uses packet-based FakeItem entities that cannot be picked up by hoppers or other plugins.
 */
public class ItemLootShower {

    // Cached version check result
    private static Boolean useFakeItems = null;

    public ItemLootShower(double itemLevel, double mobLevel, Location location, Player player) {

        this.player = player;

        if (ElitePlayerInventory.playerInventories.get(player.getUniqueId()) == null) return;

        if (!EconomySettingsConfig.isEnableCurrencyShower())
            return;

        // Legacy system requires soulbind to be enabled
        if (!useFakeItems() && !SoulbindEnchantment.isEnabled)
            return;

        if (Math.abs(mobLevel - ElitePlayerInventory.playerInventories.get(player.getUniqueId()).getFullPlayerTier(false))
                > ItemSettingsConfig.getLootLevelDifferenceLockout()) {
            new BukkitRunnable() {
                int counter = 0;

                @Override
                public void run() {
                    counter++;
                    if (!player.isValid() || counter > 20 * 5) {
                        cancel();
                        return;
                    }
                    ActionBarCompositor.show(player, ActionBarCompositor.Source.CRITICAL_WARNING,
                            ItemSettingsConfig.getLevelRangeTooDifferent()
                                    .replace("$playerLevel", ElitePlayerInventory.playerInventories.get(player.getUniqueId()).getFullPlayerTier(false) + "")
                                    .replace("$bossLevel", (int) mobLevel + ""));
                }
            }.runTaskTimer(MetadataHandler.PLUGIN, 0, 1);
            return;
        }
        if (ItemSettingsConfig.isPutLootDirectlyIntoPlayerInventory())
            addDirectly(getCurrencyAmount(itemLevel));
        else
            addIndirectly(location, HarvesterSkill.applyEliteCoinBonus(player, getCurrencyAmount(itemLevel)));
    }

    public static void shutdown() {
        useFakeItems = null;
    }

    private final Player player;

    /**
     * Check if we should use FakeItem (1.21.4+) or real Items (older versions)
     */
    private static boolean useFakeItems() {
        if (useFakeItems == null) {
            // Check if the NMS adapter supports FakeItems
            useFakeItems = NMSManager.getAdapter().supportsFakeItems();
        }
        return useFakeItems;
    }

    public ItemLootShower(Location location, Player player, int amount) {
        this.player = player;
        addIndirectly(location, HarvesterSkill.applyEliteCoinBonus(player, amount));
    }

    private void addIndirectly(Location location, int currencyAmount2) {
        new BukkitRunnable() {
            int currencyAmount = currencyAmount2;

            @Override
            public void run() {

                if (currencyAmount <= 0) {
                    cancel();
                    return;
                }

                if (currencyAmount >= 1000) {
                    if (ThreadLocalRandom.current().nextDouble() < 0.65) {
                        dropOneThousand(location);
                        currencyAmount -= 1000;
                        return;
                    }
                }

                if (currencyAmount >= 500) {
                    if (ThreadLocalRandom.current().nextDouble() < 0.65) {
                        dropFiveHundred(location);
                        currencyAmount -= 500;
                        return;
                    }
                }

                if (currencyAmount >= 100) {
                    if (ThreadLocalRandom.current().nextDouble() < 0.65) {
                        dropOneHundred(location);
                        currencyAmount -= 100;
                    }

                } else if (currencyAmount >= 50) {
                    if (ThreadLocalRandom.current().nextDouble() < 0.65) {
                        dropFifty(location);
                        currencyAmount -= 50;
                    }

                } else if (currencyAmount >= 20) {
                    if (ThreadLocalRandom.current().nextDouble() < 0.65) {
                        dropTwenty(location);
                        currencyAmount -= 20;
                    }

                } else if (currencyAmount >= 10) {
                    if (ThreadLocalRandom.current().nextDouble() < 0.65) {
                        dropTen(location);
                        currencyAmount -= 10;
                    }

                } else if (currencyAmount >= 5) {
                    if (ThreadLocalRandom.current().nextDouble() < 0.65) {
                        dropFive(location);
                        currencyAmount -= 5;
                    }

                } else {
                    dropOne(location);
                    currencyAmount--;
                }
            }
        }.runTaskTimer(MetadataHandler.PLUGIN, 2, 2);
    }

    public static int getCurrencyAmount(double eliteMobTier) {
        return (int) (eliteMobTier / 2D * EconomySettingsConfig.getCurrencyShowerMultiplier());
    }

    /**
     * Credits currency handed straight to a player, with the Harvester coin bonus the dropped-coin path also applies.
     * Shared by the direct elite-kill shower and direct currency loot entries.
     *
     * @return the amount credited after the bonus, for the caller's message
     */
    public static int awardCurrencyDirectly(Player player, int baseCurrencyAmount) {
        int currencyAmount = HarvesterSkill.applyEliteCoinBonus(player, baseCurrencyAmount);
        EconomyHandler.addCurrency(player.getUniqueId(), currencyAmount);
        return currencyAmount;
    }

    private void addDirectly(int baseCurrencyAmount) {
        int currencyAmount = awardCurrencyDirectly(player, baseCurrencyAmount);
        player.sendMessage(EconomySettingsConfig.getChatCurrencyShowerMessage()
                .replace("$currency_name", EconomySettingsConfig.getCurrencyName())
                .replace("$amount", currencyAmount + ""));
    }

    /**
     * Generate currency item. Every bundled NMS adapter (1.21.4+) supports FakeItems.
     */
    private void generateCurrencyItem(Material material, Location location, double value, String colorCode) {
        if (useFakeItems()) {
            generateFakeCurrencyItem(material, location, value, colorCode);
        }
    }

    /**
     * Modern implementation using packet-based FakeItem (1.21.4+)
     */
    private void generateFakeCurrencyItem(Material material, Location location, double value, String colorCode) {
        ItemStack currencyItemStack = ItemStackGenerator.generateItemStack(material, "",
                new ArrayList<>(List.of("EliteMobsCurrencyItem", value + "", ThreadLocalRandom.current().nextDouble() + "")));

        String model = null;
        try {
            model = EconomySettingsConfig.getThisConfiguration().getString("lootShowerDataV2." + (int) value);
        } catch (Exception ex) {
            Logger.warn("Failed to get coin model for value " + value + " !");
            ex.printStackTrace();
        }

        if (model == null) Logger.warn("No model found for value " + value + " !");
        else setCoinModel(currencyItemStack, model);

        // Create packet-based FakeItem - only visible to the target player
        Location spawnLocation = location.clone().add(0, 1, 0);
        FakeItem fakeItem = NMSManager.getAdapter().fakeItemBuilder()
                .itemStack(currencyItemStack)
                .billboard(Display.Billboard.CENTER)
                .scale(0.6f)
                .customName(ChatColorConverter.convert(colorCode + (int) value + " " + EconomySettingsConfig.getCurrencyName()))
                .customNameVisible(true)
                .build(spawnLocation);

        // Show only to the target player
        fakeItem.displayTo(player);

        // Start the coin animation
        new FakeCoin(value, player, fakeItem, spawnLocation);
    }

    private void dropOne(Location location) {
        try {
            generateCurrencyItem(Material.getMaterial(EconomySettingsConfig.getLootShowerMaterial1()), location, 1, "&7");
        } catch (Exception ex) {
            Logger.warn("Material for EliteMob shower 1 is invalid. Defaulting to gold nugget.");
            generateCurrencyItem(Material.GOLD_NUGGET, location, 1, "&7");
        }
    }

    private void dropFive(Location location) {
        try {
            generateCurrencyItem(Material.getMaterial(EconomySettingsConfig.getLootShowerMaterial5()), location, 5, "&f");
        } catch (Exception ex) {
            Logger.warn("Material for EliteMob shower 5 is invalid. Defaulting to gold ingot.");
            generateCurrencyItem(Material.GOLD_INGOT, location, 5, "&f");
        }
    }

    private void dropTen(Location location) {
        try {
            generateCurrencyItem(Material.getMaterial(EconomySettingsConfig.getLootShowerMaterial10()), location, 10, "&a");
        } catch (Exception ex) {
            Logger.warn("Material for EliteMob shower 10 is invalid. Defaulting to Gold block.");
            generateCurrencyItem(Material.GOLD_BLOCK, location, 10, "&a");
        }
    }

    private void dropTwenty(Location location) {
        try {
            generateCurrencyItem(Material.getMaterial(EconomySettingsConfig.getLootShowerMaterial20()), location, 20, "&2");
        } catch (Exception ex) {
            Logger.warn("Material for EliteMob shower 20 is invalid. Defaulting to emerald.");
            generateCurrencyItem(Material.EMERALD, location, 20, "&2");
        }
    }

    private void dropFifty(Location location) {
        try {
            generateCurrencyItem(Material.getMaterial(EconomySettingsConfig.getLootShowerMaterial50()), location, 50, "&2");
        } catch (Exception ex) {
            Logger.warn("Material for EliteMob shower 50 is invalid. Defaulting to emerald block.");
            generateCurrencyItem(Material.EMERALD_BLOCK, location, 50, "&2");
        }
    }

    private void dropOneHundred(Location location) {
        try {
            generateCurrencyItem(Material.getMaterial(EconomySettingsConfig.getLootShowerMaterial100()), location, 100, "&2");
        } catch (Exception ex) {
            Logger.warn("Material for EliteMob shower 100 is invalid. Defaulting to diamond.");
            generateCurrencyItem(Material.DIAMOND, location, 100, "&2");
        }
    }

    private void dropFiveHundred(Location location) {
        try {
            generateCurrencyItem(Material.getMaterial(EconomySettingsConfig.getLootShowerMaterial500()), location, 500, "&2");
        } catch (Exception ex) {
            Logger.warn("Material for EliteMob shower 500 is invalid. Defaulting to diamond block.");
            generateCurrencyItem(Material.DIAMOND_BLOCK, location, 500, "&2");
        }
    }

    private void dropOneThousand(Location location) {
        try {
            generateCurrencyItem(Material.getMaterial(EconomySettingsConfig.getLootShowerMaterial1000()), location, 1000, "&2");
        } catch (Exception ex) {
            Logger.warn("Material for EliteMob shower 1000 is invalid. Defaulting to nether star.");
            generateCurrencyItem(Material.NETHER_STAR, location, 1000, "&2");
        }
    }

    private ItemStack setCoinModel(ItemStack itemStack, String data) {
        CustomModelAdder.addCustomModel(itemStack, data);
        return itemStack;
    }

    /**
     * Packet-based coin that floats toward the player and awards currency on "pickup".
     * Since this is packet-based, no other plugins or hoppers can interact with it.
     * Used on 1.21.4+
     */
    private class FakeCoin {
        private final double value;
        private final FakeItem fakeItem;
        private Location currentLocation;
        private Vector velocity;

        public FakeCoin(double value, Player player, FakeItem fakeItem, Location spawnLocation) {
            this.value = value;
            this.fakeItem = fakeItem;
            this.currentLocation = spawnLocation.clone();

            // Initial upward + random horizontal velocity
            this.velocity = new Vector(
                    (ThreadLocalRandom.current().nextDouble() - 0.5) * 0.3,
                    0.4,
                    (ThreadLocalRandom.current().nextDouble() - 0.5) * 0.3
            );

            // Animation task
            new BukkitRunnable() {
                int counter = 0;
                final int LAUNCH_TICKS = 15; // Initial launch phase
                final float ROTATION_PER_TICK = 9f; // 360 degrees / 40 ticks = 1 full turn per 2 seconds
                boolean attracting = false;
                float rotation = 0; // Y-axis rotation in degrees

                @Override
                public void run() {
                    if (counter >= 20 * 60 * 5 - 1) {
                        cancel();
                        fakeItem.remove();
                        return;
                    }
                    Player targetPlayer = player.isOnline() ? player : null;

                    // Player disconnected or invalid
                    if (targetPlayer == null || !targetPlayer.isValid()) {
                        cancel();
                        fakeItem.remove();
                        return;
                    }

                    // Different world
                    if (!targetPlayer.getWorld().equals(currentLocation.getWorld())) {
                        cancel();
                        fakeItem.remove();
                        return;
                    }

                    // Check if close enough to "collect"
                    double distanceSquared = targetPlayer.getLocation().add(0, 1, 0).distanceSquared(currentLocation);
                    if (distanceSquared <= 1.5) {
                        cancel();
                        collectCoin(targetPlayer);
                        return;
                    }

                    // Too far away - give up after some time
                    if (counter > 20 * 10 && distanceSquared > 900) {
                        cancel();
                        fakeItem.remove();
                        return;
                    }

                    // Update rotation - 1 full turn every 2 seconds
                    rotation += ROTATION_PER_TICK;
                    if (rotation >= 360) rotation -= 360;
                    fakeItem.setYawRotation(rotation);

                    // Launch phase - apply gravity and initial velocity
                    if (counter < LAUNCH_TICKS) {
                        velocity.setY(velocity.getY() - 0.04); // Gravity
                        currentLocation.add(velocity);
                        fakeItem.teleport(currentLocation);
                    }
                    // Attract phase - float toward player
                    else {
                        if (!attracting) {
                            attracting = true;
                            velocity = new Vector(0, 0, 0);
                        }

                        Location targetLoc = targetPlayer.getLocation().add(0, 1, 0);
                        Vector direction = targetLoc.clone().subtract(currentLocation).toVector();

                        if (direction.lengthSquared() > 0.01) {
                            direction.normalize().multiply(0.35);
                            currentLocation.add(direction);
                            fakeItem.teleport(currentLocation);
                        }
                    }

                    counter++;
                }
            }.runTaskTimer(MetadataHandler.PLUGIN, 1, 1);
        }

        private void collectCoin(Player targetPlayer) {
            fakeItem.remove();
            EconomyHandler.addCurrency(targetPlayer.getUniqueId(), value);
            double runningTotal = MessageThrottler.pushCurrency(targetPlayer, value);

            ActionBarCompositor.show(targetPlayer, ActionBarCompositor.Source.ECONOMY,
                    EconomySettingsConfig.getActionBarCurrencyShowerMessage()
                            .replace("$currency_name", EconomySettingsConfig.getCurrencyName())
                            .replace("$amount", Round.twoDecimalPlaces(runningTotal) + ""));
        }
    }
}
