package com.magmaguy.elitemobs.config;

import com.magmaguy.easyminecraftgoals.NMSAdapter;
import com.magmaguy.easyminecraftgoals.NMSManager;
import com.magmaguy.magmacore.config.ConfigurationFile;
import lombok.Getter;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

public class MobCombatSettingsConfig extends ConfigurationFile {
    @Getter
    private static boolean doNaturalMobSpawning;
    @Getter
    private static boolean doSpawnersSpawnEliteMobs;
    @Getter
    private static double aggressiveMobConversionPercentage;
    @Getter
    private static int naturalEliteMobLevelCap;
    @Getter
    private static boolean doEliteArmor;
    @Getter
    private static boolean doEliteHelmets;
    @Getter
    private static boolean enableVisualEffectsForNaturalMobs;
    @Getter
    private static boolean disableVisualEffectsForSpawnerMobs;
    @Getter
    private static boolean enableWarningVisualEffects;
    @Getter
    private static boolean enableDeathMessages;
    @Getter
    private static boolean displayDamageOnHit;
    @Getter
    private static boolean useDistanceBasedNaturalEliteLevels;
    @Getter
    private static List<String> distanceBasedNaturalEliteLevelWorlds;
    @Getter
    private static double blockDistanceBetweenLevelIncrements;
    /**
     * @deprecated Use {@link #useDistanceBasedNaturalEliteLevels}.
     */
    @Deprecated
    @Getter
    private static boolean increaseDifficultyWithSpawnDistance;
    /**
     * @deprecated Use {@link #blockDistanceBetweenLevelIncrements}.
     */
    @Deprecated
    @Getter
    private static double distanceToIncrement;
    /**
     * @deprecated Distance-based natural elite levels always increase by 1 level per increment.
     */
    @Deprecated
    @Getter
    private static double levelToIncrement;
    @Getter
    private static boolean obfuscateMobPowers;
    @Getter
    private static double damageToEliteMultiplier;
    @Getter
    private static double damageToPlayerMultiplier;
    @Getter
    private static boolean showCustomBossLocation;
    @Getter
    private static String bossLocationMessage;
    @Getter
    private static String timedEventLocationHint;
    @Getter
    private static List<String> timedEventDirections;
    @Getter
    private static List<String> commandsOnDeath;
    @Getter
    private static String bossKillParticipationMessage;
    @Getter
    private static boolean regenerateCustomBossHealthOnCombatEnd;
    @Getter
    private static int combatEndOutOfRangeSeconds;
    @Getter
    private static String defaultOtherWorldBossLocationMessage;
    @Getter
    private static String weakTextColor;
    @Getter
    private static String resistTextColor;
    @Getter
    private static String weakText;
    @Getter
    private static String resistText;
    @Getter
    private static boolean doWeakEffect;
    @Getter
    private static boolean doResistEffect;
    @Getter
    private static double normalizedBaselineDamage;
    @Getter
    private static double normalizedBaselineHealth;
    @Getter
    private static double normalizedDamageToEliteMultiplier;
    @Getter
    private static double normalizedDamageToPlayerMultiplier;
    @Getter
    private static boolean normalizeRegionalBosses;
    @Getter
    private static boolean useScaledCombatForNaturalElites;
    @Getter
    private static double scaledDamageToEliteMultiplier;
    @Getter
    private static double scaledDamageToPlayerMultiplier;
    @Getter
    private static boolean useRecommendedHealthScaling;
    @Getter
    private static String scaledStandardLevelSymbol;
    @Getter
    private static String scaledHighThreatLevelSymbol;
    @Getter
    private static String fullHealMessage;
    @Getter
    private static double resistanceDamageMultiplier;
    @Getter
    private static double strengthDamageMultiplier;
    @Getter
    private static double weaknessDamageMultiplier;
    @Getter
    private static double blockingDamageReduction;
    @Getter
    private static boolean displayVisualHealthBars;
    @Getter
    private static boolean displayNumericHealth;
    @Getter
    private static boolean displayBossBarForHighMultiplier;
    @Getter
    private static double bossBarHealthMultiplierThreshold;
    @Getter
    private static int combatDisplayTimeoutSeconds;
    @Getter
    private static boolean useFixedHealthBarSize;
    @Getter
    private static String healPopupFormat;
    @Getter
    private static String xpPopupFormat;
    @Getter
    private static String healthDisplaySeparator;
    @Getter
    private static String invulnerablePopupText;
    @Getter
    private static String fallbackBossBarName;
    @Getter
    private static boolean autoclickerThrottleEnabled;
    @Getter
    private static int autoclickerThrottleMaxHitsPerSecond;
    @Getter
    private static int autoclickerThrottlePenaltySeconds;
    @Getter
    private static String autoclickerThrottleMessage;
    @Getter
    private static int damageIndicatorParticleCap;
    // Seeded with the shipped default so the cap is still sane if it is read before the config file
    // has been loaded - otherwise an uninitialized 0.0 would silently disable critical strikes.
    @Getter
    private static double maximumCriticalStrikeChance = 0.40;
    private static MobCombatSettingsConfig instance;

    public MobCombatSettingsConfig() {
        super("MobCombatSettings.yml");
    }

    public MobCombatSettingsConfig(java.io.File file) {
        super(file);
    }

    public static void toggleNaturalMobSpawning(boolean enabled) {
        doNaturalMobSpawning = enabled;
        instance.fileConfiguration.set("doNaturalEliteMobSpawning", enabled);
        ConfigurationEngine.fileSaverCustomValues(instance.fileConfiguration, instance.file);
    }

    public static boolean isUseDistanceBasedNaturalEliteLevelsForWorld(String worldName) {
        return useDistanceBasedNaturalEliteLevels &&
                isWorldAllowedForDistanceBasedNaturalEliteLevels(worldName, distanceBasedNaturalEliteLevelWorlds);
    }

    static boolean isWorldAllowedForDistanceBasedNaturalEliteLevels(String worldName, List<String> configuredWorlds) {
        if (configuredWorlds == null || configuredWorlds.isEmpty()) return true;
        if (worldName == null || worldName.isBlank()) return false;
        return configuredWorlds.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .anyMatch(configuredWorld -> !configuredWorld.isEmpty() && configuredWorld.equalsIgnoreCase(worldName));
    }

    @Override
    public void initializeValues() {
        instance = this;
        // Proximity-based boss-bar admission no longer exists. Remove the retired key so the
        // generated configuration does not advertise a setting that cannot affect behavior.
        fileConfiguration.set("proximityBossBarHealthMultiplierThreshold", null);
        doNaturalMobSpawning = ConfigurationEngine.setBoolean(
                List.of("Sets if naturally spawned elites will spawn. Note: event mobs like the zombie king are not naturally spawned elites! You will have to disable events if you want to disable event bosses."),
                fileConfiguration, "doNaturalEliteMobSpawning", true);
        doSpawnersSpawnEliteMobs = ConfigurationEngine.setBoolean(
                List.of("Sets if spawns spawned from mob spawners can be converted to elites. Not recommended!"),
                fileConfiguration, "doSpawnersSpawnEliteMobs", false);
        aggressiveMobConversionPercentage = ConfigurationEngine.setDouble(
                List.of("Sets the percentage of naturally spawned mobs that get converted to elite mobs."),
                fileConfiguration, "eliteMobsSpawnPercentage", 0.05);
        naturalEliteMobLevelCap = ConfigurationEngine.setInt(
                List.of("Sets the maximum level elites can spawn at.", "Note: elite mob level is based on player skill levels and gear. The skill system scales up to level 100."),
                fileConfiguration, "naturalEliteMobsLevelCap", 120);
        doEliteArmor = ConfigurationEngine.setBoolean(
                List.of("Sets if elites will wear armor based on their level. This is for visual purposes only and does not affect combat."),
                fileConfiguration, "doElitesWearArmor", true);
        doEliteHelmets = ConfigurationEngine.setBoolean(
                List.of("Sets if elites will wear helmets based on their level. This will prevent them from easily burning away during the daytime."),
                fileConfiguration, "doElitesWearHelmets", true);
        enableVisualEffectsForNaturalMobs = ConfigurationEngine.setBoolean(
                List.of("Sets if elites will have visual trails around them warning players about what players they have."),
                fileConfiguration, "doNaturalEliteMobVisualEffects", true);
        disableVisualEffectsForSpawnerMobs = !ConfigurationEngine.setBoolean(
                List.of("Sets if elites spawned from spawners will do visual effects."),
                fileConfiguration, "doSpawnerEliteMobVisualEffects", false);
        enableWarningVisualEffects = ConfigurationEngine.setBoolean(
                List.of("Sets if some powers will do the warning phase of the power. This is very important as warning phases usually mean the power can be dodged, and the visual lets players know where to dodge to."),
                fileConfiguration, "doPowerBuildupVisualEffects", true);
        enableDeathMessages = ConfigurationEngine.setBoolean(
                List.of("Sets if custom death messages will be used when players die from elites, and if bosses send their death messages."),
                fileConfiguration, "doCustomEliteMobsDeathMessages", true);
        displayDamageOnHit = ConfigurationEngine.setBoolean(
                List.of("Sets if EliteMobs will show damage indicators for damage done to elites."),
                fileConfiguration, "doDisplayMobDamageOnHit", true);
        useDistanceBasedNaturalEliteLevels = ConfigurationEngine.setBoolean(
                List.of("Sets if naturally spawned elite mobs use fixed distance-based levels instead of EliteMobs' normal player-aware scaling.",
                        "This is disabled by default because EliteMobs scales much better to players without this feature.",
                        "When enabled, natural elite levels are based only on their block distance from the world's spawn and the blockDistanceBetweenLevelIncrements setting.",
                        "This only affects naturally spawned elites. Event mobs, custom bosses, regional bosses, instanced bosses and spawner elites do not use this setting.",
                        "Consequences of enabling this:",
                        "- Natural elites stop scaling to player progression in the normal EliteMobs way.",
                        "- Scaled combat for natural elites no longer applies to these mobs because fixed world level matters again.",
                        "- High-level players can farm predictable high-level regions.",
                        "- Low-level players can be locked out of most of the map.",
                        "- Players can outgrow their base area and be forced to move because nearby mobs stop giving useful progress.",
                        "- Building location becomes a combat-balance decision.",
                        "- Random teleport systems can place players in impossible or highly farmable level bands.",
                        "- Moving world spawn reshuffles the level map.",
                        "- Each world uses its own spawn point, so Nether, End and custom worlds can have surprising level rings.",
                        "- The natural elite level cap creates a far-distance plateau where everything past the cap radius has the capped level.",
                        "- WorldGuard min/max level flags can still clamp the calculated level.",
                        "- Loot, XP and economy rewards tied to mob level become easier to target by coordinates.",
                        "- Anti-farm protections still help but do not remove the incentive to farm fixed high-level regions."),
                fileConfiguration, "useDistanceBasedNaturalEliteLevels", false);
        distanceBasedNaturalEliteLevelWorlds = ConfigurationEngine.setList(
                List.of("Sets which worlds use distance-based natural elite levels when useDistanceBasedNaturalEliteLevels is enabled.",
                        "Leave this empty to apply distance-based natural elite levels to all valid worlds.",
                        "Add exact world names here to limit the feature to only those worlds. Matching is case-insensitive.",
                        "This still only affects naturally spawned elites. Event mobs, custom bosses, regional bosses, instanced bosses and spawner elites do not use this setting.",
                        "Example:",
                        "- world"),
                file, fileConfiguration, "distanceBasedNaturalEliteLevelWorlds", Collections.emptyList(), false);
        blockDistanceBetweenLevelIncrements = Math.max(1D, ConfigurationEngine.setDouble(
                List.of("Sets the block distance between level increments for fixed distance-based natural elite levels.",
                        "If this is 100, natural elite level increases by 1 every 100 blocks from the world's spawn.",
                        "With the default of 100, a naturally spawned elite 10,000 blocks from spawn is level 100 before the natural elite level cap and WorldGuard limits are applied."),
                fileConfiguration, "blockDistanceBetweenLevelIncrements", 100D));
        increaseDifficultyWithSpawnDistance = useDistanceBasedNaturalEliteLevels;
        distanceToIncrement = blockDistanceBetweenLevelIncrements;
        levelToIncrement = 1;
        obfuscateMobPowers = ConfigurationEngine.setBoolean(
                List.of("Sets if the powers of elites will be hidden until they enter combat. This is recommended for performance reasons."),
                fileConfiguration, "hideEliteMobPowersUntilAggro", true);
        damageToEliteMultiplier = ConfigurationEngine.setDouble(
                List.of("Sets the multiplier for the damage dealt to all bosses spawned by EliteMobs, except those using the normalized damage system (regional dungeon bosses). Higher values increase the damage dealt, making bosses easier to kill.", "2.0 = 200%, 0.5 = 50%"),
                fileConfiguration, "damageToEliteMobMultiplierV2", 1);
        damageToPlayerMultiplier = ConfigurationEngine.setDouble(
                List.of("Sets the multiplier for the damage dealt to players by elites. Higher values increase the amount of damage dealt by bosses, except those using the normalized damage system (regional dungeon bosses), making bosses hit harder.", "2.0 = 200%, 0.5 = 50%"),
                fileConfiguration, "damageToPlayerMultiplierV2", 1);
        showCustomBossLocation = ConfigurationEngine.setBoolean(
                List.of("Sets if special bosses can be tracked."),
                fileConfiguration, "showCustomBossLocation", true);
        bossLocationMessage = ConfigurationEngine.setString(
                List.of("Sets the message sent to players to track a boss location."),
                file, fileConfiguration, "bossLocationMessage", "&7[EM] &2[Click to track!]", true);
        timedEventLocationHint = ConfigurationEngine.setString(
                List.of("Adds the boss name, distance in blocks and compass direction to the tracking prompt for timed events.",
                        "Use $name, $distance and $direction. Leave blank to show only bossLocationMessage."),
                file, fileConfiguration, "timedEventLocationHint", "&r$name &7(&f$distance &7blocks, &f$direction&7)", true);
        List<String> directions = List.of("north", "northeast", "east", "southeast", "south", "southwest", "west", "northwest",
                "above", "below", "here");
        timedEventDirections = ConfigurationEngine.setList(
                List.of("Labels for $direction, clockwise from north in 45 degree steps, followed by above, below and here."),
                file, fileConfiguration, "timedEventDirections", directions, true);
        if (timedEventDirections.size() != directions.size()) timedEventDirections = directions;
        //Accepts placeholders $players, $level and $name
        commandsOnDeath = ConfigurationEngine.setList(
                List.of("Sets the commands that run when an elite dies. Valid placeholders are:", "$level for the level of the boss", "$name for the name of the boss", "$players will make the command run for each player that participated in the kill. As an example, if Bob and Steve killed a boss, 'broadcast $players killed the boss!' will run 'bob killed the boss' and 'steve killed the boss!'"),
                file, fileConfiguration, "commandsOnEliteMobDeath", Collections.emptyList(), false);
        //Accepts placeholder $playerDamage
        bossKillParticipationMessage = ConfigurationEngine.setString(
                List.of("Sets the message sent to players that participate in big boss kills."),
                file, fileConfiguration, "bossKillParticipationMessage", "&eYour damage: &2$playerDamage", true);
        regenerateCustomBossHealthOnCombatEnd = ConfigurationEngine.setBoolean(
                List.of("Sets if bosses regenerate health when they go out of combat. Strongly recommended."),
                fileConfiguration, "regenerateCustomBossHealthOnCombatEnd", true);
        // 10 s lets a player close the gap an enderman teleport, a knockback or kiting opens (a sprinting player
        // covers a 30-block follow range in about 6 s) while an abandoned boss still resets soon after.
        combatEndOutOfRangeSeconds = ConfigurationEngine.setInt(
                List.of("Sets how many seconds in a row no player may be within an elite's follow range before the elite leaves combat.",
                        "Leaving combat is what heals bosses when regenerateCustomBossHealthOnCombatEnd is true, so a short gap",
                        "(an enderman teleport, a knockback, a player kiting) no longer resets a fight that is still going.",
                        "Set to 1 or less to end combat at the first once-a-second check that finds nobody in range."),
                fileConfiguration, "combatEndOutOfRangeSeconds", 10);
        defaultOtherWorldBossLocationMessage = ConfigurationEngine.setString(
                List.of("Sets the message sent to players that are trying to track bosses currently in a different world."),
                file, fileConfiguration, "defaultOtherWorldBossLocationMessage", "$name: In different world!", true);
        weakTextColor = ConfigurationEngine.setString(
                List.of("Sets the prefix added to damage indicators when players hit a boss with something that boss is weak against."),
                file, fileConfiguration, "weakTextColor", "&9", false);
        resistTextColor = ConfigurationEngine.setString(
                List.of("Sets the prefix added to damage indicators when players hit a boss with something that boss is strong against."),
                file, fileConfiguration, "resistTextColor", "&c", false);
        weakText = ConfigurationEngine.setString(
                List.of("Sets the message that appears when players hit the boss with something that boss is weak against."),
                file, fileConfiguration, "weakText", "&9&lWeak!", true);
        resistText = ConfigurationEngine.setString(
                List.of("Sets the message that appears when players hit the boss with something that boss is strong against."),
                file, fileConfiguration, "resistText", "&c&lResist!", true);
        doWeakEffect = ConfigurationEngine.setBoolean(
                List.of("Sets if visuals will be used to show that a boss is weak against an attack."),
                fileConfiguration, "doWeakEffect", true);
        doResistEffect = ConfigurationEngine.setBoolean(
                List.of("Sets if visuals will be used to show that a boss is strong against an attack."),
                fileConfiguration, "doResistEffect", true);
        normalizedDamageToEliteMultiplier = ConfigurationEngine.setDouble(
                List.of("Sets the multiplier for the damage dealt to bosses using the normalized damage system (regional dungeon bosses). Higher values increase the damage dealt, making bosses easier to kill.", "2.0 = 200%, 0.5 = 50%"),
                fileConfiguration, "normalizedDamageToEliteMultiplier", 1);
        normalizedDamageToPlayerMultiplier = ConfigurationEngine.setDouble(
                List.of("Sets the multiplier for the damage dealt to players by bosses using the normalized damage system (regional dungeon bosses). Higher values increase the amount of damage dealt by bosses, making bosses hit harder.", "2.0 = 200%, 0.5 = 50%"),
                fileConfiguration, "normalizedDamageToPlayerMultiplier", 1);
        normalizedBaselineDamage = ConfigurationEngine.setDouble(
                List.of("Sets the baseline damage for custom bosses using the normalized damage (usually regional bosses)."),
                fileConfiguration, "normalizedBaselineDamageV3", 3);
        normalizedBaselineHealth = ConfigurationEngine.setDouble(
                List.of("Sets the baseline health for custom bosses using the normalized health (usually regional bosses)."),
                fileConfiguration, "normalizedRegionalBossBaselineHealthV3", 4);
        normalizeRegionalBosses = ConfigurationEngine.setBoolean(
                List.of("Sets if regional bosses will used the normalized combat system.", "This is very strongly recommended, and premade content will not be balanced properly if modified."),
                fileConfiguration, "normalizeRegionalBosses", true);
        useScaledCombatForNaturalElites = ConfigurationEngine.setBoolean(
                List.of("Sets if naturally spawned elite mobs use scaled combat.",
                        "Scaled combat simulates the boss at the player's level, so gear still matters but level doesn't.",
                        "This makes overworld elites feel equally fair for all players regardless of progression.",
                        "Dungeon bosses use normalized combat and are unaffected by this setting."),
                fileConfiguration, "useScaledCombatForNaturalElites", true);
        scaledDamageToEliteMultiplier = ConfigurationEngine.setDouble(
                List.of("Sets the multiplier for player damage dealt to bosses using scaled combat.",
                        "2.0 = 200%, 0.5 = 50%"),
                fileConfiguration, "scaledDamageToEliteMultiplier", 1);
        scaledDamageToPlayerMultiplier = ConfigurationEngine.setDouble(
                List.of("Sets the multiplier for damage dealt to players by bosses using scaled combat.",
                        "2.0 = 200%, 0.5 = 50%"),
                fileConfiguration, "scaledDamageToPlayerMultiplier", 1);
        useRecommendedHealthScaling = ConfigurationEngine.setBoolean(
                List.of("Sets whether naturally spawned elite mobs use the recommended EliteMobs 10 health scaling values.",
                        "When true, natural elites use the current recommended scaling model. This is strongly recommended.",
                        "When false, natural elite HP and player damage numbers against natural elites are side-loaded to use much smaller legacy-style values closer to EliteMobs 9.",
                        "This exists for backwards compatibility with servers that built integrations around older EliteMobs combat numbers.",
                        "False is no longer recommended because it makes player progression feel flatter and players will feel their power growth much less clearly.",
                        "This setting does not change normalized regional boss combat."),
                fileConfiguration, "useRecommendedHealthScaling", true);
        scaledStandardLevelSymbol = ConfigurationEngine.setString(
                List.of("Sets the symbol shown in place of a numeric level for scaled entities with no custom health multiplier.",
                        "This is only used for scaled entities.",
                        "Default: 「⚔」"),
                file, fileConfiguration, "scaledStandardLevelSymbol", "「⚔」", true);
        scaledHighThreatLevelSymbol = ConfigurationEngine.setString(
                List.of("Sets the symbol shown in place of a numeric level for scaled entities with a health multiplier above 1.",
                        "This is only used for scaled entities and is intended to signal higher event-style threat.",
                        "Default: ☠"),
                file, fileConfiguration, "scaledHighThreatLevelSymbol", "☠", true);
        fullHealMessage = ConfigurationEngine.setString(
                List.of("Sets the message that appears when a boss heals from going out of combat."),
                file, fileConfiguration, "fullHealMessage", "&2FULL HEAL!", true);
        resistanceDamageMultiplier = ConfigurationEngine.setDouble(
                List.of("Sets the damage reduction per resistance level applied to elite mob damage.",
                        "Resistance I = (1 * this value), Resistance II = (2 * this value), etc.",
                        "Default of 0.2 matches vanilla: Resistance I = 20% reduction, Resistance V = 100% reduction (immune)."),
                fileConfiguration, "resistanceDamageMultiplierV2", 0.2);
        strengthDamageMultiplier = ConfigurationEngine.setDouble(
                List.of("Sets the outgoing damage bonus per strength level for players and elites.",
                        "Strength I = + (1 * this value), Strength II = + (2 * this value), etc.",
                        "Default of 0.2 means Strength I = +20% damage."),
                fileConfiguration, "strengthDamageMultiplierV2", 0.2);
        weaknessDamageMultiplier = ConfigurationEngine.setDouble(
                List.of("Sets the outgoing damage penalty per weakness level for players and elites.",
                        "Weakness I = - (1 * this value), Weakness II = - (2 * this value), etc.",
                        "Default of 0.2 means Weakness I = -20% damage."),
                fileConfiguration, "weaknessDamageMultiplierV2", 0.2);
        blockingDamageReduction = ConfigurationEngine.setDouble(
                List.of("Sets the multiplier applied to damage reduction when a player is holding up a shield for melee attacks (powers excluded)."),
                fileConfiguration, "blockingDamageReduction", 0.8);
        displayVisualHealthBars = ConfigurationEngine.setBoolean(
                List.of("Sets if visual health bars (using bar characters) will be displayed above elite mobs during combat.",
                        "The number of bars scales with the health multiplier of the boss."),
                fileConfiguration, "displayVisualHealthBars", true);
        displayNumericHealth = ConfigurationEngine.setBoolean(
                List.of("Sets if numeric health values (current/max) will be displayed above the visual health bars."),
                fileConfiguration, "displayNumericHealth", true);
        displayBossBarForHighMultiplier = ConfigurationEngine.setBoolean(
                List.of("Sets if boss bars (at the top of the screen) will be displayed while eligible bosses actively target a player."),
                fileConfiguration, "displayBossBarForHighMultiplier", true);
        bossBarHealthMultiplierThreshold = ConfigurationEngine.setDouble(
                List.of("Sets the health multiplier threshold above which boss bars will be displayed when entering combat.",
                        "Bosses with a health multiplier greater than this value show a boss bar to their current target and to the players fighting them."),
                fileConfiguration, "bossBarHealthMultiplierThreshold", 1.0);
        combatDisplayTimeoutSeconds = ConfigurationEngine.setInt(
                List.of("Sets how many seconds after the last combat action the overhead visual and numeric health displays remain visible.",
                        "Top-of-screen boss bars (at most 3 per player) show the boss targeting a player who has none,",
                        "then bosses the player damaged or was damaged by within this many seconds."),
                fileConfiguration, "combatDisplayTimeoutSeconds", 30);
        useFixedHealthBarSize = ConfigurationEngine.setBoolean(
                List.of("Sets if the health bar should always be a fixed size (10 bars) regardless of boss health multiplier.",
                        "When false (default), the health bar scales with the boss health multiplier, adding more bars and rows for tankier bosses.",
                        "When true, the health bar is always a single row of 10 bars."),
                fileConfiguration, "useFixedHealthBarSize", false);
        healPopupFormat = ConfigurationEngine.setString(
                List.of("Format for the heal popup text when a boss partially heals.",
                        "Use $amount for the heal amount. Color is applied automatically."),
                file, fileConfiguration, "healPopupFormat", "+$amount HP", true);
        xpPopupFormat = ConfigurationEngine.setString(
                List.of("Format for the XP gain popup text.",
                        "Use $amount for the XP amount."),
                file, fileConfiguration, "xpPopupFormat", "+$amount \u2726XP", true);
        healthDisplaySeparator = ConfigurationEngine.setString(
                List.of("Separator between current and max health in the numeric health display."),
                file, fileConfiguration, "healthDisplaySeparator", " &7/ ", true);
        invulnerablePopupText = ConfigurationEngine.setString(
                List.of("Text shown when a player tries to damage an elite while leash-return protection is active."),
                file, fileConfiguration, "invulnerablePopupText", "&9&lINVULNERABLE", true);
        fallbackBossBarName = ConfigurationEngine.setString(
                List.of("Fallback boss-bar name used when an elite has no configured display name."),
                file, fileConfiguration, "fallbackBossBarName", "Elite Boss", true);
        autoclickerThrottleEnabled = ConfigurationEngine.setBoolean(
                List.of("Sets if EliteMobs will penalize players who hit elites faster than legitimate clicking allows (autoclickers).",
                        "When a player lands more than autoclickerThrottleMaxHitsPerSecond melee hits on elites within one second, they are locked out of dealing damage to elites for autoclickerThrottlePenaltySeconds seconds and warned in chat."),
                fileConfiguration, "autoclickerThrottleEnabled", true);
        autoclickerThrottleMaxHitsPerSecond = ConfigurationEngine.setInt(
                List.of("Sets the maximum number of melee hits a player can land on elites within a one-second sliding window before the throttle fires."),
                fileConfiguration, "autoclickerThrottleMaxHitsPerSecond", 5);
        autoclickerThrottlePenaltySeconds = ConfigurationEngine.setInt(
                List.of("Sets how many seconds a player is locked out of dealing damage to elites after tripping the autoclicker throttle."),
                fileConfiguration, "autoclickerThrottlePenaltySeconds", 5);
        autoclickerThrottleMessage = ConfigurationEngine.setString(
                List.of("Sets the message sent to players when the autoclicker throttle fires. Placeholder: $seconds for the remaining penalty duration."),
                file, fileConfiguration, "autoclickerThrottleMessage", "&c[EliteMobs] &7You are attacking too fast. Damage to elites disabled for &e$seconds&7s.", true);
        damageIndicatorParticleCap = ConfigurationEngine.setInt(
                List.of("Caps the number of red 'damage indicator' particles the server is allowed to send the client per melee hit.",
                        "Vanilla spawns one particle per 2 HP of damage dealt, packed into a single packet. With EliteMobs scaling player damage into the millions at high levels, that single packet asks the client to instantiate hundreds of thousands of particles locally, which freezes the client.",
                        "Set to a small positive value (default 16) to collapse the burst into a normal-looking puff. The cap is purely cosmetic: damage, sounds, health bars, and every other game state are unaffected.",
                        "Set to 0 (or any negative value) to disable the cap and let vanilla decide."),
                fileConfiguration, "damageIndicatorParticleCap", 16);

        maximumCriticalStrikeChance = ConfigurationEngine.setDouble(
                List.of("Sets the highest critical strike chance a player can reach, from 0.0 to 1.0.",
                        "Critical strike chance adds up across held and equipped items, so without a cap it is possible to crit on every single hit.",
                        "Past 0.5 the critical hit becomes the typical hit, so it stops standing out as a critical strike at all while still adding damage.",
                        "Values above 0.5 are not recommended for that reason."),
                fileConfiguration, "maximumCriticalStrikeChance", 0.40);

        // Push the cap into MagmaCore's netty interceptor. NMSManager is
        // initialized before configs are loaded so the adapter is always
        // present here, but guard for the case where the server version
        // wasn't recognized and the adapter failed to load.
        NMSAdapter adapter = NMSManager.getAdapter();
        if (adapter != null) adapter.setDamageIndicatorParticleCap(damageIndicatorParticleCap);
    }
}
