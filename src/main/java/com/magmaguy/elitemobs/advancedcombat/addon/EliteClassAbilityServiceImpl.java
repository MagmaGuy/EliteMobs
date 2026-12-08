package com.magmaguy.elitemobs.advancedcombat.addon;

import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.advancedcombat.AdvancedCombatModule;
import com.magmaguy.elitemobs.advancedcombat.classes.AbilitySlot;
import com.magmaguy.elitemobs.advancedcombat.classes.ClassFormDefinition;
import com.magmaguy.elitemobs.advancedcombat.content.BuiltInClassContent;
import com.magmaguy.elitemobs.api.classability.ClassAbilityBindResult;
import com.magmaguy.elitemobs.api.classability.ClassAbilityHandler;
import com.magmaguy.elitemobs.api.classability.ClassAbilitySlot;
import com.magmaguy.elitemobs.api.classability.ClassAbilityUseResult;
import com.magmaguy.elitemobs.api.classability.EliteClassAbilityService;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** EliteMobs implementation behind the addon class ability interface. */
final class EliteClassAbilityServiceImpl implements EliteClassAbilityService, Listener {
    private final CustomClassAbilities abilities = CustomClassAbilities.get();
    // Players whose API cast is running, so a handler that calls castAbility again cannot nest a second cast.
    private final Set<UUID> casting = new HashSet<>();
    private boolean closed;

    @Override
    public void registerAbility(
            Plugin owner,
            NamespacedKey key,
            String displayName,
            String description,
            double resourceCost,
            ClassAbilityHandler handler) {
        requireUsable();
        requireEnabledOwner(owner);
        abilities.register(owner, key, displayName, description, resourceCost, handler);
    }

    @Override
    public ClassAbilityBindResult bind(Plugin owner, NamespacedKey key, String formId, ClassAbilitySlot slot) {
        requireUsable();
        requireEnabledOwner(owner);
        return abilities.bind(owner, key, formId, internal(slot),
                id -> BuiltInClassContent.catalog().find(id).isPresent());
    }

    @Override
    public boolean unbind(Plugin owner, String formId, ClassAbilitySlot slot) {
        requireUsable();
        return abilities.unbind(owner, formId, internal(slot));
    }

    @Override
    public boolean unregisterAbility(Plugin owner, NamespacedKey key) {
        requireUsable();
        return abilities.unregister(owner, key);
    }

    @Override
    public void unregisterOwner(Plugin owner) {
        requireUsable();
        abilities.unregisterOwner(owner);
    }

    @Override
    public Optional<NamespacedKey> boundAbility(String formId, ClassAbilitySlot slot) {
        requireUsable();
        Objects.requireNonNull(formId, "formId");
        return Optional.ofNullable(abilities.bound(formId, internal(slot)))
                .map(bound -> bound.registration().key());
    }

    @Override
    public List<String> formIds() {
        return BuiltInClassContent.catalog().forms().stream().map(ClassFormDefinition::id).toList();
    }

    @Override
    public ClassAbilityUseResult castAbility(Player player, ClassAbilitySlot slot) {
        requireUsable();
        Objects.requireNonNull(player, "player");
        AbilitySlot abilitySlot = internal(slot);
        if (!AdvancedCombatModule.isInitialized()) return ClassAbilityUseResult.ADVANCED_COMBAT_DISABLED;
        if (!player.isOnline() || player.isDead()) return ClassAbilityUseResult.PLAYER_UNAVAILABLE;
        if (!casting.add(player.getUniqueId())) return ClassAbilityUseResult.UNAVAILABLE;
        try {
            return AdvancedCombatModule.get().castAbility(player, abilitySlot);
        } finally {
            casting.remove(player.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPluginDisable(PluginDisableEvent event) {
        if (closed || event.getPlugin() == MetadataHandler.PLUGIN) return;
        abilities.unregisterOwner(event.getPlugin());
    }

    void shutdown() {
        if (closed) return;
        closed = true;
        abilities.clear();
    }

    private static AbilitySlot internal(ClassAbilitySlot slot) {
        return switch (Objects.requireNonNull(slot, "slot")) {
            case MOBILITY -> AbilitySlot.MOBILITY;
            case SIGNATURE -> AbilitySlot.SIGNATURE;
            case UTILITY -> AbilitySlot.UTILITY;
        };
    }

    private void requireUsable() {
        if (closed) throw new IllegalStateException("EliteMobs class ability service is shut down");
        if (!Bukkit.isPrimaryThread())
            throw new IllegalStateException("EliteMobs class ability operations must run on the server thread");
    }

    private static void requireEnabledOwner(Plugin owner) {
        Objects.requireNonNull(owner, "owner");
        if (!owner.isEnabled()) throw new IllegalStateException("Class ability owner plugin is not enabled");
    }
}
