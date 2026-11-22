package com.magmaguy.elitemobs.advancedcombat.addon;

import com.magmaguy.elitemobs.advancedcombat.abilities.AbilityExecutionTraits;
import com.magmaguy.elitemobs.advancedcombat.abilities.AbilityFamily;
import com.magmaguy.elitemobs.advancedcombat.abilities.AbilityTarget;
import com.magmaguy.elitemobs.advancedcombat.abilities.AbilityTuning;
import com.magmaguy.elitemobs.advancedcombat.abilities.FixedAbilitySpec;
import com.magmaguy.elitemobs.advancedcombat.classes.AbilitySlot;
import com.magmaguy.elitemobs.api.classability.ClassAbilityBindResult;
import com.magmaguy.elitemobs.api.classability.ClassAbilityHandler;
import org.bukkit.NamespacedKey;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Runtime-only addon abilities and the form slots they override.
 *
 * <p>This sits on top of the fixed built-in registry and never changes it: a slot with a binding
 * resolves here first, and every other slot keeps its validated built-in ability. Nothing here is
 * persisted. Lookups are safe from any thread; mutations run on the server thread.</p>
 */
public final class CustomClassAbilities {
    private static final CustomClassAbilities INSTANCE = new CustomClassAbilities();

    private final Map<NamespacedKey, Registration> registrations = new ConcurrentHashMap<>();
    private final Map<SlotKey, Bound> bindings = new ConcurrentHashMap<>();
    private final Set<Session> sessions = new LinkedHashSet<>();

    private CustomClassAbilities() {
    }

    public static CustomClassAbilities get() {
        return INSTANCE;
    }

    /** One registered ability. Its identity ties running casts to the handler that started them. */
    public record Registration(
            Plugin owner,
            NamespacedKey key,
            String displayName,
            String description,
            double resourceCost,
            ClassAbilityHandler handler) {
    }

    /** A registered ability in one form slot, with the spec the built-in cast flow reads. */
    public record Bound(String formId, AbilitySlot slot, Registration registration, FixedAbilitySpec spec) {
    }

    /** The pending work of one cast. */
    public interface Session {
        UUID casterId();

        Registration registration();

        /** False once the cast has no pending work left; such a session is dropped. */
        boolean pending();

        void cancel();
    }

    private record SlotKey(String formId, AbilitySlot slot) {
    }

    public void register(
            Plugin owner,
            NamespacedKey key,
            String displayName,
            String description,
            double resourceCost,
            ClassAbilityHandler handler) {
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(handler, "handler");
        String name = requireText(displayName, "displayName");
        String text = requireText(description, "description");
        if (!Double.isFinite(resourceCost) || resourceCost <= 0D || resourceCost > 100D)
            throw new IllegalArgumentException("resourceCost must be above 0 and at most 100");
        String ownerNamespace = new NamespacedKey(owner, "ownership_probe").getNamespace();
        if (!ownerNamespace.equals(key.getNamespace()))
            throw new IllegalArgumentException("Class ability key " + key
                    + " is outside plugin namespace " + ownerNamespace);
        Registration previous = registrations.get(key);
        if (previous != null && previous.owner() != owner)
            throw new IllegalArgumentException("Class ability " + key + " is already registered by another plugin");

        Registration registration = new Registration(owner, key, name, text, resourceCost, handler);
        registrations.put(key, registration);
        if (previous == null) return;
        bindings.replaceAll((slot, bound) -> bound.registration() == previous
                ? bound(slot.formId(), slot.slot(), registration) : bound);
        cancelSessions(session -> session.registration() == previous);
    }

    public ClassAbilityBindResult bind(
            Plugin owner,
            NamespacedKey key,
            String formId,
            AbilitySlot slot,
            Predicate<String> knownForm) {
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(formId, "formId");
        Objects.requireNonNull(slot, "slot");
        Registration registration = registrations.get(key);
        if (registration == null || registration.owner() != owner) return ClassAbilityBindResult.UNKNOWN_ABILITY;
        if (!knownForm.test(formId)) return ClassAbilityBindResult.UNKNOWN_FORM;
        SlotKey slotKey = new SlotKey(formId, slot);
        Bound current = bindings.get(slotKey);
        if (current != null && current.registration().owner() != owner)
            return ClassAbilityBindResult.SLOT_OWNED_BY_ANOTHER_PLUGIN;
        bindings.put(slotKey, bound(formId, slot, registration));
        return ClassAbilityBindResult.BOUND;
    }

    public boolean unbind(Plugin owner, String formId, AbilitySlot slot) {
        Objects.requireNonNull(owner, "owner");
        SlotKey slotKey = new SlotKey(Objects.requireNonNull(formId, "formId"), Objects.requireNonNull(slot, "slot"));
        Bound current = bindings.get(slotKey);
        if (current == null || current.registration().owner() != owner) return false;
        bindings.remove(slotKey);
        return true;
    }

    public boolean unregister(Plugin owner, NamespacedKey key) {
        Objects.requireNonNull(owner, "owner");
        Registration registration = registrations.get(Objects.requireNonNull(key, "key"));
        if (registration == null || registration.owner() != owner) return false;
        remove(registration);
        return true;
    }

    public void unregisterOwner(Plugin owner) {
        Objects.requireNonNull(owner, "owner");
        for (Registration registration : new ArrayList<>(registrations.values()))
            if (registration.owner() == owner) remove(registration);
    }

    private void remove(Registration registration) {
        registrations.remove(registration.key(), registration);
        bindings.values().removeIf(bound -> bound.registration() == registration);
        cancelSessions(session -> session.registration() == registration);
    }

    /** The override for a form slot, or null when the slot casts its built-in ability. */
    public Bound bound(String formId, AbilitySlot slot) {
        // Checked first because the HUD asks for every slot of every player on each refresh.
        if (bindings.isEmpty()) return null;
        return bindings.get(new SlotKey(formId, slot));
    }

    /** Whether this exact registration is still the one registered under its key. */
    public boolean isCurrent(Registration registration) {
        return registrations.get(registration.key()) == registration;
    }

    public void track(Session session) {
        sessions.removeIf(tracked -> tracked != session && !tracked.pending());
        sessions.add(session);
    }

    public void untrack(Session session) {
        sessions.remove(session);
    }

    public void cancelCaster(UUID casterId) {
        if (sessions.isEmpty()) return;
        cancelSessions(session -> session.casterId().equals(casterId));
    }

    public void cancelAllCasts() {
        cancelSessions(session -> true);
    }

    /** Drops every registration and binding and cancels every pending cast. */
    public void clear() {
        registrations.clear();
        bindings.clear();
        cancelAllCasts();
    }

    private void cancelSessions(Predicate<Session> selected) {
        for (Session session : new ArrayList<>(sessions))
            if (selected.test(session)) session.cancel();
        sessions.removeIf(selected);
    }

    private static Bound bound(String formId, AbilitySlot slot, Registration registration) {
        return new Bound(formId, slot, registration, new FixedAbilitySpec(
                registration.key().toString(),
                slot,
                AbilityFamily.CUSTOM,
                AbilityTarget.SELF,
                Set.of(),
                AbilityTuning.combat(0D, 0D, 0D, 0),
                AbilityExecutionTraits.STANDARD,
                registration.resourceCost()));
    }

    private static String requireText(String value, String field) {
        Objects.requireNonNull(value, field);
        String stripped = value.strip();
        if (stripped.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return stripped;
    }
}
