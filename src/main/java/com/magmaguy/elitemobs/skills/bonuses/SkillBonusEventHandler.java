package com.magmaguy.elitemobs.skills.bonuses;

import com.magmaguy.elitemobs.api.EliteMobDamagedByPlayerEvent;
import com.magmaguy.elitemobs.api.PlayerDataLoadedEvent;
import com.magmaguy.elitemobs.api.PlayerDamagedByEliteMobEvent;
import com.magmaguy.elitemobs.config.SkillsConfig;
import com.magmaguy.elitemobs.skills.ArmorSkillHealthBonus;
import com.magmaguy.elitemobs.skills.CombatLevelDisplay;
import com.magmaguy.elitemobs.playerdata.database.PlayerData;
import com.magmaguy.elitemobs.skills.SkillXPBar;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.WeaponIdentityResolver;
import com.magmaguy.elitemobs.skills.bonuses.skills.armor.IronStanceSkill;
import com.magmaguy.elitemobs.skills.bonuses.skills.bows.OverdrawSkill;
import com.magmaguy.elitemobs.skills.bonuses.skills.crossbows.SteadyAimSkill;
import com.magmaguy.elitemobs.skills.bonuses.skills.hoes.GrimReachSkill;
import com.magmaguy.elitemobs.skills.bonuses.skills.spears.LongReachSkill;
import com.magmaguy.elitemobs.skills.bonuses.skills.spears.PolearmMasterySkill;
import com.magmaguy.elitemobs.skills.bonuses.skills.swords.FlurrySkill;
import com.magmaguy.elitemobs.skills.bonuses.skills.swords.PoiseSkill;
import com.magmaguy.elitemobs.skills.bonuses.skills.swords.SwiftStrikesSkill;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;

import java.util.UUID;

/**
 * Central event handler for processing skill bonuses.
 * <p>
 * Delegates to the unified applySkillBonuses() methods on the event classes
 * for clean, centralized skill bonus processing.
 */
public class SkillBonusEventHandler implements Listener {

    public SkillBonusEventHandler() {
        // Register ourselves as listener
    }

    /**
     * Handles player receiving damage from elite mobs.
     * Delegates to the event's unified skill bonus processing.
     */
    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onPlayerDamagedByEliteMob(PlayerDamagedByEliteMobEvent event) {
        if (!SkillsConfig.isSkillSystemEnabled()) return;
        if (SkillsConfig.isWorldExcludedFromSkills(event.getPlayer())) return;
        event.applySkillBonuses();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(org.bukkit.event.entity.PlayerDeathEvent event) {
        SkillBonus skill = SkillBonusRegistry.getSkillById("armor_second_wind");
        if (skill instanceof com.magmaguy.elitemobs.skills.bonuses.skills.armor.SecondWindSkill secondWind)
            secondWind.cancelPending(event.getEntity());
    }

    /**
     * Loads player skill selections on join.
     */
    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerDataLoaded(PlayerDataLoadedEvent event) {
        if (!SkillsConfig.isSkillSystemEnabled()) return;
        Player player = event.getPlayer();
        if (!player.isOnline()) return;
        PlayerSkillSelection.onPlayerJoin(player);
        refreshSkillState(player);
    }

    /**
     * Saves player skill selections and cleans up on quit.
     */
    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();

        // Save and cleanup
        PlayerSkillSelection.onPlayerLeave(player);
        SkillBonusRegistry.removeAllBonuses(player);
        // Keep the armor health modifier on quit so Bukkit doesn't clamp current HP
        // to the lowered max and persist it. applyHealthBonus on join is idempotent
        // and will refresh the modifier from the current armor level.
        ArmorSkillHealthBonus.resetPlayerHealthDisplay(player);
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerChangedWorld(PlayerChangedWorldEvent event) {
        if (!SkillsConfig.isSkillSystemEnabled()) return;
        refreshSkillState(event.getPlayer());
    }

    /** Applies a change of skillSystemEnabled to a player who is already online. */
    public static void applySkillSystemSetting(Player player) {
        if (SkillsConfig.isSkillSystemEnabled()) {
            if (!PlayerData.isDataLoaded(player.getUniqueId())) return;
            PlayerSkillSelection.onPlayerJoin(player);
            refreshSkillState(player);
            return;
        }
        SkillBonusRegistry.removeAllBonuses(player);
        SkillXPBar.removeAllBars(player);
        CombatLevelDisplay.createDisplay(player); // Shows what is left to show without skills, such as a class label.
    }

    private static void refreshSkillState(Player player) {
        if (SkillsConfig.isWorldExcludedFromSkills(player)) {
            SkillBonusRegistry.removeAllBonuses(player);
            ArmorSkillHealthBonus.applyHealthBonus(player);
            SkillXPBar.removeAllBars(player);
            CombatLevelDisplay.removeDisplay(player);
            return;
        }

        SkillBonusRegistry.applyAllBonuses(player);
        // Apply armor skill health bonus (+1 heart per armor level)
        ArmorSkillHealthBonus.applyHealthBonus(player);
        CombatLevelDisplay.createDisplay(player);
    }

    /**
     * Gets weapon skill type from an item stack (for weapon switch handling).
     */
    private static SkillType getWeaponSkillTypeFromItem(ItemStack item) {
        return WeaponIdentityResolver.progressionSkill(item);
    }

    // ==================== WEAPON SKILL EVENT HOOKS ====================

    /**
     * Handles player dealing damage to elite mobs.
     * Delegates to the event's unified skill bonus processing.
     */
    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void onEliteMobDamagedByPlayer(EliteMobDamagedByPlayerEvent event) {
        if (!SkillsConfig.isSkillSystemEnabled()) return;
        if (SkillsConfig.isWorldExcludedFromSkills(event.getPlayer())) return;
        // Skip skill processing for bypass/custom damage events (DOT ticks, AOE secondary hits, etc.)
        // These are intentionally flagged to prevent recursive skill activation. A staff or wand's
        // primary hit is custom damage too, but it is the weapon's real attack and runs its skills.
        if (event.isCustomDamage() && event.getMagicHit() == null) return;
        event.applySkillBonuses();
    }

    /**
     * Handles weapon switching - applies/removes passive weapon skill effects.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onItemHeldChange(PlayerItemHeldEvent event) {
        if (!SkillsConfig.isSkillSystemEnabled()) return;
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        if (SkillsConfig.isWorldExcludedFromSkills(player)) {
            SkillBonusRegistry.removeAllBonuses(player);
            ArmorSkillHealthBonus.applyHealthBonus(player);
            return;
        }

        // Determine old and new weapon types
        ItemStack oldItem = player.getInventory().getItem(event.getPreviousSlot());
        ItemStack newItem = player.getInventory().getItem(event.getNewSlot());
        SkillType oldType = getWeaponSkillTypeFromItem(oldItem);
        SkillType newType = getWeaponSkillTypeFromItem(newItem);

        // Remove effects from old weapon type
        if (oldType == SkillType.SWORDS) {
            if (SwiftStrikesSkill.hasActiveSkill(uuid)) {
                SwiftStrikesSkill.removeSpeedBonus(player);
            }
            if (PoiseSkill.hasActiveSkill(uuid)) {
                PoiseSkill.removeKnockbackResistance(player);
            }
            if (FlurrySkill.hasActiveSkill(uuid)) {
                FlurrySkill.removeAttackSpeedModifier(player);
            }
        }
        if (oldType == SkillType.HOES) {
            GrimReachSkill.removeReachBonus(player);
        }
        if (oldType == SkillType.SPEARS) {
            LongReachSkill.removeReachBonus(player);
            PolearmMasterySkill.removeAttackSpeedBonus(player);
        }
        if (oldType == SkillType.BOWS) {
            OverdrawSkill.stopDrawing(uuid);
        }

        // Apply effects for new weapon type
        if (newType == SkillType.SWORDS) {
            if (FlurrySkill.hasActiveSkill(uuid)) {
                int skillLevel = SkillBonusRegistry.getPlayerSkillLevel(player, SkillType.SWORDS);
                FlurrySkill.applyAttackSpeedModifier(player, FlurrySkill.getAttackSpeedBonus(player, skillLevel));
            }
            if (SwiftStrikesSkill.hasActiveSkill(uuid)) {
                int skillLevel = SkillBonusRegistry.getPlayerSkillLevel(player, SkillType.SWORDS);
                SwiftStrikesSkill.applySpeedBonus(player, skillLevel);
            }
            if (PoiseSkill.hasActiveSkill(uuid)) {
                int skillLevel = SkillBonusRegistry.getPlayerSkillLevel(player, SkillType.SWORDS);
                PoiseSkill.applyKnockbackResistance(player, skillLevel);
            }
        }
        if (newType == SkillType.HOES) {
            int skillLevel = SkillBonusRegistry.getPlayerSkillLevel(player, SkillType.HOES);
            GrimReachSkill.applyReachBonus(player, skillLevel);
            SkillBonus grimReach = SkillBonusRegistry.getSkillById(GrimReachSkill.SKILL_ID);
            if (grimReach != null && grimReach.isActive(player)) {
                SkillBonus.sendSkillActionBar(player, grimReach);
            }
        }
        if (newType == SkillType.SPEARS) {
            int skillLevel = SkillBonusRegistry.getPlayerSkillLevel(player, SkillType.SPEARS);
            LongReachSkill.applyReachBonus(player, skillLevel);
            SkillBonus longReach = SkillBonusRegistry.getSkillById(LongReachSkill.SKILL_ID);
            if (longReach != null && longReach.isActive(player)) {
                SkillBonus.sendSkillActionBar(player, longReach);
            }
            if (PolearmMasterySkill.hasActiveSkill(uuid)) {
                PolearmMasterySkill.applyAttackSpeedBonus(player, skillLevel);
            }
        }
    }

    /**
     * Handles bow draw start for Overdraw skill.
     */
    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (!SkillsConfig.isSkillSystemEnabled()) return;
        if (SkillsConfig.isWorldExcludedFromSkills(event.getPlayer())) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (event.getItem() == null) return;
        if (event.getItem().getType() != Material.BOW) return;

        UUID uuid = event.getPlayer().getUniqueId();
        if (OverdrawSkill.hasActiveSkill(uuid)) {
            OverdrawSkill.startDrawing(uuid);
        }
    }

    /**
     * Handles bow shoot for Overdraw skill - snapshots draw duration for the damage event.
     * Each released projectile owns its draw time independently of later shots.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onBowShoot(EntityShootBowEvent event) {
        if (!SkillsConfig.isSkillSystemEnabled()) return;
        if (event.getEntity() instanceof Player player) {
            if (SkillsConfig.isWorldExcludedFromSkills(player)) return;
            if (event.isCancelled()) OverdrawSkill.stopDrawing(player.getUniqueId());
            else if (event.getProjectile() instanceof org.bukkit.entity.Projectile projectile)
                OverdrawSkill.snapshotDrawDuration(player.getUniqueId(), projectile);
        }
    }

    /**
     * Handles player movement for SteadyAim and IronStance skills.
     * Only tracks actual movement (not just head rotation).
     */
    @EventHandler(priority = EventPriority.NORMAL)
    public void onPlayerMove(PlayerMoveEvent event) {
        if (!SkillsConfig.isSkillSystemEnabled()) return;
        if (event.getTo() == null) return;
        if (SkillsConfig.isWorldExcludedFromSkills(event.getPlayer())) return;
        UUID uuid = event.getPlayer().getUniqueId();

        // Check if player actually moved (not just head rotation)
        boolean moved = event.getFrom().getX() != event.getTo().getX() ||
                event.getFrom().getY() != event.getTo().getY() ||
                event.getFrom().getZ() != event.getTo().getZ();

        if (SteadyAimSkill.hasActiveSkill(uuid)) {
            SteadyAimSkill.updatePlayerMovement(uuid, moved);
        }
        if (moved) {
            IronStanceSkill.updatePlayerMovement(uuid, true);
        }
    }

    /**
     * Cleans up all static resources on shutdown.
     */
    public static void shutdown() {
        PlayerSkillSelection.shutdown();
    }
}
