package com.magmaguy.elitemobs.dungeons;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.DungeonInstallEvent;
import com.magmaguy.elitemobs.api.DungeonUninstallEvent;
import com.magmaguy.elitemobs.config.DungeonsConfig;
import com.magmaguy.elitemobs.config.contentpackages.ContentPackagesConfigFields;
import com.magmaguy.elitemobs.mobconstructor.custombosses.InstancedBossEntity;
import com.magmaguy.elitemobs.utils.EventCaller;
import org.bukkit.entity.Player;

import java.io.File;

public class DynamicDungeonPackage extends EMPackage implements CombatContent {
    private static final int MIN_LEVEL = 5;
    private static final int MAX_LEVEL = 200;

    public DynamicDungeonPackage(ContentPackagesConfigFields contentPackagesConfigFields) {
        super(contentPackagesConfigFields);
    }

    @Override
    public void doInstall(Player player) {
        DungeonInstallEvent event = new DungeonInstallEvent(contentPackagesConfigFields);
        new EventCaller(event);
        contentPackagesConfigFields.simpleInstall();
        notify(player, DungeonsConfig.getDynamicDungeonInstalledMessage().replace("$name", contentPackagesConfigFields.getFilename()));
        notify(player, DungeonsConfig.getDynamicDungeonAccessMessage1());
        notify(player, DungeonsConfig.getDynamicDungeonAccessMessage2());
        notify(player, DungeonsConfig.getDynamicDungeonAccessMessage3());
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
        return MIN_LEVEL;
    }

    @Override
    public int getHighestLevel() {
        return MAX_LEVEL;
    }
}
