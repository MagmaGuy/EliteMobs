package com.magmaguy.elitemobs.config.contentpackages.premade;

import com.magmaguy.elitemobs.config.contentpackages.ContentPackagesConfigFields;
import org.bukkit.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * FrostCone's Christmas Quest Pack for The Adventurers Guild (2026-12-04): two quests and the showdown arena.
 * The filename matches the content package file the pack ships, so the downloaded file takes the place of these
 * defaults; this entry gives /em setup the package and its Nightbreak slug before and after the download. Until
 * Nightbreak publishes the slug, the setup menu lists it under Coming soon (NightbreakContentManager.isKnownUnpublished)
 * and nothing downloads it, so it needs no coming-soon mark.
 */
public class ChristmasQuestPack extends ContentPackagesConfigFields {
    public ChristmasQuestPack() {
        super("em_christmas_elf_quest_arena",
                true,
                "&2Christmas Quest Pack",
                new ArrayList<>(List.of("&fThe culprit has fled into a copy of the Wood League",
                        "&farena. Corner them and bring them to justice!")),
                "https://nightbreak.io/content/adventurers-guild-christmas-quest/",
                DungeonSizeCategory.ARENA,
                "em_christmas_elf_quest_arena",
                World.Environment.NORMAL,
                true,
                "em_christmas_elf_quest_arena,219.5,77,280.5,180,75",
                "em_christmas_elf_quest_arena,219.5,71,295.5,180,0",
                1,
                "&aSnowman Murder Showdown\n$bossCount boss encounter",
                "&8[EM] &aThe culprit is cornered in the arena!",
                "&8[EM] &aYou left the showdown arena.",
                List.of("filename=em_christmas_elf_quest_culprit.yml"),
                "em_christmas_elf_quest_arena",
                -1,
                false);
        this.contentType = ContentType.DYNAMIC_DUNGEON;
        setDifficulties(List.of(Map.of("name", "normal", "levelSync", "+5", "id", 0)));
        setListedInTeleports(false);
        setDungeonLockoutMinutes(0);
        setSetupMenuDescription(List.of(
                "&2A Christmas mystery for The Adventurers Guild!",
                "&2Needs The Adventurers Guild hub."));
        setNightbreakSlug("adventurers-guild-christmas-quest");
    }
}
