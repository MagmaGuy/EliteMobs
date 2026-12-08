package com.magmaguy.elitemobs.advancedcombat;

import com.magmaguy.elitemobs.api.EliteMobDamagedByPlayerEvent;
import com.magmaguy.elitemobs.advancedcombat.classes.ClassFormDefinition;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassPresentationTheme;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassText;
import com.magmaguy.elitemobs.advancedcombat.presentation.ClassUiText;
import com.magmaguy.elitemobs.presentation.actionbar.ActionBarCompositor;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.WeaponIdentityResolver;
import com.magmaguy.magmacore.util.ChatColorConverter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.magmaguy.elitemobs.advancedcombat.presentation.ClassText.ui;

/**
 * Encourages playing the active class's weapons: class weapons hit elites 10% harder and
 * off-class weapons 20% softer, with a rate-limited action-bar reminder. Vanilla-mob combat is
 * deliberately untouched because EliteMobs separates elite combat from vanilla balance.
 */
public final class ClassWeaponAffinity implements Listener {

    private static final int CLASS_WEAPON_BONUS_PERCENT = 10;
    private static final double CLASS_WEAPON_MULTIPLIER = 1D + CLASS_WEAPON_BONUS_PERCENT / 100D;
    private static final int OFF_CLASS_WEAPON_PENALTY_PERCENT = 20;
    private static final double OFF_CLASS_WEAPON_MULTIPLIER = 1D - OFF_CLASS_WEAPON_PENALTY_PERCENT / 100D;
    private static final long WARNING_INTERVAL_MILLIS = 5L * 60L * 1_000L;

    private final Map<UUID, Long> lastWarnings = new HashMap<>();
    private final Set<UUID> chatWarnedThisSession = new HashSet<>();

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEliteDamagedByPlayer(EliteMobDamagedByPlayerEvent event) {
        if (com.magmaguy.elitemobs.combatsystem.CombatDamageContext.isDamageTransferActive()) return;
        // Class ability damage took the affinity when the cast started (ClassAbilityGear), and
        // bleeds and detonations derive from a hit that already carries it.
        if (com.magmaguy.elitemobs.combatsystem.CombatDamageContext.isClassAbilityDamageActive()) return;
        Player player = event.getPlayer();
        if (!AdvancedCombatModule.isInitialized()) return;
        AdvancedCombatModule module = AdvancedCombatModule.get();
        if (!module.mechanicsActive(player) || !module.hasActiveClass(player)) return;
        SkillType weaponSkill = WeaponIdentityResolver.progressionSkill(
                player.getInventory().getItemInMainHand());
        if (weaponSkill == null) return; // bare hands and non-weapons stay neutral
        boolean classWeapon = module.activeClassWeaponAffinities(player).contains(weaponSkill);
        event.setDamage(event.getDamage() * multiplier(classWeapon));
        if (!classWeapon) warnOffClassWeapon(player, module);
    }

    /**
     * The affinity factor for the weapon in the player's main hand right now: 1.1 for a class weapon,
     * 0.8 for an off-class weapon, 1.0 for bare hands, a non-weapon or no active class.
     */
    public static double currentMultiplier(Player player) {
        if (!AdvancedCombatModule.isInitialized()) return 1D;
        AdvancedCombatModule module = AdvancedCombatModule.get();
        if (!module.mechanicsActive(player) || !module.hasActiveClass(player)) return 1D;
        return multiplier(module.activeClassWeaponAffinities(player),
                WeaponIdentityResolver.progressionSkill(player.getInventory().getItemInMainHand()));
    }

    static double multiplier(Set<SkillType> classWeapons, SkillType weaponSkill) {
        if (weaponSkill == null) return 1D;
        return multiplier(classWeapons.contains(weaponSkill));
    }

    private static double multiplier(boolean classWeapon) {
        return classWeapon ? CLASS_WEAPON_MULTIPLIER : OFF_CLASS_WEAPON_MULTIPLIER;
    }

    private void warnOffClassWeapon(Player player, AdvancedCombatModule module) {
        long now = System.currentTimeMillis();
        Long previous = lastWarnings.get(player.getUniqueId());
        if (previous != null && now - previous < WARNING_INTERVAL_MILLIS) return;
        ClassFormDefinition form = module.profile(player.getUniqueId())
                .flatMap(profile -> profile.optionalActiveLineage())
                .map(active -> module.catalog().require(active.activeFormId()))
                .orElse(null);
        if (form == null) return;
        lastWarnings.put(player.getUniqueId(), now);
        String header = ClassPresentationTheme.gradient(ClassPresentationTheme.RED, ui(ClassUiText.WEAPON_OFF_CLASS));
        String bonus = bonusDescription(form);
        ActionBarCompositor.show(
                player,
                ActionBarCompositor.Source.AFFINITY_WARNING,
                ChatColorConverter.convert(
                        header + " &8» " + ui(ClassUiText.WEAPON_OFF_CLASS_SHORT,
                                "$percent", OFF_CLASS_WEAPON_PENALTY_PERCENT) + " " + bonus));
        if (chatWarnedThisSession.add(player.getUniqueId()))
            player.sendMessage(ChatColorConverter.convert(
                    header + " &8» " + ui(ClassUiText.WEAPON_OFF_CLASS_CHAT,
                            "$percent", OFF_CLASS_WEAPON_PENALTY_PERCENT) + " " + bonus));
    }

    public static String description(ClassFormDefinition form) {
        return bonusDescription(form) + " "
                + ui(ClassUiText.WEAPON_PENALTY, "$percent", OFF_CLASS_WEAPON_PENALTY_PERCENT);
    }

    private static String bonusDescription(ClassFormDefinition form) {
        String weapons = form.weaponAffinities().stream()
                .map(ClassText::skillName)
                .reduce((left, right) -> ui(ClassUiText.WEAPON_AND, "$left", left, "$right", right))
                .orElse("");
        return ui(ClassUiText.WEAPON_BONUS, "$weapons", weapons,
                "$percent", CLASS_WEAPON_BONUS_PERCENT, "$class", ClassText.formName(form));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        lastWarnings.remove(event.getPlayer().getUniqueId());
        chatWarnedThisSession.remove(event.getPlayer().getUniqueId());
    }

    void shutdown() {
        lastWarnings.clear();
        chatWarnedThisSession.clear();
    }
}
