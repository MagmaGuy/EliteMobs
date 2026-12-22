package com.magmaguy.elitemobs.skills.bonuses;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.skills.bonuses.interfaces.CooldownSkill;
import com.magmaguy.elitemobs.utils.GameClock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Toggling a skill in the menu, relogging or visiting an excluded world must not refresh its cooldown. Runs over
 * every registered cooldown skill, so a new one that clears its cooldown on deactivation fails here.
 */
class SkillCooldownPersistenceTest {
    private ServerMock server;
    private PlayerMock player;

    @BeforeEach
    void open() {
        server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        GameClock.initialize();
        SkillBonusInitializer.initialize();
        player = server.addPlayer("Fighter");
    }

    @AfterEach
    void close() {
        SkillBonusRegistry.shutdown();
        GameClock.shutdown();
        MockBukkit.unmock();
        MetadataHandler.PLUGIN = null;
    }

    @Test
    void togglingASkillKeepsItsCooldown() {
        List<String> refreshed = new ArrayList<>();
        for (SkillBonus skill : cooldownSkills()) {
            skill.applyBonus(player, 75);
            ((CooldownSkill) skill).startCooldown(player, 75);
            skill.onDeactivate(player);
            assertFalse(skill.isActive(player), skill.getSkillId());
            skill.onActivate(player);
            if (!((CooldownSkill) skill).isOnCooldown(player)) refreshed.add(skill.getSkillId());
        }
        assertEquals(List.of(), refreshed);
    }

    @Test
    void relogRemovalKeepsEveryCooldown() {
        for (SkillBonus skill : cooldownSkills()) {
            skill.applyBonus(player, 75);
            ((CooldownSkill) skill).startCooldown(player, 75);
        }
        SkillBonusRegistry.removeAllBonuses(player);
        List<String> refreshed = new ArrayList<>();
        for (SkillBonus skill : cooldownSkills()) {
            assertFalse(skill.isActive(player), skill.getSkillId());
            if (!((CooldownSkill) skill).isOnCooldown(player)) refreshed.add(skill.getSkillId());
        }
        assertEquals(List.of(), refreshed);
    }

    /** Logout and excluded worlds rely on this: a skill that stayed active would leave its player behind for good. */
    @Test
    void removingAllBonusesDeactivatesEverySkill() {
        for (SkillBonus skill : SkillBonusRegistry.getAllBonuses()) skill.onActivate(player);
        SkillBonusRegistry.removeAllBonuses(player);
        assertEquals(List.of(), SkillBonusRegistry.getAllBonuses().stream()
                .filter(skill -> skill.isActive(player)).map(SkillBonus::getSkillId).toList());
    }

    /** Vorpal Strike and the tick-based skills use the scheduler, so their cooldowns still have to run out. */
    @Test
    void aTickCooldownKeptThroughAToggleStillEnds() {
        for (String id : List.of("swords_vorpal_strike", "swords_riposte", "bows_dead_eye", "crossbows_arrow_rain")) {
            SkillBonus skill = SkillBonusRegistry.getSkillById(id);
            skill.applyBonus(player, 75);
            ((CooldownSkill) skill).startCooldown(player, 75);
            skill.onDeactivate(player);
            server.getScheduler().performTicks(((CooldownSkill) skill).getCooldownSeconds(75) * 20L + 1);
            assertFalse(((CooldownSkill) skill).isOnCooldown(player), id);
        }
    }

    /** Players who never come back must not stay in the cooldown maps. */
    @Test
    void anEndedCooldownIsDroppedWhenAnotherOneStarts() throws Exception {
        for (SkillBonus skill : cooldownSkills()) {
            Map<UUID, Long> ends = cooldownEnds(skill);
            if (ends == null) continue; // Vorpal Strike's entries remove themselves when their task runs.
            UUID gone = UUID.randomUUID();
            ends.put(gone, -1L);
            ((CooldownSkill) skill).startCooldown(player, 75);
            assertFalse(ends.containsKey(gone), skill.getSkillId());
            assertTrue(ends.containsKey(player.getUniqueId()), skill.getSkillId());
        }
    }

    private static List<SkillBonus> cooldownSkills() {
        List<SkillBonus> skills = SkillBonusRegistry.getAllBonuses().stream()
                .filter(CooldownSkill.class::isInstance).toList();
        assertTrue(skills.size() >= 24, "Only " + skills.size() + " cooldown skills registered");
        return skills;
    }

    /** The map a skill writes to in startCooldown, found by the entry it adds for a throwaway player. */
    @SuppressWarnings("unchecked")
    private Map<UUID, Long> cooldownEnds(SkillBonus skill) throws IllegalAccessException {
        PlayerMock probe = server.addPlayer();
        Map<String, Map<UUID, Long>> candidates = new HashMap<>();
        for (Class<?> type = skill.getClass(); type != SkillBonus.class; type = type.getSuperclass())
            for (Field field : type.getDeclaredFields()) {
                if (!Map.class.isAssignableFrom(field.getType())) continue;
                field.setAccessible(true);
                Object value = field.get(Modifier.isStatic(field.getModifiers()) ? null : skill);
                candidates.put(field.getName(), (Map<UUID, Long>) value);
            }
        ((CooldownSkill) skill).startCooldown(probe, 75);
        for (Map<UUID, Long> candidate : candidates.values())
            if (((Map<UUID, ?>) candidate).get(probe.getUniqueId()) instanceof Long) return candidate;
        return null;
    }
}
