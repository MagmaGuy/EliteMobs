package com.magmaguy.elitemobs.events;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.CustomEventStartEvent;
import com.magmaguy.elitemobs.api.internal.RemovalReason;
import com.magmaguy.elitemobs.config.custombosses.CustomBossesConfig;
import com.magmaguy.elitemobs.config.custombosses.CustomBossesConfigFields;
import com.magmaguy.elitemobs.config.EventsConfig;
import com.magmaguy.elitemobs.config.PeaceBannerConfig;
import com.magmaguy.elitemobs.config.customevents.CustomEventsConfig;
import com.magmaguy.elitemobs.config.customevents.CustomEventsConfigFields;
import com.magmaguy.elitemobs.mobconstructor.custombosses.CustomBossEntity;
import com.magmaguy.elitemobs.peacebanner.PeaceBannerManager;
import com.magmaguy.elitemobs.utils.EventCaller;
import com.magmaguy.magmacore.util.Logger;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.util.Vector;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class ActionEvent extends CustomEvent {

    private static final List<ActionEvent> blueprintEvents = new ArrayList<>();
    private static final Set<UUID> playerCooldowns = new HashSet<>();
    private final double chance;
    private final List<Material> breakableMaterials;
    private Player player;
    private BukkitTask playerCooldownTask;

    public ActionEvent(CustomEventsConfigFields customEventsConfigFields) {
        super(customEventsConfigFields);
        this.chance = customEventsConfigFields.getChance();
        this.breakableMaterials = customEventsConfigFields.getBreakableMaterials();
    }

    public static void shutdown() {
        blueprintEvents.clear();
        playerCooldowns.clear();
    }

    /**
     * Initializes events directly from the configuration files, and keeps a copy to run checks over in order to instantiate
     * events for the server to run
     */
    public static void initializeBlueprintEvents() {
        //The setup also calls this after changing the setting
        blueprintEvents.clear();
        if (!EventsConfig.isActionEventsEnabled()) return;
        for (CustomEventsConfigFields customEventsConfigFields : CustomEventsConfig.getCustomEvents().values()) {
            if (customEventsConfigFields.isEnabled())
                switch (customEventsConfigFields.getEventType()) {
                    case BREAK_BLOCK, FISH, TILL_SOIL:
                        blueprintEvents.add(new ActionEvent(customEventsConfigFields));
                        break;
                    default:
                        break;
                }
        }
    }

    public boolean checkBlockBreakStartConditions(Material material) {
        if (ThreadLocalRandom.current().nextDouble() >= chance) return false;
        return breakableMaterials.contains(material);
    }

    public boolean checkFishStartConditions() {
        return ThreadLocalRandom.current().nextDouble() < chance;
    }

    public boolean checkTillSoilStartConditions() {
        return ThreadLocalRandom.current().nextDouble() < chance;
    }

    public void instantiateEvent(Location location, Player player) {
        if (PeaceBannerConfig.isSuppressEvents() && PeaceBannerManager.isProtected(location)) return;
        UUID playerId = player.getUniqueId();
        if (!playerCooldowns.add(playerId)) return;
        ActionEvent actionEvent = null;
        boolean started = false;
        try {
            actionEvent = new ActionEvent(customEventsConfigFields);
            actionEvent.player = player;
            actionEvent.setEventStartLocation(location);
            CustomEventStartEvent customEventStartEvent = new CustomEventStartEvent(actionEvent);
            new EventCaller(customEventStartEvent);
            if (customEventStartEvent.isCancelled() || !actionEvent.startConditions.areValid()) return;

            List<CustomBossesConfigFields> definitions = new ArrayList<>();
            for (String filename : primaryCustomBossFilenames) {
                CustomBossesConfigFields definition = CustomBossesConfig.getCustomBoss(filename);
                if (definition == null) {
                    Logger.warn("Missing custom boss " + filename + "; cancelled action event " + customEventsConfigFields.getFilename());
                    return;
                }
                definitions.add(definition);
            }
            if (definitions.isEmpty()) {
                Logger.warn("No bosses configured; cancelled action event " + customEventsConfigFields.getFilename());
                return;
            }
            for (CustomBossesConfigFields definition : definitions)
                actionEvent.primaryEliteMobs.add(CustomBossEntity.forEvent(definition));
            for (CustomBossEntity customBossEntity : actionEvent.primaryEliteMobs) {
                customBossEntity.spawn(actionEvent.getEventStartLocation(), false);
                if (!customBossEntity.exists()) {
                    Logger.warn("Boss spawn was refused; cancelled action event " + customEventsConfigFields.getFilename());
                    return;
                }
            }
            actionEvent.start();
            started = true;
        } finally {
            if (!started) {
                playerCooldowns.remove(playerId);
                if (actionEvent != null) actionEvent.rollbackStartup();
            }
        }
    }

    private void rollbackStartup() {
        if (playerCooldownTask != null) playerCooldownTask.cancel();
        if (eventWatchdog != null) eventWatchdog.cancel();
        for (CustomBossEntity boss : primaryEliteMobs) {
            try {
                boss.remove(RemovalReason.OTHER);
            } catch (RuntimeException cleanupFailure) {
                Logger.warn("Failed to remove rejected action-event boss "
                        + boss.getCustomBossesConfigFields().getFilename() + ": " + cleanupFailure.getMessage());
            }
        }
    }

    @Override
    public void startModifiers() {
        UUID playerUUID = player.getUniqueId();
        playerCooldowns.add(playerUUID);
        playerCooldownTask = Bukkit.getScheduler().runTaskLater(MetadataHandler.PLUGIN, () -> playerCooldowns.remove(playerUUID), 20L * 60L * EventsConfig.getActionEventMinimumCooldown());
    }

    @Override
    public void eventWatchdog() {
        //Nothing really for the duration here
    }

    @Override
    public void endModifiers() {
        //No need to track action events
    }

    /** Whether any enabled blueprint uses this trigger; the location checks below are skipped when none does. */
    private static boolean hasBlueprint(EventType eventType) {
        for (ActionEvent actionEvent : blueprintEvents)
            if (actionEvent.eventType.equals(eventType)) return true;
        return false;
    }

    public static class ActionEventEvents implements Listener {
        @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
        public void onBlockBreakEvent(BlockBreakEvent event) {
            if (!hasBlueprint(EventType.BREAK_BLOCK)) return;
            if (playerCooldowns.contains(event.getPlayer().getUniqueId())) return;
            if (!CustomEvent.isLocationValid(event.getBlock().getLocation())) return;
            for (ActionEvent actionEvent : blueprintEvents)
                if (actionEvent.eventType.equals(EventType.BREAK_BLOCK) &&
                        actionEvent.checkBlockBreakStartConditions(event.getBlock().getType()))
                    actionEvent.instantiateEvent(event.getBlock().getLocation().clone().add(new Vector(0.5, 0, 0.5)), event.getPlayer());
        }


        @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
        public void onFishEvent(PlayerFishEvent event) {
            if (event.getCaught() == null) return;
            if (!hasBlueprint(EventType.FISH)) return;
            if (playerCooldowns.contains(event.getPlayer().getUniqueId())) return;
            if (!CustomEvent.isLocationValid(event.getCaught().getLocation())) return;
            for (ActionEvent actionEvent : blueprintEvents)
                if (actionEvent.eventType.equals(EventType.FISH) && actionEvent.checkFishStartConditions())
                    actionEvent.instantiateEvent(event.getCaught().getLocation(), event.getPlayer());
        }

        @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
        public void onTillSoil(PlayerInteractEvent event) {
            if (!event.getAction().equals(Action.RIGHT_CLICK_BLOCK)) return;
            if (event.getClickedBlock() == null) return;
            if (!hasBlueprint(EventType.TILL_SOIL)) return;
            if (playerCooldowns.contains(event.getPlayer().getUniqueId())) return;
            //The cheap hoe and soil checks run before the world, match and WorldGuard location checks
            if (!(event.getPlayer().getInventory().getItemInMainHand().getType().equals(Material.DIAMOND_HOE) ||
                    event.getPlayer().getInventory().getItemInMainHand().getType().equals(Material.IRON_HOE) ||
                    event.getPlayer().getInventory().getItemInMainHand().getType().equals(Material.GOLDEN_HOE) ||
                    event.getPlayer().getInventory().getItemInMainHand().getType().equals(Material.STONE_HOE) ||
                    event.getPlayer().getInventory().getItemInMainHand().getType().equals(Material.WOODEN_HOE) ||
                    event.getPlayer().getInventory().getItemInMainHand().getType().equals(Material.NETHERITE_HOE)))
                return;
            if (!(event.getClickedBlock().getType().equals(Material.DIRT) ||
                    event.getClickedBlock().getType().equals(Material.GRASS_BLOCK))) return;
            Location location = event.getClickedBlock().getLocation().clone().add(new Vector(0.5, 1, 0.5));
            if (!CustomEvent.isLocationValid(location)) return;
            for (ActionEvent actionEvent : blueprintEvents)
                if (actionEvent.eventType.equals(EventType.TILL_SOIL) && actionEvent.checkTillSoilStartConditions())
                    actionEvent.instantiateEvent(location, event.getPlayer());
        }
    }
}
