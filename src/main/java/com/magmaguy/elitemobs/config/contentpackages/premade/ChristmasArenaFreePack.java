package com.magmaguy.elitemobs.config.contentpackages.premade;

import com.magmaguy.elitemobs.config.contentpackages.ContentPackagesConfigFields;

import java.util.List;

public class ChristmasArenaFreePack extends ContentPackagesConfigFields {
    public ChristmasArenaFreePack() {
        super("em_christmas_arena", true);
        setName("&bEliteMobs Christmas Arena (Free)");
        setContentType(ContentType.ITEMS_PACKAGE);
        setCustomInfo(List.of(
                "&7Pip Smallwood invites you to his Winter Jam:",
                "&730 waves in the Wood League arena. What could go wrong?",
                "&6Credits: MagmaGuy, Frostcone"));
        setCustomItemFilenames(List.of(
                "em_christmas_arena_bottle_shard.yml",
                "em_christmas_arena_fine_swine_wine.yml",
                "em_christmas_arena_glacierheart_boots.yml",
                "em_christmas_arena_glacierheart_chestplate.yml",
                "em_christmas_arena_glacierheart_helmet.yml",
                "em_christmas_arena_glacierheart_leggings.yml",
                "em_christmas_arena_glacierheart_pickaxe.yml",
                "em_christmas_arena_glacierheart_shovel.yml",
                "em_christmas_arena_glacierheart_sword.yml",
                "em_christmas_arena_hoarfrost_boots.yml",
                "em_christmas_arena_hoarfrost_chestplate.yml",
                "em_christmas_arena_hoarfrost_helmet.yml",
                "em_christmas_arena_hoarfrost_leggings.yml",
                "em_christmas_arena_hoarfrost_sword.yml",
                "em_christmas_arena_holly_jolly_loaf.yml",
                "em_christmas_arena_party_hat.yml",
                "em_christmas_arena_payment_cookies.yml",
                "em_christmas_arena_snowman_grilled_steak.yml",
                "em_christmas_arena_wintergold_boots.yml",
                "em_christmas_arena_wintergold_chestplate.yml",
                "em_christmas_arena_wintergold_helmet.yml",
                "em_christmas_arena_wintergold_leggings.yml",
                "em_christmas_arena_wintergold_sword.yml"));
        setSetupMenuDescription(List.of(
                "&b30 winter waves, three bosses and their loot.",
                "&bNeeds The Adventurers Guild hub."));
        setDefaultDungeon(true);
        setDownloadLink("https://nightbreak.io/content/christmas-arena-free/");
        setNightbreakSlug("christmas-arena-free");
    }
}
