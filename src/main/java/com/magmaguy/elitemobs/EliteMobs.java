package com.magmaguy.elitemobs;

/*
 * Created by MagmaGuy on 07/10/2016.
 */

import com.magmaguy.easyminecraftgoals.NMSManager;
import com.magmaguy.elitemobs.api.EMDungeonLocator;
import com.magmaguy.elitemobs.api.EliteMobsInitializedEvent;
import com.magmaguy.elitemobs.collateralminecraftchanges.KeepNeutralsAngry;
import com.magmaguy.elitemobs.collateralminecraftchanges.PlayerDeathMessageByEliteMob;
import com.magmaguy.elitemobs.commands.CommandHandler;
import com.magmaguy.elitemobs.combatsystem.LevelScaling;
import com.magmaguy.elitemobs.combatsystem.antiexploit.AutoclickerThrottle;
import com.magmaguy.elitemobs.config.*;
import com.magmaguy.elitemobs.config.commands.CommandsConfig;
import com.magmaguy.elitemobs.config.contentpackages.ContentPackagesConfig;
import com.magmaguy.elitemobs.config.customarenas.CustomArenasConfig;
import com.magmaguy.elitemobs.config.custombosses.CustomBossesConfig;
import com.magmaguy.elitemobs.config.custombosses.CustomBossesConfigFields;
import com.magmaguy.elitemobs.config.customevents.CustomEventsConfig;
import com.magmaguy.elitemobs.config.customitems.CustomItemsConfig;
import com.magmaguy.elitemobs.config.customquests.CustomQuestsConfig;
import com.magmaguy.elitemobs.config.customspawns.CustomSpawnConfig;
import com.magmaguy.elitemobs.config.customtreasurechests.CustomTreasureChestsConfig;
import com.magmaguy.elitemobs.config.enchantments.EnchantmentsConfig;
import com.magmaguy.elitemobs.config.luapowers.LuaPowersConfig;
import com.magmaguy.elitemobs.config.menus.MenusConfig;
import com.magmaguy.elitemobs.config.mobproperties.MobPropertiesConfig;
import com.magmaguy.elitemobs.config.npcs.NPCsConfig;
import com.magmaguy.elitemobs.config.potioneffects.PotionEffectsConfig;
import com.magmaguy.elitemobs.config.powers.PowersConfig;
import com.magmaguy.elitemobs.config.skillbonuses.SkillBonusesConfig;
import com.magmaguy.elitemobs.config.wormholes.WormholeConfig;
import com.magmaguy.elitemobs.dungeons.EMPackage;
import com.magmaguy.elitemobs.dungeons.EliteMobsWorld;
import com.magmaguy.elitemobs.dungeons.RetiredWorldRedirect;
import com.magmaguy.elitemobs.economy.VaultCompatibility;
import com.magmaguy.elitemobs.entitytracker.EntityTracker;
import com.magmaguy.elitemobs.events.ActionEvent;
import com.magmaguy.elitemobs.events.TimedEvent;
import com.magmaguy.elitemobs.explosionregen.Explosion;
import com.magmaguy.elitemobs.advancedcombat.menu.ClassSelectionMenu;
import com.magmaguy.elitemobs.instanced.MatchInstance;
import com.magmaguy.elitemobs.instanced.WorldOperationQueue;
import com.magmaguy.elitemobs.instanced.arena.ArenaInstance;
import com.magmaguy.elitemobs.instanced.dungeons.DungeonInstance;
import com.magmaguy.elitemobs.instanced.dungeons.DungeonKillTargetObjective;
import com.magmaguy.elitemobs.items.ItemLootShower;
import com.magmaguy.elitemobs.items.LootTables;
import com.magmaguy.elitemobs.items.customenchantments.*;
import com.magmaguy.elitemobs.items.customitems.CustomItem;
import com.magmaguy.elitemobs.items.customloottable.SharedLootTable;
import com.magmaguy.elitemobs.items.potioneffects.custom.Harm;
import com.magmaguy.elitemobs.items.potioneffects.custom.Heal;
import com.magmaguy.elitemobs.items.potioneffects.custom.Saturation;
import com.magmaguy.elitemobs.menus.*;
import com.magmaguy.elitemobs.mobconstructor.PersistentObjectHandler;
import com.magmaguy.elitemobs.mobconstructor.EliteMindServiceModule;
import com.magmaguy.elitemobs.mobconstructor.EliteLuaPowerServiceModule;
import com.magmaguy.elitemobs.mobconstructor.custombosses.CustomBossEntity;
import com.magmaguy.elitemobs.mobconstructor.custombosses.CustomMusic;
import com.magmaguy.elitemobs.mobconstructor.custombosses.InstancedBossEntity;
import com.magmaguy.elitemobs.mobconstructor.custombosses.RegionalBossEntity;
import com.magmaguy.elitemobs.mobconstructor.custombosses.transitiveblocks.TransitiveBlockCommand;
import com.magmaguy.elitemobs.mobconstructor.mobdata.PluginMobProperties;
import com.magmaguy.elitemobs.mobconstructor.mobdata.aggressivemobs.EliteMobProperties;
import com.magmaguy.elitemobs.npcs.NPCEntity;
import com.magmaguy.elitemobs.npcs.NPCInteractions;
import com.magmaguy.elitemobs.npcs.chatter.NPCProximitySensor;
import com.magmaguy.elitemobs.npcs.scripts.NPCScriptManager;
import com.magmaguy.elitemobs.pathfinding.Navigation;
import com.magmaguy.elitemobs.pathfinding.patrol.PatrolService;
import com.magmaguy.elitemobs.pathfinding.patrol.PatrolEditor;
import com.magmaguy.elitemobs.peacebanner.PeaceBannerItem;
import com.magmaguy.elitemobs.peacebanner.PeaceBannerManager;
import com.magmaguy.elitemobs.playerdata.ElitePlayerInventory;
import com.magmaguy.elitemobs.playerdata.database.PlayerData;
import com.magmaguy.elitemobs.playerdata.statusscreen.*;
import com.magmaguy.elitemobs.powers.meta.CombatEnterScanPower;
import com.magmaguy.elitemobs.powers.meta.ElitePower;
import com.magmaguy.elitemobs.powers.scripts.ScriptAction;
import com.magmaguy.elitemobs.powers.scripts.ScriptListener;
import com.magmaguy.elitemobs.powers.specialpowers.TrackingFireballSupport;
import com.magmaguy.elitemobs.powers.specialpowers.SpiritWalkSupport;
import com.magmaguy.elitemobs.powers.specialpowers.ZombieNecronomiconSupport;
import com.magmaguy.elitemobs.powerstances.MajorPowerStanceMath;
import com.magmaguy.elitemobs.powerstances.MinorPowerStanceMath;
import com.magmaguy.elitemobs.quests.DynamicQuest;
import com.magmaguy.elitemobs.quests.Quest;
import com.magmaguy.elitemobs.quests.QuestTracking;
import com.magmaguy.elitemobs.quests.dialogue.QuestDialogueBossBarManager;
import com.magmaguy.elitemobs.quests.menus.QuestInventoryMenu;
import com.magmaguy.elitemobs.quests.playercooldowns.PlayerQuestCooldowns;
import com.magmaguy.elitemobs.skills.CombatLevelDisplay;
import com.magmaguy.elitemobs.skills.ArmorSkillHealthBonus;
import com.magmaguy.elitemobs.skills.HealthDisplayCoordinator;
import com.magmaguy.elitemobs.skills.SkillSystemMigration;
import com.magmaguy.elitemobs.skills.SkillXPBar;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusInitializer;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusRegistry;
import com.magmaguy.elitemobs.thirdparty.bstats.CustomCharts;
import com.magmaguy.elitemobs.thirdparty.custommodels.CustomModel;
import com.magmaguy.elitemobs.thirdparty.custommodels.modelengine.ModelEngineReservedAddresses;
import com.magmaguy.elitemobs.thirdparty.placeholderapi.Placeholders;
import com.magmaguy.elitemobs.thirdparty.worldguard.WorldGuardCompatibility;
import com.magmaguy.elitemobs.treasurechest.TreasureChest;
import com.magmaguy.elitemobs.utils.BossBarUtil;
import com.magmaguy.elitemobs.utils.ConfigurationLocation;
import com.magmaguy.elitemobs.utils.GameClock;
import com.magmaguy.elitemobs.versionnotifier.VersionChecker;
import com.magmaguy.elitemobs.wormhole.Wormhole;
import com.magmaguy.elitemobs.wormhole.WormholeManager;
import com.magmaguy.magmacore.MagmaCore;
import com.magmaguy.magmacore.initialization.PluginInitializationConfig;
import com.magmaguy.magmacore.initialization.PluginInitializationContext;
import com.magmaguy.magmacore.location.LocationQueryRegistry;
import com.magmaguy.magmacore.nightbreak.NightbreakPluginSpec;
import com.magmaguy.magmacore.nightbreak.NightbreakPluginUpdater;
import com.magmaguy.magmacore.util.Logger;
import com.magmaguy.magmacore.util.NamedDeathLogFilter;
import org.bstats.bukkit.Metrics;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;

public class EliteMobs extends JavaPlugin {
    private boolean missingModelsWarningSent;

    public static final NightbreakPluginSpec NIGHTBREAK_PLUGIN_SPEC = new NightbreakPluginSpec(
            "EliteMobs",
            "em",
            "elitemobs.downloadall",
            "elitemobs.setup",
            "elitemobs.setup",
            "https://nightbreak.io/plugin/elitemobs/",
            "Reloaded EliteMobs.",
            ChangelogsConfig::getMessages,
            ChangelogsConfig::getLogoutMessages);

    public static List<World> validWorldList = new ArrayList<>();
    public static boolean worldGuardIsEnabled = false;
    public static Metrics metrics;
    public Object placeholders = null;

    public static void initializeConfigs() {
        new CustomModelsConfig();
        new DefaultConfig();
        new ItemSettingsConfig();
        new ProceduralItemGenerationSettingsConfig();
        new ClassLootSettingsConfig();
        new StaticItemNamesConfig();
        PotionEffectsConfig.initializeConfigs();
        new EconomySettingsConfig();
        new EventsConfig();
        new SkillsConfig();
        new AntiExploitConfig();
        new CombatTagConfig();
        new AntiExploitConfig();
        new AdventurersGuildConfig();
        new ValidWorldsConfig();

        new MenusConfig();
        MobPropertiesConfig.initializeConfigs();

        new MobCombatSettingsConfig();
        CommandsConfig.initializeConfigs();
        new DiscordSRVConfig();
        new PeaceBannerConfig();
        new QuestsConfig();
        new PartyConfig();
        new WormholesConfig();
        new ArenasConfig();
        new DungeonsConfig();
        new AdvancedCombatSystemConfig();
        new CommandMessagesConfig();
        new ChangelogsConfig();
        new InitializeConfig();
        new SoundsConfig();
        new com.magmaguy.elitemobs.config.GamblingConfig();
    }

    public static void worldScanner() {
        for (World world : Bukkit.getWorlds())
            if (ValidWorldsConfig.getInstance().getFileConfiguration().getBoolean("validWorlds." + world.getName())) {
                validWorldList.add(world);
            }

    }

    private com.magmaguy.magmacore.enchantments.EnchantmentAnvil.Registration enchantmentAnvil;
    // Location registrations made on enable, removed on disable so /em reload does not stack duplicates.
    private EMDungeonLocator registeredDungeonLocator;
    private com.magmaguy.magmacore.location.RegionProtectionProvider registeredProtectionProvider;
    private com.magmaguy.magmacore.location.api.LocationOwnershipEntry registeredOwnershipEntry;

    @Override
    public void onEnable() {
        // ═══════════════════════════════════════════════════════
        // SYNC PREAMBLE -- quick setup, stays on main thread
        // ═══════════════════════════════════════════════════════
        MetadataHandler.pluginState = PluginState.INITIALIZING;
        MetadataHandler.shutdownRequested = false;

        Bukkit.getLogger().info(" _____ _     _____ _____ ________  ______________  _____");
        Bukkit.getLogger().info("|  ___| |   |_   _|_   _|  ___|  \\/  |  _  | ___ \\/  ___|");
        Bukkit.getLogger().info("| |__ | |     | |   | | | |__ | .  . | | | | |_/ /\\ `--.");
        Bukkit.getLogger().info("|  __|| |     | |   | | |  __|| |\\/| | | | | ___ \\ `--. \\");
        Bukkit.getLogger().info("| |___| |_____| |_  | | | |___| |  | \\ \\_/ / |_/ //\\__/ /");
        Bukkit.getLogger().info("\\____/\\_____/\\___/  \\_/ \\____/\\_|  |_/\\___/\\____/ \\____/");
        Bukkit.getLogger().info("By MagmaGuy - v. " + MetadataHandler.PLUGIN.getDescription().getVersion());

        MagmaCore.onEnable(this);
        // Hides vanilla's "Named entity ... died" console line for elites; the config switch is read at each death.
        NamedDeathLogFilter.register(entity -> DefaultConfig.isHideEliteDeathsFromConsole() && EntityTracker.isEliteMob(entity));
        if (!missingModelsWarningSent && !Bukkit.getPluginManager().isPluginEnabled(MODELS_PLUGIN)) {
            missingModelsWarningSent = true;
            Logger.warn("Wands, staves, their enchantments, and the mage class require FreeMinecraftModels. "
                    + "These optional features are unavailable. Download: https://nightbreak.io/plugin/freeminecraftmodels/");
        }
        enchantmentAnvil = com.magmaguy.magmacore.enchantments.EnchantmentAnvil.register(this, item -> null, item -> {
            if (com.magmaguy.elitemobs.items.ItemTagger.isEliteItem(item))
                return "Use the EliteMobs enchanter for elite items.";
            if (item.getType() == org.bukkit.Material.ENCHANTED_BOOK)
                for (var enchantment : org.bukkit.enchantments.Enchantment.values())
                    if (enchantment.getKey().getNamespace().equals("minecraft")
                            && com.magmaguy.elitemobs.items.ItemTagger.getEnchantment(item.getItemMeta(), enchantment.getKey())
                            > enchantment.getMaxLevel())
                        return "Use the EliteMobs enchanter for extended native enchantment books.";
            return null;
        });
        com.magmaguy.magmacore.menus.NightbreakSetupIcons.setAdditionalResourcePackAvailableSupplier(DefaultConfig::useResourcePackModels);
        MagmaCore.exportSharedAssets(this);
        MagmaCore.enableWorldProtections(this);
        com.magmaguy.magmacore.instance.InstanceProtector.setContainerAllowlist(
                block -> com.magmaguy.elitemobs.treasurechest.TreasureChest.getTreasureChest(block.getLocation()) != null);

        NMSManager.initializeAdapter(this);

        double configuredMinecraftMaxHealth = Bukkit.getServer().spigot().getConfig().getDouble("settings.attribute.maxHealth.max");
        if (!Double.isFinite(configuredMinecraftMaxHealth) || configuredMinecraftMaxHealth < LevelScaling.DEFAULT_MINECRAFT_MAX_HEALTH) {
            Bukkit.getServer().spigot().getConfig().set("settings.attribute.maxHealth.max", LevelScaling.DEFAULT_MINECRAFT_MAX_HEALTH);
            try {
                File spigotConfigContainer = new File(Paths.get(MetadataHandler.PLUGIN.getDataFolder().getParentFile().getCanonicalFile().getParentFile().toString() + "/spigot.yml").toString());
                Bukkit.getServer().spigot().getConfig().save(spigotConfigContainer);
                Logger.info("New default max health set correctly!");
            } catch (IOException e) {
                Logger.warn("Failed to save max health value! For the plugin to work correctly, you should increase your max health on the spigot.yml config file to " + LevelScaling.DEFAULT_MINECRAFT_MAX_HEALTH);
            }
        }
        // The server enforces the cap it started with, so a raised cap must be applied before elites use it.
        if (LevelScaling.getMinecraftMaxHealth() < LevelScaling.DEFAULT_MINECRAFT_MAX_HEALTH) {
            LevelScaling.applySpigotAttributeCaps();
            if (LevelScaling.getMinecraftMaxHealth() < LevelScaling.DEFAULT_MINECRAFT_MAX_HEALTH)
                Logger.warn("Restart the server to apply the max health of " + LevelScaling.DEFAULT_MINECRAFT_MAX_HEALTH + " set in spigot.yml. Until then, elite health is capped at " + LevelScaling.getMinecraftMaxHealth() + ".");
        }

        //Remove entities that should not exist
        CrashFix.startupCheck();

        MagmaCore.startInitialization(this,
                new PluginInitializationConfig("EliteMobs", "elitemobs.*", 34),
                this::asyncInitialization,
                this::syncInitialization,
                () -> {
                    if (MetadataHandler.shutdownRequested) {
                        Logger.warn("EliteMobs init cancelled -- server shutting down.");
                        return;
                    }
                    MetadataHandler.pluginState = PluginState.INITIALIZED;
                    EventsRegistrer.registerPostInitializationEvents();
                    com.magmaguy.elitemobs.transport.TransportModule.initialize();
                    // FMM publishes its authored magic-weapon registry while the
                    // importer rebuilds model content asynchronously.  The first
                    // custom-item construction can therefore run before the
                    // staff/wand definitions are visible and leave the Advanced
                    // Combat debug prototypes absent from CustomItem's registry.
                    // Retry registration after the normal post-enable work so the
                    // /em loot debug loadout is deterministic on a cold boot.
                    Bukkit.getScheduler().runTaskLater(this, () -> {
                        if (!MetadataHandler.shutdownRequested && isEnabled()) {
                            com.magmaguy.elitemobs.advancedcombat.weapons.AdvancedMagicWeaponItems.register();
                        }
                    }, 40L);
                    Bukkit.getPluginManager().callEvent(new EliteMobsInitializedEvent());
                    Logger.info("EliteMobs fully initialized!");
                    NightbreakPluginUpdater.autoDownloadPluginUpdateIfEnabled(this, NIGHTBREAK_PLUGIN_SPEC);
                    if (MetadataHandler.pendingReloadSender != null) {
                        Logger.sendMessage(MetadataHandler.pendingReloadSender, com.magmaguy.elitemobs.config.CommandMessagesConfig.getReloadSuccessMessage());
                        MetadataHandler.pendingReloadSender = null;
                    }
                },
                throwable -> {
                    com.magmaguy.elitemobs.items.EliteEnchantmentCatalog.close();
                    MetadataHandler.pluginState = PluginState.UNINITIALIZED;
                    MetadataHandler.pendingReloadSender = null;
                    EliteMindServiceModule.shutdown();
                    EliteLuaPowerServiceModule.shutdown();
                    com.magmaguy.elitemobs.advancedcombat.AdvancedCombatModule.shutdownIfInitialized();
                    com.magmaguy.elitemobs.advancedcombat.AdvancedCombatRuntime.shutdownIfInitialized();
                    com.magmaguy.elitemobs.advancedcombat.AdvancedCombatStateRecovery.clearAllOnlinePlayers();
                    throwable.printStackTrace();
                });
    }

    private void asyncInitialization(PluginInitializationContext initializationContext) {
        initializationContext.step("Configs");
        initializeConfigs();
        initializationContext.step("Database");
        new DatabaseConfig();
        initializationContext.step("Skill Bonuses Config");
        new SkillBonusesConfig();
        initializationContext.step("Power Stances");
        MinorPowerStanceMath.initializeVectorCache();
        MajorPowerStanceMath.initializeVectorCache();
        initializationContext.step("Configuration Export");
        ConfigurationExporter.initializeConfigs();
        //Initialize importer before loading content configs so that newly imported
        //files are on disk when the config classes scan for them.
        initializationContext.step("Content Importer");
        waitForModelRegistryRebuild(MagmaCore.initializeImporter(this));
        // Enchantments and events come after the importer so a pack imported on this boot or reload
        // registers its own enchantments and events now, not only on the next reload.
        initializationContext.step("Enchantments");
        com.magmaguy.elitemobs.items.EliteEnchantmentCatalog.prepare();
        new EnchantmentsConfig();
        // Publish on the server thread before authored item construction resolves providers.
        try {
            Bukkit.getScheduler().callSyncMethod(this, () -> {
                com.magmaguy.elitemobs.items.EliteEnchantmentCatalog.publish();
                return null;
            }).get();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted publishing enchantments", interrupted);
        } catch (java.util.concurrent.ExecutionException failure) {
            throw new IllegalStateException("Cannot publish enchantments", failure.getCause());
        }
        initializationContext.step("Events");
        new CustomEventsConfig();
        ActionEvent.initializeBlueprintEvents();
        TimedEvent.initializeBlueprintEvents();
        initializationContext.step("Powers Config");
        new LuaPowersConfig();
        new PowersConfig();
        new EliteMobPowersConfig();
        initializationContext.step("Mob Properties");
        PluginMobProperties.initializePluginMobValues();
        initializationContext.step("Custom Items");
        new CustomItemsConfig();
        CustomItem.initializeCustomItems(initializationContext::isShutdownRequested);
        initializationContext.step("Loot Tables");
        LootTables.initialize();
        initializationContext.step("Content Packages Config");
        new ContentPackagesConfig();
        initializationContext.step("Custom Bosses Config");
        new CustomBossesConfig();
        initializationContext.step("NPC Scripts");
        NPCScriptManager.initialize();
        initializationContext.step("NPCs Config");
        new NPCsConfig();
        initializationContext.step("Wormholes Config");
        new WormholeConfig();
        initializationContext.step("Arenas Config");
        new CustomArenasConfig();
        initializationContext.step("Quests Config");
        new CustomQuestsConfig();
        initializationContext.step("Special Items Config");
        new SpecialItemSystemsConfig();
    }

    private static final String MODELS_PLUGIN = "FreeMinecraftModels";
    private static final long MODEL_REGISTRY_TIMEOUT_MS = 300_000L;
    private static final long MODEL_REGISTRY_POLL_MS = 100L;

    /** Import dispatch acknowledges FMM's reload before returning; only its completed state is usable. */
    private void waitForModelRegistryRebuild(com.magmaguy.magmacore.dlc.ConfigurationImporter importer) {
        if (importer == null || !importer.isModelsInstalled()) return;
        org.bukkit.plugin.Plugin models = Bukkit.getPluginManager().getPlugin(MODELS_PLUGIN);
        if (models == null) return;
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(MODEL_REGISTRY_TIMEOUT_MS);
        boolean announced = false;
        while (true) {
            if (MagmaCore.isShutdownRequested(this)) return;
            var state = com.magmaguy.magmacore.initialization.PluginInitializationManager.getState(MODELS_PLUGIN);
            if (!models.isEnabled() || state == com.magmaguy.magmacore.initialization.PluginInitializationState.FAILED)
                throw new IllegalStateException("FreeMinecraftModels failed to reload imported content; EliteMobs initialization stopped.");
            if (state == com.magmaguy.magmacore.initialization.PluginInitializationState.INITIALIZED) return;
            if (!announced) {
                Logger.info("Imported new models; waiting for " + MODELS_PLUGIN + " to rebuild its model registry...");
                announced = true;
            }
            if (System.nanoTime() >= deadline)
                throw new IllegalStateException("Timed out waiting for FreeMinecraftModels to reload imported content; "
                        + "EliteMobs initialization stopped before loading incomplete models and items.");
            try {
                Thread.sleep(MODEL_REGISTRY_POLL_MS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while waiting for imported model reload", interrupted);
            }
        }
    }

    /**
     * FMM keeps the dungeon predicate registered on enable, and with it this instance, until it is
     * removed. EliteMobs compiles against an FMM API without the removal method, so it is looked up
     * reflectively and skipped on jars that lack it.
     */
    private static void unregisterModelsDungeonLocator() {
        org.bukkit.plugin.Plugin models = Bukkit.getPluginManager().getPlugin(MODELS_PLUGIN);
        if (models == null || !models.isEnabled()) return;
        try {
            Class.forName("com.magmaguy.freeminecraftmodels.api.LocationAPI", false, models.getClass().getClassLoader())
                    .getMethod("unregisterDungeonLocator", String.class)
                    .invoke(null, "EliteMobs");
        } catch (ClassNotFoundException | NoSuchMethodException ignored) {
            // Older FMM jar without the removal method; nothing to remove from here.
        } catch (ReflectiveOperationException | LinkageError e) {
            Logger.warn("Failed to unregister the EliteMobs dungeon locator from " + MODELS_PLUGIN + ": " + e);
        }
    }

    /** Removes only the locator, protection provider and ownership service this instance registered. */
    private void unregisterLocationProviders() {
        if (registeredDungeonLocator != null) {
            LocationQueryRegistry.unregisterDungeonLocator(registeredDungeonLocator);
            registeredDungeonLocator = null;
        }
        if (registeredProtectionProvider != null) {
            LocationQueryRegistry.unregisterProtectionProvider(registeredProtectionProvider);
            registeredProtectionProvider = null;
        }
        if (registeredOwnershipEntry != null) {
            Bukkit.getServicesManager().unregister(java.util.function.Predicate.class, registeredOwnershipEntry);
            registeredOwnershipEntry = null;
        }
    }

    private void syncInitialization(PluginInitializationContext initializationContext) {
        //Initializes custom models
        initializationContext.step("Custom Models");
        CustomModel.initialize();
        //Reserves ModelEngine addresses if present
        ModelEngineReservedAddresses.reserve();

        if (worldGuardIsEnabled) Logger.info("WorldGuard compatibility is enabled!");
        else Logger.info("WorldGuard compatibility is not enabled!");

        //Enable Vault
        initializationContext.step("Economy");
        try {
            VaultCompatibility.vaultSetup();
        } catch (Exception e) {
            Logger.warn("Something went wrong with the vault configuration - your Vault " + "version is probably not compatible with this EliteMobs version. Please contact the dev about this error.");
            VaultCompatibility.VAULT_ENABLED = false;
        }

        //Hook up all listeners, some depend on config
        initializationContext.step("Event Listeners");
        EventsRegistrer.registerEvents();
        com.magmaguy.elitemobs.testing.SkillSystemTest.registerRecoveryListeners();
        EliteLuaPowerServiceModule.initialize();
        EliteMindServiceModule.initialize();
        PatrolService.initialize();
        PatrolEditor.initialize();

        //Launch the local data cache
        initializationContext.step("Player Database");
        PlayerData.initializeDatabaseConnection();
        ElitePlayerInventory.initialize();

        //Initialize skill system
        initializationContext.step("Skills System");
        SkillSystemMigration.initialize();
        SkillBonusInitializer.initialize();
        // Re-apply skill bonuses for any players already online (e.g. after plugin reload)
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!PlayerData.isDataLoaded(p.getUniqueId())) continue;
            SkillBonusRegistry.applyAllBonuses(p);
            ArmorSkillHealthBonus.applyHealthBonus(p);
        }
        CombatLevelDisplay.initialize();

        initializationContext.step("Party System");
        com.magmaguy.elitemobs.parties.PartyManager.initialize();

        //Initialize gambling system
        initializationContext.step("Gambling System");
        if (GamblingConfig.isGamblingEnabled()) {
            com.magmaguy.elitemobs.economy.GamblingEconomyHandler.initialize();
            com.magmaguy.elitemobs.gambling.DebtCollectorManager.initialize();
        }

        //Get world list
        initializationContext.step("World Scanner");
        worldScanner();

        //Start the repeating tasks such as scanners
        initializationContext.step("Scheduled Tasks");
        launchRunnables();
        com.magmaguy.elitemobs.utils.MessageThrottler.start();

        // Small check to make sure that PlaceholderAPI is installed
        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            Placeholders placeholders = new Placeholders();
            placeholders.register();
            this.placeholders = placeholders;
        }

        //Enable stats
        metrics = new Metrics(this, 1081);
        //Initialize custom charts
        new CustomCharts();

        //Initialize em package content, such as world loading
        initializationContext.step("Content Packages");
        ContentPackagesConfig.initializePackages();
        EMDungeonLocator emDungeonLocator = new EMDungeonLocator();
        LocationQueryRegistry.registerDungeonLocator(emDungeonLocator);
        registeredDungeonLocator = emDungeonLocator;

        // Dungeon ownership includes unprotected worlds. Report protection only
        // when this dungeon also has active InstanceProtector rules.
        java.util.function.Predicate<org.bukkit.Location> emProtectionFn = loc ->
                loc != null && loc.getWorld() != null
                        && com.magmaguy.elitemobs.dungeons.EliteMobsWorld.isEliteMobsWorld(loc.getWorld().getUID())
                        && com.magmaguy.magmacore.instance.InstanceProtector.isProtectedWorld(loc.getWorld());

        // Kind-tagging for typed queries — every EM-owned location reports its
        // package type and DungeonSizeCategory so cross-plugin scripts can branch
        // on whether they're in an adventure, minidungeon, raid, etc., without
        // hardcoding world names. Always includes "elitemobs" as a stable base tag.
        java.util.function.Function<org.bukkit.Location, java.util.Set<String>> emKindsFn = loc -> {
            if (loc == null || loc.getWorld() == null) return java.util.Collections.emptySet();
            com.magmaguy.elitemobs.dungeons.EMPackage pkg =
                    com.magmaguy.elitemobs.dungeons.EMPackage.getContent(loc.getWorld().getName());
            if (!(pkg instanceof com.magmaguy.elitemobs.dungeons.WorldPackage)) return java.util.Collections.emptySet();
            java.util.Set<String> kinds = new java.util.HashSet<>();
            kinds.add("elitemobs");
            kinds.add("dungeon");
            kinds.add("world_package");
            if (pkg instanceof com.magmaguy.elitemobs.dungeons.WorldDungeonPackage) kinds.add("open_world_dungeon");
            com.magmaguy.elitemobs.config.contentpackages.ContentPackagesConfigFields.DungeonSizeCategory size =
                    pkg.getContentPackagesConfigFields().getDungeonSizeCategory();
            if (size != null) kinds.add(size.name().toLowerCase(java.util.Locale.ROOT));
            return kinds;
        };

        // Cross-plugin discovery via Bukkit's ServicesManager. Any consumer plugin
        // shading MagmaCore (FMM, MegaBlockSurvivors, BetterStructures, …) can call
        // em.location.owned_by(loc, "EliteMobs"), .owners(loc), .is_protected(loc),
        // .kinds_at(loc), .has_kind(loc, "adventure") and see this entry, independent
        // of which classloader hosts their Lua scripts.
        // Same entry LocationOwnership.registerTyped builds, kept so onDisable can unregister exactly it.
        registeredOwnershipEntry = new com.magmaguy.magmacore.location.api.LocationOwnershipEntry(
                "EliteMobs",
                loc -> {
                    java.util.Set<String> kinds = emKindsFn.apply(loc);
                    return kinds != null && !kinds.isEmpty();
                },
                emKindsFn, emProtectionFn);
        com.magmaguy.magmacore.location.api.LocationOwnership.register(this, registeredOwnershipEntry);

        // Same protection function on EM's own LocationQueryRegistry copy so
        // EM-internal callers of is_protected get the right answer too.
        registeredProtectionProvider = new com.magmaguy.magmacore.location.RegionProtectionProvider() {
            @Override public boolean isProtected(org.bukkit.Location loc) { return emProtectionFn.test(loc); }
            @Override public String providerName() { return "EliteMobs"; }
        };
        LocationQueryRegistry.registerProtectionProvider(registeredProtectionProvider);

        // Legacy bridge: older FMM jars don't query LocationOwnership yet, so push
        // directly into their isolated registry. Newer FMM picks it up via the
        // ServicesManager path above and ignores this side; harmless either way.
        if (Bukkit.getPluginManager().getPlugin("FreeMinecraftModels") != null) {
            try {
                com.magmaguy.freeminecraftmodels.api.LocationAPI.registerDungeonLocator(
                        "EliteMobs", emDungeonLocator::contains);
            } catch (NoClassDefFoundError e) {
                // FMM too old to expose LocationAPI — older versions also lack
                // the LocationOwnership ServicesManager path, so just warn.
                Logger.warn("Failed to bridge dungeon locator into FreeMinecraftModels — the "
                        + "installed FMM jar is older than 2.4.0 (missing LocationAPI). "
                        + "is_in_dungeon in FMM scripts will not see EliteMobs dungeons.");
            }
        }
        com.magmaguy.elitemobs.scripting.LuaEntityEnricher.register();
        com.magmaguy.elitemobs.scripting.LuaWorldEnricher.register();

        //Initialize custom & regional bosses
        initializationContext.step("Custom Bosses");
        CustomBossesConfig.initializeBosses();

        //Initialize treasure chests (requires block state access)
        initializationContext.step("Treasure Chests");
        new CustomTreasureChestsConfig();

        //Initialize NPCs (requires entity spawning)
        initializationContext.step("NPCs");
        NPCsConfig.initializeNPCs();

        //Initialize em package content
        initializationContext.step("EM Packages");
        for (EMPackage emPackage : EMPackage.getEmPackages().values())
            try {
                if (emPackage.isInstalled()) emPackage.initializeContent();
            } catch (Exception exception) {
                Logger.warn("Failed to load EliteMobs Package " + emPackage.getContentPackagesConfigFields().getFilename() + " !");
                exception.printStackTrace();
            }

        //Re-resolve wormhole destinations now that packages are loaded
        for (EMPackage emPackage : EMPackage.getEmPackages().values())
            if (emPackage.isInstalled())
                for (Wormhole wormhole : Wormhole.getWormholes())
                    wormhole.onDungeonInstall(emPackage.getContentPackagesConfigFields().getFilename());

        //Initialize custom spawn methods, this runs late because it compares loaded worlds against worlds listed in the config
        initializationContext.step("Custom Spawns");
        try {
            new CustomSpawnConfig();
        } catch (Exception ex) {
            Logger.warn("You are using a version of Spigot or a branch thereof (Paper, Purpur, so on) that is (probably) HORRIBLY outdated!" + " This issue will probably be fixed if you update your server version to the latest patch of the version" +
                    " you are running.");
            Logger.warn(" This does not mean that you have to update your Minecraft version, but it does mean you must update your server version to the latest patch" + " available for that Minecraft version. Download from trustworthy sources, as if you download Spigot from some random website other than Spigot," + " you are probably not getting the latest version (and also there's a high chance you'll get a virus).");
        }

        //Commands
        initializationContext.step("Commands");
        CommandHandler.registerCommands();

        // Peace Banner system
        PeaceBannerManager.loadData();
        PeaceBannerItem.registerRecipe();

        /*
        Check for new plugin version or for dungeon updates
         */
        VersionChecker.check();
        com.magmaguy.elitemobs.config.translations.TranslationUpdater.start();

        DynamicQuest.startRandomizingQuests();
        CustomBossEntity.startUpdatingDynamicLevels();

        EntityTracker.managedEntityWatchdog();
        //initialize the centralized wormhole manager
        WormholeManager.getInstance(false);

        // Regenerate cached item stacks after all plugins have loaded
        // This ensures custom skins are applied correctly (ResourcePackManager may not be loaded during initial item generation)
        initializationContext.step("Item Cache");
        CustomItem.regenerateCachedItemStacks();
    }

    @Override
    public void onLoad() {
        //Initializes some core utilities that are shared across MagmaGuy's plugins
        MetadataHandler.PLUGIN = this;
        MagmaCore.createInstance(this, NIGHTBREAK_PLUGIN_SPEC);

        // Check the optional dependency before loading a class that references its types.
        worldGuardIsEnabled = false;
        if (Bukkit.getPluginManager().getPlugin("WorldGuard") != null) {
            try {
                worldGuardIsEnabled = WorldGuardCompatibility.initialize();
            } catch (NoClassDefFoundError | IllegalStateException ex) {
                Logger.warn("Error loading WorldGuard. EliteMobs-specific flags are unavailable: " + ex);
            }
        }

    }

    @Override
    public void onDisable() {
        shutdownStep(com.magmaguy.elitemobs.items.EliteEnchantmentCatalog::close);
        MetadataHandler.shutdownRequested = true;
        // bStats runs its own scheduler thread; without this every reload leaves one
        // reporting for, and holding on to, the previous instance.
        if (metrics != null) {
            shutdownStep(metrics::shutdown);
            metrics = null;
        }
        shutdownStep(EliteMobs::unregisterModelsDungeonLocator);
        if (enchantmentAnvil != null) { shutdownStep(enchantmentAnvil::close); enchantmentAnvil = null; }
        shutdownStep(CustomItem::shutdownCacheRegeneration);
        shutdownStep(com.magmaguy.elitemobs.commands.LanguageCommand::shutdown);
        shutdownStep(com.magmaguy.elitemobs.config.translations.TranslationUpdater::shutdown);
        // Before cancelTasks, which would drop the delayed CSV save; this writes pending translation changes now.
        shutdownStep(com.magmaguy.elitemobs.config.translations.TranslationsConfig::shutdown);
        shutdownStep(ClassSelectionMenu::shutdown);
        shutdownStep(() -> MagmaCore.requestInitializationShutdown(this));
        shutdownStep(PatrolEditor::shutdown);
        shutdownStep(com.magmaguy.elitemobs.transport.TransportModule::shutdown);
        shutdownStep(PatrolService::shutdown);
        // Physical class servants and portal surfaces must be removed while their native Mind
        // runtime is still available.
        shutdownStep(com.magmaguy.elitemobs.advancedcombat.AdvancedCombatModule::shutdownIfInitialized);
        shutdownStep(EliteMindServiceModule::shutdown);
        shutdownStep(EliteLuaPowerServiceModule::shutdown);
        shutdownStep(AutoclickerThrottle::shutdown);
        shutdownStep(SpiritWalkSupport::shutdown);
        shutdownStep(com.magmaguy.elitemobs.combatsystem.combattag.CombatTag::shutdown);
        shutdownStep(ZombieNecronomiconSupport::shutdown);
        shutdownStep(RetiredWorldRedirect::shutdown);
        if (MetadataHandler.pluginState == PluginState.INITIALIZING) {
            shutdownStep(() -> Bukkit.getServer().getScheduler().cancelTasks(MetadataHandler.PLUGIN));
            MetadataHandler.pluginState = PluginState.UNINITIALIZED;
            shutdownStep(HealthDisplayCoordinator::shutdown);
            shutdownStep(this::unregisterLocationProviders);
            shutdownStep(() -> MagmaCore.shutdown(this));
            Logger.info("EliteMobs shutdown during init -- cancelled async loading.");
            return;
        }
        if (MetadataHandler.pluginState == PluginState.UNINITIALIZED) {
            shutdownStep(HealthDisplayCoordinator::shutdown);
            shutdownStep(this::unregisterLocationProviders);
            shutdownStep(() -> MagmaCore.shutdown(this));
            return;
        }
        Logger.info("Starting EliteMobs shutdown sequence...");
        shutdownStep(Explosion::shutdown);
        shutdownStep(PeaceBannerManager::shutdown);
        shutdownStep(com.magmaguy.elitemobs.parties.PartyManager::shutdown);
        shutdownStep(() -> Bukkit.getServer().getScheduler().cancelTasks(MetadataHandler.PLUGIN));
        shutdownStep(Wormhole::shutdown);
        shutdownStep(RegionalBossEntity::flushOnShutdown);
        shutdownStep(InstancedBossEntity::shutdown);
        shutdownStep(NPCEntity::shutdown);
        shutdownStep(PersistentObjectHandler::shutdown);
        shutdownStep(EntityTracker::wipeShutdown);
        shutdownStep(com.magmaguy.elitemobs.powers.lua.ScriptableBoss::shutdownDeathPhases);
        shutdownStep(TimedEvent::shutdown);
        shutdownStep(ActionEvent::shutdown);
        shutdownStep(PeaceBannerItem::unregisterRecipe);
        shutdownStep(validWorldList::clear);
        shutdownStep(() -> CustomBossesConfigFields.getRegionalElites().clear());
        shutdownStep(() -> CustomItem.getCustomItems().clear());
        shutdownStep(() -> CustomItem.getCustomItemStackList().clear());
        shutdownStep(() -> CustomItem.getCustomItemStackShopList().clear());
        shutdownStep(() -> CustomItem.getLimitedItems().clear());
        shutdownStep(() -> CustomItem.getScalableItems().clear());
        shutdownStep(() -> CustomItem.getFixedItems().clear());
        shutdownStep(() -> CustomItem.getTieredLoot().clear());
        shutdownStep(() -> CustomItem.getWeighedFixedItems().clear());
        shutdownStep(EMPackage::shutdown);
        shutdownStep(RegionalBossEntity::regionalBossesShutdown);
        if (this.placeholders != null) shutdownStep(() -> ((Placeholders) placeholders).unregister());
        shutdownStep(com.magmaguy.elitemobs.items.potioneffects.PlayerPotionEffects::shutdown);
        shutdownStep(() -> HandlerList.unregisterAll(MetadataHandler.PLUGIN));
        shutdownStep(TreasureChest::shutdown);
        shutdownStep(WorldOperationQueue::shutdown);
        shutdownStep(MatchInstance::shutdown);
        shutdownStep(DynamicQuest::shutdown);
        shutdownStep(ProceduralShopMenu::shutdown);
        shutdownStep(EliteMobsWorld::shutdown);
        shutdownStep(Navigation::shutdown);
        shutdownStep(QuestDialogueBossBarManager::shutdown);
        shutdownStep(BossBarUtil::shutdown);
        shutdownStep(com.magmaguy.elitemobs.testing.SkillSystemTest::shutdown);
        shutdownStep(ScriptAction::shutdown);
        shutdownStep(CustomMusic::shutdown);
        shutdownStep(CustomBossEntity::shutdown);
        shutdownStep(com.magmaguy.elitemobs.combatsystem.displays.BossHealthDisplay::shutdown);
        // Memory leak fixes - clear static collections
        shutdownStep(ItemLootShower::shutdown);
        shutdownStep(com.magmaguy.elitemobs.utils.MessageThrottler::shutdown);
        shutdownStep(TrackingFireballSupport::shutdown);
        shutdownStep(VersionChecker::shutdown);
        shutdownStep(KeepNeutralsAngry::shutdown);
        shutdownStep(SharedLootTable::shutdown);
        shutdownStep(LootMenu::shutdown);
        shutdownStep(TeleportsPage.TeleportsPageEvents::shutdown);
        shutdownStep(BossTrackingPage.BossTrackingPageEvents::shutdown);
        // Additional memory leak fixes
        shutdownStep(PlayerDeathMessageByEliteMob::shutdown);
        shutdownStep(NPCInteractions::shutdown);
        shutdownStep(com.magmaguy.elitemobs.items.GearRestrictionHandler::shutdown);
        shutdownStep(com.magmaguy.elitemobs.antiexploit.FarmingProtection::shutdown);
        shutdownStep(NPCProximitySensor::shutdown);
        shutdownStep(PlayerQuestCooldowns::shutdown);
        shutdownStep(GetLootMenu::shutdown);
        shutdownStep(TransitiveBlockCommand::shutdown);
        shutdownStep(Saturation::shutdown);
        shutdownStep(Heal::shutdown);
        shutdownStep(Harm::shutdown);
        shutdownStep(ScriptListener::shutdown);
        shutdownStep(CombatEnterScanPower::shutdown);
        shutdownStep(QuestTracking::shutdown);
        // Menu shutdowns
        shutdownStep(CustomShopMenu::shutdown);
        shutdownStep(SellMenu::shutdown);
        shutdownStep(RepairMenu::shutdown);
        shutdownStep(UnbindMenu::shutdown);
        // Gambling menu shutdowns
        shutdownStep(com.magmaguy.elitemobs.menus.gambling.BettingMenu::shutdown);
        shutdownStep(com.magmaguy.elitemobs.menus.gambling.BlackjackGame::shutdown);
        shutdownStep(com.magmaguy.elitemobs.menus.gambling.CoinFlipGame::shutdown);
        shutdownStep(com.magmaguy.elitemobs.menus.gambling.HigherLowerGame::shutdown);
        shutdownStep(com.magmaguy.elitemobs.menus.gambling.SlotMachineGame::shutdown);
        shutdownStep(com.magmaguy.elitemobs.gambling.DebtCollectorManager::shutdown);
        shutdownStep(com.magmaguy.elitemobs.economy.GamblingEconomyHandler::shutdown);
        shutdownStep(DynamicDungeonBrowser::shutdown);
        shutdownStep(InstancedDungeonBrowser::shutdown);
        shutdownStep(BuyOrSellMenu.BuyOrSellMenuEvents::shutdown);
        shutdownStep(Quest::shutdown);
        shutdownStep(QuestInventoryMenu::shutdown);
        shutdownStep(com.magmaguy.elitemobs.utils.SimpleScoreboard::shutdown);
        shutdownStep(com.magmaguy.elitemobs.quests.menus.QuestScreenSession::shutdown);
        shutdownStep(StatsPage.StatsPageEvents::shutdown);
        shutdownStep(GearPage.GearPageEvents::shutdown);
        shutdownStep(CommandsPage.CommandsPageEvents::shutdown);
        shutdownStep(CoverPage.CoverPageEvents::shutdown);
        shutdownStep(SkillsPage.SkillsPageEvents::shutdown);
        shutdownStep(StatusInventorySafety::shutdown);
        shutdownStep(SkillSystemMigration::shutdown);
        shutdownStep(SkillBonusInitializer::shutdown);
        shutdownStep(SkillXPBar::shutdown);
        shutdownStep(CombatLevelDisplay::shutdown);
        shutdownStep(com.magmaguy.elitemobs.advancedcombat.AdvancedCombatRuntime::shutdownIfInitialized);
        shutdownStep(HealthDisplayCoordinator::shutdown);
        shutdownStep(com.magmaguy.elitemobs.presentation.actionbar.ActionBarCompositor::shutdown);
        shutdownStep(com.magmaguy.elitemobs.combatsystem.combattag.DungeonCombatRuntime::shutdownIfInitialized);
        shutdownStep(com.magmaguy.elitemobs.utils.BossBarOrderManager::shutdown);
        shutdownStep(ArenaMenu.ArenaMenuEvents::shutdown);
        shutdownStep(ItemEnchantmentMenu.ItemEnchantMenuEvents::shutdown);
        shutdownStep(EliteScrollMenu.EliteScrollMenuEvents::shutdown);
        shutdownStep(ArrowShopMenu::shutdown);
        shutdownStep(SkillBonusMenu.SkillBonusMenuEvents::shutdown);
        // Third pass memory leak fixes
        shutdownStep(CrashFix::shutdown);
        shutdownStep(com.magmaguy.elitemobs.commands.admin.RemoveCommand::shutdown);
        shutdownStep(com.magmaguy.magmacore.instance.InstanceProtector::shutdown);
        shutdownStep(ConfigurationLocation::shutdown);
        // Fourth pass memory leak fixes
        shutdownStep(ElitePlayerInventory::shutdown);
        shutdownStep(KeepNeutralsAngry::shutdown);
        shutdownStep(Navigation::shutdown);
        shutdownStep(com.magmaguy.elitemobs.combatsystem.PlayerAttackCooldownTracker::shutdown);
        shutdownStep(GameClock::shutdown);
        shutdownStep(DungeonInstance::shutdown);
        shutdownStep(ArenaInstance::shutdown);
        shutdownStep(NPCScriptManager::shutdown);
        // Final pass memory leak fixes
        shutdownStep(ElitePower::shutdown);
        shutdownStep(EliteMobProperties::shutdown);
        Logger.info("Saving EliteMobs databases...");
        shutdownStep(PlayerData::closeConnection);
        shutdownStep(this::unregisterLocationProviders);
        shutdownStep(() -> MagmaCore.shutdown(this));
        MetadataHandler.pluginState = PluginState.UNINITIALIZED;
        Logger.info("All done! Good night.");
    }

    /**
     * Runs one onDisable step. A failed step is logged and the next one still runs: later steps release state that
     * outlives this plugin instance (packet handlers on player channels, dungeon worlds, the database connection),
     * and a restart-free update enables the next instance straight away. LinkageError covers optional-dependency
     * classes that can no longer load.
     */
    private void shutdownStep(Runnable step) {
        try {
            step.run();
        } catch (RuntimeException | LinkageError failure) {
            getLogger().log(Level.WARNING, "An EliteMobs shutdown step failed; the remaining steps still run.", failure);
        }
    }

    /*
    Repeating tasks that run as long as the server is on
     */
    private void launchRunnables() {
        //save regional bosses when the files update
        GameClock.initialize();
        RegionalBossEntity.regionalDataSaver();
    }

}
