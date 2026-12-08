package com.magmaguy.elitemobs.advancedcombat;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.combatsystem.combattag.PlayerCombatState;
import com.magmaguy.elitemobs.config.AdvancedCombatSystemConfig;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassPresentationTheme;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassText;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassUiText;
import com.magmaguy.elitemobs.presentation.actionbar.ActionBarCompositor;
import com.magmaguy.elitemobs.skills.HealthDisplayCoordinator;
import com.magmaguy.elitemobs.skills.HealthPercentagePreserver;
import com.magmaguy.magmacore.util.ChatColorConverter;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Cake;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;

/**
 * Bukkit adapter for the fixed health, hunger, food-healing, and out-of-combat baseline.
 */
public final class AdvancedCombatRuntime implements Listener, PlayerCombatState.Listener {

    private static final String HEALTH_MODIFIER_KEY = "advanced_combat_health";

    private static AdvancedCombatRuntime instance;
    private static Function<Player, String> hudProvider = AdvancedCombatRuntime::defaultHud;

    private final PlayerCombatState combatState;
    private final Map<UUID, PlayerBaseline> activePlayers = new HashMap<>();
    private final AdvancedCombatShutdownPolicy shutdownPolicy = new AdvancedCombatShutdownPolicy();
    private BukkitTask reconciliationTask;
    private BukkitTask hungerEnforcementTask;
    private com.magmaguy.easyminecraftgoals.ammunition.RangedAmmunition rangerAmmunition;

    public AdvancedCombatRuntime(PlayerCombatState combatState) {
        if (instance != null)
            throw new IllegalStateException("[Beta] Advanced Combat System runtime is already initialized.");
        this.combatState = combatState;
        instance = this;
    }

    public static boolean isActive(Player player) {
        return instance != null && AdvancedCombatSystemConfig.isEnabled()
                && AdvancedCombatScope.covers(player)
                && instance.activePlayers.containsKey(player.getUniqueId());
    }

    public static void shutdownIfInitialized() {
        if (instance != null) instance.shutdown();
    }

    /** Keeps the owned max-health modifier in place while /em reload rebuilds the runtime. */
    public static void prepareForSoftReload() {
        if (instance != null) instance.shutdownPolicy.prepareSoftReload();
    }

    public static void installHudProvider(Function<Player, String> provider) {
        hudProvider = Objects.requireNonNull(provider, "provider");
    }

    public static void clearHudProvider() {
        hudProvider = AdvancedCombatRuntime::defaultHud;
    }

    public void start() {
        if (reconciliationTask != null)
            throw new IllegalStateException("[Beta] Advanced Combat System runtime is already running.");
        rangerAmmunition = com.magmaguy.easyminecraftgoals.NMSManager.getAdapter()
                .grantOrdinaryAmmunition(MetadataHandler.PLUGIN, player -> isActive(player)
                        && AdvancedCombatModule.activeClassLineageSnapshot(player.getUniqueId())
                        .map(lineage -> lineage.root().id().equals("ranger")).orElse(false));
        combatState.addListener(this);
        reconciliationTask = Bukkit.getScheduler().runTaskTimer(
                MetadataHandler.PLUGIN,
                this::reconcilePlayers,
                1L,
                AdvancedCombatRules.RECONCILIATION_INTERVAL_TICKS);
        hungerEnforcementTask = Bukkit.getScheduler().runTaskTimer(
                MetadataHandler.PLUGIN,
                this::enforceActiveHunger,
                1L,
                1L);
    }

    public void shutdown() {
        if (rangerAmmunition != null) {
            rangerAmmunition.close();
            rangerAmmunition = null;
        }
        boolean preserveHealth = shutdownPolicy.consumeHealthCleanup()
                == AdvancedCombatShutdownPolicy.HealthCleanup.PRESERVE_FOR_SOFT_RELOAD;
        combatState.removeListener(this);
        if (reconciliationTask != null) {
            reconciliationTask.cancel();
            reconciliationTask = null;
        }
        if (hungerEnforcementTask != null) {
            hungerEnforcementTask.cancel();
            hungerEnforcementTask = null;
        }
        for (UUID playerId : activePlayers.keySet().toArray(UUID[]::new)) {
            Player player = Bukkit.getPlayer(playerId);
            if (player != null) leave(player, preserveHealth);
        }
        activePlayers.clear();
        HandlerList.unregisterAll(this);
        if (instance == this) instance = null;
    }

    private void reconcilePlayers() {
        for (Player player : Bukkit.getOnlinePlayers()) reconcilePlayer(player, false, true);
    }

    private void reconcilePlayer(Player player, boolean enteredNewWorld) {
        reconcilePlayer(player, enteredNewWorld, false);
    }

    private void reconcilePlayer(Player player, boolean enteredNewWorld, boolean periodicHealing) {
        // The health pool, fixed hunger, and out-of-combat regen are reserved for EliteMobs
        // managed/protected worlds, or run in every world under enableInAllWorlds. The
        // outside-worlds class-control toggle must never feed this condition: toggling in a
        // normal world grants ability input only.
        boolean shouldBeActive = AdvancedCombatSystemConfig.isEnabled()
                && AdvancedCombatScope.covers(player);
        boolean isActive = activePlayers.containsKey(player.getUniqueId());
        if (isActive && player.isDead() && AdvancedCombatSystemConfig.isEnabled()
                && AdvancedCombatScope.coversWorldOf(player)) return;
        if (shouldBeActive && !isActive) {
            enter(player);
        } else if (!shouldBeActive && isActive) {
            leave(player);
        } else if (shouldBeActive) {
            maintain(player, periodicHealing);
            if (enteredNewWorld) player.sendMessage(ChatColorConverter.convert(ClassText.ui(ClassUiText.ENTRY_WARNING)));
        }
    }

    private void enter(Player player) {
        AttributeInstance maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealth == null) return;

        // A hard server stop may have serialized our namespaced attribute modifier without the
        // in-memory baseline that normally removes it. Normalize first so the new baseline and
        // health ratio are never derived from an already-expanded value.
        clearPersistedState(player);

        PlayerBaseline baseline = new PlayerBaseline(
                player.getFoodLevel(),
                player.getSaturation(),
                player.getExhaustion());
        activePlayers.put(player.getUniqueId(), baseline);

        boolean healthChanged = updateHealthModifier(player, true);
        HealthDisplayCoordinator.acquire(player, HealthDisplayCoordinator.Owner.ADVANCED_COMBAT);
        AdvancedFoodItems.restorePlayerInventory(player);
        maintainHunger(player);
        if (healthChanged) scheduleHungerRefresh(player);
        renderHud(player);
        player.sendMessage(ChatColorConverter.convert(ClassText.ui(ClassUiText.ENTRY_WARNING)));
        if (AdvancedCombatModule.isInitialized()
                && !AdvancedCombatModule.get().hasActiveClass(player)) {
            player.sendMessage(ChatColorConverter.convert(noClassChatLine()));
            ActionBarCompositor.show(
                    player,
                    ActionBarCompositor.Source.SKILL_FEEDBACK,
                    ChatColorConverter.convert(noClassActionBar()));
        }
    }

    /** The chat line for a player who enters the mode without a class, before colour conversion. */
    static String noClassChatLine() {
        return ClassText.ui(ClassUiText.NO_CLASS_ACTIVE_HINT, "$title",
                ClassPresentationTheme.gradient(ClassPresentationTheme.GOLD, ClassText.ui(ClassUiText.NO_CLASS_ACTIVE)));
    }

    /** The action-bar reminder for a player who enters the mode without a class, before colour conversion. */
    static String noClassActionBar() {
        return ClassText.ui(ClassUiText.NO_CLASS_SHORT_HINT, "$title",
                ClassPresentationTheme.gradient(ClassPresentationTheme.GOLD, ClassText.ui(ClassUiText.NO_CLASS_SHORT)));
    }

    /** The health part of the combat HUD: {@code &cHP 20/40} in English. */
    public static String healthLine(String current, String maximum) {
        return ClassText.ui(ClassUiText.HUD_HEALTH, "$current", current, "$maximum", maximum);
    }

    private void maintain(Player player, boolean periodicHealing) {
        boolean healthChanged = updateHealthModifier(player, true);
        if (periodicHealing && !combatState.isInCombat(player.getUniqueId())) {
            AttributeInstance maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
            if (maxHealth != null && player.getHealth() < maxHealth.getValue()) {
                double healing = maxHealth.getValue()
                        * AdvancedCombatRules.OUT_OF_COMBAT_HEAL_FRACTION_PER_SECOND;
                applyHealing(player, healing, EntityRegainHealthEvent.RegainReason.CUSTOM);
            }
        }
        // Food is no longer rewritten. This only returns stacks rewritten by 10.9.20 and older to
        // vanilla, wherever the player got them from, so they stack with ordinary food again.
        AdvancedFoodItems.restorePlayerInventory(player);
        maintainHunger(player);
        if (healthChanged) scheduleHungerRefresh(player);
        renderHud(player);
    }

    private void leave(Player player) {
        leave(player, false);
    }

    private void leave(Player player, boolean preserveHealth) {
        PlayerBaseline baseline = activePlayers.remove(player.getUniqueId());
        AdvancedFoodItems.restorePlayerInventory(player);
        if (!preserveHealth) updateHealthModifier(player, false);
        HealthDisplayCoordinator.release(player, HealthDisplayCoordinator.Owner.ADVANCED_COMBAT);
        ActionBarCompositor.clear(player, ActionBarCompositor.Source.CLASS_HUD);
        if (baseline == null) return;
        player.setFoodLevel(baseline.foodLevel());
        player.setSaturation(Math.min(baseline.saturation(), baseline.foodLevel()));
        player.setExhaustion(baseline.exhaustion());
        player.sendHealthUpdate();
    }

    /** Removes only state identified by EliteMobs' stable namespaced modifier key. */
    public static void clearPersistedState(Player player) {
        if (!updateHealthModifier(player, false)) return;
        HealthDisplayCoordinator.release(player, HealthDisplayCoordinator.Owner.ADVANCED_COMBAT);
        HealthDisplayCoordinator.clearStaleAdvancedDisplay(player);
        // The original pre-crash hunger baseline cannot be recovered. Full hunger is the least
        // surprising safe handoff back to vanilla and matches the mode's normal OOC guarantee.
        player.setFoodLevel(AdvancedCombatRules.VANILLA_FULL_FOOD_LEVEL);
        player.setSaturation(0F);
        player.setExhaustion(0F);
        player.sendHealthUpdate();
    }

    private static boolean updateHealthModifier(Player player, boolean shouldExist) {
        AttributeInstance maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealth == null) return false;
        NamespacedKey modifierKey = new NamespacedKey(MetadataHandler.PLUGIN, HEALTH_MODIFIER_KEY);
        AttributeModifier existing = maxHealth.getModifiers().stream()
                .filter(modifier -> modifier.getKey().equals(modifierKey))
                .findFirst()
                .orElse(null);
        if (shouldExist == (existing != null)) return false;

        HealthPercentagePreserver.during(player, maxHealth, () -> {
            if (existing != null) maxHealth.removeModifier(existing);
            if (shouldExist) {
                maxHealth.addModifier(new AttributeModifier(
                        modifierKey,
                        AdvancedCombatRules.maxHealthFlatIncrease(),
                        AttributeModifier.Operation.ADD_NUMBER,
                        EquipmentSlotGroup.ANY));
            }
        });
        return true;
    }

    private static void maintainHunger(Player player) {
        if (player.getFoodLevel() != AdvancedCombatRules.FOOD_LEVEL)
            player.setFoodLevel(AdvancedCombatRules.FOOD_LEVEL);
        if (player.getSaturation() != 0F) player.setSaturation(0F);
        if (player.getExhaustion() != 0F) player.setExhaustion(0F);
        AttributeInstance maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        double displayedHealth = player.getHealth();
        if (player.isHealthScaled() && maxHealth != null && maxHealth.getValue() > 0D)
            displayedHealth = player.getHealth() / maxHealth.getValue() * player.getHealthScale();
        player.sendHealthUpdate(
                displayedHealth,
                AdvancedCombatRules.FOOD_LEVEL,
                0F);
    }

    private void enforceActiveHunger() {
        for (UUID playerId : activePlayers.keySet().toArray(UUID[]::new)) {
            Player player = Bukkit.getPlayer(playerId);
            if (player == null || !player.isOnline() || player.isDead()) continue;
            if (!isActive(player)) {
                reconcilePlayer(player, false);
                continue;
            }
            capDamageOverTime(player);
            if (player.getFoodLevel() != AdvancedCombatRules.FOOD_LEVEL
                    || player.getSaturation() != 0F
                    || player.getExhaustion() != 0F)
                maintainHunger(player);
        }
    }

    /** Fixed beta policy, including effects already present when entering a managed world. */
    private static void capDamageOverTime(Player player) {
        if (player.getFireTicks() > 60) player.setFireTicks(60);
        var poison = player.getPotionEffect(org.bukkit.potion.PotionEffectType.POISON);
        if (poison == null || !poison.isInfinite() && poison.getDuration() <= 60) return;
        // Bukkit does not replace an equal-amplifier effect with a shorter duration.
        player.removePotionEffect(poison.getType());
        player.addPotionEffect(new org.bukkit.potion.PotionEffect(poison.getType(), 60,
                poison.getAmplifier(), poison.isAmbient(), poison.hasParticles(), poison.hasIcon()));
    }

    private static void renderHud(Player player) {
        ActionBarCompositor.show(
                player,
                ActionBarCompositor.Source.CLASS_HUD,
                ChatColorConverter.convert(hudProvider.apply(player)));
    }

    private static String defaultHud(Player player) {
        AttributeInstance maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        String current = CombatHealthFormatter.format(player.getHealth());
        String maximum = maxHealth == null
                ? current
                : CombatHealthFormatter.format(maxHealth.getValue());
        return healthLine(current, maximum);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFoodLevelChange(FoodLevelChangeEvent event) {
        if (!(event.getEntity() instanceof Player player) || !isActive(player)) return;
        event.setFoodLevel(AdvancedCombatRules.FOOD_LEVEL);
        scheduleHungerRefresh(player);
    }

    // Not ignoreCancelled: Bukkit reports every right click in the air as cancelled (no block to
    // use), and that is how food is usually eaten.
    @EventHandler(priority = EventPriority.LOWEST)
    public void onFoodUseAttempt(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (!isActive(player)
                || (event.getAction() != Action.RIGHT_CLICK_AIR
                && event.getAction() != Action.RIGHT_CLICK_BLOCK)) return;
        Block clicked = event.getClickedBlock();
        boolean eatingCake = event.getAction() == Action.RIGHT_CLICK_BLOCK
                && clicked != null
                && clicked.getType() == Material.CAKE;
        if (!isFood(event.getItem()) && !eatingCake) return;
        // CraftBukkit fires PlayerInteractEvent before the server evaluates FoodComponent's
        // can-consume predicate, and food is ordinary food that the server refuses at 20 hunger.
        // CakeBlock uses the same hunger gate without a held food item, so it must pass through
        // this preflight too. Reassert the eatable server value here even in PEACEFUL, where the
        // player's own tick otherwise raises it to 20 between scheduler heartbeats.
        player.setFoodLevel(AdvancedCombatRules.FOOD_LEVEL);
        player.setSaturation(0F);
        player.setExhaustion(0F);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onNaturalHealing(EntityRegainHealthEvent event) {
        if (!(event.getEntity() instanceof Player player) || !isActive(player)) return;
        if (event.getRegainReason() == EntityRegainHealthEvent.RegainReason.SATIATED
                || event.getRegainReason() == EntityRegainHealthEvent.RegainReason.REGEN) {
            event.setCancelled(true);
            return;
        }
        scheduleHungerRefresh(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerDamaged(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || !isActive(player)) return;
        if (event.getFinalDamage() > 0D) scheduleHungerRefresh(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFoodConsumed(PlayerItemConsumeEvent event) {
        Player player = event.getPlayer();
        if (!isActive(player)) return;
        double saturation = saturationOf(event.getItem());
        if (saturation <= 0D) return;

        Bukkit.getScheduler().runTask(MetadataHandler.PLUGIN, () -> {
            if (!player.isOnline() || !isActive(player) || player.isDead()) return;
            AttributeInstance maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
            if (maxHealth == null) return;
            double healing = saturation * AdvancedCombatRules.FOOD_SATURATION_TO_HEALTH;
            applyHealing(player, healing, EntityRegainHealthEvent.RegainReason.EATING);
            maintainHunger(player);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCakeConsumed(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (!isActive(player)
                || event.getHand() != EquipmentSlot.HAND
                || event.getAction() != Action.RIGHT_CLICK_BLOCK
                || event.useInteractedBlock() == org.bukkit.event.Event.Result.DENY) return;
        Block clicked = event.getClickedBlock();
        if (clicked == null || clicked.getType() != Material.CAKE
                || !(clicked.getBlockData() instanceof Cake cake)) return;

        int previousBites = cake.getBites();
        int maximumBites = cake.getMaximumBites();
        org.bukkit.Location cakeLocation = clicked.getLocation();
        Bukkit.getScheduler().runTask(MetadataHandler.PLUGIN, () -> {
            if (!player.isOnline() || !isActive(player) || player.isDead()) return;
            Block current = cakeLocation.getBlock();
            boolean sliceConsumed = current.getType() == Material.CAKE
                    ? current.getBlockData() instanceof Cake currentCake
                    && currentCake.getBites() > previousBites
                    : previousBites >= maximumBites;
            if (!sliceConsumed) return;
            applyHealing(
                    player,
                    AdvancedCombatRules.CAKE_SLICE_HEALTH,
                    EntityRegainHealthEvent.RegainReason.EATING);
            maintainHunger(player);
        });
    }

    private static void scheduleHungerRefresh(Player player) {
        Bukkit.getScheduler().runTask(MetadataHandler.PLUGIN, () -> {
            if (player.isOnline() && isActive(player)) maintainHunger(player);
        });
    }

    private static double applyHealing(
            Player player,
            double requestedHealing,
            EntityRegainHealthEvent.RegainReason reason) {
        if (!Double.isFinite(requestedHealing) || requestedHealing <= 0D || player.isDead()) return 0D;
        AttributeInstance maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealth == null) return 0D;
        double missingHealth = Math.max(0D, maxHealth.getValue() - player.getHealth());
        if (missingHealth <= 0D) return 0D;

        EntityRegainHealthEvent event = new EntityRegainHealthEvent(
                player, Math.min(requestedHealing, missingHealth), reason);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled() || !Double.isFinite(event.getAmount()) || event.getAmount() <= 0D) return 0D;

        double before = player.getHealth();
        player.setHealth(Math.min(maxHealth.getValue(), before + event.getAmount()));
        return Math.max(0D, player.getHealth() - before);
    }

    static double saturationOf(ItemStack itemStack) {
        return AdvancedFoodItems.saturationOf(itemStack);
    }

    private static boolean isFood(ItemStack itemStack) {
        return AdvancedFoodItems.isFood(itemStack);
    }

    @Override
    public void onCombatStarted(UUID playerId) {
        Player player = Bukkit.getPlayer(playerId);
        if (player == null || !isActive(player)) return;
        String started = ClassText.ui(ClassUiText.COMBAT_STARTED);
        ActionBarCompositor.show(
                player,
                ActionBarCompositor.Source.COMBAT_TRANSITION,
                ChatColorConverter.convert(started),
                ActionBarCompositor.readingDurationTicks(started));
    }

    @Override
    public void onCombatEnded(UUID playerId) {
        Player player = Bukkit.getPlayer(playerId);
        if (player != null && isActive(player))
            ActionBarCompositor.show(
                    player,
                    ActionBarCompositor.Source.COMBAT_TRANSITION,
                    ChatColorConverter.convert(ClassText.ui(ClassUiText.COMBAT_ENDED)));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(MetadataHandler.PLUGIN, () -> {
            if (instance == this && player.isOnline()) reconcilePlayer(player, false);
        }, 1L);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerChangedWorld(PlayerChangedWorldEvent event) {
        Player player = event.getPlayer();
        // Restore the vanilla baseline before destination-world food or healing
        // events can run. Entering another managed world may wait for its setup.
        if (!AdvancedCombatScope.covers(player)) {
            if (activePlayers.containsKey(player.getUniqueId())) leave(player);
            else AdvancedCombatStateRecovery.reconcile(player);
            return;
        }
        Bukkit.getScheduler().runTask(MetadataHandler.PLUGIN, () -> {
            if (instance == this && player.isOnline()) reconcilePlayer(player, true);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(MetadataHandler.PLUGIN, () -> {
            if (instance != this || !player.isOnline()) return;
            reconcilePlayer(player, false);
            if (player.isOnline() && isActive(player)) scheduleHungerRefresh(player);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (!activePlayers.containsKey(player.getUniqueId())) return;
        // Death replaces Bukkit's FoodData. If the player later leaves the mode, restore that
        // post-respawn vanilla state rather than hunger captured before a previous life.
        activePlayers.put(player.getUniqueId(), new PlayerBaseline(
                AdvancedCombatRules.VANILLA_FULL_FOOD_LEVEL, 5F, 0F));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        if (activePlayers.containsKey(event.getPlayer().getUniqueId())) leave(event.getPlayer());
    }

    private record PlayerBaseline(int foodLevel, float saturation, float exhaustion) {
    }

}
