package com.magmaguy.elitemobs.dungeons;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.DungeonInstallEvent;
import com.magmaguy.elitemobs.api.DungeonUninstallEvent;
import com.magmaguy.elitemobs.config.DungeonsConfig;
import com.magmaguy.elitemobs.config.contentpackages.ContentPackagesConfig;
import com.magmaguy.elitemobs.config.contentpackages.ContentPackagesConfigFields;
import com.magmaguy.elitemobs.mobconstructor.custombosses.InstancedBossEntity;
import com.magmaguy.elitemobs.utils.EventCaller;
import org.bukkit.entity.Player;

import java.io.File;

public class WorldInstancedDungeonPackage extends EMPackage implements CombatContent {
    private int level;

    public WorldInstancedDungeonPackage(ContentPackagesConfigFields contentPackagesConfigFields) {
        super(contentPackagesConfigFields);
    }

    @Override
    public void doInstall(Player player) {
        DungeonInstallEvent event = new DungeonInstallEvent(contentPackagesConfigFields);
        new EventCaller(event);
        contentPackagesConfigFields.simpleInstall();
        notify(player, DungeonsConfig.getInstancedDungeonInstalledMessage().replace("$name", contentPackagesConfigFields.getFilename()));
        if (!contentPackagesConfigFields.isEnchantmentChallenge()) {
            notify(player, DungeonsConfig.getInstancedDungeonAccessMessage());
            notify(player, DungeonsConfig.getInstancedDungeonInstallNote());
        } else {
            notify(player, DungeonsConfig.getEnchantmentDungeonInstalledMessage());
            ContentPackagesConfig.getEnchantedChallengeDungeonPackages().put(contentPackagesConfigFields.getFilename(), contentPackagesConfigFields);
        }
        this.isInstalled = true;
    }

    @Override
    public void doUninstall(Player player) {
        DungeonUninstallEvent event = new DungeonUninstallEvent(contentPackagesConfigFields);
        new EventCaller(event);
        if (event.isCancelled()) return;
        contentPackagesConfigFields.simpleUninstall();
        isInstalled = false;
        notify(player, DungeonsConfig.getContentUninstalledMessage().replace("$name", contentPackagesConfigFields.getName()));
    }

    @Override
    public void baseInitialization() {
        this.level = contentPackagesConfigFields.getContentLevel();
        File file = new File(MetadataHandler.PLUGIN.getDataFolder().getAbsolutePath() +
                File.separatorChar + "world_blueprints" + File.separatorChar + contentPackagesConfigFields.getDungeonConfigFolderName());
        if (!file.exists() || !com.magmaguy.elitemobs.utils.WorldInstantiator.validateBlueprint(
                contentPackagesConfigFields.getWorldName(), contentPackagesConfigFields.getDungeonConfigFolderName(),
                contentPackagesConfigFields.getEnvironment())) {
            this.isDownloaded = false;
            this.isInstalled = false;
            return;
        }
        // A matching directory name does not establish ownership. Retain crash leftovers;
        // the running instance lifecycle cleans up worlds it creates.
        this.isDownloaded = true;
        this.isInstalled = contentPackagesConfigFields.isEnabled();
        com.magmaguy.elitemobs.utils.WorldInstantiator.convertBlueprint(
                contentPackagesConfigFields.getWorldName(), contentPackagesConfigFields.getDungeonConfigFolderName(),
                contentPackagesConfigFields.getEnvironment());
    }

    @Override
    public void initializeContent() {
    }

    @Override
    public int getBossCount() {
        return InstancedBossEntity.countPlacedBosses(contentPackagesConfigFields.getWorldName());
    }

    @Override
    public int getLowestLevel() {
        return level;
    }

    @Override
    public int getHighestLevel() {
        return level;
    }
}
