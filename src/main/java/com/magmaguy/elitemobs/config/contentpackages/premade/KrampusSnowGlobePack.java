package com.magmaguy.elitemobs.config.contentpackages.premade;

import com.magmaguy.elitemobs.config.contentpackages.ContentPackagesConfigFields;
import org.bukkit.World;

import java.util.List;
import java.util.Map;

public class KrampusSnowGlobePack extends ContentPackagesConfigFields {
    public KrampusSnowGlobePack() {
        super("em_christmas_paintbox_village",
                true,
                "&2[Dynamic] &bKrampus's Snow Globe",
                List.of(
                        "&fKrampus has locked this year's naughtiest people inside his magic snow globe.",
                        "&6Credits: Dali, Frost"),
                "https://nightbreak.io/content/krampuss-snow-globe/",
                DungeonSizeCategory.MINIDUNGEON,
                "paintbox_village",
                World.Environment.NORMAL,
                true,
                "paintbox_village,-28.98,62,-123.40,42,0",
                "paintbox_village,-31.66,62,-120.43,42,0",
                1,
                "Difficulty: &cHard\n$bossCount bosses, from tier $lowestTier to $highestTier\n&bFind Aino inside Krampus's snow globe!",
                "&8[EM] &bYou shrink into Krampus's Snow Globe...",
                "&8[EM] &bYou have left Krampus's Snow Globe.",
                List.of(
                        "filename=em_christmas_paintbox_village_krampus_nisse_hide_1.yml",
                        "filename=em_christmas_paintbox_village_krampus_nisse_hide_2.yml",
                        "filename=em_christmas_paintbox_village_krampus_nisse_hide_3.yml",
                        "filename=em_christmas_paintbox_village_keeper.yml"),
                "em_christmas_paintbox_village",
                -1,
                false);
        setContentType(ContentType.DYNAMIC_DUNGEON);
        setDifficulties(List.of(
                Map.of("name", "normal", "levelSync", "+5", "id", 0)));
        setDungeonLockoutMinutes(1440);
        setSetupMenuDescription(List.of(
                "&bA dynamic Christmas Minidungeon!"));
        setNightbreakSlug("krampuss-snow-globe");
    }
}
