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
            return super.getContentState();
        }

        int enabled = 0;
        for (CustomEventsConfigFields event : customEvents)
            if (event.isEnabled()) enabled++;

        isInstalled = enabled > 0;
        ContentState state = super.getContentState();
        if (state == ContentState.INSTALLED && enabled < customEvents.size()) return ContentState.PARTIALLY_INSTALLED;
        return state;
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

    @Override
    public void doDownload(Player player) {
        if (!allFilesDownloaded || isOutOfDate()) {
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
