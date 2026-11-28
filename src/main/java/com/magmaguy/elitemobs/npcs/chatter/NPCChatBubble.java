package com.magmaguy.elitemobs.npcs.chatter;

import com.magmaguy.easyminecraftgoals.internal.FakeText;
import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.npcs.NPCEntity;
import com.magmaguy.elitemobs.pathfinding.patrol.PatrolEditor;
import com.magmaguy.elitemobs.pathfinding.patrol.PatrolService;
import com.magmaguy.elitemobs.utils.VisualDisplay;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

public class NPCChatBubble {

    public NPCChatBubble(String message, NPCEntity npcEntity, Player player) {

        if (!npcEntity.getNPCsConfigFields().isCanTalk()) return;
        if (PatrolService.isActivelyMoving(npcEntity) || PatrolEditor.isEditing(npcEntity)) return;

        if (message == null) return;
        if (npcEntity.getVillager() == null || !npcEntity.getVillager().isValid()) return;
        if (npcEntity.getVillager().hasPotionEffect(PotionEffectType.INVISIBILITY)) return;
        if (npcEntity.getIsTalking()) return;
        npcEntity.startTalkingCooldown();

        int lineCounter = 0;
        Vector towardPlayer = towardPlayer(npcEntity.getVillager().getLocation(), player.getLocation());

        for (String substring : message.split("\\\\n")) {

            Location newLocation = npcEntity.getVillager().getEyeLocation().clone()
                    .add(towardPlayer)
                    .add(new Vector(0, -0.4 - (0.2 * lineCounter), 0));

            FakeText fakeText = VisualDisplay.generateFakeText(newLocation, substring, player);
            if (fakeText == null) return;

            new BukkitRunnable() {
                int counter = 0;
                Location currentLocation = newLocation.clone();

                @Override
                public void run() {
                    if (counter > 20 * 5 || npcEntity.getVillager() == null || !npcEntity.getVillager().isValid()
                            || PatrolService.isActivelyMoving(npcEntity) || PatrolEditor.isEditing(npcEntity)) {
                        fakeText.remove();
                        cancel();
                        return;
                    }
                    currentLocation.add(0, 0.005, 0);
                    fakeText.teleport(currentLocation);
                    counter++;
                }
            }.runTaskTimer(MetadataHandler.PLUGIN, 0, 1);

            lineCounter++;

        }

    }

    /**
     * Half a block from the NPC toward the player, on the horizontal plane. A player standing on the NPC leaves no
     * direction (normalizing it gives NaN), so the bubble then sits in front of the NPC, or on it if it has no facing.
     */
    static Vector towardPlayer(Location npc, Location player) {
        Vector offset = new Vector(player.getX() - npc.getX(), 0, player.getZ() - npc.getZ());
        if (!isUsable(offset)) offset = npc.getDirection().setY(0);
        if (!isUsable(offset)) return new Vector(0, 0, 0);
        return offset.normalize().multiply(0.5);
    }

    private static boolean isUsable(Vector vector) {
        return Double.isFinite(vector.getX()) && Double.isFinite(vector.getZ()) && vector.lengthSquared() > 1.0E-6;
    }

}
