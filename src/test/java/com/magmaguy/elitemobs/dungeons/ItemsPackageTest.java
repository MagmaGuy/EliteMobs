package com.magmaguy.elitemobs.dungeons;

import com.magmaguy.elitemobs.config.contentpackages.premade.ChristmasArenaFreePack;
import com.magmaguy.elitemobs.config.contentpackages.premade.ChristmasArenaPremiumPack;
import com.magmaguy.elitemobs.config.contentpackages.premade.DefaultCustomItemsPackage;
import com.magmaguy.elitemobs.config.customitems.CustomItemsConfig;
import com.magmaguy.elitemobs.config.customitems.CustomItemsConfigFields;
import com.magmaguy.magmacore.menus.ContentPackage.ContentState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

class ItemsPackageTest {
    private final HashMap<String, CustomItemsConfigFields> originalItems = new HashMap<>(CustomItemsConfig.getCustomItems());
    private final HashMap<String, EMPackage> originalPackages = new HashMap<>(EMPackage.getEmPackages());

    @AfterEach
    void restore() {
        CustomItemsConfig.getCustomItems().clear();
        CustomItemsConfig.getCustomItems().putAll(originalItems);
        EMPackage.getEmPackages().clear();
        EMPackage.getEmPackages().putAll(originalPackages);
    }

    @Test
    void aMissingArenaItemRequiresTheArchiveEvenWhenOtherItemsAreEnabled() {
        for (var config : java.util.List.of(new ChristmasArenaFreePack(), new ChristmasArenaPremiumPack())) {
            var files = config.getCustomItemFilenames();
            var items = CustomItemsConfig.getCustomItems();
            items.clear();
            items.put(files.getFirst(), new CustomItemsConfigFields(files.getFirst(), true));
            var incomplete = new ItemsPackage(config);
            assertEquals(ContentState.NOT_DOWNLOADED, incomplete.getContentState());
            assertFalse(incomplete.isInstalled());
            assertFalse(incomplete.isDownloaded());

            for (String file : files) items.put(file, new CustomItemsConfigFields(file, true));
            var complete = new ItemsPackage(config);
            assertEquals(ContentState.INSTALLED, complete.getContentState());
            items.get(files.getFirst()).setEnabled(false);
            assertEquals(ContentState.PARTIALLY_INSTALLED, complete.getContentState());
            complete.setOutOfDate(true);
            assertEquals(ContentState.OUT_OF_DATE_UPDATABLE, complete.getContentState());
            items.values().forEach(item -> item.setEnabled(false));
            assertEquals(ContentState.NOT_INSTALLED, complete.getContentState());
            assertFalse(complete.isInstalled());
        }
    }

    @Test
    void bundledItemsRemainLocallyManageableWhenSomeDefaultsAreMissing() {
        var config = new DefaultCustomItemsPackage();
        var filename = config.getCustomItemFilenames().getFirst();
        CustomItemsConfig.getCustomItems().clear();
        CustomItemsConfig.getCustomItems().put(filename, new CustomItemsConfigFields(filename, true));
        var bundled = new ItemsPackage(config);
        assertEquals(ContentState.INSTALLED, bundled.getContentState());
        CustomItemsConfig.getCustomItems().get(filename).setEnabled(false);
        assertEquals(ContentState.NOT_INSTALLED, bundled.getContentState());
    }
}
