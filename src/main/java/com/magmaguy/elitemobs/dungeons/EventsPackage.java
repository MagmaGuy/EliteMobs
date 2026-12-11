package com.magmaguy.elitemobs.dungeons;

import com.magmaguy.elitemobs.config.DungeonsConfig;
import com.magmaguy.elitemobs.config.contentpackages.ContentPackagesConfigFields;
import com.magmaguy.elitemobs.config.customevents.CustomEventsConfig;
import com.magmaguy.elitemobs.config.customevents.CustomEventsConfigFields;
import com.magmaguy.magmacore.menus.NightbreakSetupIcons;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public class EventsPackage extends EMPackage {
    private final List<CustomEventsConfigFields> customEvents = new ArrayList<>();
    private final boolean allFilesDownloaded;

    public EventsPackage(ContentPackagesConfigFields contentPackagesConfigFields) {
        super(contentPackagesConfigFields);
        List<String> filenames = contentPackagesConfigFields.getCustomEventFilenames();
        for (String filename : filenames) {
            CustomEventsConfigFields event = CustomEventsConfig.getCustomEvent(filename);
            if (event != null) customEvents.add(event);
        }
        allFilesDownloaded = !customEvents.isEmpty() && customEvents.size() == filenames.size();
        // Sets isInstalled and isDownloaded now, so a bulk download run before the setup menu opens skips an installed package.
        getContentState();
    }

    @Override
    protected ContentState getContentState() {
        isDownloaded = allFilesDownloaded;
        if (!allFilesDownloaded) {
            isInstalled = false;
            return ContentState.NOT_DOWNLOADED;
        }

        int enabled = 0;
        for (CustomEventsConfigFields event : customEvents)
            if (event.isEnabled()) enabled++;

        isInstalled = enabled > 0;
        if (!isInstalled) return ContentState.NOT_INSTALLED;
        return enabled == customEvents.size() ? ContentState.INSTALLED : ContentState.PARTIALLY_INSTALLED;
    }

    private void handleInstallation(Player player, boolean enable) {
        if (bulkMemberTogglesLocked()) {
            notify(player, DungeonsConfig.getContentToggleInProgressMessage());
            return;
        }
        String actionMessage = enable
                ? DungeonsConfig.getEventsInstallingMessage().replace("$count", String.valueOf(customEvents.size()))
                : DungeonsConfig.getEventsUninstallingMessage().replace("$count", String.valueOf(customEvents.size()));
        notify(player, actionMessage);

        notify(player, DungeonsConfig.getEventsSavingMessage().replace("$count", String.valueOf(customEvents.size())));

        submitBulkMemberSaves(player, customEvents, enable, DungeonsConfig.getEventsReloadingMessage());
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

    /**
     * Events packages are Nightbreak downloads (the Goblins and Christmas Events
     * packs ship none of their files in the jar). When any event file is missing,
     * download the package. When every file is present, a click that lands here
     * comes from a partially installed package, so finish enabling its members
     * (see {@link ItemsPackage#doDownload} for that repair).
     */
    @Override
    public void doDownload(Player player) {
        if (!allFilesDownloaded) {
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
