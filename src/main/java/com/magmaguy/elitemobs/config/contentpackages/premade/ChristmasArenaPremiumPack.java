package com.magmaguy.elitemobs.config.contentpackages.premade;

import com.magmaguy.elitemobs.config.contentpackages.ContentPackagesConfigFields;

import java.util.List;

public class ChristmasArenaPremiumPack extends ContentPackagesConfigFields {
    public ChristmasArenaPremiumPack() {
        super("em_christmas_arena_premium", true);
        setName("&cEliteMobs Christmas Arena (Premium)");
        setContentType(ContentType.ITEMS_PACKAGE);
        setCustomInfo(List.of(
                "&7Pip's Winter Jam with custom models, original music",
                "&7and the Emberheart set.",
                "&7Requires EliteMobs Christmas Arena (Free).",
                "&6Credits: MagmaGuy, Frostcone"));
        setCustomItemFilenames(List.of(
                "em_christmas_arena_premium_emberheart_boots.yml",
                "em_christmas_arena_premium_emberheart_bow.yml",
                "em_christmas_arena_premium_emberheart_chestplate.yml",
                "em_christmas_arena_premium_emberheart_helmet.yml",
                "em_christmas_arena_premium_emberheart_leggings.yml",
                "em_christmas_arena_premium_emberheart_shield.yml",
                "em_christmas_arena_premium_emberheart_sword.yml"));
        setSetupMenuDescription(List.of(
                "&cUpgrades the free Christmas Arena with custom models,",
                "&cmusic and more loot.",
                "&cRequires the free Christmas Arena and FreeMinecraftModels."));
        setDefaultDungeon(true);
        setDownloadLink("https://nightbreak.io/content/christmas-arena-premium/");
        setNightbreakSlug("christmas-arena-premium");
    }
}
