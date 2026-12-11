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
    private boolean allFilesDownloaded = true;


    public EventsPackage(ContentPackagesConfigFields contentPackagesConfigFields) {
        super(contentPackagesConfigFields);
        for (String customEventName : contentPackagesConfigFields.getCustomEventFilenames()) {
            if (CustomEventsConfig.getCustomEvent(customEventName) != null)
                customEvents.add(CustomEventsConfig.getCustomEvent(customEventName));
            else {
//                Logger.warn("Could not find file " + customEventName); todo: might want to reenable this with an alternative for finding out if something was installed
                allFilesDownloaded = false;
            }
        }
        // Sets isInstalled and isDownloaded now, so a bulk download run before the setup menu opens skips an installed package.
        getContentState();
    }

    @Override
    protected ContentState getContentState() {
        boolean allInstalled = true;
        boolean someInstalled = false;

        if (customEvents.isEmpty()) return ContentState.NOT_DOWNLOADED;

        for (CustomEventsConfigFields customEventsConfigFields : customEvents) {
            if (!customEventsConfigFields.isEnabled()) allInstalled = false;
            if (customEventsConfigFields.isEnabled()) someInstalled = true;
        }

        if (allInstalled) {
            isInstalled = true;
            isDownloaded = true;
            return ContentState.INSTALLED;
        }
        if (someInstalled) {
            isInstalled = true;
            isDownloaded = true;
            return ContentState.PARTIALLY_INSTALLED;
        }
        if (allFilesDownloaded) {
            isDownloaded = true;
            return ContentState.NOT_INSTALLED;
        }
        return ContentState.NOT_DOWNLOADED;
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

    /**
     * Bundled content: partial means members were disabled, not that files are
     * missing. See {@link ItemsPackage#getPartiallyInstalledItemStack}.
     */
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
