package com.magmaguy.elitemobs.config.contentpackages.premade;

import com.magmaguy.elitemobs.config.contentpackages.ContentPackagesConfigFields;

import java.util.List;

public class ChristmasElfEventsFreePack extends ContentPackagesConfigFields {
    public ChristmasElfEventsFreePack() {
        super("em_christmas_elves", true);
        setName("&cEliteMobs Christmas Elf Events (Free)");
        setContentType(ContentType.EVENTS_PACKAGE);
        setCustomInfo(List.of(
                "&7Ten bad elves are loose in the snow, stealing",
                "&7presents, dinners and chocolate coins.",
                "&6Credits: MagmaGuy, Frostcone"));
        setCustomEventFilenames(List.of(
                "em_christmas_elves_caroler_event.yml",
                "em_christmas_elves_coinsnatcher_event.yml",
                "em_christmas_elves_feaststealer_event.yml",
                "em_christmas_elves_frostcaster_event.yml",
                "em_christmas_elves_giftgrabber_event.yml",
                "em_christmas_elves_icepicker_event.yml",
                "em_christmas_elves_mistletoxic_event.yml",
                "em_christmas_elves_nutcracker_event.yml",
                "em_christmas_elves_toybreaker_event.yml",
                "em_christmas_elves_twinkler_event.yml"));
        setSetupMenuDescription(List.of(
                "&cTen bad elves that roam",
                "&cthe snowy and cold biomes.",
                "&cRequires FreeMinecraftModels."));
        setDefaultDungeon(true);
        setDownloadLink("https://nightbreak.io/content/christmas-elf-events-free/");
        setNightbreakSlug("christmas-elf-events-free");
    }
}
