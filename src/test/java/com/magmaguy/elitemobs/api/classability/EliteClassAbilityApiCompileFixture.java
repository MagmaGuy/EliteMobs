package com.magmaguy.elitemobs.api.classability;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.Plugin;

/** Compile-only consumer fixture: the example from the service documentation, using only API types. */
final class EliteClassAbilityApiCompileFixture {
    private EliteClassAbilityApiCompileFixture() {
    }

    static boolean useApi(EliteClassAbilityService abilities, Plugin plugin) {
        NamespacedKey key = new NamespacedKey(plugin, "ice_lance");
        abilities.registerAbility(plugin, key, "Ice Lance",
                "Hurls a shard of ice at the elite you aim at.", 30D, cast -> {
                    LivingEntity target = cast.aimedEnemy(24D).orElse(null);
                    if (target == null) return ClassAbilityCastResult.NO_VALID_TARGET;
                    cast.damage(target, 1.5D);
                    return ClassAbilityCastResult.SUCCESS;
                });
        boolean bound = abilities.bind(plugin, key, "spellcaster", ClassAbilitySlot.SIGNATURE).bound();
        abilities.unbind(plugin, "spellcaster", ClassAbilitySlot.SIGNATURE);
        abilities.unregisterAbility(plugin, key);
        abilities.unregisterOwner(plugin);
        return bound;
    }
}
