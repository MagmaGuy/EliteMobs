package com.magmaguy.elitemobs.advancedcombat;

import com.magmaguy.easyminecraftgoals.NMSAdapter;
import com.magmaguy.easyminecraftgoals.NMSManager;
import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.combatsystem.combattag.DungeonCombatRuntime;
import com.magmaguy.elitemobs.config.AdvancedCombatSystemConfig;
import com.magmaguy.elitemobs.config.contentpackages.ContentPackagesConfigFields;
import com.magmaguy.elitemobs.dungeons.EliteMobsWorld;
import com.magmaguy.magmacore.instance.InstanceProtector;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.BlockFace;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;
import org.mockito.MockedStatic;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

/**
 * enableInAllWorlds runs the Advanced Combat mode (health pool, fixed hunger, no natural regeneration) for players in
 * every world. With the key off, its default, only EliteMobs content worlds run it, as before the key existed.
 * The runtime and its listeners are the real ones; a login is MockBukkit's reconnect, which fires the join event.
 */
class AdvancedCombatAllWorldsTest {
    private static final double VANILLA_HEALTH = 20D;
    private static final double POOL_HEALTH = VANILLA_HEALTH + AdvancedCombatRules.maxHealthFlatIncrease();

    private ServerMock server;
    private Plugin plugin;
    private WorldMock normal, otherNormal, content;
    private ModePlayer player;
    private MockedStatic<NMSManager> nms;
    private DungeonCombatRuntime combatClock;
    private final Map<Field, Object> previousSettings = new HashMap<>();

    /** A player whose client-only health packets, which MockBukkit does not model, are accepted and dropped. */
    private static final class ModePlayer extends PlayerMock {
        private boolean healthScaled;
        private double healthScale = 20D;

        private ModePlayer(ServerMock server, String name) {
            super(server, name);
        }

        @Override public void sendHealthUpdate(double health, int foodLevel, float saturation) { }

        @Override public void sendHealthUpdate() { }

        @Override public void setHealthScaled(boolean scaled) { healthScaled = scaled; }

        @Override public boolean isHealthScaled() { return healthScaled; }

        @Override public void setHealthScale(double scale) { healthScale = scale; }

        @Override public double getHealthScale() { return healthScale; }
    }

    @BeforeEach
    void open() throws ReflectiveOperationException {
        server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        plugin = MetadataHandler.PLUGIN;
        normal = server.addSimpleWorld("world");
        otherNormal = server.addSimpleWorld("world_nether");
        content = server.addSimpleWorld("em_primis");
        EliteMobsWorld.create(content.getUID(), new ContentPackagesConfigFields("primis.yml", true));
        set("enabled", true);
        set("enableInAllWorlds", false);
        // The runtime asks the adapter for the Ranger's packet ammunition when it starts; none is granted here.
        NMSAdapter adapter = mock(NMSAdapter.class);
        nms = mockStatic(NMSManager.class);
        nms.when(NMSManager::getAdapter).thenReturn(adapter);
        player = new ModePlayer(server, "Member");
        server.addPlayer(player);
        player.teleport(normal.getSpawnLocation());
    }

    @AfterEach
    void close() throws ReflectiveOperationException {
        try {
            AdvancedCombatRuntime.shutdownIfInitialized();
            DungeonCombatRuntime.shutdownIfInitialized();
            EliteMobsWorld.destroy(content.getUID());
            InstanceProtector.shutdown();
            for (Map.Entry<Field, Object> entry : previousSettings.entrySet()) entry.getKey().set(null, entry.getValue());
            if (nms != null) nms.close();
        } finally {
            MockBukkit.unmock();
        }
    }

    @Test
    void withTheKeyOffANormalWorldPlayerHasNoneOfTheModeAndAContentWorldPlayerHasIt() {
        startRuntime();
        server.getScheduler().performTicks(25);
        assertVanilla("a normal world, key off");

        player.teleport(content.getSpawnLocation());
        server.getScheduler().performTicks(25);
        assertMode("a content world, key off");

        player.teleport(normal.getSpawnLocation());
        server.getScheduler().performTicks(25);
        assertVanilla("back in the normal world, key off");
    }

    @Test
    void withTheKeyOnANormalWorldPlayerHasTheModeAndKeepsItAcrossAWorldChangeAndARelog() throws ReflectiveOperationException {
        set("enableInAllWorlds", true);
        startRuntime();
        server.getScheduler().performTicks(25);
        assertMode("a normal world, key on");

        player.teleport(otherNormal.getSpawnLocation());
        server.getScheduler().performTicks(25);
        assertMode("another normal world, key on");

        player.disconnect();
        assertEquals(VANILLA_HEALTH, maxHealth(), "a logout hands the player back at vanilla max health");
        player.reconnect();
        server.getScheduler().performTicks(25);
        assertMode("after logging back in, key on");
    }

    @Test
    void theKeyNeedsTheCombatSystemEnabled() throws ReflectiveOperationException {
        set("enableInAllWorlds", true);
        set("enabled", false);
        assertFalse(AdvancedCombatScope.everywhere());
        assertFalse(AdvancedCombatScope.covers(player));
        assertFalse(AdvancedCombatScope.coversWorldOf(player));
    }

    @Test
    void turningTheKeyOffThroughAReloadRestoresVanillaMaxHealthAndHunger() throws ReflectiveOperationException {
        set("enableInAllWorlds", true);
        startRuntime();
        server.getScheduler().performTicks(25);
        assertMode("a normal world, key on");

        // /em reload: the soft-reload shutdown keeps the health modifier, the config loads with the key off, and
        // the recovery pass that runs for every online player before the new runtime starts clears what is left.
        AdvancedCombatRuntime.prepareForSoftReload();
        AdvancedCombatRuntime.shutdownIfInitialized();
        DungeonCombatRuntime.shutdownIfInitialized();
        set("enableInAllWorlds", false);
        AdvancedCombatStateRecovery.reconcile(player);
        startRuntime();
        server.getScheduler().performTicks(25);

        assertVanilla("a normal world after the key went off");
        player.setFoodLevel(11);
        server.getScheduler().performTicks(25);
        assertEquals(11, player.getFoodLevel(), "hunger is no longer held in place");
    }

    @Test
    void foodIsLeftAsItIsAndAnEatenCarrotHealsHalfItsSaturation() throws ReflectiveOperationException {
        set("enableInAllWorlds", true);
        startRuntime();
        player.getInventory().setItem(0, new ItemStack(Material.CARROT, 10));
        server.getScheduler().performTicks(45);
        assertMode("a normal world, key on");

        ItemStack held = player.getInventory().getItem(0);
        assertTrue(held.isSimilar(new ItemStack(Material.CARROT)), "the mode leaves food in the inventory unchanged");
        assertTrue(player.getInventory().addItem(new ItemStack(Material.CARROT)).isEmpty());
        assertEquals(11, player.getInventory().getItem(0).getAmount(), "more of the same food joins the stack");

        player.setHealth(20D);
        Bukkit.getPluginManager().callEvent(new PlayerItemConsumeEvent(player, new ItemStack(Material.CARROT), EquipmentSlot.HAND));
        server.getScheduler().performTicks(1);
        assertEquals(20D + 3.6D * AdvancedCombatRules.FOOD_SATURATION_TO_HEALTH, player.getHealth(), 1e-4,
                "a carrot (3.6 saturation) heals 1.8");
        assertEquals(AdvancedCombatRules.FOOD_LEVEL, player.getFoodLevel(), "hunger after eating");
    }

    @Test
    void aRightClickInTheAirWithFoodPutsHungerBackBelowFull() throws ReflectiveOperationException {
        set("enableInAllWorlds", true);
        startRuntime();
        server.getScheduler().performTicks(25);
        assertMode("a normal world, key on");

        // A PEACEFUL world raises hunger to 20 between scheduler ticks, without an event. Bukkit reports a right
        // click in the air as cancelled, and the server would refuse ordinary food at 20.
        player.setFoodLevel(20);
        PlayerInteractEvent click = new PlayerInteractEvent(
                player, Action.RIGHT_CLICK_AIR, new ItemStack(Material.CARROT), null, BlockFace.SELF);
        assertTrue(click.isCancelled(), "Bukkit's default for a click in the air");
        Bukkit.getPluginManager().callEvent(click);
        assertEquals(AdvancedCombatRules.FOOD_LEVEL, player.getFoodLevel(), "hunger when the server decides whether the food can be eaten");
    }

    private void startRuntime() {
        combatClock = new DungeonCombatRuntime(400L, 100L);
        Bukkit.getPluginManager().registerEvents(combatClock, plugin);
        combatClock.start();
        AdvancedCombatRuntime runtime = new AdvancedCombatRuntime(combatClock);
        Bukkit.getPluginManager().registerEvents(runtime, plugin);
        runtime.start();
    }

    private void assertMode(String where) {
        assertTrue(AdvancedCombatRuntime.isActive(player), "the mode is active in " + where);
        assertEquals(POOL_HEALTH, maxHealth(), "the health pool in " + where);
        assertEquals(AdvancedCombatRules.FOOD_LEVEL, player.getFoodLevel(), "fixed hunger in " + where);
        player.setFoodLevel(7);
        server.getScheduler().performTicks(2);
        assertEquals(AdvancedCombatRules.FOOD_LEVEL, player.getFoodLevel(), "hunger is held in place in " + where);
        assertTrue(naturalRegenerationCancelled(), "natural regeneration is cancelled in " + where);
    }

    private void assertVanilla(String where) {
        assertFalse(AdvancedCombatRuntime.isActive(player), "the mode is not active in " + where);
        assertEquals(VANILLA_HEALTH, maxHealth(), "vanilla max health in " + where);
        assertFalse(naturalRegenerationCancelled(), "natural regeneration is left alone in " + where);
    }

    private double maxHealth() {
        return player.getAttribute(Attribute.MAX_HEALTH).getValue();
    }

    private boolean naturalRegenerationCancelled() {
        EntityRegainHealthEvent event = new EntityRegainHealthEvent(player, 1D, EntityRegainHealthEvent.RegainReason.SATIATED);
        Bukkit.getPluginManager().callEvent(event);
        return event.isCancelled();
    }

    private void set(String name, Object value) throws ReflectiveOperationException {
        Field field = AdvancedCombatSystemConfig.class.getDeclaredField(name);
        field.setAccessible(true);
        previousSettings.putIfAbsent(field, field.get(null));
        field.set(null, value);
    }
}
