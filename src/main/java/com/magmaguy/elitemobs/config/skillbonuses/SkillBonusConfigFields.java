package com.magmaguy.elitemobs.config.skillbonuses;

import com.magmaguy.elitemobs.config.CustomConfigFields;
import com.magmaguy.elitemobs.skills.SkillType;
import com.magmaguy.elitemobs.skills.bonuses.SkillBonusType;
import lombok.Getter;
import org.bukkit.Material;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Base configuration fields for skill bonuses.
 * <p>
 * Each skill bonus has a YAML config file defining its presentation: name, description, lore and
 * bonus templates, menu icon, unlock tier, bonus type and whether it is enabled. Balance numbers
 * (damage, chances, cooldowns, stacks) live in each skill's code.
 */
public class SkillBonusConfigFields extends CustomConfigFields {

    @Getter
    private String name = "Skill";

    @Getter
    private List<String> description = List.of("A skill bonus");

    @Getter
    private SkillType skillType = SkillType.SWORDS;

    @Getter
    private SkillBonusType bonusType = SkillBonusType.PASSIVE;

    @Getter
    private int unlockTier = 1;

    @Getter
    private Material displayMaterial = Material.IRON_SWORD;

    @Getter
    private int customModelData = 0;

    @Getter
    private String skillId;

    @Getter
    protected List<String> loreTemplates = List.of();

    @Getter
    protected String formattedBonusTemplate = "";

    /**
     * Fallback constructor for user-created or orphaned config files.
     * Used by MagmaCore when no matching premade config class exists.
     */
    public SkillBonusConfigFields(String filename, boolean isEnabled) {
        super(filename, isEnabled);
        this.skillId = filename.replace(".yml", "").toLowerCase(Locale.ROOT);
    }

    /**
     * Constructor for premade skill config files.
     */
    public SkillBonusConfigFields(String filename,
                                   boolean isEnabled,
                                   String name,
                                   List<String> description,
                                   SkillType skillType,
                                   SkillBonusType bonusType,
                                   int unlockTier,
                                   Material displayMaterial) {
        super(filename, isEnabled);
        this.name = name;
        this.description = description;
        this.skillType = skillType;
        this.bonusType = bonusType;
        this.unlockTier = unlockTier;
        this.displayMaterial = displayMaterial;
        // Generate skillId from filename
        this.skillId = filename.replace(".yml", "").toLowerCase(Locale.ROOT);
    }

    @Override
    public void processConfigFields() {
        migrateLegacyDisplayDefaults();

        this.isEnabled = processBoolean("isEnabled", isEnabled, true, true);
        this.name = translatable(filename, "name", processString("name", name, "Skill", true));
        this.description = translatable(filename, "description", processStringList("description", description, description, true));

        // Process skill type
        String skillTypeStr = processString("skillType", skillType.name(), skillType.name(), true);
        try {
            this.skillType = SkillType.valueOf(skillTypeStr.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            this.skillType = SkillType.SWORDS;
        }

        // Process bonus type
        String bonusTypeStr = processString("bonusType", bonusType.name(), bonusType.name(), true);
        try {
            this.bonusType = SkillBonusType.valueOf(bonusTypeStr.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            this.bonusType = SkillBonusType.PASSIVE;
        }

        this.unlockTier = processInt("unlockTier", unlockTier, 1, true);

        // Display
        String materialStr = processString("displayMaterial", displayMaterial.name(), displayMaterial.name(), true);
        try {
            this.displayMaterial = Material.valueOf(materialStr.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            this.displayMaterial = Material.IRON_SWORD;
        }
        this.customModelData = processInt("customModelData", customModelData, 0, false);

        // Generate skill ID from filename
        this.skillId = filename.replace(".yml", "").toLowerCase(Locale.ROOT);

        // Translatable lore and formatted bonus templates
        // Premade skills must write their display templates so server owners can actually customize them.
        // User-created/orphaned configs retain the old optional behavior when no template was supplied.
        this.loreTemplates = translatable(filename, "loreTemplates", processStringList(
                "loreTemplates", loreTemplates, List.of(), !loreTemplates.isEmpty()));
        this.formattedBonusTemplate = translatable(filename, "formattedBonusTemplate", processString(
                "formattedBonusTemplate", formattedBonusTemplate, "", !formattedBonusTemplate.isEmpty()));

        processAdditionalFields();
    }

    /**
     * Gives premade skills a chance to update an untouched shipped display value before it is
     * registered with the translation system. Implementations must only replace exact legacy
     * defaults so independently customized fields remain unchanged.
     */
    protected void migrateLegacyDisplayDefaults() {
    }

    protected final void migrateStringIfExact(String path, String legacyValue, String replacement) {
        if (Objects.equals(fileConfiguration.getString(path), legacyValue))
            fileConfiguration.set(path, replacement);
    }

    protected final void migrateStringListIfExact(String path, List<String> legacyValue, List<String> replacement) {
        if (Objects.equals(fileConfiguration.getStringList(path), legacyValue))
            fileConfiguration.set(path, replacement);
    }

    /**
     * Override in subclasses to process additional fields.
     */
    public void processAdditionalFields() {
    }

    /**
     * Gets the required level for this skill's unlock tier.
     *
     * @return The required level
     */
    public int getRequiredLevel() {
        return switch (unlockTier) {
            case 1 -> 10;
            case 2 -> 25;
            case 3 -> 50;
            case 4 -> 75;
            default -> 100;
        };
    }
}
