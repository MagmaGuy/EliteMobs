package com.magmaguy.elitemobs.powers.specialpowers;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.config.DefaultConfig;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.mobconstructor.custombosses.CustomBossEntity;
import com.magmaguy.elitemobs.thirdparty.custommodels.CustomModel;
import com.magmaguy.magmacore.util.ChatColorConverter;
import org.bukkit.entity.Entity;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class NameTagMessageSupport {
    private NameTagMessageSupport() {
    }

    public static void nameTagProcessor(EliteEntity eliteEntity, Entity entity, List<String> list) {
        if (entity == null || !eliteEntity.isValid() || list == null || list.isEmpty()) {
            return;
        }
        String tempName = ChatColorConverter.convert(list.get(ThreadLocalRandom.current().nextInt(list.size())));
        entity.setCustomName(tempName);
        // The model hides the mob it stands in for, name included.
        CustomModel customModel = eliteEntity instanceof CustomBossEntity customBossEntity ? customBossEntity.getCustomModel() : null;
        if (customModel != null) customModel.setName(tempName, true);
        new BukkitRunnable() {
            @Override
            public void run() {
                if (!entity.isValid()) {
                    return;
                }
                entity.setCustomName(eliteEntity.getName());
                if (customModel == null || ((CustomBossEntity) eliteEntity).getCustomModel() != customModel) return;
                customModel.setName(eliteEntity.getName(), true);
                eliteEntity.setNameVisible(eliteEntity.isInCombat() || DefaultConfig.isAlwaysShowNametags());
            }
        }.runTaskLater(MetadataHandler.PLUGIN, 4 * 20L);
    }
}
