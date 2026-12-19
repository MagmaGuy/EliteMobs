package com.magmaguy.elitemobs.items.customloottable;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.config.ClassLootSettingsConfig.Difficulty;
import com.magmaguy.elitemobs.config.ClassLootSettingsConfig.Rank;
import com.magmaguy.elitemobs.config.ItemSettingsConfig;
import com.magmaguy.elitemobs.config.ClassLootSettingsConfig;
import com.magmaguy.elitemobs.config.PartyConfig;
import com.magmaguy.elitemobs.config.SpecialItemSystemsConfig;
import com.magmaguy.elitemobs.config.enchantments.EnchantmentsConfig;
import com.magmaguy.elitemobs.config.enchantments.EnchantmentsConfigFields;
import com.magmaguy.elitemobs.config.custombosses.CustomBossesConfigFields;
import com.magmaguy.elitemobs.config.customitems.CustomItemsConfigFields;
import com.magmaguy.elitemobs.instanced.dungeons.DifficultyResolver;
import com.magmaguy.elitemobs.instanced.dungeons.DungeonInstance;
import com.magmaguy.elitemobs.items.ClassLootCoverage;
import com.magmaguy.elitemobs.items.ClassLootFamily;
import com.magmaguy.elitemobs.items.LootTables;
import com.magmaguy.elitemobs.items.customitems.CustomItem;
import com.magmaguy.elitemobs.items.itemconstructor.ClassLootItemConstructor;
import com.magmaguy.elitemobs.mobconstructor.custombosses.InstancedBossEntity;
import com.magmaguy.elitemobs.playerdata.database.PlayerData;
import com.magmaguy.elitemobs.parties.PartyManager;
import com.magmaguy.elitemobs.parties.PartyOperationResult;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockito.MockedStatic;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** The actual loot table filters and delivers; only item construction is supplied. */
class ExternalInstanceLootTest {
    private static final Material[] MATERIALS = {Material.DIAMOND, Material.EMERALD, Material.GOLD_INGOT};
    private ServerMock server;
    private PlayerMock player;
    private Location location;
    private MockedStatic<PlayerData> playerData;
    private final Map<Field, Object> previousConfig = new HashMap<>();

    @BeforeEach void open() throws Exception {
        server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        player = server.addPlayer();
        player.openInventory(server.createInventory(player, 9));
        location = player.getLocation().clone();
        playerData = mockStatic(PlayerData.class);
        config("directDropCustomLootMessage", "Received $itemName");
        // Delivery is under test, not the rare-drop particles, which read every vanilla enchantment's settings.
        // Pinned off whatever an earlier test class loaded (FreshCustomEnchantmentTest loads the real defaults).
        config("enableRareItemParticleEffects", false);
        for (String field : List.of("greedListTitle", "greedListLore1", "greedListLore2", "greedListLore3",
                "needListTitle", "needListLore1", "needListLore2", "needListLore3"))
            config(com.magmaguy.elitemobs.config.menus.premade.LootMenuConfig.class, field, field);
    }

    @AfterEach void close() throws Exception {
        try {
            SharedLootTable.shutdown();
            com.magmaguy.elitemobs.menus.LootMenu.shutdown();
            PartyManager.shutdown();
            CustomItem.getCustomItems().clear();
            if (playerData != null) playerData.close();
            for (var entry : previousConfig.entrySet()) entry.getKey().set(null, entry.getValue());
        } finally {
            MockBukkit.unmock();
        }
    }

    @ParameterizedTest(name = "{displayName} [{index}] {arguments}")
    @CsvSource({"false,false", "false,true", "true,false", "true,true"})
    void externalClassRewardsStayInTheMatchEvenAfterContributorsLeave(boolean direct, boolean party) throws Exception {
        config("putLootDirectlyIntoPlayerInventory", direct);
        var other = contributor();
        if (party) partyWith(other);
        var boss = classBoss(other, false);

        try (var construction = classConstruction()) {
            ClassLootCoverage.dropLoot(boss);
        }

        assertTrue(SharedLootTable.getSharedLootTables().isEmpty(), "External matches must never create a delayed dungeon vote");
        assertEquals(2, location.getWorld().getEntitiesByClass(Item.class).size(), "Every contributor's reward must remain in the source world");
        assertTrue(player.getInventory().isEmpty());
        assertTrue(other.getInventory().isEmpty());
        var lobby = server.addSimpleWorld("lobby").getSpawnLocation();
        player.teleport(lobby);
        other.teleport(lobby);
        // Removing the match's ground items models its world teardown; delayed jobs must not pay into the lobby.
        location.getWorld().getEntitiesByClass(Item.class).forEach(Item::remove);
        server.getScheduler().performTicks(20 * 61);
        assertTrue(player.getInventory().isEmpty());
        assertTrue(other.getInventory().isEmpty());
        assertTrue(lobby.getWorld().getEntitiesByClass(Item.class).isEmpty());
    }

    /**
     * Class loot goes to each player who dealt 10% of all the damage or 10% of the boss's max health (100 here).
     * A phase boss reports only its last phase's max health, so a solo kill could fall under the max-health bar.
     */
    @ParameterizedTest(name = "{displayName} [{index}] {arguments}")
    @CsvSource({
            "5,0,1",     // solo: 5% of the max health, all of the damage
            "8,20,2",    // under 10% of the max health, 29% of the damage
            "15,200,2",  // 7% of the damage, but 15% of the max health
            "5,200,1",   // under both: 5% of the max health, 2% of the damage
            "10,90,2"    // exactly 10% of the damage qualifies
    })
    void classLootGoesToEachPlayerWithATenthOfAllDamageOrOfMaxHealth(double mine, double theirs, int rewards) throws Exception {
        config("putLootDirectlyIntoPlayerInventory", false);
        var other = contributor();
        var boss = classBoss(other, false);
        boss.getDamagers().clear();
        boss.getDamagers().put(player, mine);
        if (theirs > 0) boss.getDamagers().put(other, theirs);

        try (var construction = classConstruction()) {
            ClassLootCoverage.dropLoot(boss);
        }

        assertEquals(rewards, location.getWorld().getEntitiesByClass(Item.class).size());
    }

    /** Twelve even shares are 8% each, under the share bar; each player's 30% of the max health keeps them all eligible. */
    @Test void aRaidOfMoreThanTenEvenPlayersKeepsItsClassLoot() throws Exception {
        config("putLootDirectlyIntoPlayerInventory", false);
        var other = contributor();
        var boss = classBoss(other, false);
        boss.getDamagers().clear();
        boss.getDamagers().put(player, 30D);
        boss.getDamagers().put(other, 30D);
        for (int i = 0; i < 10; i++) boss.getDamagers().put(contributor(), 30D);

        try (var construction = classConstruction()) {
            ClassLootCoverage.dropLoot(boss);
        }

        assertEquals(12, location.getWorld().getEntitiesByClass(Item.class).size());
    }

    @Test void eliteMobsDungeonClassRewardsStillEnterTheDungeonVote() throws Exception {
        var other = contributor();
        var boss = classBoss(other, true);
        try (var construction = classConstruction()) {
            ClassLootCoverage.dropLoot(boss);
        }
        var vote = SharedLootTable.getSharedLootTables().get(boss);
        assertNotNull(vote);
        assertEquals(2, vote.getLoot().size());
        assertTrue(player.getInventory().isEmpty());
        assertTrue(location.getWorld().getEntitiesByClass(Item.class).isEmpty());
    }

    @ParameterizedTest(name = "{displayName} [{index}] {arguments}")
    @ValueSource(booleans = {false, true})
    void externalEquipmentCannotJoinARecipientsDungeonOrPartyVote(boolean direct) throws Exception {
        config("putLootDirectlyIntoPlayerInventory", direct);
        var other = contributor();
        partyWith(other);
        recipientDifficulty(0);
        var table = new CustomLootTable();
        item("sword.yml", Material.DIAMOND_SWORD, false);
        new EliteCustomLootEntry(table.getEntries(), Map.of("filename", "sword.yml", "chance", 1,
                "difficultyID", List.of("0")), "external_guard.yml");
        var boss = spy(new InstancedBossEntity(bossFields(), location, 30, "0"));
        doReturn(location).when(boss).getLocation();
        boss.getDamagers().put(player, 50D);
        boss.getDamagers().put(other, 50D);

        table.bossDrop(player, 30, location, boss);

        assertTrue(SharedLootTable.getSharedLootTables().isEmpty());
        assertFalse(PartyManager.shouldUsePartyLoot(other, boss), "External rewards cannot outlive their owner's match through party voting");
        assertTrue(player.getInventory().isEmpty());
        assertEquals(1, location.getWorld().getEntitiesByClass(Item.class).size());
    }

    @ParameterizedTest(name = "{displayName} [{index}] {arguments}")
    @ValueSource(strings = {"custom", "vanilla", "special"})
    void directInventorySettingCannotDeliverExternalItemsToAContributorWhoAlreadyLeft(String kind) throws Exception {
        config("putLootDirectlyIntoPlayerInventory", true);
        var source = spy(new InstancedBossEntity(bossFields(), location, 30, "0"));
        doReturn(location).when(source).getLocation();
        var lobby = server.addSimpleWorld("lobby").getSpawnLocation();
        player.teleport(lobby);
        item("reward.yml", Material.DIAMOND, false);
        if (kind.equals("custom")) {
            var entry = new EliteCustomLootEntry(new java.util.ArrayList<>(), Map.of("filename", "reward.yml"), "external.yml");
            assertTrue(entry.directDrop(30, player, source));
        } else if (kind.equals("vanilla")) {
            var table = new CustomLootTable();
            new VanillaCustomLootEntry(table.getEntries(), "material=DIAMOND:chance=1", "external.yml");
            table.bossDrop(player, 30, location, source);
        } else {
            // Only the authored special-item registry is supplied; weighted selection and delivery run unchanged.
            try (var specialItems = mockStatic(SpecialItemSystemsConfig.class)) {
                specialItems.when(SpecialItemSystemsConfig::getSpecialValues)
                        .thenReturn(new HashMap<>(Map.of(CustomItem.getCustomItem("reward.yml"), 1D)));
                LootTables.generateSpecialLoot(player, 30, source);
            }
        }
        assertTrue(player.getInventory().isEmpty());
        assertTrue(lobby.getWorld().getEntitiesByClass(Item.class).isEmpty());
        assertEquals(1, location.getWorld().getEntitiesByClass(Item.class).size());
    }

    @ParameterizedTest(name = "{displayName} [{index}] {arguments}")
    @ValueSource(booleans = {false, true})
    void ordinarySpecialLootKeepsTheConfiguredDeliveryAtThePlayersCurrentLocation(boolean direct) throws Exception {
        config("putLootDirectlyIntoPlayerInventory", direct);
        var source = mock(com.magmaguy.elitemobs.mobconstructor.custombosses.CustomBossEntity.class);
        when(source.getLocation()).thenReturn(location);
        var destination = server.addSimpleWorld("destination").getSpawnLocation();
        player.teleport(destination);
        item("reward.yml", Material.DIAMOND, false);
        try (var specialItems = mockStatic(SpecialItemSystemsConfig.class)) {
            specialItems.when(SpecialItemSystemsConfig::getSpecialValues)
                    .thenReturn(new HashMap<>(Map.of(CustomItem.getCustomItem("reward.yml"), 1D)));
            LootTables.generateSpecialLoot(player, 30, source);
        }
        assertEquals(direct, player.getInventory().contains(Material.DIAMOND));
        assertEquals(direct ? 0 : 1, destination.getWorld().getEntitiesByClass(Item.class).size());
        assertTrue(location.getWorld().getEntitiesByClass(Item.class).isEmpty());
    }

    private PlayerMock contributor() {
        var other = server.addPlayer();
        other.teleport(location);
        other.openInventory(server.createInventory(other, 9));
        playerData.when(() -> PlayerData.isInMemory(any(java.util.UUID.class))).thenReturn(true);
        return other;
    }

    private void partyWith(PlayerMock other) throws Exception {
        config(PartyConfig.class, "enabled", true);
        config(PartyConfig.class, "sidebarEnabled", false);
        config(PartyConfig.class, "sharedProgressRange", 100D);
        config(PartyConfig.class, "inviteTimeoutSeconds", 60);
        config(PartyConfig.class, "lootVoteMaximumLifetimeSeconds", 120);
        // Every roster change rebuilds the PlaceholderAPI party snapshot, which renders these two line templates.
        config(PartyConfig.class, "sidebarLeaderLine", "$player$health$lives");
        config(PartyConfig.class, "sidebarMemberLine", "$player$health$lives");
        player.addAttachment(MetadataHandler.PLUGIN, "elitemobs.party", true);
        other.addAttachment(MetadataHandler.PLUGIN, "elitemobs.party", true);
        assertEquals(PartyOperationResult.SUCCESS, PartyManager.create(player, false));
        assertEquals(PartyOperationResult.SUCCESS, PartyManager.invite(player, other.getName(), false));
        assertEquals(PartyOperationResult.SUCCESS, PartyManager.accept(other, false));
    }

    private InstancedBossEntity classBoss(PlayerMock other, boolean dungeon) throws Exception {
        config(ClassLootSettingsConfig.class, "enabled", true);
        config(ClassLootSettingsConfig.class, "chances", Map.of(Rank.TRASH, 1D));
        config(ClassLootSettingsConfig.class, "categoryWeights", Map.of(ClassLootFamily.SWORDS.category(), 1D));
        config(ClassLootSettingsConfig.class, "difficultyIds", Map.of("0", Difficulty.NORMAL));
        var enchantment = mock(EnchantmentsConfigFields.class);
        config(EnchantmentsConfig.class, "enchantments", new HashMap<>(Map.of("soulbind.yml", enchantment)));
        var fields = spy(bossFields());
        fields.setClassLoot(true);
        doReturn(table(true)).when(fields).getCustomLootTable();
        var boss = spy(new InstancedBossEntity(fields, location, 30, "0"));
        if (dungeon) doReturn(mock(DungeonInstance.class)).when(boss).getDungeonInstance();
        doReturn(location).when(boss).getLocation();
        doReturn(100D).when(boss).getMaxHealth();
        boss.getDamagers().put(player, 50D);
        boss.getDamagers().put(other, 50D);
        return boss;
    }

    private MockedStatic<ClassLootItemConstructor> classConstruction() {
        var construction = mockStatic(ClassLootItemConstructor.class);
        construction.when(() -> ClassLootItemConstructor.available(any(), any(), any())).thenReturn(true);
        construction.<IntFunction<ItemStack>>when(() -> ClassLootItemConstructor.prepare(
                        any(), anyInt(), any(), any(), any(), any(), any(), any()))
                .thenReturn(level -> new ItemStack(Material.DIAMOND_SWORD));
        return construction;
    }

    @ParameterizedTest(name = "{displayName} [{index}] {arguments}")
    @CsvSource({"false,0", "false,1", "false,2", "true,0", "true,1", "true,2"})
    void bossDifficultyOverridesAConflictingRecipientDungeonForOrdinaryDrops(boolean direct, int tier) throws Exception {
        config("putLootDirectlyIntoPlayerInventory", direct);
        recipientDifficulty((tier + 1) % 3);
        var table = table(false);
        var source = new InstancedBossEntity(bossFields(), location, 30, Integer.toString(tier));

        table.bossDrop(player, 30, location, source);

        for (int candidate = 0; candidate < MATERIALS.length; candidate++)
            assertEquals(candidate == tier ? 1 : 0, awarded(MATERIALS[candidate]),
                    "Only the source boss's difficulty may award its item");
    }

    @ParameterizedTest(name = "{displayName} [{index}] {arguments}")
    @ValueSource(booleans = {false, true})
    void sourceLessChestRetainsTheRecipientsDungeonDifficulty(boolean direct) throws Exception {
        config("putLootDirectlyIntoPlayerInventory", direct);
        recipientDifficulty(1);

        table(false).treasureChestDropAtLevel(player, 30, location);

        assertEquals(0, awarded(Material.DIAMOND));
        assertEquals(1, awarded(Material.EMERALD));
        assertEquals(0, awarded(Material.GOLD_INGOT));
    }

    @ParameterizedTest(name = "{displayName} [{index}] {arguments}")
    @ValueSource(ints = {0, 1, 2})
    void classLootCandidateSelectionUsesTheExternalBossDifficulty(int tier) {
        recipientDifficulty((tier + 1) % 3);
        var table = table(true);
        var fields = spy(bossFields());
        doReturn(table).when(fields).getCustomLootTable();
        var boss = new InstancedBossEntity(fields, location, 30, Integer.toString(tier));
        var difficulty = Difficulty.values()[tier];
        // Profile construction has separate coverage. This isolates eligibility before its roll.
        try (var construction = mockStatic(ClassLootItemConstructor.class)) {
            construction.when(() -> ClassLootItemConstructor.available(any(), eq(difficulty), eq(Rank.TRASH)))
                    .thenReturn(true);

            var candidates = ClassLootCoverage.candidates(fields, difficulty, Rank.TRASH, player, boss);

            assertEquals(List.of("tier_" + tier + ".yml"), candidates.stream()
                    .map(EliteCustomLootEntry::getFilename).toList());
            assertTrue(candidates.getFirst().willDrop(player, boss),
                    "The post-selection chance roll must retain the source's difficulty context");
        }
    }

    private CustomBossesConfigFields bossFields() {
        return new CustomBossesConfigFields("external_guard.yml", EntityType.ZOMBIE, true, "External guard", "dynamic");
    }

    private CustomLootTable table(boolean classLoot) {
        var table = new CustomLootTable();
        for (int tier = 0; tier < MATERIALS.length; tier++) {
            String filename = "tier_" + tier + ".yml";
            item(filename, MATERIALS[tier], classLoot);
            new EliteCustomLootEntry(table.getEntries(), Map.of("filename", filename, "chance", 1,
                    "difficultyID", List.of(Integer.toString(tier))), "external_guard.yml");
        }
        return table;
    }

    private void item(String filename, Material material, boolean classLoot) {
        var fields = mock(CustomItemsConfigFields.class);
        when(fields.isEnabled()).thenReturn(true);
        when(fields.getMaterial()).thenReturn(material);
        when(fields.getClassLootFamily()).thenReturn(ClassLootFamily.SWORDS);
        var item = mock(CustomItem.class);
        when(item.getCustomItemsConfigFields()).thenReturn(fields);
        when(item.getPermission()).thenReturn("");
        when(item.getItemType()).thenReturn(classLoot ? CustomItem.ItemType.CLASS_LOOT : CustomItem.ItemType.UNIQUE);
        when(item.getScalability()).thenReturn(CustomItem.Scalability.SCALABLE);
        when(item.generateItemStack(anyInt(), any(), any())).thenAnswer(ignored -> new ItemStack(material));
        when(item.generateItemStackExact(anyInt(), any(), any())).thenAnswer(ignored -> new ItemStack(material));
        when(item.dropPlayerLoot(any(), anyInt(), any(), any())).thenAnswer(call -> {
            Location drop = call.getArgument(2);
            return drop.getWorld().dropItem(drop, new ItemStack(material));
        });
        when(item.dropPlayerLootExact(any(), anyInt(), any(), any())).thenAnswer(call -> {
            Location drop = call.getArgument(2);
            return drop.getWorld().dropItem(drop, new ItemStack(material));
        });
        CustomItem.getCustomItems().put(filename, item);
    }

    private void recipientDifficulty(int tier) {
        var dungeon = mock(DungeonInstance.class);
        var resolver = new DifficultyResolver("recipient.yml", List.of());
        when(dungeon.matchesDifficulty(anyList(), anyString())).thenAnswer(call ->
                resolver.matches(call.getArgument(0), Integer.toString(tier), call.getArgument(1)));
        playerData.when(() -> PlayerData.getMatchInstance(player)).thenReturn(dungeon);
    }

    private int awarded(Material material) {
        int stored = java.util.Arrays.stream(player.getInventory().getContents()).filter(java.util.Objects::nonNull)
                .filter(item -> item.getType() == material).mapToInt(ItemStack::getAmount).sum();
        return stored + location.getWorld().getEntitiesByClass(Item.class).stream()
                .map(Item::getItemStack).filter(item -> item.getType() == material).mapToInt(ItemStack::getAmount).sum();
    }

    private void config(String name, Object value) throws Exception {
        config(ItemSettingsConfig.class, name, value);
    }

    private void config(Class<?> owner, String name, Object value) throws Exception {
        var field = owner.getDeclaredField(name);
        field.setAccessible(true);
        previousConfig.putIfAbsent(field, field.get(null));
        field.set(null, value);
    }
}
