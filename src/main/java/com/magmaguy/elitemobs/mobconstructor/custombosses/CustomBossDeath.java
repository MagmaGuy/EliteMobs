package com.magmaguy.elitemobs.mobconstructor.custombosses;

import com.magmaguy.elitemobs.announcements.InstancedBossAudience;
import com.magmaguy.elitemobs.api.EliteMobDeathEvent;
import com.magmaguy.elitemobs.combatsystem.ScaledCombatRewardResolver;
import com.magmaguy.elitemobs.config.MobCombatSettingsConfig;
import com.magmaguy.elitemobs.ondeathcommands.OnDeathCommands;
import com.magmaguy.elitemobs.thirdparty.discordsrv.DiscordSRVAnnouncement;
import com.magmaguy.magmacore.util.ChatColorConverter;
import com.magmaguy.magmacore.util.Round;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;

import java.util.*;

public class CustomBossDeath implements Listener {

    private static void doLoot(CustomBossEntity customBossEntity) {
        if (customBossEntity.isTriggeredAntiExploit()) return;
        com.magmaguy.elitemobs.items.ClassLootCoverage.dropLoot(customBossEntity);
        if (customBossEntity.customBossesConfigFields.getUniqueLootList() == null ||
                customBossEntity.customBossesConfigFields.getUniqueLootList().isEmpty()) return;

        // Get locked out players for instanced bosses
        Set<Player> lockedOutPlayers = Set.of();
        if (customBossEntity instanceof InstancedBossEntity instancedBoss) {
            lockedOutPlayers = instancedBoss.getLockoutPlayers();
        }

        for (Player player : customBossEntity.getDamagers().keySet()) {
            // Skip loot for locked out players
            if (lockedOutPlayers.contains(player)) continue;
            dropLoot(player, customBossEntity);
        }
        for (Player player : com.magmaguy.elitemobs.parties.PartyManager.expandSharedCreditParticipants(
                customBossEntity.getDamagers().keySet(), customBossEntity)) {
            if (lockedOutPlayers.contains(player) || customBossEntity.getDamagers().containsKey(player)) continue;
            dropLoot(player, customBossEntity, true);
        }
    }

    public static void dropLoot(Player player, CustomBossEntity customBossEntity) {
        dropLoot(player, customBossEntity, false);
    }

    private static void dropLoot(Player player, CustomBossEntity boss, boolean materialsOnly) {
        int rewardLevel = ScaledCombatRewardResolver.getRewardLevel(boss, player);
        boss.customBossesConfigFields.getCustomLootTable().bossDrop(player, rewardLevel, boss.getLocation(), boss, materialsOnly);
    }

    /** A boss inside a dungeon instance tells that instance's players only; every other boss tells the server. */
    private static void sendPublicDeathLine(CustomBossEntity customBossEntity, String line) {
        InstancedBossAudience.send(customBossEntity, line, () -> Bukkit.broadcastMessage(line));
    }

    static void doDeathMessage(CustomBossEntity customBossEntity) {
        if (!MobCombatSettingsConfig.isEnableDeathMessages()) return;

        //Do death message
        StringBuilder playersList = new StringBuilder();
        StringBuilder playersNameList = new StringBuilder();
        for (Player player : customBossEntity.getDamagers().keySet()) {
            if (playersList.length() == 0) {
                playersList.append(player.getDisplayName());
                playersNameList.append(player.getName());
            } else {
                playersList.append(", &f").append(player.getDisplayName());
                playersNameList.append(", ").append(player.getName());
            }
        }

        playersList = new StringBuilder(ChatColorConverter.convert(playersList.toString()));

        if (customBossEntity.hasDamagers())
            if (customBossEntity.customBossesConfigFields.getDeathMessages() != null &&
                    !customBossEntity.customBossesConfigFields.getDeathMessages().isEmpty()) {
                Player topDamager = null, secondDamager = null, thirdDamager = null;

                HashMap<Player, Double> sortedMap = sortByComparator(customBossEntity.getDamagers(), false);

                Iterator<Player> sortedMapIterator = sortedMap.keySet().iterator();
                for (int i = 1; i < 4; i++) {
                    if (i > sortedMap.size())
                        break;
                    Player nextPlayer = sortedMapIterator.next();
                    switch (i) {
                        case 1:
                            topDamager = nextPlayer;
                            break;
                        case 2:
                            secondDamager = nextPlayer;
                            break;
                        case 3:
                            thirdDamager = nextPlayer;
                            break;
                    }
                }

                for (String line : customBossEntity.customBossesConfigFields.getDeathMessages()) {
                    String string = line;
                    if (string.contains("$damager1Name"))
                        if (topDamager != null)
                            string = string.replace("$damager1Name", topDamager.getName());
                        else
                            string = "";
                    if (string.contains("$damager1name"))
                        if (topDamager != null)
                            string = string.replace("$damager1name", topDamager.getDisplayName());
                        else
                            string = "";
                    if (string.contains("$damager1damage"))
                        if (topDamager != null)
                            string = string.replace("$damager1damage",
                                    Round.twoDecimalPlaces(customBossEntity.getDamagers().get(topDamager)) + "");
                        else
                            string = "";
                    if (string.contains("$damager2Name"))
                        if (secondDamager != null)
                            string = string.replace("$damager2Name", secondDamager.getName());
                        else
                            string = "";
                    if (string.contains("$damager2name"))
                        if (secondDamager != null)
                            string = string.replace("$damager2name", secondDamager.getDisplayName());
                        else
                            string = "";
                    if (string.contains("$damager2damage"))
                        if (secondDamager != null)
                            string = string.replace("$damager2damage",
                                    Round.twoDecimalPlaces(customBossEntity.getDamagers().get(secondDamager)) + "");
                        else
                            string = "";
                    if (string.contains("$damager3Name"))
                        if (thirdDamager != null)
                            string = string.replace("$damager3Name", thirdDamager.getName());
                        else
                            string = "";
                    if (string.contains("$damager3name"))
                        if (thirdDamager != null)
                            string = string.replace("$damager3name", thirdDamager.getDisplayName());
                        else
                            string = "";
                    if (string.contains("$damager3damage"))
                        if (thirdDamager != null)
                            string = string.replace("$damager3damage",
                                    Round.twoDecimalPlaces(customBossEntity.getDamagers().get(thirdDamager)) + "");
                        else
                            string = "";
                    if (string.contains("$playersName"))
                        string = string.replace("$playersName", playersNameList.toString());
                    if (string.contains("$players"))
                        string = string.replace("$players", playersList.toString());
                    // Emptied because nobody took that place. Lines the file leaves blank are still sent.
                    if (string.isEmpty() && !line.isEmpty()) continue;
                    if (customBossEntity.customBossesConfigFields.getAnnouncementPriority() > 0)
                        sendPublicDeathLine(customBossEntity, ChatColorConverter.convert(string));
                    if (string.length() > 0)
                        if (customBossEntity.customBossesConfigFields.getAnnouncementPriority() > 2)
                            new DiscordSRVAnnouncement(ChatColorConverter.convert(string));
                        else if (customBossEntity.customBossesConfigFields.getAnnouncementPriority() < 1)
                            for (Player player : customBossEntity.getDamagers().keySet())
                                player.sendMessage(ChatColorConverter.convert(string));
                }

                for (Player player : Bukkit.getOnlinePlayers())
                    if (customBossEntity.getDamagers().containsKey(player))
                        player.sendMessage(
                                        MobCombatSettingsConfig.getBossKillParticipationMessage().replace(
                                                "$playerDamage",
                                                Round.twoDecimalPlaces(customBossEntity.getDamagers().get(player)) + ""));

            } else {
                if (customBossEntity.customBossesConfigFields.getDeathMessage() != null
                        && !customBossEntity.customBossesConfigFields.getDeathMessage().isEmpty()) {
                    String deathMsg = customBossEntity.customBossesConfigFields.getDeathMessage()
                            .replace("$playersName", playersNameList.toString())
                            .replace("$players", playersList.toString());
                    if (customBossEntity.customBossesConfigFields.getAnnouncementPriority() == 0)
                        for (Player player : customBossEntity.getDamagers().keySet())
                            player.sendMessage(ChatColorConverter.convert(deathMsg));
                    if (customBossEntity.customBossesConfigFields.getAnnouncementPriority() > 0)
                        sendPublicDeathLine(customBossEntity, ChatColorConverter.convert(deathMsg));
                    if (customBossEntity.customBossesConfigFields.getAnnouncementPriority() > 2)
                        new DiscordSRVAnnouncement(ChatColorConverter.convert(deathMsg));
                }
            }
    }

    //sorts damagers
    private static HashMap<Player, Double> sortByComparator(Map<Player, Double> unsortMap, final boolean order) {

        List<Map.Entry<Player, Double>> list = new LinkedList<Map.Entry<Player, Double>>(unsortMap.entrySet());

        // Sorting the list based on values
        Collections.sort(list, new Comparator<Map.Entry<Player, Double>>() {
            public int compare(Map.Entry<Player, Double> o1,
                               Map.Entry<Player, Double> o2) {
                if (order)
                    return o1.getValue().compareTo(o2.getValue());
                else
                    return o2.getValue().compareTo(o1.getValue());
            }
        });

        // Maintaining insertion order with the help of LinkedList
        HashMap<Player, Double> sortedMap = new LinkedHashMap<Player, Double>();
        for (Map.Entry<Player, Double> entry : list)
            sortedMap.put(entry.getKey(), entry.getValue());

        return sortedMap;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEliteMobDeath(EliteMobDeathEvent event) {
        if (!(event.getEliteEntity() instanceof CustomBossEntity customBossEntity)) return;

        doLoot(customBossEntity);
        doDeathMessage(customBossEntity);

        //untrack from trackable custom bosses
        CustomBossEntity.trackableCustomBosses.remove(customBossEntity);

        if (customBossEntity.customBossesConfigFields.getOnDeathCommands() != null &&
                !customBossEntity.customBossesConfigFields.getOnDeathCommands().isEmpty())
            OnDeathCommands.parseConsoleCommand(customBossEntity.customBossesConfigFields.getOnDeathCommands(), event);

        //Ender Dragons end without an entity death, so they have no vanilla drops to remove
        if (!customBossEntity.customBossesConfigFields.isDropsVanillaLoot() && event.getEntityDeathEvent() != null) {
            event.getEntityDeathEvent().setDroppedExp(0);
            for (ItemStack itemStack : event.getEntityDeathEvent().getDrops())
                itemStack.setAmount(0);
        }

    }

}
