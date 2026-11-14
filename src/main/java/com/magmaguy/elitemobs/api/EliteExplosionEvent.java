package com.magmaguy.elitemobs.api;

import com.magmaguy.elitemobs.CrashFix;
import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.config.powers.PowersConfigFields;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import lombok.Getter;
import org.bukkit.Location;
import org.bukkit.block.BlockState;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.FallingBlock;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class EliteExplosionEvent extends Event implements Cancellable {

    private static final HandlerList handlers = new HandlerList();
    @Getter
    private final EliteEntity eliteEntity;
    @Getter
    private final List<BlockState> blockStates;
    @Getter
    private final PowersConfigFields powersConfigFields;
    @Getter
    private Location explosionSourceLocation;
    private boolean isCancelled = false;

    public EliteExplosionEvent(EliteEntity eliteEntity,
                               PowersConfigFields powersConfigFields,
                               Location explosionSourceLocation,
                               List<BlockState> blockStates) {
        this.eliteEntity = eliteEntity;
        this.explosionSourceLocation = explosionSourceLocation;
        this.powersConfigFields = powersConfigFields;
        this.blockStates = blockStates;
    }

    public static HandlerList getHandlerList() {
        return handlers;
    }

    public void setExplosionSourceLocation(Location explosionSourceLocation) {
        this.explosionSourceLocation = explosionSourceLocation;
    }

    @Override
    public boolean isCancelled() {
        return this.isCancelled;
    }

    @Override
    public void setCancelled(boolean b) {
        this.isCancelled = b;
    }

    @Override
    public HandlerList getHandlers() {
        return handlers;
    }

    public void visualExplosionEffect(PowersConfigFields powersConfigFields) {
        VisualExplosionEffectType visualExplosionEffectType;

        // Compared without the extension: these powers are now registered as .lua files, and their legacy .yml
        // names resolve to the same .lua entry through PowersConfig.getPower.
        String powerName = powersConfigFields == null ? null : powerBaseName(powersConfigFields.getFilename());
        if (powerName == null)
            visualExplosionEffectType = VisualExplosionEffectType.NORMAL;
        else if (powerName.equals("ender_dragon_empowered_lightning"))
            visualExplosionEffectType = VisualExplosionEffectType.ASCEND;
        else if (powerName.equals("ender_dragon_tornado")) {
            visualExplosionEffectType = VisualExplosionEffectType.HIGH_POWER;
        } else
            visualExplosionEffectType = VisualExplosionEffectType.NORMAL;

        //One removal task for the whole explosion instead of one per block: it runs on the same tick and removes the
        //blocks in the order they were spawned. It is scheduled first so blocks spawned before a failure still go.
        java.util.List<FallingBlock> fallingBlocks = new java.util.ArrayList<>(blockStates.size());
        new BukkitRunnable() {
            @Override
            public void run() {
                for (FallingBlock fallingBlock : fallingBlocks)
                    if (fallingBlock.isValid())
                        fallingBlock.remove();
            }
        }.runTaskLater(MetadataHandler.PLUGIN, 20 * 4);

        for (BlockState blockState : blockStates) {
            FallingBlock fallingBlock = blockState.getBlock().getWorld().spawnFallingBlock(blockState.getLocation().add(new Vector(0, 0.2, 0)), blockState.getBlockData());
            fallingBlock.setDropItem(false);
            fallingBlock.setHurtEntities(true);

            switch (visualExplosionEffectType) {
                case ASCEND:
                    fallingBlock.setVelocity(fallingBlock.getLocation().clone().subtract(explosionSourceLocation)
                            .toVector().normalize().setY(1).normalize().multiply(ThreadLocalRandom.current().nextDouble()));
                    fallingBlock.setGravity(false);
                    fallingBlock.setGlowing(true);
                    break;
                case HIGH_POWER:
                    fallingBlock.setVelocity(fallingBlock.getLocation().clone().subtract(explosionSourceLocation).toVector().normalize().setY(2).multiply(0.9));
                    break;
                case NORMAL:
                default:
                    fallingBlock.setVelocity(fallingBlock.getLocation().clone().subtract(explosionSourceLocation).toVector().normalize().setY(1).multiply(0.5));
            }

            fallingBlocks.add(fallingBlock);

            CrashFix.registerVisualFallingBlock(fallingBlock);
        }
    }

    private static String powerBaseName(String filename) {
        if (filename == null) return null;
        String name = filename.toLowerCase(java.util.Locale.ROOT);
        for (String extension : new String[]{".yml", ".yaml", ".lua"})
            if (name.endsWith(extension)) return name.substring(0, name.length() - extension.length());
        return name;
    }

    public enum VisualExplosionEffectType {
        NORMAL,
        HIGH_POWER,
        ASCEND
    }

    public static class EliteExplosionEvents implements Listener {
        @EventHandler(ignoreCancelled = true)
        public void onBlockDrop(EntityChangeBlockEvent event) {
            if (!event.getEntity().getType().equals(EntityType.FALLING_BLOCK)) return;
            if (!CrashFix.isVisualFallingBlock(event.getEntity())) return;
            event.setCancelled(true);
            event.getEntity().remove();
        }
    }

}
