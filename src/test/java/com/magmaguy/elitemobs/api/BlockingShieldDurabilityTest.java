package com.magmaguy.elitemobs.api;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.collateralminecraftchanges.AlternativeDurabilityLoss;
import com.magmaguy.elitemobs.config.ItemSettingsConfig;
import com.magmaguy.elitemobs.entitytracker.EntityTracker;
import com.magmaguy.elitemobs.items.ItemTagger;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.playerdata.ElitePlayerInventory;
import org.bukkit.Material;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Zombie;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/** An elite shield wears down like the rest of a player's elite gear, on death only. Ordinary shields still break. */
class BlockingShieldDurabilityTest {
    /** A vanilla shield has 336 durability. A constant, because Paper cannot load Material data before the mock server. */
    private static final int LAST_POINT = 335;

    private MockedStatic<ItemSettingsConfig> settings;
    private MockedStatic<ElitePlayerInventory> inventories;
    private MockedStatic<EntityTracker> tracker;
    private MockedStatic<ItemTagger> tagger;
    private PlayerMock player;

    @BeforeEach
    void open() {
        var server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        settings = mockStatic(ItemSettingsConfig.class);
        settings.when(ItemSettingsConfig::isEliteDurability).thenReturn(true);
        settings.when(ItemSettingsConfig::isPreventEliteItemsFromBreaking).thenReturn(true);
        inventories = mockStatic(ElitePlayerInventory.class);
        inventories.when(() -> ElitePlayerInventory.getPlayer(any())).thenReturn(mock(ElitePlayerInventory.class));
        EliteEntity elite = mock(EliteEntity.class);
        when(elite.getLivingEntity()).thenReturn(mock(Zombie.class));
        tracker = mockStatic(EntityTracker.class);
        tracker.when(() -> EntityTracker.getEliteMobEntity(any(org.bukkit.entity.Entity.class))).thenReturn(elite);
        // MockBukkit has no custom tag container, so a named shield stands in for an elite one.
        tagger = mockStatic(ItemTagger.class);
        tagger.when(() -> ItemTagger.isEliteItem(any())).thenAnswer(call ->
                ((ItemStack) call.getArgument(0)).getItemMeta().hasDisplayName());
        player = new PlayerMock(server, "Blocker") {
            @Override public boolean isBlocking() { return true; }
        };
        server.addPlayer(player);
    }

    @AfterEach
    void close() {
        tagger.close();
        tracker.close();
        inventories.close();
        settings.close();
        MockBukkit.unmock();
        MetadataHandler.PLUGIN = null;
    }

    @Test
    void anEliteShieldLosesNothingWhileBlocking() {
        player.getInventory().setItemInOffHand(shield(true, 10));
        blockAnEliteArrow();
        assertEquals(10, damage(player.getInventory().getItemInOffHand()));
    }

    @Test
    void anEliteShieldOnItsLastPointIsNotDestroyed() {
        player.getInventory().setItemInMainHand(shield(true, LAST_POINT));
        blockAnEliteArrow();
        assertEquals(Material.SHIELD, player.getInventory().getItemInMainHand().getType());
        assertEquals(LAST_POINT, damage(player.getInventory().getItemInMainHand()));
    }

    @Test
    void anOrdinaryShieldWearsDownAndBreaks() {
        player.getInventory().setItemInOffHand(shield(false, 10));
        blockAnEliteArrow();
        assertEquals(15, damage(player.getInventory().getItemInOffHand()));

        player.getInventory().setItemInOffHand(shield(false, LAST_POINT));
        blockAnEliteArrow();
        assertTrue(player.getInventory().getItemInOffHand().getType().isAir());
    }

    /** With death durability off, elite gear follows vanilla, and so does the shield. */
    @Test
    void anEliteShieldFollowsVanillaWhenDeathDurabilityIsOff() {
        settings.when(ItemSettingsConfig::isEliteDurability).thenReturn(false);
        player.getInventory().setItemInOffHand(shield(true, 10));
        blockAnEliteArrow();
        assertEquals(15, damage(player.getInventory().getItemInOffHand()));
    }

    @Test
    void anUnbreakableShieldTakesNoDamage() {
        ItemStack shield = shield(false, LAST_POINT);
        shield.editMeta(meta -> meta.setUnbreakable(true));
        player.getInventory().setItemInOffHand(shield);
        blockAnEliteArrow();
        assertEquals(LAST_POINT, damage(player.getInventory().getItemInOffHand()));
    }

    @Test
    void aShieldBreaksAtItsOwnMaximum() {
        ItemStack shield = shield(false, 96);
        shield.editMeta(Damageable.class, meta -> meta.setMaxDamage(100));
        player.getInventory().setItemInOffHand(shield);
        blockAnEliteArrow();
        assertTrue(player.getInventory().getItemInOffHand().getType().isAir());
    }

    /** Blocking ordinary mobs goes through vanilla's own item damage. */
    @Test
    void vanillaWearIsCancelledForEliteShieldsOnly() {
        assertTrue(itemDamage(shield(true, 0)).isCancelled());
        assertFalse(itemDamage(shield(false, 0)).isCancelled());
    }

    private PlayerItemDamageEvent itemDamage(ItemStack item) {
        PlayerItemDamageEvent event = new PlayerItemDamageEvent(player, item, 1, 1);
        new AlternativeDurabilityLoss().onDurabilityLoss(event);
        return event;
    }

    private void blockAnEliteArrow() {
        Arrow arrow = mock(Arrow.class);
        when(arrow.getShooter()).thenReturn(mock(Zombie.class));
        EntityDamageByEntityEvent event = mock(EntityDamageByEntityEvent.class);
        when(event.getDamager()).thenReturn(arrow);
        when(event.getEntity()).thenReturn(player);
        new PlayerDamagedByEliteMobEvent.PlayerDamagedByEliteMobEventFilter().onEliteDamagePlayer(event);
    }

    private static ItemStack shield(boolean elite, int damage) {
        ItemStack shield = new ItemStack(Material.SHIELD);
        shield.editMeta(Damageable.class, meta -> {
            meta.setDamage(damage);
            if (elite) meta.setDisplayName("Elite shield");
        });
        return shield;
    }

    private static int damage(ItemStack shield) {
        return ((Damageable) shield.getItemMeta()).getDamage();
    }
}
