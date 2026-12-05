package com.magmaguy.elitemobs.advancedcombat.input;

import com.magmaguy.elitemobs.combatsystem.CombatDamageContext;
import com.magmaguy.elitemobs.advancedcombat.MonotonicTickClock;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassPresentationTheme;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassUiText;
import com.magmaguy.elitemobs.advancedcombat.classes.AbilitySlot;
import com.magmaguy.elitemobs.presentation.actionbar.ActionBarCompositor;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import static com.magmaguy.elitemobs.advancedcombat.presentation.ClassText.ui;

/**
 * Interprets the F-key ability layer without owning combat behavior.
 * F,F selects mobility, F+left-click signature and F+right-click utility.
 * Hotbar inputs also work inside the open chord. Jumping is not a Java chord input.
 * Sneak-double-F toggles
 * the layer outside managed content when permitted. Bedrock has no F-key input, so starting to
 * sneak opens the window for Bedrock players instead, a jump inside it is their mobility, and
 * /em class controls is their toggle.
 */
public final class ClassAbilityInputRouter implements Listener {


    private final Plugin plugin;
    private final ClassAbilityInput input;
    private final ClassControlMode controlMode = new ClassControlMode();
    private final Map<UUID, PendingGesture> pendingGestures = new HashMap<>();
    private final Map<UUID, RecentDispatch> recentDispatches = new HashMap<>();
    private final Set<UUID> dispatchingAbilities = new HashSet<>();
    // Players whose jump key is down, so only a fresh press casts, not a held jump or another key changing.
    private final Set<UUID> heldJumps = new HashSet<>();
    private long nextGestureGeneration;

    public ClassAbilityInputRouter(Plugin plugin, ClassAbilityInput input) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.input = Objects.requireNonNull(input, "input");
    }

    public boolean isGestureOpen(UUID playerId) {
        PendingGesture pending = pendingGestures.get(playerId);
        return pending != null && pending.state().isOpenAt(MonotonicTickClock.currentTick());
    }

    /** Whether this player may currently issue class-ability input. */
    public boolean controlsEnabled(Player player) {
        Objects.requireNonNull(player, "player");
        // Without an outside-content toggle the control mode is just the content check and has no
        // toggle to clear, so run that cheap check before building the active-class snapshot.
        if (!controlMode.outsideToggleOn(player.getUniqueId()))
            return input.controlsAlwaysAvailable(player) && input.hasActiveClass(player);
        return controlsEnabled(player, input.hasActiveClass(player));
    }

    /** Reuses the caller's active-class snapshot within one server-thread operation. */
    public boolean controlsEnabled(Player player, boolean hasActiveClass) {
        return hasActiveClass && controlModeEnabled(Objects.requireNonNull(player, "player"));
    }

    /** Cancels pending gesture timeouts and releases all retained player state. */
    public void shutdown() {
        for (PendingGesture gesture : pendingGestures.values()) gesture.timeoutTask().cancel();
        pendingGestures.clear();
        controlMode.clearAll();
        recentDispatches.clear();
        dispatchingAbilities.clear();
        heldJumps.clear();
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onSwapHands(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        UUID playerId = player.getUniqueId();
        boolean abilityInputReady = input.hasActiveClass(player) && input.fLayerSupported(player);
        ClassControlMode.FAction action = controlMode.pressF(
                playerId,
                MonotonicTickClock.currentTick(),
                player.isSneaking(),
                input.controlsAlwaysAvailable(player),
                input.outsideControlsAllowed(),
                abilityInputReady);
        switch (action) {
            case PASS_THROUGH -> closeGesture(player);
            case TOGGLE_BLOCKED -> {
                // The vanilla swap proceeds; the message only explains why the layer cannot enable.
                closeGesture(player);
                sendControlFeedback(player, action, true);
            }
            case TOGGLED_ON, TOGGLED_OFF -> {
                // Deliberately not cancelled: this second vanilla swap undoes the first tap's swap,
                // so the double-tap leaves the player's hands exactly as they started.
                closeGesture(player);
                input.onControlModeChanged(player);
                sendControlFeedback(player, action, true);
            }
            case OPEN_ABILITIES -> {
                event.setCancelled(true);
                PendingGesture pending = pendingGestures.get(playerId);
                ClassAbilityGestureState state = pending == null
                        ? ClassAbilityGestureState.closed()
                        : pending.state();
                applyGestureTransition(player, state.pressF(
                        MonotonicTickClock.currentTick(), player.isSneaking()));
            }
        }
    }

    /**
     * Starting to sneak opens the ability window for Bedrock players, who have no F key. The sneak itself always
     * goes through, so dialogue, flight, dismounting and sneak enchantments keep it; a sneak another plugin
     * cancelled (dialogue advances this way) opens nothing.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) return;
        Player player = event.getPlayer();
        if (input.fLayerSupported(player) || !controlsEnabled(player)) return;
        applyGestureTransition(player, ClassAbilityGestureState.closed().pressSneak(MonotonicTickClock.currentTick()));
    }

    /** The command form of the outside-content toggle, for players without an F key. */
    public void toggleOutsideControls(Player player) {
        ClassControlMode.FAction action = controlMode.toggle(player.getUniqueId(), input.outsideControlsAllowed());
        closeGesture(player);
        if (action != ClassControlMode.FAction.TOGGLE_BLOCKED) input.onControlModeChanged(player);
        sendControlFeedback(player, action, input.fLayerSupported(player));
    }

    /**
     * A jump inside the Bedrock window casts mobility. Jump is one button on controller, touch and keyboard, where
     * reaching hotbar slot 1 on a controller takes several bumper presses. The jump itself still happens: input
     * events cannot be cancelled and the client already moved. Java players keep F,F.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onJump(PlayerInputEvent event) {
        Player player = event.getPlayer();
        if (!event.getInput().isJump()) {
            heldJumps.remove(player.getUniqueId());
            return;
        }
        if (!heldJumps.add(player.getUniqueId())) return;
        PendingGesture pending = pendingGestures.get(player.getUniqueId());
        if (pending == null || input.fLayerSupported(player)) return;
        applyGestureTransition(player, pending.state().jump(MonotonicTickClock.currentTick()));
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onAbilityHotbarSelection(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        PendingGesture pending = pendingGestures.get(player.getUniqueId());
        if (pending == null) return;

        // The open gesture is the authorization: it was granted at F-time at most one chord window
        // ago. Eligibility that lapsed since then is re-checked by useAbility, which gives feedback
        // instead of silently swallowing the selection.
        ClassAbilityGestureState.Transition transition = pending.state().selectHotbar(
                MonotonicTickClock.currentTick(), event.getNewSlot());
        if (transition.consumesInput()) event.setCancelled(true);
        applyGestureTransition(player, transition);
    }

    /**
     * Chord-window mouse bindings: left click selects signature, right click selects utility.
     *
     * <p>Air-click interact events are born with {@code useInteractedBlock=DENY}, which Bukkit
     * reports as cancelled — {@code ignoreCancelled} would make this handler deaf to air clicks.</p>
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onChordInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        PendingGesture pending = pendingGestures.get(player.getUniqueId());
        long currentTick = MonotonicTickClock.currentTick();
        if (pending == null) {
            // The other-hand half of a click that was consumed this tick must not use its item.
            RecentDispatch recent = recentDispatches.get(player.getUniqueId());
            if (recent != null && recent.serverTick() == currentTick
                    && (event.getAction() == Action.RIGHT_CLICK_AIR
                    || event.getAction() == Action.RIGHT_CLICK_BLOCK))
                event.setCancelled(true);
            return;
        }
        ClassAbilityGestureState.Transition transition = switch (event.getAction()) {
            case LEFT_CLICK_AIR, LEFT_CLICK_BLOCK -> pending.state().leftClick(currentTick);
            case RIGHT_CLICK_AIR, RIGHT_CLICK_BLOCK -> pending.state().rightClick(currentTick);
            default -> null;
        };
        if (transition == null) return;
        if (transition.consumesInput()) event.setCancelled(true);
        applyGestureTransition(player, transition);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChordInteractEntity(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        PendingGesture pending = pendingGestures.get(player.getUniqueId());
        if (pending == null) {
            // A model can translate a consumed block/air click into an entity permission
            // check on the next tick. It must not also open an NPC menu behind the skill.
            RecentDispatch recent = recentDispatches.get(player.getUniqueId());
            if (recent != null && MonotonicTickClock.currentTick() - recent.serverTick() <= 1L)
                event.setCancelled(true);
            return;
        }
        ClassAbilityGestureState.Transition transition =
                pending.state().rightClick(MonotonicTickClock.currentTick());
        if (transition.consumesInput()) event.setCancelled(true);
        applyGestureTransition(player, transition);
    }

    /** Cancels the vanilla melee hit when it selects the chord signature ability. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player)) return;
        if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK
                && event.getCause() != EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK) return;
        if (CombatDamageContext.isPlayerToEliteBypassActive()) return;
        if (dispatchingAbilities.contains(player.getUniqueId())) return;
        PendingGesture pending = pendingGestures.get(player.getUniqueId());
        if (pending != null) {
            ClassAbilityGestureState.Transition transition =
                    pending.state().leftClick(MonotonicTickClock.currentTick());
            if (transition.consumesInput()) event.setCancelled(true);
            applyGestureTransition(player, transition);
            return;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        clearPlayer(player);
        controlMode.clear(player.getUniqueId());
        heldJumps.remove(player.getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        clearPlayer(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        clearPlayer(player);
    }

    private void openGesture(Player player, ClassAbilityGestureState state) {
        UUID playerId = player.getUniqueId();
        closeGesture(player);
        long generation = ++nextGestureGeneration;
        BukkitTask timeout = Bukkit.getScheduler().runTaskLater(plugin,
                () -> expireGesture(playerId, generation),
                state.windowTicks() + 1L);
        pendingGestures.put(playerId, new PendingGesture(state, generation, timeout));
        // A vanilla client sends no slot-change packet when the pressed digit is the already-held
        // slot, so advertise that ability's mirror key (7/8/9) instead of a key that cannot work.
        int heldSlot = player.getInventory().getHeldItemSlot();
        boolean javaKeys = input.fLayerSupported(player);
        ActionBarCompositor.show(
                player,
                ActionBarCompositor.Source.ABILITY_INPUT,
                ChatColor.GRAY + "[" + (javaKeys ? (heldSlot == 0 ? "7" : "1") + "/F" : ui(ClassUiText.INPUT_JUMP)) + "] "
                        + ChatColor.WHITE
                        + input.abilityName(player, AbilitySlot.MOBILITY)
                        + ChatColor.GRAY + "  [" + (javaKeys ? (heldSlot == 1 ? "8" : "2") + "/LMB" : ui(ClassUiText.INPUT_ATTACK)) + "] "
                        + ChatColor.WHITE
                        + input.abilityName(player, AbilitySlot.SIGNATURE)
                        + ChatColor.GRAY + "  [" + (javaKeys ? (heldSlot == 2 ? "9" : "3") + "/RMB" : ui(ClassUiText.INPUT_USE)) + "] "
                        + ChatColor.WHITE
                        + input.abilityName(player, AbilitySlot.UTILITY),
                state.windowTicks() + 1L);
    }

    private void expireGesture(UUID playerId, long generation) {
        PendingGesture gesture = pendingGestures.get(playerId);
        if (gesture == null || gesture.generation() != generation) return;
        pendingGestures.remove(playerId);
        Player player = Bukkit.getPlayer(playerId);
        if (player != null) ActionBarCompositor.clear(player, ActionBarCompositor.Source.ABILITY_INPUT);
    }

    private void closeGesture(Player player) {
        PendingGesture gesture = pendingGestures.remove(player.getUniqueId());
        if (gesture == null) return;
        gesture.timeoutTask().cancel();
        ActionBarCompositor.clear(player, ActionBarCompositor.Source.ABILITY_INPUT);
    }

    private void applyGestureTransition(
            Player player,
            ClassAbilityGestureState.Transition transition) {
        closeGesture(player);
        switch (transition.outcome()) {
            case CHORD_OPENED -> openGesture(player, transition.next());
            case MOBILITY -> dispatch(player, AbilitySlot.MOBILITY);
            case SIGNATURE -> dispatch(player, AbilitySlot.SIGNATURE);
            case UTILITY -> dispatch(player, AbilitySlot.UTILITY);
            case PASS_THROUGH -> {
            }
        }
    }

    private void clearPlayer(Player player) {
        closeGesture(player);
        recentDispatches.remove(player.getUniqueId());
        dispatchingAbilities.remove(player.getUniqueId());
    }

    private boolean controlModeEnabled(Player player) {
        return controlMode.enabled(
                player.getUniqueId(),
                input.controlsAlwaysAvailable(player),
                input.outsideControlsAllowed());
    }

    private static void sendControlFeedback(Player player, ClassControlMode.FAction action, boolean javaKeys) {
        String header = ClassPresentationTheme.gradient(
                ClassPresentationTheme.PURPLE, ui(ClassUiText.CONTROLS_TOGGLE_HEADER));
        String message = switch (action) {
            case TOGGLED_ON -> header + " &8» " + ui(ClassUiText.CONTROLS_TOGGLE_ON) + " &8- " + (javaKeys
                    ? com.magmaguy.elitemobs.advancedcombat.presentation.ClassSkillTutorial.controls()
                    : com.magmaguy.elitemobs.advancedcombat.presentation.ClassSkillTutorial.bedrockControls());
            case TOGGLED_OFF -> header + " &8» " + ui(ClassUiText.CONTROLS_TOGGLE_OFF) + " &8- "
                    + ui(javaKeys ? ClassUiText.CONTROLS_OFF_JAVA : ClassUiText.CONTROLS_OFF_BEDROCK);
            case TOGGLE_BLOCKED -> header + " &8» " + ui(ClassUiText.CONTROLS_TOGGLE_BLOCKED) + " &8- "
                    + ui(ClassUiText.CONTROLS_BLOCKED_REASON);
            default -> null;
        };
        if (message != null)
            player.sendMessage(com.magmaguy.magmacore.util.ChatColorConverter.convert(message));
    }

    private void dispatch(Player player, AbilitySlot abilitySlot) {
        UUID playerId = player.getUniqueId();
        long currentTick = MonotonicTickClock.currentTick();
        RecentDispatch recent = recentDispatches.get(playerId);
        if (recent != null && recent.serverTick() == currentTick && recent.abilitySlot() == abilitySlot) return;
        recentDispatches.put(playerId, new RecentDispatch(currentTick, abilitySlot));
        if (!dispatchingAbilities.add(playerId)) return;
        try {
            input.useAbility(player, abilitySlot);
        } finally {
            dispatchingAbilities.remove(playerId);
        }
    }

    private record PendingGesture(
            ClassAbilityGestureState state,
            long generation,
            BukkitTask timeoutTask) {
    }

    private record RecentDispatch(long serverTick, AbilitySlot abilitySlot) {
    }
}
