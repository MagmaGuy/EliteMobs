package com.magmaguy.elitemobs.mobconstructor.custombosses;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.config.EventsConfig;
import com.magmaguy.elitemobs.config.MobCombatSettingsConfig;
import com.magmaguy.elitemobs.config.custombosses.CustomBossesConfigFields;
import com.magmaguy.elitemobs.instanced.dungeons.DungeonInstance;
import com.magmaguy.elitemobs.mobconstructor.PersistentObjectHandler;
import org.bukkit.ChatColor;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;
import org.mockito.MockedStatic;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * A boss inside a dungeon instance sends its spawn and death lines to that instance's players only.
 * Bosses outside an instance keep the server-wide line and the announcementBroadcastWorldOnly setting.
 */
class InstancedBossAnnouncementTest {
    private static final String SPAWN = "The wind howls.";
    private static final String DEATH = "The queen is no more, slain by $playersName!";

    private ServerMock server;
    private WorldMock overworld;
    private WorldMock instanceWorld;
    /** In the instance's participant list but still outside its world, as between admission and the entry teleport. */
    private PlayerMock participant;
    /** Standing in the instance world without being a participant. */
    private PlayerMock staff;
    private PlayerMock outsider;
    private CustomBossesConfigFields config;
    private final Map<Field, Object> previousSettings = new HashMap<>();

    @BeforeEach
    void open() throws ReflectiveOperationException {
        server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        overworld = server.addSimpleWorld("world");
        instanceWorld = server.addSimpleWorld("em_id_frost_palace_1");
        participant = player("Participant", overworld);
        staff = player("Staff", instanceWorld);
        outsider = player("Outsider", overworld);
        config = new CustomBossesConfigFields("queen.yml", EntityType.ZOMBIE, true, "Queen", "1");
        config.setAnnouncementPriority(2);
        config.setSpawnMessage(SPAWN);
        config.setDeathMessage(DEATH);
        set(MobCombatSettingsConfig.class, "enableDeathMessages", true);
        set(MobCombatSettingsConfig.class, "bossKillParticipationMessage", "Your damage: $playerDamage");
        set(EventsConfig.class, "announcementBroadcastWorldOnly", false);
        // These tests read the announcement lines alone. The click-to-track line of showCustomBossLocation needs
        // DefaultConfig's text and goes to the boss's world, so it is pinned off whatever an earlier test class
        // loaded into the static (CombatBehaviorFixture loads the real MobCombatSettings.yml defaults).
        set(MobCombatSettingsConfig.class, "showCustomBossLocation", false);
        drainAll();
    }

    @AfterEach
    void close() throws ReflectiveOperationException {
        for (Map.Entry<Field, Object> entry : previousSettings.entrySet()) entry.getKey().set(null, entry.getValue());
        PersistentObjectHandler.shutdown();
        MockBukkit.unmock();
    }

    @Test
    void anInstancedBossAnnouncesItsSpawnToItsInstanceOnly() {
        try (MockedStatic<DungeonInstance> ignored = instanceOwning(instanceWorld, participant)) {
            bossIn(instanceWorld).announceSpawn();
        }
        assertEquals(List.of(SPAWN), messages(participant), "a participant not yet teleported in still gets the line");
        assertEquals(List.of(SPAWN), messages(staff), "players standing in the instance world get the line");
        assertEquals(List.of(), messages(outsider), "the rest of the server does not");
    }

    @Test
    void anInstancedBossIgnoresTheWorldOnlySettingAndStillReachesItsParticipants() throws ReflectiveOperationException {
        set(EventsConfig.class, "announcementBroadcastWorldOnly", true);
        try (MockedStatic<DungeonInstance> ignored = instanceOwning(instanceWorld, participant)) {
            bossIn(instanceWorld).announceSpawn();
        }
        assertEquals(List.of(SPAWN), messages(participant));
        assertEquals(List.of(SPAWN), messages(staff));
        assertEquals(List.of(), messages(outsider));
    }

    @Test
    void anInstancedBossAnnouncesItsDeathToItsInstanceOnly() {
        CustomBossEntity boss = bossIn(instanceWorld);
        boss.getDamagers().put(participant, 12.0);
        try (MockedStatic<DungeonInstance> ignored = instanceOwning(instanceWorld, participant)) {
            CustomBossDeath.doDeathMessage(boss);
        }
        String line = "The queen is no more, slain by Participant!";
        assertEquals(List.of(line), messages(participant));
        assertEquals(List.of(line), messages(staff));
        assertEquals(List.of(), messages(outsider));
    }

    @Test
    void anInstancedBossAnnouncesItsRankedDeathLinesToItsInstanceOnly() {
        config.setDeathMessages(new ArrayList<>(List.of("Thawed!", "1st: $damager1Name with $damager1damage")));
        CustomBossEntity boss = bossIn(instanceWorld);
        boss.getDamagers().put(participant, 12.0);
        try (MockedStatic<DungeonInstance> ignored = instanceOwning(instanceWorld, participant)) {
            CustomBossDeath.doDeathMessage(boss);
        }
        List<String> lines = List.of("Thawed!", "1st: Participant with 12.0");
        // The damager's own participation line is not a public announcement and follows the ranked lines.
        assertEquals(List.of("Thawed!", "1st: Participant with 12.0", "Your damage: 12.0"), messages(participant));
        assertEquals(lines, messages(staff));
        assertEquals(List.of(), messages(outsider));
    }

    @Test
    void aBossOutsideAnInstanceStillAnnouncesToTheServer() {
        CustomBossEntity boss = bossIn(instanceWorld);
        boss.getDamagers().put(staff, 5.0);
        assertNull(DungeonInstance.forWorld(instanceWorld.getUID()), "no instance owns this world");

        boss.announceSpawn();
        CustomBossDeath.doDeathMessage(boss);

        List<String> lines = List.of(SPAWN, "The queen is no more, slain by Staff!");
        assertEquals(lines, messages(participant));
        assertEquals(lines, messages(staff));
        assertEquals(lines, messages(outsider));
    }

    @Test
    void aBossOutsideAnInstanceStillFollowsTheWorldOnlySettingForItsSpawnLine() throws ReflectiveOperationException {
        set(EventsConfig.class, "announcementBroadcastWorldOnly", true);
        CustomBossEntity boss = bossIn(instanceWorld);
        boss.getDamagers().put(staff, 5.0);

        boss.announceSpawn();
        CustomBossDeath.doDeathMessage(boss);

        String death = "The queen is no more, slain by Staff!";
        assertEquals(List.of(death), messages(participant), "the death line stays server-wide, as before");
        assertEquals(List.of(SPAWN, death), messages(staff));
        assertEquals(List.of(death), messages(outsider));
    }

    private CustomBossEntity bossIn(WorldMock world) {
        CustomBossEntity boss = new InstancedBossEntity(config, world.getSpawnLocation(), 10);
        // A boss whose body is not materialized is located by its persistent location, as spawn() sets it.
        boss.setPersistentLocation(world.getSpawnLocation());
        assertEquals(world, boss.getLocation().getWorld());
        return boss;
    }

    /** Registers a dungeon instance as the owner of the world, the way a running instance is found. */
    private static MockedStatic<DungeonInstance> instanceOwning(WorldMock world, PlayerMock... participants) {
        DungeonInstance instance = mock(DungeonInstance.class);
        when(instance.getParticipants()).thenReturn(new HashSet<>(Set.of(participants)));
        when(instance.getWorld()).thenReturn(world);
        MockedStatic<DungeonInstance> lookup = mockStatic(DungeonInstance.class, CALLS_REAL_METHODS);
        lookup.when(() -> DungeonInstance.forWorld(world.getUID())).thenReturn(instance);
        return lookup;
    }

    private PlayerMock player(String name, WorldMock world) {
        PlayerMock player = server.addPlayer(name);
        player.teleport(world.getSpawnLocation());
        return player;
    }

    private void drainAll() {
        messages(participant);
        messages(staff);
        messages(outsider);
    }

    private static List<String> messages(PlayerMock player) {
        List<String> messages = new ArrayList<>();
        for (String message = player.nextMessage(); message != null; message = player.nextMessage())
            messages.add(ChatColor.stripColor(message));
        return messages;
    }

    private void set(Class<?> owner, String name, Object value) throws ReflectiveOperationException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        previousSettings.putIfAbsent(field, field.get(null));
        field.set(null, value);
    }
}
