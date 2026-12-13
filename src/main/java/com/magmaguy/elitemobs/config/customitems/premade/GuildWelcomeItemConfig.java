package com.magmaguy.elitemobs.config.customitems.premade;

import com.magmaguy.elitemobs.config.customitems.CustomItemsConfigFields;
import com.magmaguy.elitemobs.items.customitems.CustomItem;
import com.magmaguy.elitemobs.skills.SkillType;
import org.bukkit.Material;

import java.util.List;

/** Quest-only companions to Magmaguy's original Toothpick. Each has its own translatable item file. */
public abstract class GuildWelcomeItemConfig extends CustomItemsConfigFields {
    protected GuildWelcomeItemConfig(String weapon, Material material, String name, List<String> lore) {
        super("magmaguys_toothpick_" + weapon, material != null, material, name, lore);
        setItemType(CustomItem.ItemType.UNIQUE);
        setEnchantments(List.of("VANISHING_CURSE,1"));
    }

    public static final class Axe extends GuildWelcomeItemConfig {
        public Axe() {
            super("axe", Material.WOODEN_AXE,
                    "<g:#FF4500:#FF6347>Magmaguy</g>&c's <g:#228B22:#32CD32>Chopstick</g>",
                    List.of("&aJust the one. Nobody knows where the other went!"));
        }
    }

    public static final class Bow extends GuildWelcomeItemConfig {
        public Bow() {
            super("bow", Material.BOW,
                    "<g:#FF4500:#FF6347>Magmaguy</g>&c's <g:#228B22:#32CD32>Dental Floss</g>",
                    List.of("&aBarely used. Honest!"));
        }
    }

    public static final class Crossbow extends GuildWelcomeItemConfig {
        public Crossbow() {
            super("crossbow", Material.CROSSBOW,
                    "<g:#FF4500:#FF6347>Magmaguy</g>&c's <g:#228B22:#32CD32>Toothpick Dispenser</g>",
                    List.of("&aOne at a time, please!"));
        }
    }

    public static final class Trident extends GuildWelcomeItemConfig {
        public Trident() {
            super("trident", Material.TRIDENT,
                    "<g:#FF4500:#FF6347>Magmaguy</g>&c's <g:#228B22:#32CD32>Dinner Fork</g>",
                    List.of("&aThree prongs, and one of them is still clean!"));
        }
    }

    public static final class Scythe extends GuildWelcomeItemConfig {
        public Scythe() {
            super("scythe", Material.WOODEN_HOE,
                    "<g:#FF4500:#FF6347>Magmaguy</g>&c's <g:#228B22:#32CD32>Back Scratcher</g>",
                    List.of("&aReaches the spot. Reaches a lot of spots!"));
        }
    }

    public static final class Mace extends GuildWelcomeItemConfig {
        public Mace() {
            super("mace", Material.getMaterial("MACE"),
                    "<g:#FF4500:#FF6347>Magmaguy</g>&c's <g:#228B22:#32CD32>Meat Tenderizer</g>",
                    List.of("&aTenderizes most things. Not only meat!"));
        }
    }

    public static final class Spear extends GuildWelcomeItemConfig {
        public Spear() {
            super("spear", Material.getMaterial("WOODEN_SPEAR"),
                    "<g:#FF4500:#FF6347>Magmaguy</g>&c's <g:#228B22:#32CD32>Skewer</g>",
                    List.of("&aThe kebab is long gone!"));
        }
    }

    public static final class Staff extends GuildWelcomeItemConfig {
        public Staff() {
            super("staff", Material.getMaterial("WOODEN_SPEAR"),
                    "<g:#FF4500:#FF6347>Magmaguy</g>&c's <g:#228B22:#32CD32>Breadstick</g>",
                    List.of("&aSlightly stale, so it holds a spell nicely!"));
            setWeaponType(SkillType.STAVES);
            setFmmItemModel("fmm_default_arcane_staff");
        }
    }

    public static final class Wand extends GuildWelcomeItemConfig {
        public Wand() {
            super("wand", Material.BLAZE_ROD,
                    "<g:#FF4500:#FF6347>Magmaguy</g>&c's <g:#228B22:#32CD32>Matchstick</g>",
                    List.of("&aStrike anywhere. Preferably on an elite!"));
            setWeaponType(SkillType.WANDS);
            setFmmItemModel("fmm_default_arcane_wand");
        }
    }
}
