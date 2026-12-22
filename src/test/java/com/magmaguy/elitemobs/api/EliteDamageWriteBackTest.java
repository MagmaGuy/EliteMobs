package com.magmaguy.elitemobs.api;

import com.google.common.base.Function;
import com.magmaguy.elitemobs.MetadataHandler;
import com.magmaguy.elitemobs.advancedcombat.CombatTestEntities;
import com.magmaguy.elitemobs.advancedcombat.minions.ClassMinionManager;
import com.magmaguy.elitemobs.api.internal.RemovalReason;
import com.magmaguy.elitemobs.dungeons.EliteMobsWorld;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.elitemobs.mobconstructor.mobdata.aggressivemobs.EliteMobProperties;
import org.bukkit.Bukkit;
import org.bukkit.damage.DamageSource;
import org.bukkit.entity.Entity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockito.MockedStatic;

import java.util.EnumMap;
import java.util.Map;

import static org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import static org.bukkit.event.entity.EntityDamageEvent.DamageModifier;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

/** What a power or plugin sets on EliteMobDamagedEvent is what the elite takes. */
@SuppressWarnings({"deprecation", "removal"})
class EliteDamageWriteBackTest {
    /** Vanilla armor that takes off a fifth of the hit. */
    private static final Function<Double, Double> ARMOR = damage -> -0.2 * damage;

    private MockedStatic<EliteMobsWorld> worlds;
    private EliteEntity elite;
    private double multiplier = 1;
    private double seen;

    @BeforeEach
    void open() {
        var server = MockBukkit.mock();
        MetadataHandler.PLUGIN = MockBukkit.createMockPlugin("EliteMobs");
        var world = CombatTestEntities.world("world");
        server.addWorld(world);
        worlds = mockStatic(EliteMobsWorld.class);
        worlds.when(() -> EliteMobsWorld.isEliteMobsWorld(any())).thenReturn(true);
        elite = CombatTestEntities.spawnElite(world.getSpawnLocation());
        // Same order as EventsRegistrer.
        Bukkit.getPluginManager().registerEvents(new EliteMobDamagedEvent.EliteMobDamageEventFilter(), MetadataHandler.PLUGIN);
        Bukkit.getPluginManager().registerEvents(new EliteMobDamagedByEliteMobEvent.EliteMobDamagedByEliteMobFilter(), MetadataHandler.PLUGIN);
        Bukkit.getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void onDamaged(EliteMobDamagedEvent event) {
                seen = event.getDamage();
                event.setDamage(event.getDamage() * multiplier);
            }
        }, MetadataHandler.PLUGIN);
    }

    @AfterEach
    void close() {
        elite.remove(RemovalReason.SHUTDOWN);
        worlds.close();
        MockBukkit.unmock();
        MetadataHandler.PLUGIN = null;
    }

    @Test
    void aHalvedHitLandsHalvedAndArmorScalesWithIt() {
        multiplier = 0.5;
        EntityDamageEvent fall = fall(-2);
        Bukkit.getPluginManager().callEvent(fall);
        assertEquals(5, fall.getDamage(), 1e-9);
        assertEquals(4, fall.getFinalDamage(), 1e-9);
    }

    @Test
    void anUntouchedHitKeepsItsReductions() {
        EntityDamageEvent fall = fall(-3);
        Bukkit.getPluginManager().callEvent(fall);
        assertEquals(10, fall.getDamage(), 1e-9);
        assertEquals(7, fall.getFinalDamage(), 1e-9);
    }

    /** Player hits ignore an elite's armor, so raising such a hit must not bring the armor back. */
    @Test
    void aRaisedHitDoesNotBringBackArmorThatWasTakenOff() {
        multiplier = 2;
        EntityDamageEvent hit = fall(0);
        Bukkit.getPluginManager().callEvent(hit);
        assertEquals(20, hit.getFinalDamage(), 1e-9);
    }

    @Test
    void aNegativeResultIsNoDamage() {
        multiplier = -1;
        EntityDamageEvent fall = fall(0);
        Bukkit.getPluginManager().callEvent(fall);
        assertEquals(0, fall.getFinalDamage(), 1e-9);
    }

    /** Such a hit would leave the elite with a health that is not a number, and nothing could kill it. */
    @ParameterizedTest
    @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void aResultThatIsNotAFiniteNumberChangesNothing(double broken) {
        multiplier = broken;
        EntityDamageEvent fall = fall(-2);
        Bukkit.getPluginManager().callEvent(fall);
        assertEquals(10, fall.getDamage(), 1e-9);
        assertEquals(8, fall.getFinalDamage(), 1e-9);
    }

    @Test
    void aHitFromAnotherEliteIsChangedAfterItsDamageIsKnown() {
        multiplier = 0.5;
        EliteEntity attacker = CombatTestEntities.spawnElite(elite.getLocation().add(1, 0, 0));
        try (var properties = mockStatic(EliteMobProperties.class)) {
            properties.when(() -> EliteMobProperties.getPluginData(any(org.bukkit.entity.EntityType.class)))
                    .thenReturn(mock(EliteMobProperties.class));
            properties.when(() -> EliteMobProperties.getBaselineDamage(any(), any())).thenReturn(99D);
            var hit = new EntityDamageByEntityEvent(attacker.getLivingEntity(), elite.getLivingEntity(),
                    DamageCause.ENTITY_ATTACK, 3D);
            Bukkit.getPluginManager().callEvent(hit);
            assertEquals(100, seen, 1e-9, "baseline damage plus level 1");
            assertEquals(50, hit.getDamage(), 1e-9);
        } finally {
            attacker.remove(RemovalReason.SHUTDOWN);
        }
    }

    /** A class servant is an elite too, and replaces that damage with its own. */
    @Test
    void servantsSettleTheirDamageBeforeTheEliteIsDamaged() throws NoSuchMethodException {
        EventPriority servant = priority(ClassMinionManager.class, "onMinionDamage", EntityDamageByEntityEvent.class);
        EventPriority byElite = priority(EliteMobDamagedByEliteMobEvent.EliteMobDamagedByEliteMobFilter.class,
                "onEntityDamageByEntityEvent", EntityDamageByEntityEvent.class);
        EventPriority damaged = priority(EliteMobDamagedEvent.EliteMobDamageEventFilter.class,
                "onEntityDamagedEvent", EntityDamageEvent.class);
        assertTrue(byElite.compareTo(servant) <= 0, "the servant is registered later, so it wins at the same priority");
        assertTrue(servant.compareTo(damaged) < 0);
    }

    private static EventPriority priority(Class<?> owner, String method, Class<?> event) throws NoSuchMethodException {
        return owner.getMethod(method, event).getAnnotation(EventHandler.class).priority();
    }

    private EntityDamageEvent fall(double armor) {
        Map<DamageModifier, Double> modifiers = new EnumMap<>(DamageModifier.class);
        modifiers.put(DamageModifier.BASE, 10D);
        modifiers.put(DamageModifier.ARMOR, armor);
        Map<DamageModifier, Function<? super Double, Double>> functions = new EnumMap<>(DamageModifier.class);
        functions.put(DamageModifier.BASE, damage -> -0.0);
        functions.put(DamageModifier.ARMOR, ARMOR);
        Entity body = elite.getLivingEntity();
        return new EntityDamageEvent(body, DamageCause.FALL, mock(DamageSource.class), modifiers, functions);
    }
}
