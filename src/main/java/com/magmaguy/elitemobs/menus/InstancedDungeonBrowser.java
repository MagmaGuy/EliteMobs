package com.magmaguy.elitemobs.menus;

import com.magmaguy.elitemobs.commands.DungeonCommands;
import com.magmaguy.elitemobs.config.DungeonsConfig;
import com.magmaguy.elitemobs.config.menus.premade.PlayerStatusMenuConfig;
import com.magmaguy.elitemobs.dungeons.EMPackage;
import com.magmaguy.elitemobs.dungeons.WorldInstancedDungeonPackage;
import com.magmaguy.elitemobs.instanced.MatchInstance;
import com.magmaguy.elitemobs.instanced.dungeons.DungeonInstance;
import com.magmaguy.magmacore.util.ItemStackGenerator;
import com.magmaguy.magmacore.util.Logger;
import lombok.Getter;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.*;

public class InstancedDungeonBrowser extends EliteMenu {
    private static final HashMap<Inventory, InstancedDungeonBrowser> inventories = new HashMap<>();
    private static final int BACK_SLOT = 17;

    public static void shutdown() {
        EliteMenu.closeViewers(inventories.keySet());
        inventories.clear();
    }

    /** The second row, up to the back button, only fills when there are more than nine difficulties. */
    static final List<Integer> DIFFICULTY_SLOTS = List.of(2, 4, 6, 0, 8, 1, 3, 5, 7, 9, 10, 11, 12, 13, 14, 15, 16);
    static final int FIRST_ROW = 9;
    private final List<String> difficultyNames = new ArrayList<>();
    private final List<Integer> validSlots = new ArrayList<>(List.of(18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30,
            31, 32, 33, 34, 35, 36, 37, 38, 39, 40, 41, 42, 43, 44, 45, 46, 47, 48, 49, 50, 51, 52, 53));
    @Getter
    private final EMPackage emPackage;
    private final DungeonCommands.TeleportMenuSource teleportMenuSource;
    private List<DungeonInstance> instancesList;

    public InstancedDungeonBrowser(Player player, String instancedDungeonName) {
        this(player, instancedDungeonName, DungeonCommands.TeleportMenuSource.NONE);
    }

    public InstancedDungeonBrowser(Player player, String instancedDungeonName,
                                   DungeonCommands.TeleportMenuSource teleportMenuSource) {
        EMPackage emPackage = EMPackage.getEmPackages().get(instancedDungeonName);
        this.emPackage = emPackage;
        this.teleportMenuSource = teleportMenuSource;
        if (!(emPackage instanceof WorldInstancedDungeonPackage)) {
            player.sendMessage(DungeonsConfig.getInvalidInstancedDungeonMessage());
            return;
        }
        Set<DungeonInstance> dungeonInstances = new HashSet<>();
        DungeonInstance.getDungeonInstances().forEach(instance -> {
            // Defunct instances linger in the registry while their world awaits
            // deletion and read as WAITING; listing them offered ghost lobbies.
            if (instance.getContentPackagesConfigFields().getFilename().equals(instancedDungeonName)
                    && !instance.isDefunct())
                dungeonInstances.add(instance);
        });
        instancesList = new ArrayList<>(dungeonInstances);
        difficultyNames.addAll(difficultyNames(emPackage));
        int slots;
        if (dungeonInstances.isEmpty()) slots = hasBackButton() || difficultyNames.size() > FIRST_ROW ? 18 : 9;
        else slots = 54;
        Inventory inventory = Bukkit.createInventory(player, slots);
        int difficultyCounter = 0;
        for (String difficultyName : difficultyNames) {
            List<String> description = new ArrayList<>();
            for (String string : DungeonsConfig.getInstancedDungeonDescription())
                description.add(string.replace("$dungeonName", emPackage.getContentPackagesConfigFields().getName()));
            inventory.setItem(DIFFICULTY_SLOTS.get(difficultyCounter), ItemStackGenerator.generateItemStack(Material.GREEN_STAINED_GLASS_PANE,
                    difficultyTitle(emPackage, difficultyName),
                    description));

            difficultyCounter++;
        }

        for (int i = 0; i < instancesList.size() && i < validSlots.size(); i++) {
            ItemStack itemStack = null;
            if (instancesList.get(i).getState().equals(MatchInstance.InstancedRegionState.WAITING))
                itemStack = playerItem(instancesList.get(i));
            else if (DungeonsConfig.isAllowSpectatorsInInstancedContent())
                itemStack = spectatorItem(instancesList.get(i));
            if (itemStack != null)
                inventory.setItem(validSlots.get(i), itemStack);
        }
        if (hasBackButton())
            inventory.setItem(BACK_SLOT, PlayerStatusMenuConfig.getBackItem());
        player.openInventory(inventory);
        inventories.put(inventory, this);
    }

    /** One name per button. A dungeon without difficulties has a single run, which has no name. */
    static List<String> difficultyNames(EMPackage emPackage) {
        List<Map<String, Object>> difficulties = emPackage.getContentPackagesConfigFields().getDifficulties();
        if (difficulties == null || difficulties.isEmpty()) return Collections.singletonList(null);
        if (difficulties.size() > DIFFICULTY_SLOTS.size())
            Logger.warn("Dungeon " + emPackage.getContentPackagesConfigFields().getFilename() + " has " + difficulties.size()
                    + " difficulties. Its menu only shows the first " + DIFFICULTY_SLOTS.size() + ".");
        return difficulties.stream().limit(DIFFICULTY_SLOTS.size())
                .map(difficulty -> String.valueOf(difficulty.get("name"))).toList();
    }

    static String difficultyTitle(EMPackage emPackage, String difficultyName) {
        return difficultyName == null ? emPackage.getContentPackagesConfigFields().getName()
                : DungeonsConfig.getInstancedDungeonTitle().replace("$difficulty", difficultyName);
    }

    private boolean hasBackButton() {
        return teleportMenuSource != DungeonCommands.TeleportMenuSource.NONE;
    }

    private ItemStack spectatorItem(DungeonInstance dungeonInstance) {
        List<String> players = new ArrayList<>();
        players.add(DungeonsConfig.getDungeonBrowserPlayersLabel());
        dungeonInstance.getPlayers().forEach(player -> players.add(DungeonsConfig.getDungeonBrowserPlayerEntryFormat().replace("$playerName", player.getDisplayName())));
        return ItemStackGenerator.generateItemStack(
                Material.ORANGE_STAINED_GLASS_PANE,
                DungeonsConfig.getDungeonJoinAsSpectatorText().replace("$dungeonName", dungeonInstance.getContentPackagesConfigFields().getName()),
                players);
    }

    private ItemStack playerItem(DungeonInstance dungeonInstance) {
        List<String> players = new ArrayList<>();
        players.add(DungeonsConfig.getDungeonBrowserPlayersLabel());
        dungeonInstance.getPlayers().forEach(player -> players.add(DungeonsConfig.getDungeonBrowserPlayerEntryFormat().replace("$playerName", player.getDisplayName())));
        return ItemStackGenerator.generateItemStack(
                Material.GREEN_STAINED_GLASS_PANE,
                DungeonsConfig.getDungeonJoinAsPlayerText().replace("$dungeonName", dungeonInstance.getContentPackagesConfigFields().getName()),
                players);
    }

    public static class InstancedDungeonBrowserEvents implements Listener {
        @EventHandler
        public void onInventoryInteract(InventoryClickEvent event) {
            if (!isEliteMenu(event, inventories.keySet())) return;
            event.setCancelled(true);
            if (!isTopMenu(event)) return;
            if (event.getCurrentItem() == null || event.getCurrentItem().getType().equals(Material.AIR)) return;
            InstancedDungeonBrowser instancedDungeonBrowser = inventories.get(event.getInventory());

            if (instancedDungeonBrowser.hasBackButton() && event.getSlot() == BACK_SLOT) {
                event.getWhoClicked().closeInventory();
                DungeonCommands.reopenTeleportBrowser((Player) event.getWhoClicked(), instancedDungeonBrowser.teleportMenuSource,
                        instancedDungeonBrowser.emPackage);
                return;
            }

            event.getWhoClicked().closeInventory();

            //Case for creating a new instance
            if (DIFFICULTY_SLOTS.contains(event.getSlot())) {
                DungeonInstance.setupInstancedDungeon((Player) event.getWhoClicked(),
                        instancedDungeonBrowser.getEmPackage().getContentPackagesConfigFields().getFilename(),
                        instancedDungeonBrowser.difficultyNames.get(DIFFICULTY_SLOTS.indexOf(event.getSlot())));
            } else {
                DungeonInstance dungeonInstance = instancedDungeonBrowser.instancesList.get(instancedDungeonBrowser.validSlots.indexOf(event.getSlot()));
                // The instance can die between menu render and click; re-check.
                if (dungeonInstance.isDefunct())
                    event.getWhoClicked().sendMessage(DungeonsConfig.getMatchAlreadyEndedMessage());
                else switch (dungeonInstance.getState()) {
                    case ONGOING, STARTING -> {
                        if (DungeonsConfig.isAllowSpectatorsInInstancedContent())
                            dungeonInstance.addSpectator((Player) event.getWhoClicked(), false);
                    }
                    case WAITING -> dungeonInstance.requestPartyEntry((Player) event.getWhoClicked());
                    case COMPLETED, COMPLETED_VICTORY, COMPLETED_DEFEAT ->
                            event.getWhoClicked().sendMessage(DungeonsConfig.getMatchAlreadyEndedMessage());
                }
            }
        }

        @EventHandler
        public void onClose(InventoryCloseEvent event) {
            inventories.remove(event.getInventory());
        }
    }
}
