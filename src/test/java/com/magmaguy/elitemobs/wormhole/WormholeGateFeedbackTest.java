package com.magmaguy.elitemobs.wormhole;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.PluginState;
import com.magmaguy.elitemobs.api.PlayerTeleportEvent;
import com.magmaguy.elitemobs.config.WormholesConfig;
import com.magmaguy.elitemobs.config.contentpackages.ContentPackagesConfigFields;
import com.magmaguy.elitemobs.config.wormholes.WormholeConfigFields;
import com.magmaguy.elitemobs.dungeons.EMPackage;
import com.magmaguy.elitemobs.mobconstructor.PersistentObjectHandler;
import com.magmaguy.elitemobs.playerdata.database.PlayerData;
import com.magmaguy.elitemobs.quests.playercooldowns.PlayerQuestCooldowns;
import com.magmaguy.elitemobs.transport.TransportModule;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockito.MockedStatic;

import java.lang.reflect.Field;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * EliteMobs#253: what a player standing in a wormhole hears, driven through the real per-check gate
 * ({@code checkForTeleports}) rather than {@code teleportPlayer}, which the permission gate sits in front of.
 */
class WormholeGateFeedbackTest {
    private static final String LOCKED = "You can't go here yet!";
    private static final String NOT_INSTALLED = "Dungeon $dungeonID is not installed!";
    private static final String MISSING = "portal leads nowhere";
    private static final String PERMISSION = "elitequest.test_quest.yml";
    private static final String PACKAGE = "autotester_uninstalled_dungeon.yml";

    private ServerMock server;
    private World world;
    private PluginState previousState;

    @BeforeEach
    void open() throws ReflectiveOperationException {
        server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        previousState = MetadataHandler.pluginState;
        MetadataHandler.pluginState = PluginState.INITIALIZED;
        PersistentObjectHandler.shutdown();
        server.getPluginManager().registerEvents(new PersistentObjectHandler.PersistentObjectHandlerEvents(), MetadataHandler.PLUGIN);
        server.getPluginManager().registerEvents(new PlayerTeleportEvent.PlayerTeleportEventExecutor(), MetadataHandler.PLUGIN);
        setStatic(WormholesConfig.class, "wormholeLockedMessage", LOCKED);
        setStatic(WormholesConfig.class, "dungeonNotInstalledMessage", NOT_INSTALLED);
        setStatic(WormholesConfig.class, "defaultPortalMissingMessage", MISSING);
        world = server.addSimpleWorld("hub");
    }

    @AfterEach
    void close() throws ReflectiveOperationException {
        Wormhole.shutdown();
        EMPackage.getEmPackages().clear();
        PersistentObjectHandler.shutdown();
        PlayerQuestCooldowns.getBypassedPlayers().clear();
        setStatic(WormholesConfig.class, "wormholeLockedMessage", null);
        setStatic(WormholesConfig.class, "dungeonNotInstalledMessage", null);
        setStatic(WormholesConfig.class, "defaultPortalMissingMessage", null);
        MetadataHandler.pluginState = previousState;
        MockBukkit.unmock();
        MetadataHandler.PLUGIN = null;
    }

    @Test
    void coordinateWormholeWithoutPermissionSaysLockedOnceOverThreeChecks() {
        Wormhole wormhole = coordinateWormhole(PERMISSION);
        PlayerMock player = playerAt(wormhole.getWormholeEntry1());

        check(wormhole.getWormholeEntry1(), player, 3);

        assertEquals(LOCKED, player.nextMessage());
        assertNull(player.nextMessage(), "one message per approach, not one per check");
        assertAtSource(wormhole, player);
    }

    @Test
    void lockedWormholeToAnUninstalledDungeonSaysNotInstalledOnce() {
        registerPackage(false);
        Wormhole wormhole = packageWormhole(PERMISSION);
        PlayerMock player = playerAt(wormhole.getWormholeEntry1());

        check(wormhole.getWormholeEntry1(), player, 3);

        assertEquals("Dungeon Test Dungeon is not installed!", player.nextMessage());
        assertNull(player.nextMessage());
        assertAtSource(wormhole, player);
    }

    @Test
    void permittedPlayerToAnUninstalledDungeonHearsItOnce() {
        registerPackage(false);
        Wormhole wormhole = packageWormhole(null);
        PlayerMock player = playerAt(wormhole.getWormholeEntry1());

        check(wormhole.getWormholeEntry1(), player, 3);

        assertEquals("Dungeon Test Dungeon is not installed!", player.nextMessage());
        assertNull(player.nextMessage(), "the unavailable-destination path also waits for the next approach");
    }

    @Test
    void portalLeadingNowhereSaysSoOnce() {
        registerPackage(true);
        Wormhole wormhole = packageWormhole(null);
        PlayerMock player = playerAt(wormhole.getWormholeEntry1());

        check(wormhole.getWormholeEntry1(), player, 3);

        assertEquals(MISSING, player.nextMessage());
        assertNull(player.nextMessage());
    }

    @Test
    void playerInFlightTransitStaysSilentAndKeepsNoCooldown() {
        Wormhole wormhole = coordinateWormhole(PERMISSION);
        PlayerMock player = playerAt(wormhole.getWormholeEntry1());

        try (MockedStatic<TransportModule> transport = mockStatic(TransportModule.class)) {
            transport.when(() -> TransportModule.isInTransit(any(Player.class))).thenReturn(true);
            check(wormhole.getWormholeEntry1(), player, 3);
        }
        assertNull(player.nextMessage(), "a rider passing through hears nothing");
        assertFalse(WormholeManager.getInstance(false).getPlayerTeleportData().containsKey(player.getUniqueId()));

        check(wormhole.getWormholeEntry1(), player, 1);
        assertEquals(LOCKED, player.nextMessage(), "after landing in the portal the player is told once");
    }

    @Test
    void playerOnCooldownStaysSilent() {
        Wormhole wormhole = coordinateWormhole(PERMISSION);
        PlayerMock player = playerAt(wormhole.getWormholeEntry1());
        WormholeManager.getInstance(false).addPlayerToCooldown(player, wormhole.getWormholeEntry1());

        check(wormhole.getWormholeEntry1(), player, 3);

        assertNull(player.nextMessage());
        assertAtSource(wormhole, player);
    }

    @Test
    void playerWithThePermissionGoesThrough() {
        Wormhole wormhole = coordinateWormhole(PERMISSION);
        PlayerMock player = playerAt(wormhole.getWormholeEntry1());
        player.addAttachment(MetadataHandler.PLUGIN, PERMISSION, true);

        travel(wormhole, player);
    }

    @Test
    void playerWithQuestBypassGoesThrough() {
        Wormhole wormhole = coordinateWormhole(PERMISSION);
        PlayerMock player = playerAt(wormhole.getWormholeEntry1());
        PlayerQuestCooldowns.toggleBypass(player);

        travel(wormhole, player);
    }

    @Test
    void operatorGoesThrough() {
        Wormhole wormhole = coordinateWormhole(PERMISSION);
        PlayerMock player = playerAt(wormhole.getWormholeEntry1());
        player.setOp(true);

        travel(wormhole, player);
    }

    private void travel(Wormhole wormhole, PlayerMock player) {
        try (MockedStatic<PlayerData> ignored = mockStatic(PlayerData.class)) {
            check(wormhole.getWormholeEntry1(), player, 1);
        }
        assertNull(player.nextMessage(), "no locked message for a player allowed through");
        Location destination = wormhole.getWormholeEntry2().getLocation();
        assertEquals(0, player.getLocation().distanceSquared(destination), 1e-6, "the player arrived at the other end");
    }

    private Wormhole coordinateWormhole(String permission) {
        WormholeConfigFields fields = new WormholeConfigFields("locked_coordinates.yml", true,
                "hub,1.5,64.0,1.5,0.0,0.0", "hub,40.5,64.0,40.5,0.0,0.0", Wormhole.WormholeStyle.NONE);
        fields.setPermission(permission);
        return new Wormhole(fields);
    }

    private Wormhole packageWormhole(String permission) {
        WormholeConfigFields fields = new WormholeConfigFields("hub_to_dungeon.yml", true,
                "hub,1.5,64.0,1.5,0.0,0.0", PACKAGE, Wormhole.WormholeStyle.NONE);
        fields.setPermission(permission);
        return new Wormhole(fields);
    }

    private PlayerMock playerAt(WormholeEntry entry) {
        PlayerMock player = server.addPlayer();
        player.setOp(false);
        player.teleport(entry.getLocation());
        return player;
    }

    private static void check(WormholeEntry entry, Player player, int times) {
        for (int i = 0; i < times; i++) WormholeManager.getInstance(false).checkForTeleports(entry, List.of(player));
    }

    private void assertAtSource(Wormhole wormhole, PlayerMock player) {
        assertEquals(0, player.getLocation().distanceSquared(wormhole.getWormholeEntry1().getLocation()), 1e-6,
                "the player was not moved");
        assertSame(world, player.getWorld());
        assertTrue(player.getActivePotionEffects().isEmpty(), "no blindness");
    }

    private static void registerPackage(boolean installed) {
        ContentPackagesConfigFields fields = mock(ContentPackagesConfigFields.class);
        when(fields.getName()).thenReturn("Test Dungeon");
        EMPackage emPackage = mock(EMPackage.class);
        when(emPackage.getContentPackagesConfigFields()).thenReturn(fields);
        when(emPackage.isDownloaded()).thenReturn(installed);
        when(emPackage.isInstalled()).thenReturn(installed);
        EMPackage.getEmPackages().put(PACKAGE, emPackage);
    }

    private static void setStatic(Class<?> owner, String name, Object value) throws ReflectiveOperationException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        field.set(null, value);
    }
}
