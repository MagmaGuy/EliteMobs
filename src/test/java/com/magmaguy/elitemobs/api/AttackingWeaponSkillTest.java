package com.magmaguy.elitemobs.api;

import com.magmaguy.elitemobs.combatsystem.AttackingWeapon;
import com.magmaguy.elitemobs.skills.SkillType;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * EliteMobs#245: a spear charged from the off-hand deals the hit, so the hit's weapon skill (damage scaling, skill
 * bonuses and weapon XP) is the spear's, never the main-hand item's. A normal swing still reads the main hand.
 */
class AttackingWeaponSkillTest {
    private ServerMock server;
    private UsingPlayer player;

    /** MockBukkit does not model item use; the test sets the item the player is using. */
    private static final class UsingPlayer extends PlayerMock {
        private ItemStack inUse;

        private UsingPlayer(ServerMock server) {
            super(server, "Spearman");
        }

        @Override public ItemStack getItemInUse() { return inUse; }
    }

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        player = new UsingPlayer(server);
        server.addPlayer(player);
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void offHandSpearChargeWithAnEmptyMainHandIsASpearHit() {
        ItemStack spear = new ItemStack(Material.IRON_SPEAR);
        player.getInventory().setItemInOffHand(spear);
        player.inUse = spear;

        assertSame(spear, AttackingWeapon.melee(player));
        assertFalse(AttackingWeapon.isMainHand(player));
        assertEquals(SkillType.SPEARS, EliteMobDamagedByPlayerEvent.getWeaponSkillType(player));
    }

    @Test
    void offHandSpearChargeWithASwordInTheMainHandCreditsOnlyTheSpear() {
        ItemStack spear = new ItemStack(Material.IRON_SPEAR);
        player.getInventory().setItemInMainHand(new ItemStack(Material.IRON_SWORD));
        player.getInventory().setItemInOffHand(spear);
        player.inUse = spear;

        assertSame(spear, AttackingWeapon.melee(player));
        assertEquals(SkillType.SPEARS, EliteMobDamagedByPlayerEvent.getWeaponSkillType(player));
    }

    @Test
    void aSwingWithNothingInUseReadsTheMainHand() {
        player.getInventory().setItemInMainHand(new ItemStack(Material.IRON_SWORD));
        player.getInventory().setItemInOffHand(new ItemStack(Material.IRON_SPEAR));

        assertEquals(Material.IRON_SWORD, AttackingWeapon.melee(player).getType());
        assertTrue(AttackingWeapon.isMainHand(player));
        assertEquals(SkillType.SWORDS, EliteMobDamagedByPlayerEvent.getWeaponSkillType(player));
    }

    @Test
    void anItemInUseThatIsNotASpearDoesNotReplaceTheMainHand() {
        player.getInventory().setItemInMainHand(new ItemStack(Material.IRON_AXE));
        ItemStack shield = new ItemStack(Material.SHIELD);
        player.getInventory().setItemInOffHand(shield);
        player.inUse = shield;

        assertEquals(Material.IRON_AXE, AttackingWeapon.melee(player).getType());
        assertTrue(AttackingWeapon.isMainHand(player));
        assertEquals(SkillType.AXES, EliteMobDamagedByPlayerEvent.getWeaponSkillType(player));
    }

    @Test
    void anEmptyHandSwingHasNoWeaponSkill() {
        assertNull(EliteMobDamagedByPlayerEvent.getWeaponSkillType(player));
    }
}
