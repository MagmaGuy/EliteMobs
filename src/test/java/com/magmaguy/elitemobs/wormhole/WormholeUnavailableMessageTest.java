package com.magmaguy.elitemobs.wormhole;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.config.CommandMessagesConfig;
import com.magmaguy.elitemobs.config.WormholesConfig;
import com.magmaguy.elitemobs.config.contentpackages.ContentPackagesConfigFields;
import com.magmaguy.elitemobs.config.wormholes.WormholeConfigFields;
import com.magmaguy.elitemobs.dungeons.EMPackage;
import com.magmaguy.elitemobs.mobconstructor.PersistentObjectHandler;
import org.bukkit.World;
import org.bukkit.event.world.WorldLoadEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** EliteMobs#253: what a wormhole tells a player when it cannot take them anywhere. */
class WormholeUnavailableMessageTest {
    private static final String MISSING = "portal leads nowhere";
    private static final String NOT_INSTALLED = "Dungeon $dungeonID is not installed!";
    private static final String SETUP = "To set up this portal run /em place wormhole $filename $number";
    private static final String PACKAGE = "autotester_uninstalled_dungeon.yml";

    private ServerMock server;

    @BeforeEach
    void open() throws ReflectiveOperationException {
        server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        PersistentObjectHandler.shutdown();
        server.getPluginManager().registerEvents(new PersistentObjectHandler.PersistentObjectHandlerEvents(), MetadataHandler.PLUGIN);
        setStatic(WormholesConfig.class, "defaultPortalMissingMessage", MISSING);
        setStatic(WormholesConfig.class, "dungeonNotInstalledMessage", NOT_INSTALLED);
        setStatic(CommandMessagesConfig.class, "wormholeOpSetupMessage", SETUP);
    }

    @AfterEach
    void close() throws ReflectiveOperationException {
        Wormhole.shutdown();
        EMPackage.getEmPackages().clear();
        PersistentObjectHandler.shutdown();
        setStatic(WormholesConfig.class, "defaultPortalMissingMessage", null);
        setStatic(WormholesConfig.class, "dungeonNotInstalledMessage", null);
        setStatic(CommandMessagesConfig.class, "wormholeOpSetupMessage", null);
        MockBukkit.unmock();
        MetadataHandler.PLUGIN = null;
    }

    @Test
    void setupMessageClearsWhenTheWorldLoadsAfterTheWormhole() {
        Wormhole wormhole = new Wormhole(new WormholeConfigFields("late_world_wormhole.yml", true,
                "late_world,1.5,64.0,1.5,0.0,0.0", "late_world,9.5,64.0,9.5,0.0,0.0", Wormhole.WormholeStyle.NONE));
        WormholeEntry entry = wormhole.getWormholeEntry1();
        assertNotNull(entry.getOpMessage(), "Before its world loads the end asks an admin to set it up");
        assertTrue(entry.isCoordinateInUnloadedWorld());

        World world = server.addSimpleWorld("late_world");
        server.getPluginManager().callEvent(new WorldLoadEvent(world));

        assertSame(world, entry.getLocation().getWorld());
        assertNull(entry.getOpMessage(), "A correctly configured end must not keep the set-up message");
        assertNull(entry.getPortalMissingMessage());
        assertFalse(entry.isShowDownloadHint());
        assertFalse(entry.isCoordinateInUnloadedWorld());
    }

    @Test
    void anEndWithoutALocationWorksAsSoonAsItIsPlaced() {
        World world = server.addSimpleWorld("hub");
        WormholeConfigFields fields = org.mockito.Mockito.spy(new WormholeConfigFields("unplaced.yml", true,
                "hub,1.5,64.0,1.5,0.0,0.0", null, Wormhole.WormholeStyle.NONE));
        org.mockito.Mockito.doNothing().when(fields).setWormholeEntryLocation(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyInt());
        fields.setLocation2Text("Exit");
        WormholeEntry end = new Wormhole(fields).getWormholeEntry2();
        assertFalse(WormholeEntry.getWormholeEntries().contains(end));

        PlayerMock player = server.addPlayer();
        player.teleport(world.getSpawnLocation());
        end.updateLocation(player);

        assertTrue(WormholeEntry.getWormholeEntries().contains(end), "the manager ticks registered ends only");
        assertSame(world, end.getLocation().getWorld());
    }

    @Test
    void uninstalledPackageDestinationIsReportedWhenThePortalIsUsed() throws ReflectiveOperationException {
        World world = server.addSimpleWorld("hub");
        // Built before the package exists, as on every boot: wormholes load before content packages.
        Wormhole wormhole = new Wormhole(new WormholeConfigFields("hub_to_dungeon.yml", true,
                "hub,1.5,64.0,1.5,0.0,0.0", PACKAGE, Wormhole.WormholeStyle.NONE));
        assertEquals(MISSING, wormhole.getWormholeEntry2().getPortalMissingMessage());
        registerPackage(false);

        PlayerMock player = server.addPlayer();
        player.setOp(false);
        teleport(wormhole.getWormholeEntry1(), player);

        assertEquals("Dungeon Test Dungeon is not installed!", player.nextMessage());
        assertNull(player.nextMessage());
        assertSame(world, player.getWorld());
    }

    @Test
    void installedPackageWithoutDestinationKeepsTheGenericMessage() throws ReflectiveOperationException {
        server.addSimpleWorld("hub");
        Wormhole wormhole = new Wormhole(new WormholeConfigFields("hub_to_dungeon.yml", true,
                "hub,1.5,64.0,1.5,0.0,0.0", PACKAGE, Wormhole.WormholeStyle.NONE));
        registerPackage(true);

        PlayerMock player = server.addPlayer();
        player.setOp(false);
        teleport(wormhole.getWormholeEntry1(), player);

        assertEquals(MISSING, player.nextMessage());
        assertNull(wormhole.getWormholeEntry2().getUninstalledDestinationPackage());
    }

    /** Neither kind has a fixed destination: the portal opens the menu that starts a run. */
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(classes = {
            com.magmaguy.elitemobs.dungeons.DynamicDungeonPackage.class,
            com.magmaguy.elitemobs.dungeons.WorldInstancedDungeonPackage.class})
    void anInstalledDungeonOpensItsMenu(Class<? extends EMPackage> type) throws ReflectiveOperationException {
        server.addSimpleWorld("hub");
        Wormhole wormhole = new Wormhole(new WormholeConfigFields("hub_to_dungeon.yml", true,
                "hub,1.5,64.0,1.5,0.0,0.0", PACKAGE, Wormhole.WormholeStyle.NONE));
        registerPackage(true, type);
        PlayerMock player = server.addPlayer();
        try (var dungeons = org.mockito.Mockito.mockStatic(com.magmaguy.elitemobs.commands.DungeonCommands.class)) {
            teleport(wormhole.getWormholeEntry1(), player);
            dungeons.verify(() -> com.magmaguy.elitemobs.commands.DungeonCommands.teleport(player, PACKAGE));
        }
        assertNull(player.nextMessage());
    }

    @Test
    void unknownPackageIsNotReportedAsUninstalled() {
        server.addSimpleWorld("hub");
        Wormhole wormhole = new Wormhole(new WormholeConfigFields("hub_to_nothing.yml", true,
                "hub,1.5,64.0,1.5,0.0,0.0", "no_such_package.yml", Wormhole.WormholeStyle.NONE));
        assertNull(wormhole.getWormholeEntry2().getUninstalledDestinationPackage());
        assertNull(wormhole.getWormholeEntry1().getUninstalledDestinationPackage(), "A coordinate end names no package");
    }

    private static void registerPackage(boolean installed) {
        registerPackage(installed, EMPackage.class);
    }

    private static void registerPackage(boolean installed, Class<? extends EMPackage> type) {
        ContentPackagesConfigFields fields = mock(ContentPackagesConfigFields.class);
        when(fields.getName()).thenReturn("Test Dungeon");
        EMPackage emPackage = mock(type);
        when(emPackage.getContentPackagesConfigFields()).thenReturn(fields);
        when(emPackage.isDownloaded()).thenReturn(installed);
        when(emPackage.isInstalled()).thenReturn(installed);
        EMPackage.getEmPackages().put(PACKAGE, emPackage);
    }

    private static void teleport(WormholeEntry source, PlayerMock player) throws ReflectiveOperationException {
        Method method = WormholeManager.class.getDeclaredMethod("teleportPlayer", WormholeEntry.class,
                org.bukkit.entity.Player.class);
        method.setAccessible(true);
        method.invoke(WormholeManager.getInstance(false), source, player);
    }

    private static void setStatic(Class<?> owner, String name, Object value) throws ReflectiveOperationException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        field.set(null, value);
    }
}
