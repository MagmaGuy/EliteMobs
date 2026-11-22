package com.magmaguy.elitemobs.advancedcombat.addon;

import com.magmaguy.elitemobs.advancedcombat.abilities.AbilityFamily;
import com.magmaguy.elitemobs.advancedcombat.abilities.FixedAbilityRegistry;
import com.magmaguy.elitemobs.advancedcombat.abilities.FixedAbilitySpec;
import com.magmaguy.elitemobs.advancedcombat.classes.AbilitySlot;
import com.magmaguy.elitemobs.advancedcombat.content.BuiltInClassContent;
import com.magmaguy.elitemobs.api.classability.ClassAbilityBindResult;
import com.magmaguy.elitemobs.api.classability.ClassAbilityCastResult;
import com.magmaguy.elitemobs.api.classability.ClassAbilityHandler;
import com.magmaguy.elitemobs.api.classability.ClassAbilitySlot;
import org.bukkit.NamespacedKey;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class CustomClassAbilitiesTest {
    private static final ClassAbilityHandler HANDLER = cast -> ClassAbilityCastResult.SUCCESS;
    private static final Predicate<String> KNOWN_FORM =
            id -> BuiltInClassContent.catalog().find(id).isPresent();

    private final CustomClassAbilities abilities = CustomClassAbilities.get();
    private Plugin first;
    private Plugin second;
    private NamespacedKey lance;

    @BeforeEach
    void openServer() {
        MockBukkit.mock();
        first = MockBukkit.createMockPlugin("FirstAddon");
        second = MockBukkit.createMockPlugin("SecondAddon");
        lance = new NamespacedKey(first, "ice_lance");
    }

    @AfterEach
    void closeServer() {
        abilities.clear();
        MockBukkit.unmock();
    }

    @Test
    void aBoundAbilityOverridesOneFormSlotAndUnbindingRestoresTheBuiltInAbility() {
        abilities.register(first, lance, " Ice Lance ", "Hurls ice.", 30D, HANDLER);
        assertNull(abilities.bound("spellcaster", AbilitySlot.SIGNATURE), "Registering alone overrides nothing");

        assertEquals(ClassAbilityBindResult.BOUND,
                abilities.bind(first, lance, "spellcaster", AbilitySlot.SIGNATURE, KNOWN_FORM));
        CustomClassAbilities.Bound bound = abilities.bound("spellcaster", AbilitySlot.SIGNATURE);
        assertNotNull(bound);
        assertEquals("Ice Lance", bound.registration().displayName());
        assertEquals(lance.toString(), bound.spec().id());
        assertEquals(AbilityFamily.CUSTOM, bound.spec().family());
        assertEquals(AbilitySlot.SIGNATURE, bound.spec().slot());
        assertEquals(30D, bound.spec().resourceCost());
        assertNull(abilities.bound("spellcaster", AbilitySlot.UTILITY));
        assertNull(abilities.bound("battlemage", AbilitySlot.SIGNATURE));

        assertFalse(abilities.unbind(second, "spellcaster", AbilitySlot.SIGNATURE),
                "Another plugin cannot remove the binding");
        assertTrue(abilities.unbind(first, "spellcaster", AbilitySlot.SIGNATURE));
        assertNull(abilities.bound("spellcaster", AbilitySlot.SIGNATURE));
        assertFalse(abilities.unbind(first, "spellcaster", AbilitySlot.SIGNATURE));
    }

    @Test
    void bindingReportsUnknownAbilitiesAndFormsWithoutChangingAnything() {
        assertEquals(ClassAbilityBindResult.UNKNOWN_ABILITY,
                abilities.bind(first, lance, "spellcaster", AbilitySlot.SIGNATURE, KNOWN_FORM));
        abilities.register(first, lance, "Ice Lance", "Hurls ice.", 30D, HANDLER);
        assertEquals(ClassAbilityBindResult.UNKNOWN_ABILITY,
                abilities.bind(second, lance, "spellcaster", AbilitySlot.SIGNATURE, KNOWN_FORM),
                "A plugin cannot bind another plugin's ability");
        assertEquals(ClassAbilityBindResult.UNKNOWN_FORM,
                abilities.bind(first, lance, "no_such_form", AbilitySlot.SIGNATURE, KNOWN_FORM));
        assertNull(abilities.bound("spellcaster", AbilitySlot.SIGNATURE));
        assertNull(abilities.bound("no_such_form", AbilitySlot.SIGNATURE));
    }

    @Test
    void aSlotAnotherPluginOverridesIsRefusedInsteadOfReplaced() {
        NamespacedKey rival = new NamespacedKey(second, "fire_lance");
        abilities.register(first, lance, "Ice Lance", "Hurls ice.", 30D, HANDLER);
        abilities.register(second, rival, "Fire Lance", "Hurls fire.", 40D, HANDLER);
        assertTrue(abilities.bind(first, lance, "spellcaster", AbilitySlot.SIGNATURE, KNOWN_FORM).bound());

        assertEquals(ClassAbilityBindResult.SLOT_OWNED_BY_ANOTHER_PLUGIN,
                abilities.bind(second, rival, "spellcaster", AbilitySlot.SIGNATURE, KNOWN_FORM));
        assertEquals(lance, abilities.bound("spellcaster", AbilitySlot.SIGNATURE).registration().key());

        assertTrue(abilities.bind(second, rival, "spellcaster", AbilitySlot.UTILITY, KNOWN_FORM).bound(),
                "A free slot of the same form is still available");
        abilities.unregisterOwner(first);
        assertTrue(abilities.bind(second, rival, "spellcaster", AbilitySlot.SIGNATURE, KNOWN_FORM).bound(),
                "The slot is free once its owner is gone");
    }

    @Test
    void unregisteringAnOwnerRemovesOnlyItsAbilitiesAndBindings() {
        NamespacedKey shard = new NamespacedKey(first, "ice_shard");
        NamespacedKey rival = new NamespacedKey(second, "fire_lance");
        abilities.register(first, lance, "Ice Lance", "Hurls ice.", 30D, HANDLER);
        abilities.register(first, shard, "Ice Shard", "Throws ice.", 20D, HANDLER);
        abilities.register(second, rival, "Fire Lance", "Hurls fire.", 40D, HANDLER);
        abilities.bind(first, lance, "spellcaster", AbilitySlot.SIGNATURE, KNOWN_FORM);
        abilities.bind(first, shard, "battlemage", AbilitySlot.UTILITY, KNOWN_FORM);
        abilities.bind(second, rival, "spellcaster", AbilitySlot.UTILITY, KNOWN_FORM);

        assertFalse(abilities.unregister(second, lance), "Another plugin cannot unregister the ability");
        assertTrue(abilities.unregister(first, shard));
        assertNull(abilities.bound("battlemage", AbilitySlot.UTILITY));
        assertNotNull(abilities.bound("spellcaster", AbilitySlot.SIGNATURE));

        abilities.unregisterOwner(first);
        assertNull(abilities.bound("spellcaster", AbilitySlot.SIGNATURE));
        assertEquals(rival, abilities.bound("spellcaster", AbilitySlot.UTILITY).registration().key());
        assertEquals(ClassAbilityBindResult.UNKNOWN_ABILITY,
                abilities.bind(first, lance, "spellcaster", AbilitySlot.SIGNATURE, KNOWN_FORM));
    }

    @Test
    void registeringAgainUnderTheSameKeyUpdatesExistingBindings() {
        abilities.register(first, lance, "Ice Lance", "Hurls ice.", 30D, HANDLER);
        abilities.bind(first, lance, "spellcaster", AbilitySlot.SIGNATURE, KNOWN_FORM);
        abilities.register(first, lance, "Greater Ice Lance", "Hurls more ice.", 55D, HANDLER);

        CustomClassAbilities.Bound bound = abilities.bound("spellcaster", AbilitySlot.SIGNATURE);
        assertEquals("Greater Ice Lance", bound.registration().displayName());
        assertEquals(55D, bound.spec().resourceCost());
    }

    @Test
    void registrationRejectsForeignKeysAndInvalidMetadata() {
        assertThrows(IllegalArgumentException.class, () -> abilities.register(
                second, lance, "Ice Lance", "Hurls ice.", 30D, HANDLER), "Key outside the owner's namespace");
        assertThrows(IllegalArgumentException.class, () -> abilities.register(
                first, lance, " ", "Hurls ice.", 30D, HANDLER));
        assertThrows(IllegalArgumentException.class, () -> abilities.register(
                first, lance, "Ice Lance", "", 30D, HANDLER));
        assertThrows(IllegalArgumentException.class, () -> abilities.register(
                first, lance, "Ice Lance", "Hurls ice.", 0D, HANDLER));
        assertThrows(IllegalArgumentException.class, () -> abilities.register(
                first, lance, "Ice Lance", "Hurls ice.", 101D, HANDLER));
        assertThrows(NullPointerException.class, () -> abilities.register(
                first, lance, "Ice Lance", "Hurls ice.", 30D, null));
        assertEquals(ClassAbilityBindResult.UNKNOWN_ABILITY,
                abilities.bind(first, lance, "spellcaster", AbilitySlot.SIGNATURE, KNOWN_FORM));
    }

    @Test
    void builtInRegistryValidationIsUntouchedByCustomBindings() {
        FixedAbilityRegistry builtIn = BuiltInClassContent.abilityRegistry();
        Set<String> idsBefore = Set.copyOf(builtIn.registeredIds());
        FixedAbilitySpec signatureBefore = builtIn.require("spellcaster.signature");

        abilities.register(first, lance, "Ice Lance", "Hurls ice.", 30D, HANDLER);
        assertTrue(abilities.bind(first, lance, "spellcaster", AbilitySlot.SIGNATURE, KNOWN_FORM).bound());

        assertEquals(idsBefore, builtIn.registeredIds());
        assertSame(signatureBefore, builtIn.require("spellcaster.signature"));
        assertThrows(IllegalArgumentException.class, () -> builtIn.require(lance.toString()));
        assertTrue(builtIn.registeredIds().stream()
                .noneMatch(id -> builtIn.require(id).family() == AbilityFamily.CUSTOM));

        // The exact-coverage and semantics validation still accepts the built-in set as it is...
        Map<String, FixedAbilitySpec> specs = new LinkedHashMap<>();
        for (String id : builtIn.registeredIds()) specs.put(id, builtIn.require(id));
        assertDoesNotThrow(() -> FixedAbilityRegistry.create(BuiltInClassContent.catalog(), specs));
        // ...and still refuses a custom ability as built-in content.
        FixedAbilitySpec custom = abilities.bound("spellcaster", AbilitySlot.SIGNATURE).spec();
        specs.put(custom.id(), custom);
        assertThrows(IllegalStateException.class,
                () -> FixedAbilityRegistry.create(BuiltInClassContent.catalog(), specs));
    }

    @Test
    void theServiceUnregistersAnOwnerWhenItsPluginDisablesAndForgetsEverythingOnShutdown() {
        EliteClassAbilityServiceImpl service = new EliteClassAbilityServiceImpl();
        NamespacedKey rival = new NamespacedKey(second, "fire_lance");
        service.registerAbility(first, lance, "Ice Lance", "Hurls ice.", 30D, HANDLER);
        service.registerAbility(second, rival, "Fire Lance", "Hurls fire.", 40D, HANDLER);
        assertEquals(ClassAbilityBindResult.BOUND,
                service.bind(first, lance, "spellcaster", ClassAbilitySlot.SIGNATURE));
        assertEquals(ClassAbilityBindResult.UNKNOWN_FORM,
                service.bind(first, lance, "no_such_form", ClassAbilitySlot.SIGNATURE));
        assertEquals(ClassAbilityBindResult.SLOT_OWNED_BY_ANOTHER_PLUGIN,
                service.bind(second, rival, "spellcaster", ClassAbilitySlot.SIGNATURE));
        assertTrue(service.bind(second, rival, "spellcaster", ClassAbilitySlot.MOBILITY).bound());
        assertEquals(Optional.of(lance), service.boundAbility("spellcaster", ClassAbilitySlot.SIGNATURE));
        assertTrue(service.formIds().contains("spellcaster"));

        service.onPluginDisable(new PluginDisableEvent(first));
        assertEquals(Optional.empty(), service.boundAbility("spellcaster", ClassAbilitySlot.SIGNATURE));
        assertEquals(Optional.of(rival), service.boundAbility("spellcaster", ClassAbilitySlot.MOBILITY));

        service.shutdown();
        assertNull(abilities.bound("spellcaster", AbilitySlot.MOBILITY));
        assertThrows(IllegalStateException.class, () -> service.registerAbility(
                first, lance, "Ice Lance", "Hurls ice.", 30D, HANDLER));
    }
}
