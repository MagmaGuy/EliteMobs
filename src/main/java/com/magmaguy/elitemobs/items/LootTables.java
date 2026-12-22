package com.magmaguy.elitemobs.items;

import com.magmaguy.elitemobs.antiexploit.FarmingProtection;
import com.magmaguy.elitemobs.api.EliteMobDeathEvent;
import com.magmaguy.elitemobs.combatsystem.ScaledCombatRewardResolver;
import com.magmaguy.elitemobs.config.ItemSettingsConfig;
import com.magmaguy.elitemobs.config.ProceduralItemGenerationSettingsConfig;
import com.magmaguy.elitemobs.config.SpecialItemSystemsConfig;
import com.magmaguy.elitemobs.config.powers.PowersConfig;
import com.magmaguy.elitemobs.items.customenchantments.SoulbindEnchantment;
import com.magmaguy.elitemobs.items.customitems.CustomItem;
import com.magmaguy.elitemobs.items.customloottable.SharedLootTable;
import com.magmaguy.elitemobs.items.customloottable.SharedLootItem;
import com.magmaguy.elitemobs.items.itemconstructor.ItemConstructor;
import com.magmaguy.elitemobs.items.itemconstructor.MaterialGenerator;
import com.magmaguy.elitemobs.items.itemconstructor.NameGenerator;
import com.magmaguy.elitemobs.items.upgradesystem.EliteEnchantmentItems;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.mobconstructor.custombosses.CustomBossEntity;
import com.magmaguy.elitemobs.mobconstructor.custombosses.InstancedBossEntity;
import com.magmaguy.elitemobs.mobconstructor.custombosses.RegionalBossEntity;
import com.magmaguy.elitemobs.playerdata.database.PlayerData;
import com.magmaguy.elitemobs.parties.PartyManager;
import com.magmaguy.elitemobs.utils.WeightedProbability;
import com.magmaguy.magmacore.util.Logger;
import org.bukkit.Location;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;

import java.util.HashMap;
import java.util.concurrent.ThreadLocalRandom;

import static com.magmaguy.elitemobs.utils.WeightedProbability.pickWeighedProbability;

/**
 * Created by MagmaGuy on 04/06/2017.
 */
public class LootTables implements Listener {

    private static boolean proceduralItemsOn;
    private static boolean customItemsOn;
    private static boolean weighedItemsExist;
    private static boolean fixedItemsExist;
    private static boolean limitedItemsExist;
    private static boolean scalableItemsExist;

    public static void generatePlayerLoot(EliteEntity eliteEntity) {
        if (eliteEntity.isTriggeredAntiExploit()) return;
        for (Player player : eliteEntity.getDamagers().keySet()) {

            if (player.hasMetadata("NPC") || !PlayerData.isInMemory(player.getUniqueId())) continue;
            if (eliteEntity instanceof InstancedBossEntity instancedBossEntity
                    && instancedBossEntity.getLockoutPlayers().contains(player)) continue;

            if (eliteEntity.getDamagers().get(player) / eliteEntity.getEncounterMaxHealth() < 0.1) continue;

            if (!eliteEntity.isEliteLoot()) continue;

            int rewardLevel = ScaledCombatRewardResolver.getRewardLevel(eliteEntity, player);
            int effectiveLootLevel = rewardLevel;

            // Combat level has no lower boundary for loot. High-level natural elites
            // are capped to combat level + 5 for reward tier purposes.
            // Only applies to natural elites, not custom bosses
            if (!(eliteEntity instanceof CustomBossEntity) && !FarmingProtection.shouldDropLoot(player, rewardLevel)) {
                continue;
            }
            if (!(eliteEntity instanceof CustomBossEntity)) {
                effectiveLootLevel = FarmingProtection.getEffectiveMobLevelForLoot(player, rewardLevel);
            }

            // Check if player is capped from farming natural elites
            if (!(eliteEntity instanceof CustomBossEntity) && FarmingProtection.isPlayerCapped(player)) {
                continue; // Player is capped, no loot
            }

            double itemLevel = setItemTier(effectiveLootLevel);
            double eliteLevel = effectiveLootLevel;

            //The power replaces this drop, but only while it is enabled
            if (eliteEntity.getPower("bonus_coins.yml") == null || !PowersConfig.getPower("bonus_coins.yml").isEnabled())
                new ItemLootShower(itemLevel, eliteLevel, eliteEntity.getUnsyncedLivingEntity().getLocation(), player);

            if (!(eliteEntity.isRandomLoot())) continue;

            // Skill-based gear restriction now handles equipping, not drops
            if (PartyManager.shouldUsePartyLoot(player, eliteEntity)) {
                SharedLootItem roll = rollUndeliveredLoot(effectiveLootLevel, eliteEntity);
                if (roll != null && roll.original() != null && !SharedLootTable.addPartyRoll(eliteEntity, player, roll, "", null))
                    deliverGeneratedItem(player, eliteEntity, roll.original());
            } else generateLoot(eliteEntity, player, effectiveLootLevel);

            if (SpecialItemSystemsConfig.isDropSpecialLoot()) {
                boolean shouldDropSpecialLoot = false;
                if (eliteEntity instanceof CustomBossEntity customBossEntity &&
                        customBossEntity.getCustomBossesConfigFields().getHealthMultiplier() > 1.0 &&
                        ThreadLocalRandom.current().nextDouble() < SpecialItemSystemsConfig.getBossChanceToDrop())
                    shouldDropSpecialLoot = true;
                else if (eliteEntity instanceof CustomBossEntity &&
                        ThreadLocalRandom.current().nextDouble() < SpecialItemSystemsConfig.getNonEliteChanceToDrop())
                    shouldDropSpecialLoot = true;
                if (shouldDropSpecialLoot) {
                    if (PartyManager.shouldUsePartyLoot(player, eliteEntity)) {
                        ItemStack specialItem = generateSpecialLootItem(null, 0, eliteEntity);
                        if (specialItem != null && !SharedLootTable.addPartyLoot(eliteEntity, player, specialItem))
                            deliverGeneratedItem(player, eliteEntity, specialItem);
                    } else generateSpecialLoot(player, 0, eliteEntity);
                }
            }

            if (ItemSettingsConfig.isUseEliteItemScrolls() &&
                    ThreadLocalRandom.current().nextDouble() < ItemSettingsConfig.getEliteItemScrollChance()) {
                ItemStack scrollItem = EliteScroll.generateScroll((int) itemLevel, player);
                if (deliverDirectly(eliteEntity)) {
                    HashMap<Integer, ItemStack> leftOvers = player.getInventory().addItem(scrollItem);
                    leftOvers.values().forEach(leftOver -> player.getWorld().dropItem(player.getLocation(), leftOver));
                } else {
                    Location dropLocation = supplementalDropLocation(eliteEntity, player);
                    dropLocation.getWorld().dropItem(dropLocation, scrollItem);
                }
            }
        }
    }


    public static void initialize() {
        proceduralItemsOn = ProceduralItemGenerationSettingsConfig.isDoProceduralItemDrops();
        customItemsOn = ItemSettingsConfig.isDoEliteMobsLoot() && !CustomItem.getCustomItemStackList().isEmpty();
        weighedItemsExist = CustomItem.getWeighedFixedItems() != null && !CustomItem.getWeighedFixedItems().isEmpty();
        fixedItemsExist = CustomItem.getFixedItems() != null && !CustomItem.getFixedItems().isEmpty();
        limitedItemsExist = CustomItem.getLimitedItems() != null && !CustomItem.getLimitedItems().isEmpty();
        scalableItemsExist = CustomItem.getScalableItems() != null && !CustomItem.getScalableItems().isEmpty();
    }

    private static ItemStack generateLoot(EliteEntity eliteEntity, Player player, int rewardLevel) {

        int mobTier = rewardLevel;

        /*
        Add some wiggle room to avoid making obtaining loot too linear
         */
        int itemTier = (int) setItemTier(mobTier);

        return generateLoot(itemTier, eliteEntity, player);

    }

    public static ItemStack generateLoot(int itemTier, EliteEntity eliteEntity, Player player) {

         /*
        Handle the odds of an item dropping
         */
        double baseChance = ItemSettingsConfig.getFlatDropRate();
        if (eliteEntity instanceof RegionalBossEntity)
            baseChance = ItemSettingsConfig.getRegionalBossNonUniqueDropRate();
        double dropChanceBonus = ItemSettingsConfig.getLevelIncreaseDropRate() * itemTier;

        if (ThreadLocalRandom.current().nextDouble() > baseChance + dropChanceBonus) return null;

        var limited = ScalableItemConstructor.eligibleLimitedItems(itemTier, player);
        HashMap<String, Double> weightedProbability = new HashMap<>();
        if (proceduralItemsOn) weightedProbability.put("procedural", ItemSettingsConfig.getProceduralItemWeight());
        if (customItemsOn) {
            if (weighedItemsExist) weightedProbability.put("weighed", ItemSettingsConfig.getWeighedItemWeight());
            if (fixedItemsExist) if (CustomItem.getFixedItems().containsKey(itemTier))
                weightedProbability.put("fixed", ItemSettingsConfig.getFixedItemWeight());
            if (!limited.isEmpty()) weightedProbability.put("limited", ItemSettingsConfig.getLimitedItemWeight());
            if (scalableItemsExist) weightedProbability.put("scalable", ItemSettingsConfig.getScalableItemWeight());
        }

        String selectedLootSystem = pickWeighedProbability(weightedProbability);

        if (selectedLootSystem == null) return null;

        switch (selectedLootSystem) {
            case "procedural":
                return dropProcedurallyGeneratedItem(itemTier, eliteEntity, player);
            case "weighed":
                return dropWeighedFixedItem(eliteEntity, player);
            case "fixed":
                return dropFixedItem(eliteEntity, itemTier, player);
            case "limited":
                return dropLimitedItem(eliteEntity, itemTier, player, limited);
            case "scalable":
                return dropScalableItem(eliteEntity, itemTier, player);
        }

        return null;

    }

    /** Rolls a normal Elite equipment drop without assigning ownership or delivering it. */
    private static SharedLootItem rollUndeliveredLoot(int rewardLevel, EliteEntity eliteEntity) {
        int itemTier = (int) setItemTier(rewardLevel);
        double baseChance = ItemSettingsConfig.getFlatDropRate();
        if (eliteEntity instanceof RegionalBossEntity)
            baseChance = ItemSettingsConfig.getRegionalBossNonUniqueDropRate();
        double dropChanceBonus = ItemSettingsConfig.getLevelIncreaseDropRate() * itemTier;
        if (ThreadLocalRandom.current().nextDouble() > baseChance + dropChanceBonus) return null;

        var limited = ScalableItemConstructor.eligibleLimitedItems(itemTier, null);
        HashMap<String, Double> weightedProbability = new HashMap<>();
        if (proceduralItemsOn) weightedProbability.put("procedural", ItemSettingsConfig.getProceduralItemWeight());
        if (customItemsOn) {
            if (weighedItemsExist) weightedProbability.put("weighed", ItemSettingsConfig.getWeighedItemWeight());
            if (fixedItemsExist && CustomItem.getFixedItems().containsKey(itemTier))
                weightedProbability.put("fixed", ItemSettingsConfig.getFixedItemWeight());
            if (!limited.isEmpty()) weightedProbability.put("limited", ItemSettingsConfig.getLimitedItemWeight());
            if (scalableItemsExist) weightedProbability.put("scalable", ItemSettingsConfig.getScalableItemWeight());
        }

        String selectedLootSystem = pickWeighedProbability(weightedProbability);
        if (selectedLootSystem == null) return null;
        return switch (selectedLootSystem) {
            case "procedural" -> {
                var type = MaterialGenerator.generateItemType(itemTier);
                if (type == null) yield null;
                String name = NameGenerator.generateName(type);
                yield SharedLootItem.roll(eliteEntity, rewardLevel, itemTier, tier -> {
                    var target = tier == itemTier ? type : MaterialGenerator.forRecipient(type, tier);
                    if (target == null) return null;
                    return ItemConstructor.constructProceduralItem(target, tier, eliteEntity, null, false,
                            type.equals(target) ? name : NameGenerator.generateName(target));
                });
            }
            case "weighed" -> SharedLootItem.fixed(generateWeighedFixedItemStack(null));
            case "fixed" -> SharedLootItem.fixed(generateFixedItem(itemTier, null, eliteEntity));
            case "limited", "scalable" -> {
                var candidates = selectedLootSystem.equals("limited") ? limited : CustomItem.getScalableItems();
                CustomItem item = candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
                yield ScalableItemConstructor.rollSharedItem(rewardLevel, itemTier, item, eliteEntity);
            }
            default -> null;
        };
    }

    /**
     * Used for "fake" drops. Currently this means it's used by the SimLootHandler, reason will default to shop.
     *
     * @param itemLevel
     * @param location
     * @param player
     * @return
     */
    public static ItemStack generateLoot(int itemLevel, Location location, Player player) {

         /*
        Handle the odds of an item dropping
         */
        double baseChance = ItemSettingsConfig.getFlatDropRate();
        double dropChanceBonus = ItemSettingsConfig.getLevelIncreaseDropRate() * itemLevel;

        if (ThreadLocalRandom.current().nextDouble() > baseChance + dropChanceBonus) return null;

        var limited = ScalableItemConstructor.eligibleLimitedItems(itemLevel, player);
        HashMap<String, Double> weightedProbability = new HashMap<>();
        if (proceduralItemsOn) weightedProbability.put("procedural", ItemSettingsConfig.getProceduralItemWeight());
        if (customItemsOn) {
            if (weighedItemsExist) weightedProbability.put("weighed", ItemSettingsConfig.getWeighedItemWeight());
            if (fixedItemsExist) if (CustomItem.getFixedItems().containsKey(itemLevel))
                weightedProbability.put("fixed", ItemSettingsConfig.getFixedItemWeight());
            if (!limited.isEmpty()) weightedProbability.put("limited", ItemSettingsConfig.getLimitedItemWeight());
            if (scalableItemsExist) weightedProbability.put("scalable", ItemSettingsConfig.getScalableItemWeight());
        }

        String selectedLootSystem = pickWeighedProbability(weightedProbability);

        if (selectedLootSystem == null) return null;
        switch (selectedLootSystem) {
            case "procedural":
                return dropProcedurallyGeneratedItem(itemLevel, location, player);
            case "weighed":
                return dropWeighedFixedItem(location, player);
            case "fixed":
                return dropFixedItem(location, itemLevel, player);
            case "limited":
                return dropLimitedItem(location, itemLevel, player, limited);
            case "scalable":
                return dropScalableItem(location, itemLevel, player);
        }

        return null;

    }

    public static ItemStack generateItemStack(int itemTier, Player player, EliteEntity eliteEntity) {

        var limited = ScalableItemConstructor.eligibleLimitedItems(itemTier, player);
        HashMap<String, Double> weightedProbability = new HashMap<>();
        if (proceduralItemsOn) weightedProbability.put("procedural", ItemSettingsConfig.getProceduralItemWeight());
        if (customItemsOn) {
            if (weighedItemsExist) weightedProbability.put("weighed", ItemSettingsConfig.getWeighedItemWeight());
            if (fixedItemsExist) if (CustomItem.getFixedItems().containsKey(itemTier))
                weightedProbability.put("fixed", ItemSettingsConfig.getFixedItemWeight());
            if (!limited.isEmpty()) weightedProbability.put("limited", ItemSettingsConfig.getLimitedItemWeight());
            if (scalableItemsExist) weightedProbability.put("scalable", ItemSettingsConfig.getScalableItemWeight());
        }

        String selectedLootSystem = pickWeighedProbability(weightedProbability);

        if (selectedLootSystem == null) return null;
        switch (selectedLootSystem) {
            case "procedural":
                return generateProcedurallyGeneratedItem(itemTier, player, eliteEntity);
            case "weighed":
                return generateWeighedFixedItemStack(player);
            case "fixed":
                return generateFixedItem(itemTier, player, eliteEntity);
            case "limited":
                return generateLimitedItem(itemTier, player, eliteEntity, limited);
            case "scalable":
                return generateScalableItem(itemTier, player, eliteEntity);
        }

        return null;

    }

    public static double setItemTier(int mobTier) {

        double chanceToUpgradeTier = 10 / (double) mobTier * ItemSettingsConfig.getMaximumItemLevel();

        if (ThreadLocalRandom.current().nextDouble() * 100 < chanceToUpgradeTier) return mobTier + 1D;


        double diceRoll = ThreadLocalRandom.current().nextDouble();

        /*
        10% of the time, give an item a tier below what the player is wearing
        40% of the time, give an item of the same tier as what the player is wearing
        50% of the time, give an item better than what the player is wearing
        If you're wondering why this isn't configurable, wonder instead why no one has noticed it isn't before you reading this
         */
        if (diceRoll < 0.10) mobTier -= 2;
        else if (diceRoll < 0.50) mobTier -= 1;

        if (mobTier < 0) mobTier = 0;

        return mobTier;

    }

    public static ItemStack dropWeighedFixedItem(EliteEntity eliteEntity, Player player) {
        ItemStack itemStack = generateWeighedFixedItemStack(player);
        if (deliverDirectly(eliteEntity)) addToInventoryOrDrop(player, itemStack);
        else processPhysicalItem(eliteEntity.getLocation(), itemStack, player);
        return itemStack;
    }


    public static ItemStack dropWeighedFixedItem(Location location, Player player) {
        ItemStack itemStack = generateWeighedFixedItemStack(player);
        if (ItemSettingsConfig.isPutLootDirectlyIntoPlayerInventory()) addToInventoryOrDrop(player, itemStack);
        else processPhysicalItem(location, itemStack, player);
        return itemStack;
    }

    private static HashMap<ItemStack, Double> eligibleWeightedItems(Player player) {
        HashMap<ItemStack, Double> eligible = new HashMap<>();
        for (var entry : CustomItem.getWeighedFixedItems().entrySet()) {
            String id = ItemTagger.getCustomItemId(entry.getKey());
            CustomItem definition = id == null ? null : CustomItem.getCustomItem(id);
            if (definition == null || definition.getItemType() == CustomItem.ItemType.UNIQUE
                    || !definition.getCustomItemsConfigFields().isEnabled()) continue;
            if (player != null && !LootItemPolicy.canReceive(definition, player)) continue;
            eligible.put(entry.getKey(), entry.getValue());
        }
        return eligible;
    }

    private static ItemStack generateWeighedFixedItemStack(Player player) {
        ItemStack selected = WeightedProbability.pick(eligibleWeightedItems(player));
        if (selected == null) return null;
        ItemStack result = selected.clone();
        if (LootItemPolicy.shouldSoulbind(result)) SoulbindEnchantment.addEnchantment(result, player);
        return result;
    }

    /** Cheap command admission, without constructing or delivering any item. */
    public static boolean hasAvailableLoot(int tier, Player player) {
        if (proceduralItemsOn && positiveWeight(ItemSettingsConfig.getProceduralItemWeight())) return true;
        if (!customItemsOn) return false;
        if (weighedItemsExist && positiveWeight(ItemSettingsConfig.getWeighedItemWeight())
                && !eligibleWeightedItems(player).isEmpty()) return true;
        if (fixedItemsExist && positiveWeight(ItemSettingsConfig.getFixedItemWeight())
                && CustomItem.getFixedItems().getOrDefault(tier, new java.util.ArrayList<>()).stream()
                .anyMatch(item -> LootItemPolicy.canReceive(item, player))) return true;
        if (limitedItemsExist && positiveWeight(ItemSettingsConfig.getLimitedItemWeight())
                && !ScalableItemConstructor.eligibleLimitedItems(tier, player).isEmpty()) return true;
        return scalableItemsExist && positiveWeight(ItemSettingsConfig.getScalableItemWeight())
                && CustomItem.getScalableItems().stream().anyMatch(item -> LootItemPolicy.canReceive(item, player));
    }

    private static boolean positiveWeight(double weight) {
        return Double.isFinite(weight) && weight > 0;
    }

    private static ItemStack dropProcedurallyGeneratedItem(int itemLevel, EliteEntity eliteEntity, Player player) {
        ItemStack itemStack = generateProcedurallyGeneratedItem(itemLevel, player, eliteEntity);
        if (deliverDirectly(eliteEntity)) addToInventoryOrDrop(player, itemStack);
        else processPhysicalItem(eliteEntity.getLocation(), itemStack, player);
        return itemStack;
    }

    private static ItemStack dropProcedurallyGeneratedItem(int itemLevel, Location location, Player player) {
        ItemStack itemStack = generateProcedurallyGeneratedItem(itemLevel, player, null);
        if (ItemSettingsConfig.isPutLootDirectlyIntoPlayerInventory()) addToInventoryOrDrop(player, itemStack);
        else processPhysicalItem(location, itemStack, player);
        return itemStack;
    }

    private static ItemStack generateProcedurallyGeneratedItem(int itemLevel, Player player, EliteEntity eliteEntity) {
        return ItemConstructor.constructItem(itemLevel, eliteEntity, player, false);
    }

    private static ItemStack dropScalableItem(EliteEntity eliteEntity, int itemLevel, Player player) {
        ItemStack itemStack = generateScalableItem(itemLevel, player, eliteEntity);
        if (deliverDirectly(eliteEntity)) addToInventoryOrDrop(player, itemStack);
        else processPhysicalItem(eliteEntity.getLocation(), itemStack, player);
        return itemStack;
    }

    private static ItemStack dropScalableItem(Location location, int itemLevel, Player player) {
        ItemStack itemStack = generateScalableItem(itemLevel, player, null);
        if (ItemSettingsConfig.isPutLootDirectlyIntoPlayerInventory()) addToInventoryOrDrop(player, itemStack);
        else processPhysicalItem(location, itemStack, player);
        return itemStack;
    }

    private static ItemStack generateScalableItem(int itemTier, Player player, EliteEntity eliteEntity) {
        return ScalableItemConstructor.randomizeScalableItem(itemTier, player, eliteEntity);
    }

    private static ItemStack dropLimitedItem(EliteEntity eliteEntity, int itemLevel, Player player, java.util.List<CustomItem> limited) {
        ItemStack itemStack = generateLimitedItem(itemLevel, player, eliteEntity, limited);
        if (deliverDirectly(eliteEntity)) addToInventoryOrDrop(player, itemStack);
        else processPhysicalItem(eliteEntity.getLocation(), itemStack, player);
        return itemStack;
    }

    private static ItemStack dropLimitedItem(Location location, int itemTier, Player player, java.util.List<CustomItem> limited) {
        ItemStack itemStack = generateLimitedItem(itemTier, player, null, limited);
        if (ItemSettingsConfig.isPutLootDirectlyIntoPlayerInventory()) addToInventoryOrDrop(player, itemStack);
        else processPhysicalItem(location, itemStack, player);
        return itemStack;
    }

    private static ItemStack generateLimitedItem(int itemTier, Player player, EliteEntity eliteEntity, java.util.List<CustomItem> limited) {
        return ScalableItemConstructor.randomizeLimitedItem(itemTier, player, eliteEntity, limited);
    }

    private static ItemStack dropFixedItem(EliteEntity eliteEntity, int itemTier, Player player) {
        ItemStack itemStack = generateFixedItem(itemTier, player, eliteEntity);
        if (deliverDirectly(eliteEntity)) addToInventoryOrDrop(player, itemStack);
        else processPhysicalItem(eliteEntity.getLocation(), itemStack, player);
        return itemStack;
    }

    private static ItemStack dropFixedItem(Location location, int itemTier, Player player) {
        ItemStack itemStack = generateFixedItem(itemTier, player, null);
        if (ItemSettingsConfig.isPutLootDirectlyIntoPlayerInventory()) addToInventoryOrDrop(player, itemStack);
        else processPhysicalItem(location, itemStack, player);
        return itemStack;
    }

    private static ItemStack generateFixedItem(int itemTier, Player player, EliteEntity eliteEntity) {
        return CustomItem.getFixedItems().get(itemTier).get(ThreadLocalRandom.current().nextInt(CustomItem.getFixedItems().get(itemTier).size())).generateDefaultsItemStack(player, false, eliteEntity);
    }

    private static void addToInventoryOrDrop(Player player, ItemStack itemStack) {
        if (!LootItemPolicy.canReceive(itemStack, player)) return;
        HashMap<Integer, ItemStack> leftOvers = player.getInventory().addItem(itemStack);
        leftOvers.values().forEach(leftOver -> player.getWorld().dropItem(player.getLocation(), leftOver));
    }

    private static void processPhysicalItem(Location location, ItemStack itemStack, Player player) {
        if (!LootItemPolicy.canReceive(itemStack, player)) return;
        Item item = location.getWorld().dropItem(location, itemStack);
        if (item.getItemStack().hasItemMeta() && item.getItemStack().getItemMeta().hasDisplayName()) {
            item.setCustomName(item.getItemStack().getItemMeta().getDisplayName());
            item.setCustomNameVisible(true);
        }
        SoulbindEnchantment.addPhysicalDisplay(item, player);
        RareDropEffect.runEffect(item);
    }

    public static void generateSpecialLoot(Player player, int level, EliteEntity eliteEntity) {
        ItemStack specialItem = generateSpecialLootItem(player, level, eliteEntity);
        if (specialItem == null) return;
        if (deliverDirectly(eliteEntity)) {
            HashMap<Integer, ItemStack> leftOvers = player.getInventory().addItem(specialItem);
            leftOvers.values().forEach(leftOver -> player.getWorld().dropItem(player.getLocation(), leftOver));
        } else {
            Location dropLocation = supplementalDropLocation(eliteEntity, player);
            dropLocation.getWorld().dropItem(dropLocation, specialItem);
        }
    }

    private static ItemStack generateSpecialLootItem(Player player, int level, EliteEntity eliteEntity) {
        CustomItem customItem = WeightedProbability.pickWeighedProbabilityFromCustomItems(SpecialItemSystemsConfig.getSpecialValues());
        if (customItem == null) return null;
        ItemStack specialItem = customItem.generateItemStack(level, player, eliteEntity);
        // The roll is spent rather than repeated, so everything else keeps its odds.
        return isBlankBook(specialItem) ? null : specialItem;
    }

    /** A book whose enchantment is disabled, as Mending is by default, holds nothing and the Enchanter refuses it. */
    private static boolean isBlankBook(ItemStack itemStack) {
        return itemStack != null && itemStack.getItemMeta() instanceof EnchantmentStorageMeta book
                && book.getStoredEnchants().isEmpty() && !EliteEnchantmentItems.isEliteEnchantmentBook(itemStack);
    }

    public static void deliverGeneratedItem(Player player, Location location, ItemStack itemStack) {
        deliverGeneratedItem(player, location, itemStack, ItemSettingsConfig.isPutLootDirectlyIntoPlayerInventory());
    }

    static void deliverGeneratedItem(Player player, EliteEntity source, ItemStack itemStack) {
        deliverGeneratedItem(player, source.getLocation(), itemStack, deliverDirectly(source));
    }

    private static boolean deliverDirectly(EliteEntity source) {
        return ItemSettingsConfig.isPutLootDirectlyIntoPlayerInventory()
                && !isExternalInstance(source);
    }

    private static Location supplementalDropLocation(EliteEntity source, Player player) {
        return isExternalInstance(source) ? source.getLocation() : player.getLocation();
    }

    private static boolean isExternalInstance(EliteEntity source) {
        return source instanceof InstancedBossEntity instance && instance.getDungeonInstance() == null;
    }

    private static void deliverGeneratedItem(Player player, Location location, ItemStack itemStack, boolean direct) {
        if (!LootItemPolicy.canReceive(itemStack, player)) return;
        if (LootItemPolicy.shouldSoulbind(itemStack)) SoulbindEnchantment.addEnchantment(itemStack, player);
        if (direct) {
            HashMap<Integer, ItemStack> leftOvers = player.getInventory().addItem(itemStack);
            leftOvers.values().forEach(leftOver -> player.getWorld().dropItem(player.getLocation(), leftOver));
        } else processPhysicalItem(location, itemStack, player);
    }


    @EventHandler
    public void onDeath(EliteMobDeathEvent event) {
        if (event.getEntityDeathEvent() != null && !event.getEliteEntity().isVanillaLoot())
            event.getEntityDeathEvent().getDrops().clear();
        if (!ItemSettingsConfig.isDoEliteMobsLoot()) return;
        if (!event.getEliteEntity().isEliteLoot()) return;
        if (event.getEliteEntity().getLevel() < 1) return;
        if (event.getEliteEntity().getDamagers().isEmpty()) return;

        generatePlayerLoot(event.getEliteEntity());
    }

}
