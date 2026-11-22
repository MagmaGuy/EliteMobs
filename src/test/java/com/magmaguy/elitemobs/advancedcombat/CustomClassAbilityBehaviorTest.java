package com.magmaguy.elitemobs.advancedcombat;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.advancedcombat.abilities.AbilityResult;
import com.magmaguy.elitemobs.advancedcombat.abilities.ClassAbilityAffectEliteEvent;
import com.magmaguy.elitemobs.advancedcombat.addon.CustomClassAbilities;
import com.magmaguy.elitemobs.advancedcombat.classes.AbilitySlot;
import com.magmaguy.elitemobs.api.classability.ClassAbilityCast;
import com.magmaguy.elitemobs.api.classability.ClassAbilityCastResult;
import com.magmaguy.elitemobs.api.classability.ClassAbilityHandler;
import com.magmaguy.elitemobs.api.classability.ClassAbilityHostileEffect;
import com.magmaguy.elitemobs.api.classability.ClassAbilitySlot;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CustomClassAbilityBehaviorTest extends CombatBehaviorFixture {
    private static final String FORM = "battlemage";
    private static final double COST = 70D;

    private final CustomClassAbilities abilities = CustomClassAbilities.get();
    private final List<ClassAbilityCast> casts = new ArrayList<>();
    private Plugin addon;
    private NamespacedKey key;

    @AfterEach
    void forgetCustomAbilities() {
        abilities.clear();
    }

    private LivingEntity openBattlemageWithEnemy() {
        assertTrue(module.setClassLevelForAdministration(player, FORM, 61).applied());
        addon = MockBukkit.createMockPlugin("IceAddon");
        key = new NamespacedKey(addon, "ice_lance");
        return target().getLivingEntity();
    }

    private void bind(ClassAbilityHandler handler) {
        abilities.register(addon, key, "Ice Lance", "Hurls ice at a nearby elite.", COST, cast -> {
            casts.add(cast);
            return handler.cast(cast);
        });
        assertTrue(abilities.bind(addon, key, FORM, AbilitySlot.SIGNATURE, id -> true).bound());
    }

    private static ClassAbilityCastResult strikeNearest(ClassAbilityCast cast) {
        List<LivingEntity> targets = cast.enemiesNear(cast.caster().getLocation(), 6D);
        if (targets.isEmpty()) return ClassAbilityCastResult.NO_VALID_TARGET;
        cast.damage(targets.get(0), 1.5D);
        return ClassAbilityCastResult.SUCCESS;
    }

    @Test
    void aBoundAbilityCastsThroughTheNormalCostTargetingAndDamagePath() {
        LivingEntity enemy = openBattlemageWithEnemy();
        double[] dealt = new double[1];
        bind(cast -> {
            List<LivingEntity> targets = cast.enemiesNear(cast.caster().getLocation(), 6D);
            if (targets.isEmpty()) return ClassAbilityCastResult.NO_VALID_TARGET;
            assertTrue(cast.canTarget(targets.get(0)));
            assertFalse(cast.canTarget(cast.caster()), "Class abilities never target players");
            dealt[0] = cast.damage(targets.get(0), 1.5D);
            return ClassAbilityCastResult.SUCCESS;
        });
        assertEquals("Ice Lance", module.abilityName(player, AbilitySlot.SIGNATURE));
        double healthBefore = enemy.getHealth();

        AbilityResult result = module.useAbility(player, AbilitySlot.SIGNATURE);

        assertTrue(result.successful());
        assertEquals(key.toString(), result.abilityId());
        assertFalse(result.continuesAsynchronously());
        assertTrue(dealt[0] > 0D, "The cast context must report the health it removed");
        assertTrue(enemy.getHealth() < healthBefore, "The handler's damage must reach the elite");
        ClassAbilityCast cast = casts.get(0);
        assertSame(player, cast.caster());
        assertEquals(key, cast.abilityKey());
        assertEquals(FORM, cast.formId());
        assertEquals(ClassAbilitySlot.SIGNATURE, cast.slot());
        assertEquals(61, cast.classLevel());
        assertFalse(cast.active(), "A cast without scheduled work ends with its handler");

        assertFalse(module.useAbility(player, AbilitySlot.SIGNATURE).successful(),
                "One 70-Mana cast must leave too little for a second");
        assertEquals(1, casts.size(), "The handler must not run for a cast the player cannot afford");
    }

    @Test
    void aFailedOrThrowingHandlerSpendsNothing() {
        openBattlemageWithEnemy();
        int[] calls = new int[1];
        bind(cast -> switch (calls[0]++) {
            case 0 -> ClassAbilityCastResult.NO_VALID_TARGET;
            case 1 -> throw new IllegalStateException("addon bug");
            case 2 -> null;
            default -> strikeNearest(cast);
        });

        for (int attempt = 0; attempt < 3; attempt++) {
            AbilityResult failed = module.useAbility(player, AbilitySlot.SIGNATURE);
            assertFalse(failed.successful());
            assertEquals(key.toString(), failed.abilityId());
        }
        assertTrue(module.useAbility(player, AbilitySlot.SIGNATURE).successful(),
                "Three failed casts must not have spent the Mana the fourth needs");
        assertEquals(4, casts.size());
    }

    @Test
    void withoutABindingTheFormCastsItsBuiltInAbility() {
        LivingEntity enemy = openBattlemageWithEnemy();
        String builtInName = module.abilityName(player, AbilitySlot.SIGNATURE);
        bind(CustomClassAbilityBehaviorTest::strikeNearest);
        assertNotEquals(builtInName, module.abilityName(player, AbilitySlot.SIGNATURE));

        assertTrue(abilities.unbind(addon, FORM, AbilitySlot.SIGNATURE));

        assertEquals(builtInName, module.abilityName(player, AbilitySlot.SIGNATURE));
        double healthBefore = enemy.getHealth();
        AbilityResult result = module.useAbility(player, AbilitySlot.SIGNATURE);
        assertTrue(result.successful());
        assertEquals("battlemage.signature", result.abilityId());
        assertTrue(enemy.getHealth() < healthBefore, "The built-in signature must run again");
        assertTrue(casts.isEmpty(), "An unbound handler must never run");
    }

    @Test
    void aBindingOnOneSlotLeavesTheOtherSlotsBuiltIn() {
        openBattlemageWithEnemy();
        bind(CustomClassAbilityBehaviorTest::strikeNearest);

        AbilityResult utility = module.useAbility(player, AbilitySlot.UTILITY);

        assertEquals("battlemage.utility", utility.abilityId());
        assertTrue(casts.isEmpty());
    }

    @Test
    void unregisteringTheOwnerCancelsPendingWorkAndRestoresTheBuiltInAbility() {
        LivingEntity enemy = openBattlemageWithEnemy();
        int[] counters = new int[3];
        bind(cast -> {
            cast.onCancel(() -> counters[0]++);
            cast.runLater(40L, () -> counters[1]++);
            cast.runTimer(1L, 1L, () -> counters[2]++);
            return ClassAbilityCastResult.SUCCESS;
        });
        AbilityResult result = module.useAbility(player, AbilitySlot.SIGNATURE);
        assertTrue(result.successful());
        assertTrue(result.continuesAsynchronously());
        ClassAbilityCast cast = casts.get(0);
        var scheduler = MockBukkit.getMock().getScheduler();
        scheduler.performTicks(3);
        assertTrue(cast.active());
        int pulses = counters[2];
        assertTrue(pulses >= 2, "The cast's repeating task must run while the cast is active");

        abilities.unregisterOwner(addon);

        assertEquals(1, counters[0], "Cancelling a cast with pending work must run its cleanup once");
        assertFalse(cast.active());
        scheduler.performTicks(60);
        assertEquals(0, counters[1], "The delayed task of an unregistered ability must never run");
        assertEquals(pulses, counters[2], "The repeating task of an unregistered ability must stop");
        double healthBefore = enemy.getHealth();
        assertEquals(0D, cast.damage(enemy, 1.5D), "An ended cast must deal no damage");
        assertEquals(healthBefore, enemy.getHealth());
        assertFalse(cast.authorizeEffect(enemy, ClassAbilityHostileEffect.SLOW));
        assertThrows(IllegalStateException.class, () -> cast.runLater(1L, () -> { }));
        assertNull(abilities.bound(FORM, AbilitySlot.SIGNATURE));
        assertEquals(1, counters[0]);
    }

    @Test
    void changingClassCancelsTheCastersPendingWorkButKeepsTheBinding() {
        openBattlemageWithEnemy();
        int[] counters = new int[2];
        bind(cast -> {
            cast.onCancel(() -> counters[0]++);
            cast.runLater(40L, () -> counters[1]++);
            return ClassAbilityCastResult.SUCCESS;
        });
        assertTrue(module.useAbility(player, AbilitySlot.SIGNATURE).successful());

        assertTrue(module.selectForm(player, "spellcaster").accepted());

        assertEquals(1, counters[0]);
        assertFalse(casts.get(0).active());
        MockBukkit.getMock().getScheduler().performTicks(60);
        assertEquals(0, counters[1], "A cast must not outlive the class that made it");
        assertNotNull(abilities.bound(FORM, AbilitySlot.SIGNATURE));
    }

    @Test
    void aCastWhoseTasksFinishEndsWithoutRunningItsCancelCleanup() {
        LivingEntity enemy = openBattlemageWithEnemy();
        int[] counters = new int[2];
        double[] delayedDamage = new double[1];
        bind(cast -> {
            cast.onCancel(() -> counters[0]++);
            cast.runLater(5L, () -> {
                counters[1]++;
                delayedDamage[0] = cast.damage(enemy, 1D);
            });
            return ClassAbilityCastResult.SUCCESS;
        });
        assertTrue(module.useAbility(player, AbilitySlot.SIGNATURE).successful());

        MockBukkit.getMock().getScheduler().performTicks(10);

        assertEquals(1, counters[1]);
        assertTrue(delayedDamage[0] > 0D, "A scheduled task must still deal class damage");
        assertFalse(casts.get(0).active());
        abilities.unregisterOwner(addon);
        assertEquals(0, counters[0], "A finished cast has nothing to clean up");
    }

    @Test
    void protectionPluginsCanCancelACustomAbilitysHostileEffects() {
        LivingEntity enemy = openBattlemageWithEnemy();
        Veto veto = new Veto();
        Bukkit.getPluginManager().registerEvents(veto, MetadataHandler.PLUGIN);
        double[] dealt = {-1D};
        boolean[] slowAllowed = {true};
        bind(cast -> {
            dealt[0] = cast.damage(enemy, 1.5D);
            slowAllowed[0] = cast.authorizeEffect(enemy, ClassAbilityHostileEffect.SLOW);
            return ClassAbilityCastResult.SUCCESS;
        });
        double healthBefore = enemy.getHealth();

        assertTrue(module.useAbility(player, AbilitySlot.SIGNATURE).successful());

        assertEquals(0D, dealt[0]);
        assertFalse(slowAllowed[0]);
        assertEquals(healthBefore, enemy.getHealth(), "A cancelled effect must not damage the elite");
        assertEquals(List.of(key + " DAMAGE", key + " SLOW"), veto.seen);
    }

    public static final class Veto implements Listener {
        private final List<String> seen = new ArrayList<>();

        @EventHandler
        public void onAffect(ClassAbilityAffectEliteEvent event) {
            seen.add(event.getAbilityId() + " " + event.getEffect());
            event.setCancelled(true);
        }
    }
}
