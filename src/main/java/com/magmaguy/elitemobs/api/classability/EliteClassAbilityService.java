package com.magmaguy.elitemobs.api.classability;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Optional;

/**
 * Registers addon abilities for the [Beta] Advanced Combat System and binds them to an existing
 * class form's ability slot. <b>Beta: see the package documentation.</b>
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

    /**
     * Casts the ability in {@code slot} of the player's active class form, as if the player had used that slot's
     * control: for example a menu or form button for players whose client cannot use the built-in controls.
     *
     * <p>The cast takes the same path as the built-in inputs, so everything a player's own cast goes through
     * applies: class eligibility, the rules of the world and content the player is in, flight transit, the resource
     * check and spend, a {@linkplain #bind bound} addon ability in place of the built-in one, the ability's events
     * and targeting, the skill tutorial and the player's chat and action-bar feedback, including the reason a cast
     * failed. Nothing is cast for a player who is offline or dead. Any plugin may call it; there is no permission
     * check, so check your own permission before calling on a player's behalf.</p>
     *
     * <p>Call it on the server thread. The ability runs before this method returns; an ability with effects that
     * continue afterwards (a projectile, a channel) has already been paid for when this returns {@link
     * ClassAbilityUseResult#CAST}.</p>
     *
     * <pre>{@code
     * ClassAbilityUseResult result = abilities.castAbility(player, ClassAbilitySlot.SIGNATURE);
     * if (result == ClassAbilityUseResult.NO_CLASS) openClassPicker(player);
     * }</pre>
     *
     * @return {@link ClassAbilityUseResult#CAST} when the ability fired and its cost was spent, otherwise why not;
     * a refused cast costs nothing
     * @throws IllegalStateException off the server thread, or once EliteMobs has shut the service down
     * @throws NullPointerException  for a null player or slot
     */
    ClassAbilityUseResult castAbility(Player player, ClassAbilitySlot slot);
}
