package com.magmaguy.elitemobs.items.customitems;

import com.magmaguy.elitemobs.api.utils.EliteItemManager;
import com.magmaguy.elitemobs.config.customitems.CustomItemsConfig;
import com.magmaguy.elitemobs.config.customitems.CustomItemsConfigFields;
import com.magmaguy.elitemobs.items.ScalableItemConstructor;
import com.magmaguy.elitemobs.items.customenchantments.SoulbindEnchantment;
import com.magmaguy.elitemobs.items.itemconstructor.ItemConstructor;
import com.magmaguy.elitemobs.items.itemconstructor.ItemConstructionContext;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.magmacore.util.Logger;
import lombok.Getter;
import org.bukkit.Location;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;

public class CustomItem {

    @Getter
    private static final HashMap<String, CustomItem> customItems = new HashMap<>();
    // Used to get loot via commands
    @Getter
    private static final ArrayList<ItemStack> customItemStackList = new ArrayList<>();
    // Used to get loot via custom shop, used for efficiency (avoids the double calc of the lore)
    @Getter
    private static final ArrayList<ItemStack> customItemStackShopList = new ArrayList<>();
    @Getter
    // Used to drop static loot using the weighed chance system
    private static final HashMap<ItemStack, Double> weighedFixedItems = new HashMap<>();
    @Getter
    private static final HashMap<Integer, ArrayList<ItemStack>> tieredLoot = new HashMap<>();
    @Getter
    private static final HashMap<Integer, ArrayList<CustomItem>> fixedItems = new HashMap<>();
    @Getter
    private static final List<CustomItem> scalableItems = new ArrayList<>();
    @Getter
    private static final HashMap<Integer, ArrayList<CustomItem>> limitedItems = new HashMap<>();
    private static final CacheRegenerationLifecycle cacheRegenerationLifecycle = new CacheRegenerationLifecycle();
    private static final Object cacheTaskLock = new Object();
    private static TrackedCacheTask cacheRegenerationTask;
    private static TrackedCacheTask cacheSwapTask;
    @Getter
    private final CustomItemsConfigFields customItemsConfigFields;
    @Getter
    private final HashMap<Enchantment, Integer> enchantments = new HashMap<>();
    @Getter
    private final HashMap<String, Integer> customEnchantments = new HashMap<>();
    @Getter
    private final String permission;
    @Getter
    private List<String> potionEffects = new ArrayList<>();
    @Getter
    private double dropWeight = 0;
    @Getter
    private Scalability scalability;
    @Getter
    private ItemType itemType;
    @Getter
    private int itemLevel = -1;

    /**
     * Generates a CustomItem object. This holds values for limited and dynamic items until a tier is determined for them.
     *
     * @param customItemsConfigFields Config fields upon which the values are based.
     */
    public CustomItem(CustomItemsConfigFields customItemsConfigFields) {
        this(customItemsConfigFields, null);
    }

    public CustomItem(CustomItemsConfigFields customItemsConfigFields, ItemConstructionContext construction) {
        this.customItemsConfigFields = customItemsConfigFields;
        this.itemLevel = customItemsConfigFields.getLevel();
        this.permission = customItemsConfigFields.getPermission();
        // Premade rewards for newer servers can be disabled with no matching Bukkit material.
        if (!customItemsConfigFields.isEnabled() || customItemsConfigFields.getMaterial() == null) return;
        if (construction == null ? isUnavailableWithoutModels(customItemsConfigFields)
                : !construction.modelsEnabled() && requiresModels(customItemsConfigFields)) return;
        if (itemLevel == 0 && customItemsConfigFields.getItemType() != ItemType.CLASS_LOOT)
            itemLevel = (int) EliteItemManager.getItemLevel(new ItemStack(customItemsConfigFields.getMaterial()));
        if (!parseEnchantments()) return;
        parsePotionEffects();
        parseItemType();
        if (itemType == ItemType.CLASS_LOOT) {
            if (customItemsConfigFields.getClassLootFamily() == null) return;
            scalability = Scalability.SCALABLE;
            itemLevel = Math.max(1, customItemsConfigFields.getLevel());
            addCustomItem(customItemsConfigFields.getFilename(), this);
            addCustomItem(this, construction);
            return;
        }
        int sampleLevel = itemLevel;
        ItemStack sample = generateDefaultsItemStack(null, false, null, false, construction);
        if (sample == null) return;
        itemLevel = (int) Math.round(EliteItemManager.getItemLevel(sample));
        if (parseDropWeight()) {
            scalability = Scalability.FIXED;
            if (itemType != ItemType.UNIQUE) addFixedItem(this);
        } else {
            parseScalability();
        }
        addCustomItem(customItemsConfigFields.getFilename(), this);
        // Reuse only an equivalent deterministic sample; derived levels and random rolls retain
        // their construction boundary. Each published cache still owns its own mutable stack.
        ItemStack reusable = sampleLevel == itemLevel && !customItemsConfigFields.isProceduralEnchantments()
                ? sample : null;
        appendCachedItemStacks(this, customItemStackList, customItemStackShopList, tieredLoot,
                weighedFixedItems, construction, reusable);
    }

    public static CustomItem getCustomItem(String fileName) {
        if (!fileName.contains(".yml")) fileName += ".yml";
        if (!customItems.containsKey(fileName))
            return null;
        return customItems.get(fileName);
    }

    /** Missing optional FMM content is unavailable, not an invalid loot reference. */
    public static boolean isUnavailableWithoutModels(String filename) {
        if (filename == null) return false;
        String key = filename.endsWith(".yml") ? filename : filename + ".yml";
        return isUnavailableWithoutModels(CustomItemsConfig.getCustomItems().get(key));
    }

    private static boolean isUnavailableWithoutModels(CustomItemsConfigFields config) {
        if (config == null || org.bukkit.Bukkit.getPluginManager().isPluginEnabled("FreeMinecraftModels"))
            return false;
        return requiresModels(config);
    }

    private static boolean requiresModels(CustomItemsConfigFields config) {
        if (config.getWeaponType() == com.magmaguy.elitemobs.skills.SkillType.STAVES
                || config.getWeaponType() == com.magmaguy.elitemobs.skills.SkillType.WANDS) return true;
        return config.getEnchantments().stream().anyMatch(entry -> entry.startsWith("freeminecraftmodels:"));
    }

    private static void addCustomItem(String fileName, CustomItem customItem) {
        customItems.put(fileName, customItem);
    }

    // Adds custom items to the list used by the getloot GUI
    private static void addCustomItem(CustomItem customItem, ItemConstructionContext construction) {
        ItemStack sample = customItem.generateDefaultsItemStack(null, false, null, false, construction);
        if (sample == null) return;
        customItemStackList.add(sample);
        if (isShopExcluded(customItem.getItemType())) return;
        customItemStackShopList.add(customItem.generateDefaultsItemStack(null, true, null, false, construction));
    }

    public static void addTieredLoot(CustomItem customItem) {
        addTieredLoot(customItem, null);
    }

    private static void addTieredLoot(CustomItem customItem, ItemConstructionContext construction) {
        ItemStack itemStack = customItem.generateDefaultsItemStack(null, false, null, false, construction);
        int itemTier = customItem.getItemLevel();

        if (tieredLoot.get(itemTier) == null)
            tieredLoot.put(itemTier, new ArrayList<>(Collections.singletonList(itemStack)));

        else {
            ArrayList<ItemStack> list = tieredLoot.get(itemTier);
            list.add(itemStack);
            tieredLoot.put(itemTier, list);
        }
    }

    private static void addFixedItem(CustomItem customItem) {
        if (fixedItems.get(customItem.getItemLevel()) == null || fixedItems.get(customItem.getItemLevel()).isEmpty())
            fixedItems.put(customItem.getItemLevel(), new ArrayList<>(Collections.singletonList(customItem)));
        else
            fixedItems.get(customItem.getItemLevel()).add(customItem);
    }

    private static void addLimitedItem(CustomItem customItem) {
        if (limitedItems.get(customItem.getItemLevel()) == null || limitedItems.get(customItem.getItemLevel()).isEmpty())
            limitedItems.put(customItem.getItemLevel(), new ArrayList<>(Collections.singletonList(customItem)));
        else
            limitedItems.get(customItem.getItemLevel()).add(customItem);
    }

    /**
     * Initializes all config items on startup. Needs to run after the config initialization as it relies on those values.
     * <p>
     * FreeMinecraftModels can reload its content at any time, for example when another plugin imports models
     * while the server starts. Items are only built from a capture taken while FMM is not reloading, and a build
     * that a reload overtakes is discarded and built again once FMM has finished.
     */
    public static void initializeCustomItems(BooleanSupplier cancelled) {
        List<CustomItemsConfigFields> configs = List.copyOf(CustomItemsConfig.getCustomItems().values());
        while (true) {
            awaitModels(cancelled);
            ItemConstructionContext construction = captureWhileModelsReady(configs, cancelled);
            // FMM started reloading between the wait and the capture.
            if (construction == null) continue;
            buildCustomItems(configs, construction, cancelled);
            String stale = staleModels(construction, cancelled);
            if (stale == null) return;
            Logger.info("FreeMinecraftModels reloaded its content while EliteMobs was building custom items ("
                    + stale + "); building them again.");
            clearItemRegistries();
        }
    }

    private static void buildCustomItems(List<CustomItemsConfigFields> configs, ItemConstructionContext construction,
                                         BooleanSupplier cancelled) {
        for (CustomItemsConfigFields config : configs) {
            if (cancelled.getAsBoolean()) throw new CancellationException("Item construction cancelled");
            try {
                new CustomItem(config, construction);
            } catch (Exception exception) {
                Logger.warn("Failed to generate custom item " + config.getFilename() + ": " + exception.getMessage());
                exception.printStackTrace();
            }
        }
        if (com.magmaguy.elitemobs.config.AdvancedCombatSystemConfig.isEnabled())
            com.magmaguy.elitemobs.advancedcombat.weapons.AdvancedMagicWeaponItems.register(construction);
    }

    /** Waits on the initialization worker until FMM is not initializing or reloading its content. */
    private static void awaitModels(BooleanSupplier cancelled) {
        boolean announced = false;
        while (!ItemConstructionContext.modelsReady()) {
            if (cancelled.getAsBoolean() || com.magmaguy.elitemobs.MetadataHandler.shutdownRequested)
                throw new CancellationException("Item construction cancelled");
            if (!announced) {
                Logger.info("Waiting for FreeMinecraftModels to finish loading its content before building custom items...");
                announced = true;
            }
            try {
                Thread.sleep(100);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new CancellationException("Item construction worker was interrupted");
            }
        }
    }

    /** Null when FMM began reloading before the capture ran on the server thread. */
    private static ItemConstructionContext captureWhileModelsReady(Collection<CustomItemsConfigFields> configs,
                                                                   BooleanSupplier cancelled) {
        var result = new java.util.concurrent.atomic.AtomicReference<ItemConstructionContext>();
        onServerThread(() -> {
            if (ItemConstructionContext.modelsReady()) result.set(ItemConstructionContext.capture(configs));
        }, cancelled);
        return result.get();
    }

    /**
     * Null when the build can be published. Otherwise the reason an FMM reload made it stale; any other change
     * to the captured dependencies still fails initialization.
     */
    private static String staleModels(ItemConstructionContext construction, BooleanSupplier cancelled) {
        var reason = new java.util.concurrent.atomic.AtomicReference<String>();
        onServerThread(() -> {
            if (!ItemConstructionContext.modelsReady()) {
                reason.set("a reload is in progress");
                return;
            }
            try {
                construction.requireCurrent();
            } catch (ConcurrentModificationException stale) {
                if (!construction.modelsChanged()) throw stale;
                reason.set(stale.getMessage());
            }
        }, cancelled);
        return reason.get();
    }

    /** Forgets everything a stale build registered, returning the registries to their empty startup state. */
    private static void clearItemRegistries() {
        customItems.clear();
        customItemStackList.clear();
        customItemStackShopList.clear();
        weighedFixedItems.clear();
        tieredLoot.clear();
        fixedItems.clear();
        scalableItems.clear();
        limitedItems.clear();
    }

    private static ItemConstructionContext prepareConstruction(Collection<CustomItemsConfigFields> configs,
                                                               BooleanSupplier cancelled) {
        var result = new java.util.concurrent.atomic.AtomicReference<ItemConstructionContext>();
        onServerThread(() -> result.set(ItemConstructionContext.capture(configs)), cancelled);
        return result.get();
    }

    /** Only dependency capture and final publication checks cross to the server thread. */
    private static void onServerThread(Runnable construction, BooleanSupplier cancelled) {
        Runnable guarded = () -> {
            if (cancelled.getAsBoolean() || com.magmaguy.elitemobs.MetadataHandler.shutdownRequested)
                throw new CancellationException("Item construction was cancelled");
            construction.run();
        };
        if (org.bukkit.Bukkit.isPrimaryThread()) {
            guarded.run();
            return;
        }
        Future<?> pending = org.bukkit.Bukkit.getScheduler().callSyncMethod(
                com.magmaguy.elitemobs.MetadataHandler.PLUGIN, () -> { guarded.run(); return null; });
        try {
            while (true) {
                if (cancelled.getAsBoolean() || com.magmaguy.elitemobs.MetadataHandler.shutdownRequested)
                    throw new CancellationException("Item construction was cancelled");
                try {
                    pending.get(1, TimeUnit.SECONDS);
                    return;
                } catch (TimeoutException waitingForServer) {
                    // Recheck the owning initialization/rebuild generation while waiting.
                }
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new CancellationException("Item construction worker was interrupted");
        } catch (ExecutionException failed) {
            if (failed.getCause() instanceof RuntimeException runtime) throw runtime;
            if (failed.getCause() instanceof Error error) throw error;
            throw new IllegalStateException("Item construction failed", failed.getCause());
        } finally {
            if (!pending.isDone()) pending.cancel(false);
        }
    }

    /**
     * Regenerates all cached ItemStacks used for menus and displays.
     * This is needed because on first boot, resource pack models may not be available yet
     * when items are initially generated (due to plugin load order).
     * Call this after all plugins have finished loading to ensure custom skins are applied.
     */
    public static void regenerateCachedItemStacks() {
        // Keep the old caches usable while detached items are rebuilt by the worker.
        CacheRegenerationLifecycle.Attempt<CustomItem> attempt = cacheRegenerationLifecycle.beginIf(
                () -> !com.magmaguy.elitemobs.MetadataHandler.shutdownRequested
                        && com.magmaguy.elitemobs.MetadataHandler.PLUGIN != null
                        && com.magmaguy.elitemobs.MetadataHandler.PLUGIN.isEnabled(),
                () -> customItems.values());
        if (attempt == null) return;

        //Starting a newer rebuild makes any older worker/swap stale.
        cancelTrackedCacheTasks();

        BukkitTask scheduledTask;
        try {
            scheduledTask = org.bukkit.Bukkit.getScheduler().runTaskAsynchronously(
                    com.magmaguy.elitemobs.MetadataHandler.PLUGIN,
                    () -> rebuildCachedItemStacks(attempt));
        } catch (RuntimeException exception) {
            if (cacheRegenerationLifecycle.isCurrent(attempt.generation())
                    && !com.magmaguy.elitemobs.MetadataHandler.shutdownRequested) {
                Logger.warn("Failed to schedule the cached item stack refresh.");
                exception.printStackTrace();
            }
            return;
        }

        if (!trackCacheTask(attempt.generation(), scheduledTask, true))
            scheduledTask.cancel();
    }

    private static void rebuildCachedItemStacks(CacheRegenerationLifecycle.Attempt<CustomItem> attempt) {
        try {
            ItemConstructionContext construction = prepareConstruction(
                    attempt.snapshot().stream().map(CustomItem::getCustomItemsConfigFields).toList(),
                    () -> !cacheRegenerationLifecycle.isCurrent(attempt.generation()));
            ArrayList<ItemStack> rebuiltItemStackList = new ArrayList<>();
            ArrayList<ItemStack> rebuiltItemStackShopList = new ArrayList<>();
            HashMap<Integer, ArrayList<ItemStack>> rebuiltTieredLoot = new HashMap<>();
            HashMap<ItemStack, Double> rebuiltWeighedFixedItems = new HashMap<>();

            try {
                if (!buildCachedItemStacks(
                        attempt,
                        rebuiltItemStackList,
                        rebuiltItemStackShopList,
                        rebuiltTieredLoot,
                        rebuiltWeighedFixedItems, construction))
                    return;
            } catch (Exception exception) {
                //Existing caches are left alone, so the server keeps the items it already had.
                if (cacheRegenerationLifecycle.isCurrent(attempt.generation())
                        && !com.magmaguy.elitemobs.MetadataHandler.shutdownRequested) {
                    Logger.warn("Failed to refresh the cached item stacks; items will keep the appearance they were first built with.");
                    exception.printStackTrace();
                }
                return;
            }

            if (!cacheRegenerationLifecycle.isCurrent(attempt.generation())) return;

            BukkitTask scheduledSwap;
            try {
                scheduledSwap = org.bukkit.Bukkit.getScheduler().runTask(
                        com.magmaguy.elitemobs.MetadataHandler.PLUGIN,
                        () -> applyRebuiltItemStacks(
                                attempt.generation(),
                                rebuiltItemStackList,
                                rebuiltItemStackShopList,
                                rebuiltTieredLoot,
                                rebuiltWeighedFixedItems, construction));
            } catch (RuntimeException exception) {
                if (cacheRegenerationLifecycle.isCurrent(attempt.generation())
                        && !com.magmaguy.elitemobs.MetadataHandler.shutdownRequested) {
                    Logger.warn("Failed to apply the refreshed cached item stacks.");
                    exception.printStackTrace();
                }
                return;
            }

            if (!trackCacheTask(attempt.generation(), scheduledSwap, false))
                scheduledSwap.cancel();
        } catch (Exception exception) {
            if (cacheRegenerationLifecycle.isCurrent(attempt.generation())
                    && !com.magmaguy.elitemobs.MetadataHandler.shutdownRequested) {
                Logger.warn("Failed to prepare cached item construction; existing caches were retained.");
                exception.printStackTrace();
            }
        } finally {
            clearTrackedCacheTask(attempt.generation(), true);
        }
    }

    private static boolean buildCachedItemStacks(CacheRegenerationLifecycle.Attempt<CustomItem> attempt,
                                                 ArrayList<ItemStack> itemStackList,
                                                 ArrayList<ItemStack> itemStackShopList,
                                                 HashMap<Integer, ArrayList<ItemStack>> tieredLootTarget,
                                                 HashMap<ItemStack, Double> weighedFixedItemsTarget, ItemConstructionContext construction) {
        for (CustomItem item : attempt.snapshot()) {
            if (!cacheRegenerationLifecycle.runIfCurrent(attempt.generation(), () -> {
                try {
                    appendCachedItemStacks(item, itemStackList, itemStackShopList,
                            tieredLootTarget, weighedFixedItemsTarget, construction);
                } catch (Exception failure) {
                    throw new IllegalStateException("Failed to rebuild custom item "
                            + item.getCustomItemsConfigFields().getFilename(), failure);
                }
            })) return false;
        }

        return cacheRegenerationLifecycle.isCurrent(attempt.generation());
    }

    private static void appendCachedItemStacks(CustomItem customItem,
                                               ArrayList<ItemStack> itemStackList,
                                               ArrayList<ItemStack> itemStackShopList,
                                               HashMap<Integer, ArrayList<ItemStack>> tieredLootTarget,
                                               HashMap<ItemStack, Double> weighedFixedItemsTarget, ItemConstructionContext construction) {
        appendCachedItemStacks(customItem, itemStackList, itemStackShopList, tieredLootTarget,
                weighedFixedItemsTarget, construction, null);
    }

    private static void appendCachedItemStacks(CustomItem customItem,
                                               ArrayList<ItemStack> itemStackList,
                                               ArrayList<ItemStack> itemStackShopList,
                                               HashMap<Integer, ArrayList<ItemStack>> tieredLootTarget,
                                               HashMap<ItemStack, Double> weighedFixedItemsTarget, ItemConstructionContext construction, ItemStack preparedSample) {
        if (customItem.getCustomItemsConfigFields() == null || !customItem.getCustomItemsConfigFields().isEnabled())
            return;
        if (customItem.getCustomItemsConfigFields().getMaterial() == null) return;

        boolean deterministic = !customItem.getCustomItemsConfigFields().isProceduralEnchantments();
        ItemStack defaultsItemStack = preparedSample != null ? preparedSample
                : customItem.generateDefaultsItemStack(null, false, null, false, construction);

        if (defaultsItemStack == null) return;
        // Regenerate loot menu items
        itemStackList.add(defaultsItemStack);
        if (customItem.getItemType() == ItemType.CLASS_LOOT) return;
        if (!isShopExcluded(customItem.getItemType()))
            itemStackShopList.add(customItem.generateDefaultsItemStack(null, true, null, false, construction));

        // Regenerate tiered loot
        ItemStack itemStack = deterministic ? defaultsItemStack.clone()
                : customItem.generateDefaultsItemStack(null, false, null, false, construction);
        int itemTier = customItem.getItemLevel();
        if (tieredLootTarget.get(itemTier) == null)
            tieredLootTarget.put(itemTier, new ArrayList<>(Collections.singletonList(itemStack)));
        else
            tieredLootTarget.get(itemTier).add(itemStack);

        // Regenerate weighed fixed items
        if (customItem.getItemType() != ItemType.UNIQUE && customItem.getScalability() == Scalability.FIXED
                && customItem.getDropWeight() > 0) {
            ItemStack weighedStack = deterministic ? defaultsItemStack.clone()
                    : customItem.generateDefaultsItemStack(null, false, null, false, construction);
            weighedFixedItemsTarget.put(weighedStack, customItem.getDropWeight());
        }
    }

    private static void applyRebuiltItemStacks(long generation,
                                               ArrayList<ItemStack> rebuiltItemStackList,
                                               ArrayList<ItemStack> rebuiltItemStackShopList,
                                               HashMap<Integer, ArrayList<ItemStack>> rebuiltTieredLoot,
                                               HashMap<ItemStack, Double> rebuiltWeighedFixedItems, ItemConstructionContext construction) {
        try {
            cacheRegenerationLifecycle.runIfCurrent(generation, () -> {
                construction.requireCurrent();
                //Refilled in place inside one main-thread task, so no main-thread reader ever observes a partially built cache. The collections are static final and aliased via their getters, so the references themselves must not be swapped.
                customItemStackList.clear();
                customItemStackList.addAll(rebuiltItemStackList);
                customItemStackShopList.clear();
                customItemStackShopList.addAll(rebuiltItemStackShopList);
                tieredLoot.clear();
                tieredLoot.putAll(rebuiltTieredLoot);
                weighedFixedItems.clear();
                weighedFixedItems.putAll(rebuiltWeighedFixedItems);
            });
        } catch (Exception exception) {
            Logger.warn("Failed to publish refreshed item stacks; existing caches were retained: " + exception.getMessage());
        } finally {
            clearTrackedCacheTask(generation, false);
        }
    }

    /**
     * Invalidates the active rebuild, waits for any currently constructed item to finish,
     * and cancels both the worker and a queued main-thread cache swap.
     */
    public static void shutdownCacheRegeneration() {
        cacheRegenerationLifecycle.cancel();
        cancelTrackedCacheTasks();
    }

    private static boolean trackCacheTask(long generation, BukkitTask task, boolean regenerationTask) {
        return cacheRegenerationLifecycle.runIfCurrent(generation, () -> {
            synchronized (cacheTaskLock) {
                TrackedCacheTask trackedCacheTask = new TrackedCacheTask(generation, task);
                if (regenerationTask)
                    cacheRegenerationTask = trackedCacheTask;
                else
                    cacheSwapTask = trackedCacheTask;
            }
        });
    }

    private static void clearTrackedCacheTask(long generation, boolean regenerationTask) {
        synchronized (cacheTaskLock) {
            TrackedCacheTask trackedCacheTask = regenerationTask ? cacheRegenerationTask : cacheSwapTask;
            if (trackedCacheTask == null || trackedCacheTask.generation() != generation) return;
            if (regenerationTask)
                cacheRegenerationTask = null;
            else
                cacheSwapTask = null;
        }
    }

    private static void cancelTrackedCacheTasks() {
        TrackedCacheTask regenerationTask;
        TrackedCacheTask swapTask;
        synchronized (cacheTaskLock) {
            regenerationTask = cacheRegenerationTask;
            swapTask = cacheSwapTask;
            cacheRegenerationTask = null;
            cacheSwapTask = null;
        }
        if (regenerationTask != null) regenerationTask.task().cancel();
        if (swapTask != null) swapTask.task().cancel();
    }

    private record TrackedCacheTask(long generation, BukkitTask task) {
    }

    public static int limitItemLevel(Player player, int originalLevel) {
        // Skill-based gear restriction now handles equipping, not drops
        // Items drop at their original level
        return originalLevel;
    }

    public Item dropPlayerLoot(Player player, int tier, Location location, EliteEntity eliteEntity) {
        if (!permission.isEmpty() && (player == null || !player.hasPermission(permission))) return null;
        int itemTier = limitItemLevel(player, tier);
        ItemStack itemStack = switch (getScalability()) {
            case LIMITED -> ScalableItemConstructor.constructLimitedItem(itemTier, this, player, eliteEntity);
            case SCALABLE -> ScalableItemConstructor.constructScalableItem(itemTier, this, player, eliteEntity);
            case FIXED -> generateItemStack(itemLevel, player, eliteEntity);
        };
        return dropConstructedLoot(itemStack, player, location);
    }

    public Item dropPlayerLootExact(Player player, int level, Location location, EliteEntity eliteEntity) {
        if (!permission.isEmpty() && (player == null || !player.hasPermission(permission))) return null;
        ItemStack itemStack = generateItemStackExact(level, player, eliteEntity);
        return dropConstructedLoot(itemStack, player, location);
    }

    private Item dropConstructedLoot(ItemStack itemStack, Player player, Location location) {
        if (itemStack == null || itemStack.getType().isAir() || itemStack.getAmount() <= 0) return null;
        Item loot = location.getWorld().dropItem(location, itemStack);
        if (player != null) loot.setOwner(player.getUniqueId());
        SoulbindEnchantment.addPhysicalDisplay(loot, player);
        loot.setCustomName(loot.getItemStack().getItemMeta().getDisplayName());
        loot.setCustomNameVisible(true);
        return loot;
    }

    private boolean parseEnchantments() {
        for (String string : this.customItemsConfigFields.getEnchantments())
            try {
                String name = string.split(",")[0];
                if (name.contains(":") && !name.startsWith("minecraft:")) {
                    com.magmaguy.magmacore.enchantments.EnchantmentDefinition.requireId(name);
                    String[] parts = string.split(",", -1);
                    if (parts.length != 2) throw new IllegalArgumentException("Expected namespaced_id,level");
                    int sharedLevel = Integer.parseInt(parts[1]);
                    if (sharedLevel < 1) throw new IllegalArgumentException("Custom levels must be positive");
                    if (customEnchantments.putIfAbsent(name, sharedLevel) != null)
                        throw new IllegalArgumentException("Duplicate custom enchantment identity " + name);
                    continue;
                }
                if (java.util.Set.of("multicast", "blast_radius", "ignition", "repair", "unbind", "lucky_source", "enchanted_source", "loud_strikes", "critical_strikes", "drilling", "ice_breaker", "summon_wolf", "summon_merchant", "flamethrower", "lightning", "hunter", "earthquake", "plasma_boots", "grappling_hook", "meteor_shower")
                        .contains(name.toLowerCase(Locale.ROOT))) {
                    customItemsConfigFields.setEnabled(false);
                    Logger.info("Custom item " + customItemsConfigFields.getFilename()
                            + " disabled: retired custom enchantment format " + name
                            + ". Author the current namespaced enchantment or consumable role; old formats are not converted.");
                    return false;
                }
                int level = 1;
                try {
                    level = Integer.parseInt(string.split(",")[1]);
                } catch (Exception ex) {
                    Logger.warn("Custom Item Entry " + customItemsConfigFields.getFilename() + " has an invalid enchantment entry.");
                    Logger.warn("Enchantment " + name + " is missing a level.");
                    Logger.warn("Reminder - The correct format for these is [enchantmentName],[level]");
                    Logger.warn("The name should follow the API names and the level should be above 0.");
                    Logger.warn("Defaulting " + name + " to level 1.");
                }

                Enchantment enchantment;
                try {
                    enchantment = Enchantment.getByName(name);
                    if (enchantment == null)
                        throw new Exception("Null enchantment");
                } catch (Exception ex) {
                    Logger.warn("Custom Item Entry " + customItemsConfigFields.getFilename() + " has an invalid enchantment entry.");
                    Logger.warn("Enchantment " + name + " is not a valid enchantment. Check the Spigot API for the correct names!");
                    Logger.warn("The invalid entry will be skipped.");
                    continue;
                }

                enchantments.put(enchantment, level);

            } catch (Exception ex) {
                if (string.contains(":") && !string.startsWith("minecraft:")) {
                    customItemsConfigFields.setEnabled(false);
                    Logger.warn("Custom item " + customItemsConfigFields.getFilename()
                            + " disabled: invalid shared enchantment " + string + ": " + ex.getMessage());
                    return false;
                }
                Logger.warn("Invalid enchantment entry for item " + customItemsConfigFields.getFilename());
                Logger.warn("[" + string + "] is not a valid entry and will be ignored.");
                Logger.warn("Reminder - The correct format for these is [enchantmentName],[level]");
                Logger.warn("The name should follow the API names and the level should be above 0.");
            }
        return true;
    }

    private void parsePotionEffects() {
        this.potionEffects = this.customItemsConfigFields.getPotionEffects();
    }

    private void parseItemType() {
        if (this.customItemsConfigFields.getItemType() == null) {
            this.itemType = ItemType.CUSTOM;
            return;
        }
        this.itemType = customItemsConfigFields.getItemType();
    }

    private boolean parseDropWeight() {
        String configured = customItemsConfigFields.getDropWeight();
        if (configured == null || configured.equalsIgnoreCase("dynamic")) return false;
        dropWeight = Double.parseDouble(configured);
        if (!Double.isFinite(dropWeight) || dropWeight < 0)
            throw new IllegalArgumentException("dropWeight must be finite and nonnegative for " + customItemsConfigFields.getFilename());
        return true;
    }

    private void parseScalability() {
        if (this.customItemsConfigFields.getScalability() == null) {
            this.scalability = Scalability.SCALABLE;
            return;
        }
        this.scalability = customItemsConfigFields.getScalability();
        switch (this.customItemsConfigFields.getScalability()) {
            case FIXED:
                if (!itemType.equals(ItemType.UNIQUE))
                    addFixedItem(this);
                break;
            case LIMITED:
                if (!itemType.equals(ItemType.UNIQUE))
                    addLimitedItem(this);
                break;
            case SCALABLE:
                if (!itemType.equals(ItemType.UNIQUE))
                    scalableItems.add(this);
                break;
            default:
                this.scalability = Scalability.SCALABLE;
                if (!itemType.equals(ItemType.UNIQUE))
                    scalableItems.add(this);
                Logger.warn("Item " + customItemsConfigFields.getFilename() + " does not have a valid scalability type! Defaulting to scalable.");

        }
    }

    public ItemStack generateDefaultsItemStack(Player player, boolean showItemWorth, EliteEntity eliteEntity) {
        return generateDefaultsItemStack(player, showItemWorth, eliteEntity, false);
    }

    public ItemStack generateDefaultsItemStack(Player player, boolean showItemWorth, EliteEntity eliteEntity, boolean bypass) {
        return generateDefaultsItemStack(player, showItemWorth, eliteEntity, bypass, null);
    }

    private ItemStack generateDefaultsItemStack(Player player, boolean showItemWorth, EliteEntity eliteEntity, boolean bypass, ItemConstructionContext construction) {
        if (!bypass && player != null && !permission.isEmpty() && !player.hasPermission(permission)) return null;
        if (itemType == ItemType.CLASS_LOOT) return generateClassLootItem(itemLevel, player, eliteEntity, construction);
        ItemStack itemStack =
                ItemConstructor.constructItem(
                        itemLevel,
                        customItemsConfigFields.getName(),
                        customItemsConfigFields.getMaterial(),
                        com.magmaguy.elitemobs.items.itemconstructor.EnchantmentGenerator.withProceduralEnchantments(
                                itemLevel, customItemsConfigFields, getEnchantments()),
                        com.magmaguy.elitemobs.items.itemconstructor.EnchantmentGenerator.withProceduralCustomEnchantments(
                                itemLevel, customItemsConfigFields, getCustomEnchantments()),
                        getPotionEffects(),
                        customItemsConfigFields.getLore(),
                        eliteEntity,
                        player,
                        showItemWorth,
                        customItemsConfigFields.getCustomModelID(),
                        customItemsConfigFields.getEquipmentModelID(),
                        customItemsConfigFields.isSoulbound(),
                        getCustomItemsConfigFields().getFilename(),
                        customItemsConfigFields.getScriptedItem(),
                        customItemsConfigFields.getWeaponType(),
                        customItemsConfigFields.getFmmItemModel(), construction
                );
        return itemStack;
    }

    public ItemStack generateItemStack(int itemTier, Player player, EliteEntity eliteEntity) {
        if (itemType == ItemType.CLASS_LOOT) return generateClassLootItem(itemTier, player, eliteEntity);
        ItemStack itemStack = null;
        //This can happen when doing drop tables, the loot is not yet assigned to anyone
        if (player != null)
            itemTier = limitItemLevel(player, itemTier);
        switch (this.scalability) {
            case FIXED:
                itemStack = generateDefaultsItemStack(player, false, eliteEntity);
                break;
            case LIMITED:
                itemStack = ScalableItemConstructor.constructLimitedItem(itemTier, this, player, eliteEntity);
                break;
            case SCALABLE:
                itemStack = ScalableItemConstructor.constructScalableItem(itemTier, this, player, eliteEntity);
        }
        return itemStack;
    }

    public ItemStack generateItemStackExact(int itemTier, Player player, EliteEntity eliteEntity) {
        if (itemType == ItemType.CLASS_LOOT) return generateClassLootItem(itemTier, player, eliteEntity);
        ItemStack itemStack = null;
        switch (this.scalability) {
            case FIXED:
                itemStack = generateDefaultsItemStack(player, false, eliteEntity);
                break;
            case LIMITED:
                itemStack = ScalableItemConstructor.constructLimitedItem(itemTier, this, player, eliteEntity);
                break;
            case SCALABLE:
                itemStack = ScalableItemConstructor.constructScalableItem(itemTier, this, player, eliteEntity);
        }
        return itemStack;
    }

    private ItemStack generateClassLootItem(int level, Player player, EliteEntity entity) {
        return generateClassLootItem(level, player, entity, null);
    }

    private ItemStack generateClassLootItem(int level, Player player, EliteEntity entity, ItemConstructionContext construction) {
        var boss = entity instanceof com.magmaguy.elitemobs.mobconstructor.custombosses.CustomBossEntity custom ? custom : null;
        var difficulty = boss == null ? com.magmaguy.elitemobs.config.ClassLootSettingsConfig.defaultDifficulty()
                : com.magmaguy.elitemobs.items.ClassLootCoverage.difficulty(boss);
        var rank = boss == null ? com.magmaguy.elitemobs.config.ClassLootSettingsConfig.Rank.TRASH
                : com.magmaguy.elitemobs.items.ClassLootCoverage.rank(boss);
        return com.magmaguy.elitemobs.items.itemconstructor.ClassLootItemConstructor.construct(this,
                level, difficulty, rank, entity, player, entity == null ? "Elite" : entity.getName(), construction);
    }

    public enum ItemType {
        /**
         * Default. Item enters the random elite drop pool AND is purchasable in
         * shops (CustomShopMenu).
         */
        CUSTOM,
        /**
         * Boss-only / quest-only. Item is excluded from the random elite drop pool
         * AND from shops — it can only be obtained through the explicit drop tables
         * of specific bosses, treasure chests, or quest rewards.
         */
        UNIQUE,
        /**
         * Drops only. Item enters the random elite drop pool just like CUSTOM, but
         * is excluded from shops — players can find it as a normal elite drop but
         * can never simply buy it. Useful for items that should feel earned but
         * don't need to be locked to a specific boss.
         */
        DROPPABLE,
        /** Explicit custom-item candidates for a boss's single class-based equipment roll. */
        CLASS_LOOT
    }

    /**
     * Items of these types are kept out of the shop's randomized inventory
     * ({@link #customItemStackShopList}). Drop-pool eligibility is controlled
     * separately in {@link #parseScalability()}.
     */
    private static boolean isShopExcluded(ItemType type) {
        return type == ItemType.UNIQUE || type == ItemType.DROPPABLE || type == ItemType.CLASS_LOOT;
    }

    public enum Scalability {
        FIXED,
        LIMITED,
        SCALABLE
    }

}
