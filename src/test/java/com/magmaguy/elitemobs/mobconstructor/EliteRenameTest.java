package com.magmaguy.elitemobs.mobconstructor;

import com.magmaguy.magmacore.util.ChatColorConverter;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Pins {@link EliteEntity#rename}: the name the health boss bar reads and the nametag both change. */
class EliteRenameTest {

    @Test
    void renameChangesTheEliteNameAndItsNametagWithLevelPlaceholders() {
        AtomicReference<String> nametag = new AtomicReference<>();
        TestElite elite = new TestElite(body(nametag), 42);

        String shown = elite.rename("$bossLevel &bFrost Tyrant");

        String expected = ChatColorConverter.convert("&4『&c42&4』&f &bFrost Tyrant");
        assertEquals(expected, shown);
        assertEquals(expected, elite.getName());
        assertEquals(expected, nametag.get());
    }

    @Test
    void dynamicLevelChangesReformatTheScriptedName() {
        AtomicReference<String> nametag = new AtomicReference<>();
        TestElite elite = new TestElite(body(nametag), 10);
        elite.rename("$bossLevel Frost Tyrant");
        elite.level = 12;
        elite.refreshScriptedName();
        assertEquals(ChatColorConverter.convert("&4『&c12&4』&f Frost Tyrant"), nametag.get());
        assertEquals(nametag.get(), elite.getName());
    }

    @Test
    void renameWithoutABodyStillChangesTheName() {
        TestElite elite = new TestElite(null, 5);
        elite.rename("Krampus");
        assertEquals("Krampus", elite.getName());
    }

    private static LivingEntity body(AtomicReference<String> nametag) {
        return (LivingEntity) Proxy.newProxyInstance(LivingEntity.class.getClassLoader(), new Class<?>[]{LivingEntity.class},
                (instance, method, arguments) -> switch (method.getName()) {
                    case "setCustomName" -> {
                        nametag.set((String) arguments[0]);
                        yield null;
                    }
                    case "hashCode" -> System.identityHashCode(instance);
                    case "equals" -> instance == arguments[0];
                    default -> method.getReturnType() == boolean.class ? false : null;
                });
    }

    private static final class TestElite extends EliteEntity {
        private TestElite(LivingEntity body, int level) {
            this.livingEntity = body;
            this.level = level;
        }
    }
}
