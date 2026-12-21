package com.magmaguy.elitemobs.dungeons;

import com.magmaguy.elitemobs.config.DungeonsConfig;
import com.magmaguy.elitemobs.config.contentpackages.ContentPackagesConfigFields;
import com.magmaguy.elitemobs.config.customitems.CustomItemsConfig;
import com.magmaguy.elitemobs.config.customitems.CustomItemsConfigFields;
import com.magmaguy.magmacore.menus.NightbreakSetupIcons;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class ItemsPackage extends EMPackage {
    private final List<CustomItemsConfigFields> customItems = new ArrayList<>();
    private final boolean allFilesDownloaded;

    public ItemsPackage(ContentPackagesConfigFields contentPackagesConfigFields) {
        super(contentPackagesConfigFields);
        List<String> filenames = contentPackagesConfigFields.getCustomItemFilenames();
        for (String filename : filenames) {
            CustomItemsConfigFields item = CustomItemsConfig.getCustomItems().get(filename);
            if (item != null) customItems.add(item);
        }
        allFilesDownloaded = !customItems.isEmpty() && customItems.size() == filenames.size();
        // Initialize before a bulk download can inspect this package.
        getContentState();
    }

    private boolean isNightbreakPack() {
        return getNightbreakSlug() != null && !getNightbreakSlug().isBlank();
    }

    @Override
    protected ContentState getContentState() {
        isDownloaded = allFilesDownloaded || (!isNightbreakPack() && !customItems.isEmpty());
        int enabled = 0;
        for (CustomItemsConfigFields item : customItems)
            if (item.isEnabled()) enabled++;

        isInstalled = isDownloaded && enabled > 0;
        ContentState state = super.getContentState();
        if (state == ContentState.INSTALLED && enabled < customItems.size()) return ContentState.PARTIALLY_INSTALLED;
        return state;
    }

    private void handleInstallation(Player player, boolean enable) {
        if (bulkMemberTogglesLocked()) {
            notify(player, DungeonsConfig.getContentToggleInProgressMessage());
            return;
        }
        String actionMessage = enable
                ? DungeonsConfig.getItemsInstallingMessage().replace("$count", String.valueOf(customItems.size()))
                : DungeonsConfig.getItemsUninstallingMessage().replace("$count", String.valueOf(customItems.size()));
        notify(player, actionMessage);

        notify(player, DungeonsConfig.getItemsSavingMessage().replace("$count", String.valueOf(customItems.size())));

        submitBulkMemberSaves(player, customItems, enable, DungeonsConfig.getItemsReloadingMessage());
    }

    @Override
    protected ItemStack getPartiallyInstalledItemStack() {
        return generateItemStackWithIcon(
                List.of(DungeonsConfig.getBundledContentPartialLine1(),
                        DungeonsConfig.getBundledContentPartialLine2(),
                        DungeonsConfig.getBundledContentPartialLine3()),
                Material.ORANGE_STAINED_GLASS_PANE,
                NightbreakSetupIcons.MODEL_GRAY_X);
    }

    @Override
    public void doInstall(Player player) {
        handleInstallation(player, true);
    }

    @Override
    public void doUninstall(Player player) {
        handleInstallation(player, false);
    }

    @Override
    public void doDownload(Player player) {
        // Missing files need the archive. Bundled items and disabled members can be repaired locally.
        if (isNightbreakPack() && (!allFilesDownloaded || isOutOfDate())) {
            super.doDownload(player);
            return;
        }
        handleInstallation(player, true);
    }

    @Override
    public void baseInitialization() {

    }

    @Override
    public void initializeContent() {

    }
}
