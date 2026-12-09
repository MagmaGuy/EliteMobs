package com.magmaguy.elitemobs.config.contentpackages.premade;

import com.magmaguy.elitemobs.config.contentpackages.ContentPackagesConfigFields;

import java.util.List;

/**
 * FrostCone's premium Christmas events (2026-12-09): five encounters plus Saint Nick's present quests in the
 * Adventurers Guild. It replaces the legacy itch.io "Christmas Events" pack and needs {@link ChristmasEventsFreePack}.
 * The filename matches the content package file the pack ships, so the downloaded file takes the place of these
 * defaults; this entry gives /em setup the package and its Nightbreak slug before and after the download.
 */
public class ChristmasEventsPremiumPack extends ContentPackagesConfigFields {
    public ChristmasEventsPremiumPack() {
        super("em_christmas_events_revamped_premium", true);
        setName("&cChristmas Events Premium");
        setCustomInfo(List.of(
                "&7Krampus, the Ghosts of Christmas, Mrs. Claus, Bad Santa",
                "&7and Rudolph roam the cold, and Saint Nick waits in the",
                "&7Adventurers Guild for his lost presents.",
                "&7Requires Christmas Events Free.",
                "&6Credits: MagmaGuy, Dali, Frostcone"));
        setCustomEventFilenames(List.of(
                "em_christmas_events_revamped_premium_saint_nick.yml",
                "em_christmas_events_revamped_premium_ghosts_of_christmas.yml",
                "em_christmas_events_revamped_premium_mrs_claus.yml",
                "em_christmas_events_revamped_premium_bad_santa.yml",
                "em_christmas_events_revamped_premium_rudolph.yml"));
        setSetupMenuDescription(List.of(
                "&cFive Christmas encounters that roam the snowy and",
                "&ccold biomes, plus Saint Nick and his 10 present quests.",
                "&cRequires the free Christmas Events pack."));
        setDefaultDungeon(true);
        setNightbreakSlug("christmas-events-premium");
    }
}
