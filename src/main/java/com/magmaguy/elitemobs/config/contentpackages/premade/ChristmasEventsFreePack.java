package com.magmaguy.elitemobs.config.contentpackages.premade;

import com.magmaguy.elitemobs.config.contentpackages.ContentPackagesConfigFields;

import java.util.List;

/**
 * FrostCone's free Christmas events (2026-12-09): five timed bosses for snowy and cold biomes. The filename matches
 * the content package file the pack ships, so the downloaded file takes the place of these defaults; this entry gives
 * /em setup the package and its Nightbreak slug before and after the download. Until Nightbreak publishes the slug,
 * the setup menu lists it under Coming soon.
 */
public class ChristmasEventsFreePack extends ContentPackagesConfigFields {
    public ChristmasEventsFreePack() {
        super("em_christmas_events_revamped", true);
        setName("&cChristmas Events Free");
        setCustomInfo(List.of(
                "&7Runaway presents of power are loose in the cold,",
                "&7wearing the shapes of North Pole legends.",
                "&6Credits: MagmaGuy, Frostcone"));
        setCustomEventFilenames(List.of(
                "em_christmas_events_revamped_grinch.yml",
                "em_christmas_events_revamped_santas_little_helper.yml",
                "em_christmas_events_revamped_santas_reindeer.yml",
                "em_christmas_events_revamped_the_blizzard.yml",
                "em_christmas_events_revamped_workshop_elf_shift_runner.yml"));
        setSetupMenuDescription(List.of(
                "&cFive Christmas bosses that roam",
                "&cthe snowy and cold biomes."));
        setDefaultDungeon(true);
        setNightbreakSlug("christmas-events-free");
    }
}
