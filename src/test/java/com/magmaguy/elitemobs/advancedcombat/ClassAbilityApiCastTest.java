package com.magmaguy.elitemobs.advancedcombat;

import com.magmaguy.elitemobs.advancedcombat.abilities.AbilityFailureReason;
import com.magmaguy.elitemobs.advancedcombat.abilities.AbilityRuntimeObservation;
import com.magmaguy.elitemobs.advancedcombat.addon.CustomClassAbilities;
import com.magmaguy.elitemobs.advancedcombat.addon.EliteClassAbilityServiceModule;
import com.magmaguy.elitemobs.advancedcombat.classes.AbilitySlot;
import com.magmaguy.elitemobs.api.classability.ClassAbilityCastResult;
import com.magmaguy.elitemobs.api.classability.ClassAbilitySlot;
import com.magmaguy.elitemobs.api.classability.ClassAbilityUseResult;
import com.magmaguy.elitemobs.api.classability.EliteClassAbilityService;
import com.magmaguy.elitemobs.transport.TransportModule;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockito.MockedStatic;

import java.lang.reflect.Field;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mockStatic;

/**
 * EliteMobs#249: {@link EliteClassAbilityService#castAbility}, obtained from Bukkit's services manager as an addon
 * would, against the real Advanced Combat module, engine and resources.
 */
class ClassAbilityApiCastTest extends CombatBehaviorFixture {
    private static final String FORM = "battlemage";

    private EliteClassAbilityService service;

    @BeforeEach
    void openService() throws ReflectiveOperationException {
        setModuleInstance(module);
        EliteClassAbilityServiceModule.initialize();
        service = Bukkit.getServicesManager().load(EliteClassAbilityService.class);
        assertNotNull(service, "the service is registered for addons");
    }

    @AfterEach
    void closeService() throws ReflectiveOperationException {
        CustomClassAbilities.get().clear();
        EliteClassAbilityServiceModule.shutdown();
        setModuleInstance(null);
    }

    private LivingEntity battlemageWithEnemy() {
        assertTrue(module.setClassLevelForAdministration(player, FORM, 61).applied());
        return target().getLivingEntity();
    }

    @Test
    void anApiCastFiresAndSpendsLikeTheInputPath() {
        LivingEntity enemy = battlemageWithEnemy();
        AdvancedCombatModule.drainAbilityEvidence(player.getUniqueId());
        double healthBefore = enemy.getHealth();

        assertEquals(ClassAbilityUseResult.CAST, service.castAbility(player, ClassAbilitySlot.SIGNATURE));

        assertTrue(enemy.getHealth() < healthBefore, "the signature reached the elite");
        double apiSpent = spent(AdvancedCombatModule.drainAbilityEvidence(player.getUniqueId()), "battlemage.signature");
        assertTrue(apiSpent > 0D, "the API cast spent Mana");
        ClassAbilityUseResult again = ClassAbilityUseResult.CAST;
        int casts = 1;
        while (again == ClassAbilityUseResult.CAST && casts < 50) {
            again = service.castAbility(player, ClassAbilitySlot.SIGNATURE);
            if (again == ClassAbilityUseResult.CAST) casts++;
        }
        assertEquals(ClassAbilityUseResult.NOT_ENOUGH_RESOURCE, again, "repeated casts drain the Mana and then stop");
        assertEquals(casts * apiSpent, spent(AdvancedCombatModule.drainAbilityEvidence(player.getUniqueId()),
                "battlemage.signature") + apiSpent, 1e-6, "every cast spent the same cost; the refusal spent nothing");

        // The input path, AdvancedCombatModule.useAbility, once the Mana has recovered. The repeated casts above may
        // have killed the elite, so this leg compares only the charge.
        recoverAndCast(AbilitySlot.SIGNATURE);
        double inputSpent = spent(AdvancedCombatModule.drainAbilityEvidence(player.getUniqueId()), "battlemage.signature");
        assertEquals(inputSpent, apiSpent, 1e-9, "the API and the input path charge the same cost");
    }

    @Test
    void eachSlotReachesItsAbility() {
        battlemageWithEnemy();
        for (ClassAbilitySlot slot : ClassAbilitySlot.values()) {
            AdvancedCombatModule.drainAbilityEvidence(player.getUniqueId());
            ClassAbilityUseResult result = service.castAbility(player, slot);
            List<String> touched = AdvancedCombatModule.drainAbilityEvidence(player.getUniqueId()).stream()
                    .map(AbilityRuntimeObservation::abilityId).distinct().toList();
            // The input path names the ability a slot casts in its result, cast or refused.
            String inputAbility = module.useAbility(player, AbilitySlot.valueOf(slot.name())).abilityId();
            assertTrue(touched.contains(inputAbility),
                    slot + ": the API cast (" + result + ") touched " + touched + ", the input path " + inputAbility);
        }
    }

    @Test
    void aPlayerWithoutAClassIsToldSo() {
        assertTrue(module.clearSelectedForm(player).accepted());
        assertEquals(ClassAbilityUseResult.NO_CLASS, service.castAbility(player, ClassAbilitySlot.SIGNATURE));
    }

    @Test
    void outsideEliteMobsContentWithoutControlsItIsNotAllowed() {
        battlemageWithEnemy();
        World plain = MockBukkit.getMock().addSimpleWorld("plain_world");
        player.teleport(plain.getSpawnLocation());
        module.onControlModeChanged(player);
        assertEquals(ClassAbilityUseResult.NOT_ALLOWED_HERE, service.castAbility(player, ClassAbilitySlot.SIGNATURE));
    }

    @Test
    void aPlayerOnAFlightIsInTransit() {
        battlemageWithEnemy();
        try (MockedStatic<TransportModule> transport = mockStatic(TransportModule.class)) {
            transport.when(() -> TransportModule.isInTransit(any(Player.class))).thenReturn(true);
            assertEquals(ClassAbilityUseResult.IN_TRANSIT, service.castAbility(player, ClassAbilitySlot.SIGNATURE));
        }
    }

    @Test
    void aDeadOrOfflinePlayerIsUnavailable() {
        battlemageWithEnemy();
        player.setHealth(0);
        assertEquals(ClassAbilityUseResult.PLAYER_UNAVAILABLE, service.castAbility(player, ClassAbilitySlot.SIGNATURE));
        player.respawn();
        player.disconnect();
        assertEquals(ClassAbilityUseResult.PLAYER_UNAVAILABLE, service.castAbility(player, ClassAbilitySlot.SIGNATURE));
    }

    @Test
    void withoutAdvancedCombatItSaysSo() throws ReflectiveOperationException {
        setModuleInstance(null);
        assertEquals(ClassAbilityUseResult.ADVANCED_COMBAT_DISABLED, service.castAbility(player, ClassAbilitySlot.SIGNATURE));
    }

    @Test
    void anAbilityThatCannotActReportsWhyAndSpendsNothing() {
        battlemageWithEnemy();
        Plugin addon = MockBukkit.createMockPlugin("FormAddon");
        NamespacedKey key = new NamespacedKey(addon, "refuser");
        ClassAbilityCastResult[] next = {ClassAbilityCastResult.NO_VALID_TARGET};
        service.registerAbility(addon, key, "Refuser", "Refuses on demand.", 70D, cast -> next[0]);
        assertTrue(service.bind(addon, key, FORM, ClassAbilitySlot.SIGNATURE).bound());

        assertEquals(ClassAbilityUseResult.NO_VALID_TARGET, service.castAbility(player, ClassAbilitySlot.SIGNATURE));
        next[0] = ClassAbilityCastResult.PATH_BLOCKED;
        assertEquals(ClassAbilityUseResult.PATH_BLOCKED, service.castAbility(player, ClassAbilitySlot.SIGNATURE));
        next[0] = ClassAbilityCastResult.UNAVAILABLE;
        assertEquals(ClassAbilityUseResult.UNAVAILABLE, service.castAbility(player, ClassAbilitySlot.SIGNATURE));
        next[0] = ClassAbilityCastResult.SUCCESS;
        assertEquals(ClassAbilityUseResult.CAST, service.castAbility(player, ClassAbilitySlot.SIGNATURE),
                "three refused casts left the 70 Mana the bound ability costs");
    }

    @Test
    void aHandlerCannotNestASecondApiCast() {
        battlemageWithEnemy();
        Plugin addon = MockBukkit.createMockPlugin("NestingAddon");
        NamespacedKey key = new NamespacedKey(addon, "nester");
        ClassAbilityUseResult[] inner = new ClassAbilityUseResult[1];
        service.registerAbility(addon, key, "Nester", "Casts again from inside.", 10D, cast -> {
            inner[0] = service.castAbility(cast.caster(), ClassAbilitySlot.SIGNATURE);
            return ClassAbilityCastResult.SUCCESS;
        });
        assertTrue(service.bind(addon, key, FORM, ClassAbilitySlot.SIGNATURE).bound());

        assertEquals(ClassAbilityUseResult.CAST, service.castAbility(player, ClassAbilitySlot.SIGNATURE));
        assertEquals(ClassAbilityUseResult.UNAVAILABLE, inner[0]);
    }

    @Test
    void itMustBeCalledOnTheServerThreadWithASlot() {
        battlemageWithEnemy();
        assertThrows(NullPointerException.class, () -> service.castAbility(player, null));
        ExecutionException offThread = assertThrows(ExecutionException.class, () -> CompletableFuture
                .supplyAsync(() -> service.castAbility(player, ClassAbilitySlot.SIGNATURE)).get());
        assertInstanceOf(IllegalStateException.class, offThread.getCause());
    }

    @Test
    void everyEngineFailureHasAnApiReason() {
        for (AbilityFailureReason reason : AbilityFailureReason.values())
            assertNotNull(AdvancedCombatModule.useResult(reason), reason.name());
        assertEquals(ClassAbilityUseResult.NO_VALID_TARGET, AdvancedCombatModule.useResult(AbilityFailureReason.NO_ELITE_TARGET));
        assertEquals(ClassAbilityUseResult.PATH_BLOCKED, AdvancedCombatModule.useResult(AbilityFailureReason.UNSAFE_DESTINATION));
        assertEquals(ClassAbilityUseResult.UNAVAILABLE, AdvancedCombatModule.useResult(AbilityFailureReason.NOT_MOVING));
        assertEquals(ClassAbilityUseResult.UNAVAILABLE, AdvancedCombatModule.useResult(AbilityFailureReason.INVALID_PLAYER));
    }

    private double spent(List<AbilityRuntimeObservation> evidence, String abilityId) {
        return evidence.stream()
                .filter(observation -> observation.kind() == AbilityRuntimeObservation.Kind.RESOURCE_SPENT)
                .filter(observation -> observation.abilityId().equals(abilityId))
                .mapToDouble(AbilityRuntimeObservation::amount).sum();
    }

    private static void setModuleInstance(AdvancedCombatModule value) throws ReflectiveOperationException {
        Field field = AdvancedCombatModule.class.getDeclaredField("instance");
        field.setAccessible(true);
        field.set(null, value);
    }
}
