package com.magmaguy.elitemobs.advancedcombat;

import com.magmaguy.elitemobs.advancedcombat.addon.CustomClassAbilities;
import com.magmaguy.elitemobs.advancedcombat.classes.AbilitySlot;
import com.magmaguy.elitemobs.api.classability.ClassAbilityCastResult;
import com.magmaguy.elitemobs.combatsystem.CombatDamageContext;
import com.magmaguy.elitemobs.skills.WeaponIdentityResolver;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Class ability damage reads the caster's gear once, at cast, and the affinity listener leaves it
 * alone. MockBukkit cannot parse EliteMobs item tags (ItemMetaMock#getCustomTagContainer is not
 * implemented), so equipped items are only read here through the weapon identity, and the gear
 * values themselves are covered by ClassAbilityGearTest and the real-client checks.
 */
class ClassAbilityGearBehaviorTest extends CombatBehaviorFixture {
    private static final String FORM = "battlemage"; // staves and wands; a sword is off-class
    private static final int LEVEL = 61;

    private final CustomClassAbilities abilities = CustomClassAbilities.get();

    @AfterEach
    void forgetCustomAbilities() {
        abilities.clear();
    }

    @SuppressWarnings("deprecation")
    private LivingEntity sturdyMatchedEnemy() {
        assertTrue(module.setClassLevelForAdministration(player, FORM, LEVEL).applied());
        target().setLevel(LEVEL);
        LivingEntity enemy = target().getLivingEntity();
        enemy.setMaxHealth(1.0E12D);
        enemy.setHealth(1.0E12D);
        return enemy;
    }

    @Test
    void aRunLaterHitKeepsTheCastTimeGearAfterTheHandChanges() {
        LivingEntity enemy = sturdyMatchedEnemy();
        Plugin addon = MockBukkit.createMockPlugin("GearAddon");
        NamespacedKey key = new NamespacedKey(addon, "delayed_lance");
        List<Double> dealt = new ArrayList<>();
        List<Double> factors = new ArrayList<>();
        abilities.register(addon, key, "Delayed Lance", "Strikes now and again later.", 1D, cast -> {
            factors.add(cast.gearMultiplier(enemy));
            dealt.add(cast.damage(enemy, 1D));
            cast.runLater(5L, () -> {
                factors.add(cast.gearMultiplier(enemy));
                dealt.add(cast.damage(enemy, 1D));
            });
            return ClassAbilityCastResult.SUCCESS;
        });
        assertTrue(abilities.bind(addon, key, FORM, AbilitySlot.SIGNATURE, id -> true).bound());

        assertTrue(module.useAbility(player, AbilitySlot.SIGNATURE).successful());
        assertEquals(0.5D, factors.get(0), 1.0E-12D, "an empty hand casts at half damage, no affinity");

        // A live read would now see an off-class sword, 1.25 x 0.8 against this elite.
        player.getInventory().setItemInMainHand(new ItemStack(Material.DIAMOND_SWORD));
        MockBukkit.getMock().getScheduler().performTicks(10);

        assertEquals(2, dealt.size(), "the delayed hit must have run");
        assertEquals(factors.get(0), factors.get(1), 1.0E-12D, "the cast keeps the gear it started with");
        assertTrue(dealt.get(0) > 0D);
        assertEquals(dealt.get(0), dealt.get(1), dealt.get(0) * 1.0E-9D,
                "the delayed hit deals the cast-time damage");
    }

    @Test
    void aHeldArmorPieceHasNoWeaponIdentity() {
        assertNull(WeaponIdentityResolver.progressionSkill(new ItemStack(Material.DIAMOND_CHESTPLATE)),
                "capture gives a held chestplate level 0 because it has no weapon identity");
        assertNotNull(WeaponIdentityResolver.progressionSkill(new ItemStack(Material.DIAMOND_SWORD)));
    }

    @Test
    void theAffinityListenerLeavesClassAbilityDamageAlone() throws ReflectiveOperationException {
        fullCombatActive = true; // the affinity listener only acts while class mechanics are live
        sturdyMatchedEnemy();
        // The fixture builds its module directly; the listener reads the installed one.
        java.lang.reflect.Field instance = AdvancedCombatModule.class.getDeclaredField("instance");
        instance.setAccessible(true);
        assertNull(instance.get(null));
        instance.set(null, module); // module.close() clears it again
        double emptyHanded = outgoingDamage();
        player.getInventory().setItemInMainHand(new ItemStack(Material.DIAMOND_SWORD));

        assertEquals(0.8D, outgoingDamage() / emptyHanded, 1.0E-9D,
                "a weapon hit with an off-class sword still takes x0.8 when it lands");

        for (var domain : List.of(
                CombatDamageContext.ClassAbilityDamageDomain.SINGLE_TARGET_DIRECT,
                CombatDamageContext.ClassAbilityDamageDomain.AREA_BLAST, // detonations
                CombatDamageContext.ClassAbilityDamageDomain.AREA_PERIODIC)) {
            player.getInventory().setItemInMainHand(new ItemStack(Material.DIAMOND_SWORD));
            double[] withSword = new double[1];
            CombatDamageContext.runClassAbilityDamage(domain, () -> withSword[0] = outgoingDamage());
            player.getInventory().setItemInMainHand(null);
            double[] emptyHand = new double[1];
            CombatDamageContext.runClassAbilityDamage(domain, () -> emptyHand[0] = outgoingDamage());
            assertEquals(emptyHand[0], withSword[0], 1.0E-9D, domain + ": ability damage, and a detonation"
                    + " or bleed derived from it, already carries the cast-time affinity; the listener adds none");
        }
    }
}
