package com.magmaguy.elitemobs.config.contentpackages.premade;

import com.magmaguy.elitemobs.config.contentpackages.ContentPackagesConfigFields;

import java.util.List;

public class PremiumGoblinsEventPack extends ContentPackagesConfigFields {
    public PremiumGoblinsEventPack() {
        super("premium_goblins_event_pack", true);
        setName("&2Premium Goblins Events Pack");
        setCustomInfo(List.of("Unleash even more devious goblins all across your server!"));
        setCustomEventFilenames(List.of(
                "em_premium_goblins_event_pack_alchemist_goblin_event.yml",
                "em_premium_goblins_event_pack_beekeeper_goblin_event.yml",
                "em_premium_goblins_event_pack_farmer_goblin_event.yml",
                "em_premium_goblins_event_pack_librarian_goblin_event.yml",
                "em_premium_goblins_event_pack_lumberjack_goblin_event.yml",
                "em_premium_goblins_event_pack_merchant_goblin_event.yml",
                "em_premium_goblins_event_pack_mind_goblin_event.yml",
                "em_premium_goblins_event_pack_miner_goblin_event.yml",
                "em_premium_goblins_event_pack_tinker_goblin_event.yml",
                "em_premium_goblins_event_pack_tnt_goblin_event.yml"
        ));
        setSetupMenuDescription(List.of(
                "&2Unleash even more devious goblins",
                "&2all across your server!"));
        setDefaultDungeon(true);
        setNightbreakSlug("10-premium-elitemobs-goblin-events");
    }
}
