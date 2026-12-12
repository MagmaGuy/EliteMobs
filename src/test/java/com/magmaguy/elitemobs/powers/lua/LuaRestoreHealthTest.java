package com.magmaguy.elitemobs.powers.lua;

import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Pins entity:restore_health on non-elites: it heals up to the current maximum, never lowers health. */
class LuaRestoreHealthTest {
    private ServerMock server;
    private PlayerMock player;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        player = server.addPlayer("Frost");
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private void boostMaxHealthBy(double amount) {
        player.getAttribute(Attribute.MAX_HEALTH).addModifier(new AttributeModifier(
                new NamespacedKey("elitemobs_test", "gear_health"), amount,
                AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.ANY));
    }

    @Test
    void aBoostedPlayerIsHealedToTheirCurrentMaximumNotCutToTheBase() {
        boostMaxHealthBy(10);
        assertEquals(30.0, player.getAttribute(Attribute.MAX_HEALTH).getValue());
        player.setHealth(26);
        LuaPowerEntityTables.restoreNonEliteHealth(player, 20);
        assertEquals(30.0, player.getHealth());
    }

    @Test
    void aSmallHealOnABoostedPlayerAddsExactlyTheAmount() {
        boostMaxHealthBy(10);
        player.setHealth(22);
        LuaPowerEntityTables.restoreNonEliteHealth(player, 4);
        assertEquals(26.0, player.getHealth());
    }

    @Test
    void invalidAmountsCannotDamageOrFullyHealThePlayer() {
        player.setHealth(12);
        for (double amount : new double[]{-5, 0, Double.NaN, Double.POSITIVE_INFINITY}) {
            LuaPowerEntityTables.restoreNonEliteHealth(player, amount);
            assertEquals(12, player.getHealth());
        }
    }

    @Test
    void healingNeverLowersHealthAfterAMaximumModifierIsLost() {
        boostMaxHealthBy(10);
        player.setHealth(28);
        var attribute = player.getAttribute(Attribute.MAX_HEALTH);
        attribute.getModifiers().forEach(attribute::removeModifier);
        assertEquals(20, attribute.getValue());
        LuaPowerEntityTables.restoreNonEliteHealth(player, 1);
        assertEquals(28, player.getHealth());
    }

    @Test
    void anUnboostedPlayerIsStillCappedAtTwenty() {
        player.setHealth(15);
        LuaPowerEntityTables.restoreNonEliteHealth(player, 50);
        assertEquals(20.0, player.getHealth());
    }
}
