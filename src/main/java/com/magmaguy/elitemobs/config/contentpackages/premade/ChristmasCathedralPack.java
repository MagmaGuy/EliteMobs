package com.magmaguy.elitemobs.config.contentpackages.premade;

import com.magmaguy.elitemobs.config.contentpackages.ContentPackagesConfigFields;
import org.bukkit.World;

import java.util.List;
import java.util.Map;

public class ChristmasCathedralPack extends ContentPackagesConfigFields {
    public ChristmasCathedralPack() {
        super("em_christmas_dark_cathedral_lair",
                true,
                "&2[Dynamic] &cChristmas Cathedral?",
                List.of(
                        "&fThe cultists are celebrating this year!",
                        "&fSomebody should really stop them.",
                        "&6Credits: MagmaGuy, 69OzCanOfBepis, Frost, Dali"),
                "https://nightbreak.io/content/christmas-cathedral-free/",
                DungeonSizeCategory.LAIR,
                "em_christmas_dark_cathedral",
                World.Environment.NORMAL,
                true,
                "em_christmas_dark_cathedral,47.5,85.2,199.5,-177.9,0",
                "em_christmas_dark_cathedral,47.8,84.2,189,-176.5,0",
                1,
                "Difficulty: &cHard\n$bossCount level $highestTier Big Boss!\n&cThe cult of Cthulhu plays Krampus\n&cfor the holidays. Do not encourage them!",
                "&8[EM] &cThe cultists are LARPing. &fPlease make them stop!",
                "&8[EM] &fYou leave the cultists to their LARP. &cFor now...",
                List.of(
                        "filename=em_christmas_dark_cathedral_boss_phase_display.yml"),
                "em_christmas_dark_cathedral",
                -1,
                false);
        setContentType(ContentType.DYNAMIC_DUNGEON);
        setDifficulties(List.of(
                Map.of("name", "normal", "levelSync", "+5", "id", 0),
                Map.of("name", "hard", "levelSync", "+0", "id", 1),
                Map.of("name", "mythic", "levelSync", "-5", "id", 2)));
        setDungeonLockoutMinutes(1440);
        setSetupMenuDescription(List.of(
                "&2A weird Christmas remix of The Dark Cathedral!",
                "&2The chief cultist insists that he is Krampus."));
        setNightbreakSlug("christmas-cathedral-free");
    }
}
