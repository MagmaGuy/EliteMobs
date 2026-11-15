package com.magmaguy.elitemobs.powerstances;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.api.internal.RemovalReason;
import com.magmaguy.elitemobs.entitytracker.EntityTracker;
import org.bukkit.entity.Item;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.List;

public class VisualItemRemover {

    private VisualItemRemover() {
    }

    /** Removes the items on the next tick, in one task for the whole tracker instead of one per item. */
    public static void removeItems(Object[][] multiDimensionalTrailTracker) {
        List<Item> items = new ArrayList<>();
        for (Object[] objects : multiDimensionalTrailTracker)
            for (Object object : objects)
                if (object instanceof Item item) items.add(item);
        if (items.isEmpty()) return;
        new BukkitRunnable() {
            @Override
            public void run() {
                for (Item item : items) {
                    item.remove();
                    EntityTracker.unregister(item, RemovalReason.EFFECT_TIMEOUT);
                }
            }
        }.runTask(MetadataHandler.PLUGIN);
    }

    /** Main-thread rollback path used before a prepared elite has been published. */
    public static void removeItemsNow(Object[][] multiDimensionalTrailTracker) {
        for (Object[] objects : multiDimensionalTrailTracker)
            for (Object object : objects) {
                if (!(object instanceof Item item)) continue;
                item.remove();
                EntityTracker.unregister(item, RemovalReason.EFFECT_TIMEOUT);
            }
    }

}
