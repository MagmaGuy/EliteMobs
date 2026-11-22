package com.magmaguy.elitemobs.api.classability;

import org.bukkit.NamespacedKey;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Optional;

/**
 * Registers addon abilities for the [Alpha] Advanced Combat System and binds them to an existing
 * class form's ability slot. <b>Alpha: see the package documentation.</b>
 *
 * <p>Obtain the service from Bukkit's services manager after
 * {@link com.magmaguy.elitemobs.api.EliteMobsInitializedEvent}. Every call must run on the server
 * thread. Registrations and bindings live in memory only: EliteMobs drops them when it shuts down
 * or reloads, so register again on each {@code EliteMobsInitializedEvent}, and drops an owner's
 * registrations by itself when that plugin disables. Nothing is written to player data. A player
 * whose form has no binding simply has the form's built-in ability.</p>
 *
 * <p>A bound slot keeps the player's normal input, class eligibility and resource handling: the
 * handler is only called when the player may cast and can afford the cost, and the cost is spent
 * only when the handler returns {@link ClassAbilityCastResult#SUCCESS}. Passive cost reductions
 * apply to it. Class abilities have no cooldowns; the resource cost is their pacing.</p>
 *
 * <p>While bound, the ability's name and description replace the built-in ones in the class menus,
 * {@code /em class} details, the control hints and the cast messages, and the HUD shows its cost.
 * The HUD keeps the slot's own icon. EliteMobs plays no sounds or particles for a custom ability.</p>
 *
 * <p>Example: an ability that damages the aimed elite, bound to the Spellcaster signature slot.</p>
 * <pre>{@code
 * @EventHandler
 * public void onEliteMobsReady(EliteMobsInitializedEvent event) {
 *     EliteClassAbilityService abilities =
 *             Bukkit.getServicesManager().load(EliteClassAbilityService.class);
 *     if (abilities == null) return;
 *     NamespacedKey key = new NamespacedKey(plugin, "ice_lance");
 *     abilities.registerAbility(plugin, key, "Ice Lance",
 *             "Hurls a shard of ice at the elite you aim at.", 30D, cast -> {
 *                 LivingEntity target = cast.aimedEnemy(24D).orElse(null);
 *                 if (target == null) return ClassAbilityCastResult.NO_VALID_TARGET;
 *                 cast.damage(target, 1.5D);
 *                 return ClassAbilityCastResult.SUCCESS;
 *             });
 *     if (!abilities.bind(plugin, key, "spellcaster", ClassAbilitySlot.SIGNATURE).bound())
 *         plugin.getLogger().warning("Ice Lance could not take the Spellcaster signature slot.");
 * }
 * }</pre>
 */
public interface EliteClassAbilityService {

    /**
     * Registers an ability, or replaces the owner's ability already registered under {@code key}:
     * existing bindings then cast the new handler and the old handler's scheduled tasks are cancelled.
     *
     * @param key          must be in the owner's namespace
     * @param displayName  shown to players; must not be blank
     * @param description  one sentence shown in class menus; must not be blank
     * @param resourceCost class resource spent per successful cast, above 0 and at most 100
     * @throws IllegalArgumentException for an invalid argument or a key registered by another plugin
     */
    void registerAbility(
            Plugin owner,
            NamespacedKey key,
            String displayName,
            String description,
            double resourceCost,
            ClassAbilityHandler handler);

    /**
     * Makes {@code slot} of the class form {@code formId} cast the owner's ability instead of the
     * form's built-in one, for every player whose active form it is. Binding {@link
     * ClassAbilitySlot#MOBILITY} affects that form only, not the forms that share its root's mobility.
     * A slot overridden by another plugin is never replaced.
     */
    ClassAbilityBindResult bind(Plugin owner, NamespacedKey key, String formId, ClassAbilitySlot slot);

    /**
     * Removes the owner's binding from the slot, which casts the form's built-in ability again.
     * Tasks of casts already made keep running.
     *
     * @return false when the owner has no binding there
     */
    boolean unbind(Plugin owner, String formId, ClassAbilitySlot slot);

    /**
     * Removes one ability with its bindings and cancels the tasks its casts scheduled.
     *
     * @return false when the owner has no ability under that key
     */
    boolean unregisterAbility(Plugin owner, NamespacedKey key);

    /** Removes all of the owner's abilities and bindings and cancels the tasks their casts scheduled. */
    void unregisterOwner(Plugin owner);

    /** The ability currently overriding the slot, if any. */
    Optional<NamespacedKey> boundAbility(String formId, ClassAbilitySlot slot);

    /** Ids of every class form a binding can name, such as {@code spellcaster}. */
    List<String> formIds();
}
