package com.magmaguy.elitemobs.powers.lua;

import com.magmaguy.magmacore.util.ParticleNames;
import com.magmaguy.elitemobs.combatsystem.ScaledCombatRewardResolver;
import com.magmaguy.elitemobs.entitytracker.EntityTracker;
import com.magmaguy.elitemobs.instanced.InstanceEffectPolicy;
import com.magmaguy.magmacore.util.TemporaryBlockManager;
import com.magmaguy.elitemobs.explosionregen.Explosion;
import com.magmaguy.elitemobs.items.ItemLootShower;
import com.magmaguy.elitemobs.items.LootTables;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.magmacore.scripting.ScriptDefinition;
import com.magmaguy.elitemobs.playerdata.database.PlayerData;
import com.magmaguy.elitemobs.powers.ProjectileDamage;
import com.magmaguy.elitemobs.playerdata.ElitePlayerInventory;
import com.magmaguy.elitemobs.powers.scripts.ScriptAction;
import com.magmaguy.elitemobs.powers.specialpowers.ShieldWallSupport;
import com.magmaguy.elitemobs.utils.GameClock;
import com.magmaguy.elitemobs.utils.shapes.RotatingRay;
import com.magmaguy.elitemobs.utils.shapes.StaticRay;
import com.magmaguy.elitemobs.utils.shapes.TranslatingRay;
import com.magmaguy.magmacore.scripting.zones.*;
import com.magmaguy.magmacore.util.Logger;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.inventory.ItemStack;
import com.magmaguy.elitemobs.config.powers.PowersConfig;
import com.magmaguy.elitemobs.config.powers.PowersConfigFields;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.bukkit.util.BoundingBox;
import com.magmaguy.magmacore.shaded.luaj.vm2.LuaTable;
import com.magmaguy.magmacore.shaded.luaj.vm2.LuaValue;
import com.magmaguy.magmacore.shaded.luaj.vm2.Varargs;
import com.magmaguy.magmacore.shaded.luaj.vm2.lib.VarArgFunction;

import java.util.*;
import java.util.function.BiPredicate;

import static com.magmaguy.magmacore.scripting.tables.LuaTableSupport.memberName;

final class LuaPowerSupport {
    private static final double MAX_LOCAL_QUERY_HALF_EXTENT = 128;

    private final ScriptDefinition definition;
    private final EliteEntity eliteEntity;
    private final BiPredicate<Player, Location> matchMovement;
    // Death phase: the boss died and only its surviving scheduled tasks still run.
    private boolean deathPhase = false;
    private boolean shutdownCleanup;
    private Location deathLocation = null;
    private LivingEntity deathBody = null;
    private DeathState deathState = null;

    /**
     * What the boss was when it died. A regional boss respawns as the same EliteEntity, so during the
     * death phase the boss table reads this instead of the live entity, which may be its next life.
     */
    record DeathState(String name, double maximumHealth, int level, int damagerCount, Set<String> tags,
                      boolean shieldWallActive) {
        static DeathState of(EliteEntity eliteEntity) {
            return new DeathState(eliteEntity.getName(), eliteEntity.getMaxHealth(), eliteEntity.getLevel(),
                    eliteEntity.getDamagers().size(), Collections.unmodifiableSet(new HashSet<>(eliteEntity.getTags())),
                    ShieldWallSupport.isActive(eliteEntity));
        }
    }

    LuaPowerSupport(ScriptDefinition definition, EliteEntity eliteEntity,
                    BiPredicate<Player, Location> matchMovement) {
        this.matchMovement = matchMovement;
        this.definition = definition;
        this.eliteEntity = eliteEntity;
    }

    void beginShutdownCleanup() {
        shutdownCleanup = true;
    }

    /**
     * A shutdown hook may undo its terrain and remove existing visuals, but no clock remains to
     * clean up new spawns or temporary blocks. Guard saved function references as well as fresh ones.
     */
    void guardShutdownCalls(LuaTable table, String... names) {
        if (!definition.supportsHook(ScriptableBoss.ON_REMOVE)) return;
        for (String name : names) {
            LuaValue operation = table.get(name);
            if (!operation.isfunction()) continue;
            table.set(name, new VarArgFunction() {
                @Override
                public Varargs invoke(Varargs args) {
                    return shutdownCleanup ? LuaValue.NIL : operation.invoke(args);
                }
            });
        }
    }

    /** From now on the boss has no body, stays where it died and reads as it was then. */
    void enterDeathPhase(Location deathLocation, LivingEntity deathBody, DeathState deathState) {
        this.deathPhase = true;
        this.deathLocation = deathLocation == null ? null : deathLocation.clone();
        this.deathBody = deathBody;
        this.deathState = deathState;
    }

    /** Drops the dead body reference once the runtime has shut down. */
    void releaseDeathBody() {
        deathBody = null;
    }

    boolean isDeathPhase() {
        return deathPhase;
    }

    /** The boss as it was when it died, or null while it is alive. */
    DeathState deathState() {
        return deathPhase ? deathState : null;
    }

    /** The body the boss died in, kept only so its table keeps its shape; never act on it. */
    LivingEntity deathBody() {
        return deathBody;
    }

    /** The boss's location: where it died during the death phase, its current location otherwise. */
    Location bossLocation() {
        if (deathPhase) return deathLocation == null ? null : deathLocation.clone();
        return eliteEntity.getLocation();
    }

    /** The boss's living body, or null during the death phase. */
    LivingEntity bossBody() {
        return deathPhase ? null : eliteEntity.getLivingEntity();
    }

    /** Whether the entity is the boss's own body, alive or, during the death phase, dead. */
    boolean isBossBody(Entity entity) {
        if (entity == null) return false;
        LivingEntity body = deathPhase ? deathBody : eliteEntity.getLivingEntity();
        return body != null && entity.getUniqueId().equals(body.getUniqueId());
    }

    LuaTable toLocationTable(Location location) {
        LuaTable table = new LuaTable();
        if (location == null) return table;
        table.set(memberName("x"), LuaValue.valueOf(location.getX()));
        table.set(memberName("y"), LuaValue.valueOf(location.getY()));
        table.set(memberName("z"), LuaValue.valueOf(location.getZ()));
        table.set(memberName("yaw"), LuaValue.valueOf(location.getYaw()));
        table.set(memberName("pitch"), LuaValue.valueOf(location.getPitch()));
        table.set(memberName("direction"), toVectorTable(location.getDirection()));
        if (location.getWorld() != null) {
            table.set(memberName("world"), LuaValue.valueOf(location.getWorld().getName()));
        }
        table.set(memberName("add"), new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                LuaTable target = args.arg1().istable() ? args.arg1().checktable() : table;
                int offsetIndex = args.arg1().raweq(table) ? 2 : 1;
                target.set("x", LuaValue.valueOf(target.get("x").optdouble(0) + args.optdouble(offsetIndex, 0)));
                target.set("y", LuaValue.valueOf(target.get("y").optdouble(0) + args.optdouble(offsetIndex + 1, 0)));
                target.set("z", LuaValue.valueOf(target.get("z").optdouble(0) + args.optdouble(offsetIndex + 2, 0)));
                return target;
            }
        });
        return table;
    }

    Location toLocation(LuaValue value) {
        if (value == null || value.isnil()) return bossLocation();
        if (!value.istable()) return bossLocation();
        LuaTable table = value.checktable();
        if (table.get("current_location").istable()) {
            table = table.get("current_location").checktable();
        }
        Location bossLocation = bossLocation();
        World world = bossLocation == null ? null : bossLocation.getWorld();
        if (table.get("world").isstring()) {
            world = Bukkit.getWorld(table.get("world").tojstring());
        }
        if (world == null) return null;
        return new Location(
                world,
                table.get("x").optdouble(0),
                table.get("y").optdouble(0),
                table.get("z").optdouble(0),
                (float) table.get("yaw").optdouble(0),
                (float) table.get("pitch").optdouble(0));
    }

    /** Unlike legacy location arguments, a malformed match destination must never default to the boss. */
    boolean teleportInMatch(Player player, Varargs args) {
        if (!args.arg1().istable()) return false;
        LuaTable position = args.arg1().checktable();
        if (position.get("current_location").istable()) position = position.get("current_location").checktable();
        if (!position.get("x").isnumber() || !position.get("y").isnumber() || !position.get("z").isnumber())
            return false;
        Location destination = toLocation(position);
        if (destination == null) return false;
        destination.setYaw((float) args.optdouble(2, destination.getYaw()));
        double pitch = args.optdouble(3, destination.getPitch());
        if (!Double.isFinite(pitch)) return false;
        destination.setPitch((float) Math.max(-90, Math.min(90, pitch)));
        return matchMovement.test(player, destination);
    }

    boolean faceInMatch(Player player, Vector direction) {
        if (direction == null || !Double.isFinite(direction.lengthSquared()) || direction.lengthSquared() == 0)
            return false;
        return matchMovement.test(player, player.getLocation().setDirection(direction));
    }

    LuaTable toVectorTable(Vector vector) {
        LuaTable table = new LuaTable();
        if (vector == null) {
            return table;
        }
        table.set(memberName("x"), LuaValue.valueOf(vector.getX()));
        table.set(memberName("y"), LuaValue.valueOf(vector.getY()));
        table.set(memberName("z"), LuaValue.valueOf(vector.getZ()));
        return table;
    }

    Vector toVector(LuaValue value) {
        if (value == null || value.isnil() || !value.istable()) {
            return null;
        }
        LuaTable table = value.checktable();
        if (table.get("direction").istable()) {
            table = table.get("direction").checktable();
        }
        return new Vector(
                getIndexedOrNamedDouble(table, 1, "x"),
                getIndexedOrNamedDouble(table, 2, "y"),
                getIndexedOrNamedDouble(table, 3, "z"));
    }

    private double getIndexedOrNamedDouble(LuaTable table, int index, String key) {
        LuaValue named = table.get(key);
        if (named.isnumber()) {
            return named.todouble();
        }
        LuaValue indexed = table.get(index);
        if (indexed.isnumber()) {
            return indexed.todouble();
        }
        return 0;
    }

    float getFloat(Varargs args, int index, float fallback) {
        return args.narg() >= index && args.arg(index).isnumber() ? (float) args.arg(index).todouble() : fallback;
    }

    void playSound(Location location, String soundKey, float volume, float pitch) {
        com.magmaguy.magmacore.scripting.tables.LuaWorldTable.playSound(
                location, soundKey, volume, pitch);
    }

    void spawnParticle(Location location, String particleKey, int count) {
        if (location == null || location.getWorld() == null) return;
        ParticleNames.Resolved resolved = parseParticle(particleKey);
        if (resolved == null) return;
        Particle particle = resolved.particle();
        try {
            if (particle.getDataType() == Color.class)
                location.getWorld().spawnParticle(particle, location, count, Color.WHITE);
            else location.getWorld().spawnParticle(particle, location, count, resolved.data());
        } catch (Exception exception) {
            warnUnspawnable(particleKey, exception);
        }
    }

    private ParticleNames.Resolved parseParticle(String particleKey) {
        ParticleNames.Resolved resolved = ParticleNames.resolve(particleKey);
        if (resolved == null)
            Logger.warn("Unknown particle " + particleKey + " in Lua power " + definition.getFileName() + ".");
        return resolved;
    }

    private void warnUnspawnable(String particleKey, Exception exception) {
        Logger.warn("Particle " + particleKey + " could not be spawned in Lua power " + definition.getFileName()
                + ": " + exception.getMessage());
    }

    void spawnParticle(Location location, LuaValue particleValue, int fallbackCount) {
        if (particleValue.isstring()) {
            spawnParticle(location, particleValue.tojstring(), fallbackCount);
            return;
        }
        if (location == null || location.getWorld() == null || !particleValue.istable()) {
            return;
        }
        LuaTable table = particleValue.checktable();
        String particleKey = table.get("particle").optjstring("");
        if (particleKey.isEmpty()) {
            return;
        }
        ParticleNames.Resolved resolved = parseParticle(particleKey);
        if (resolved == null) return;
        Particle particle = resolved.particle();
        try {
            int amount = table.get("amount").optint(fallbackCount);
            double x = table.get("x").optdouble(0);
            double y = table.get("y").optdouble(0);
            double z = table.get("z").optdouble(0);
            double speed = table.get("speed").optdouble(0);
            if (particle.equals(Particle.DUST)) {
                location.getWorld().spawnParticle(particle, location, amount, x, y, z, speed,
                        new Particle.DustOptions(
                                Color.fromRGB(
                                        table.get("red").optint(255),
                                        table.get("green").optint(255),
                                        table.get("blue").optint(255)),
                                1));
            } else if (particle.equals(Particle.DUST_COLOR_TRANSITION)) {
                location.getWorld().spawnParticle(particle, location, amount, x, y, z, speed,
                        new Particle.DustTransition(
                                Color.fromRGB(
                                        table.get("red").optint(255),
                                        table.get("green").optint(255),
                                        table.get("blue").optint(255)),
                                Color.fromRGB(
                                        table.get("toRed").optint(table.get("to_red").optint(255)),
                                        table.get("toGreen").optint(table.get("to_green").optint(255)),
                                        table.get("toBlue").optint(table.get("to_blue").optint(255))),
                                1));
            } else if (particle.getDataType() == Color.class) {
                // FLASH and the other tinted particles take a colour since 1.21.9; without one Bukkit refuses them.
                location.getWorld().spawnParticle(particle, location, amount, x, y, z, speed,
                        Color.fromRGB(
                                table.get("red").optint(255),
                                table.get("green").optint(255),
                                table.get("blue").optint(255)));
            } else {
                location.getWorld().spawnParticle(particle, location, amount, x, y, z, speed, resolved.data());
            }
        } catch (Exception exception) {
            warnUnspawnable(particleKey, exception);
        }
    }

    void applyPotionEffect(LivingEntity livingEntity, String effectKey, int duration, int amplifier) {
        if (!InstanceEffectPolicy.canAffect(eliteEntity, livingEntity)) {
            return;
        }
        PotionEffectType potionEffectType = PotionEffectType.getByName(effectKey.toUpperCase(Locale.ROOT));
        if (potionEffectType == null) {
            Logger.warn("Unknown potion effect " + effectKey + " in Lua power " + definition.getFileName() + ".");
            return;
        }
        livingEntity.addPotionEffect(new PotionEffect(potionEffectType, duration, amplifier));
    }

    void placeTemporaryBlock(Location location, String materialKey, int duration, boolean requireAir) {
        if (location == null || location.getWorld() == null) {
            return;
        }
        Material material = parseMaterial(materialKey);
        if (material == null) return;
        Block block = location.getBlock();
        TemporaryBlockManager.addTemporaryBlock(block, duration, material, requireAir);
    }

    Material parseMaterial(String materialKey) {
        try {
            return Material.valueOf(materialKey.toUpperCase(Locale.ROOT));
        } catch (Exception exception) {
            Logger.warn("Unknown material " + materialKey + " in Lua power " + definition.getFileName() + ".");
            return null;
        }
    }

    Collection<LivingEntity> filterEntities(World world, String filter) {
        if (world == null) {
            return Collections.emptyList();
        }
        return switch (filter.toLowerCase(Locale.ROOT)) {
            case "player", "players" -> new ArrayList<>(world.getPlayers());
            case "elite", "elites" -> world.getLivingEntities().stream()
                    .filter(livingEntity -> EntityTracker.getEliteMobEntity(livingEntity) != null)
                    .toList();
            case "mob", "mobs" -> world.getLivingEntities().stream()
                    .filter(livingEntity -> !(livingEntity instanceof Player))
                    .toList();
            default -> new ArrayList<>(world.getLivingEntities());
        };
    }

    Collection<LivingEntity> filterEntities(World world, Shape shape, String filter) {
        return filterEntities(world, shape.getEntityQueryBounds(), filter);
    }

    /** Candidates for point queries; callers retain their exact distance or box predicate. */
    Collection<LivingEntity> filterEntities(Location center, double halfX, double halfY, double halfZ, String filter) {
        World world = center.getWorld();
        if (world == null) return Collections.emptyList();
        // Keep broad or unbounded requests on the existing world query instead of walking huge section ranges.
        if (!Double.isFinite(halfX) || !Double.isFinite(halfY) || !Double.isFinite(halfZ)
                || halfX < 0 || halfY < 0 || halfZ < 0
                || halfX > MAX_LOCAL_QUERY_HALF_EXTENT || halfY > MAX_LOCAL_QUERY_HALF_EXTENT
                || halfZ > MAX_LOCAL_QUERY_HALF_EXTENT) {
            return filterEntities(world, filter);
        }
        double minX = center.getX() - halfX;
        double minY = center.getY() - halfY;
        double minZ = center.getZ() - halfZ;
        double maxX = center.getX() + halfX;
        double maxY = center.getY() + halfY;
        double maxZ = center.getZ() + halfZ;
        if (!Double.isFinite(minX) || !Double.isFinite(minY) || !Double.isFinite(minZ)
                || !Double.isFinite(maxX) || !Double.isFinite(maxY) || !Double.isFinite(maxZ)) {
            return filterEntities(world, filter);
        }
        return filterEntities(world, new BoundingBox(minX, minY, minZ, maxX, maxY, maxZ), filter);
    }

    private Collection<LivingEntity> filterEntities(World world, BoundingBox bounds, String filter) {
        if (world == null) return Collections.emptyList();
        if (bounds == null || bounds.getWidthX() > MAX_LOCAL_QUERY_HALF_EXTENT * 2
                || bounds.getHeight() > MAX_LOCAL_QUERY_HALF_EXTENT * 2
                || bounds.getWidthZ() > MAX_LOCAL_QUERY_HALF_EXTENT * 2) {
            return filterEntities(world, filter);
        }
        double minX = Math.nextDown(bounds.getMinX());
        double minY = Math.nextDown(bounds.getMinY());
        double minZ = Math.nextDown(bounds.getMinZ());
        double maxX = Math.nextUp(bounds.getMaxX());
        double maxY = Math.nextUp(bounds.getMaxY());
        double maxZ = Math.nextUp(bounds.getMaxZ());
        if (!Double.isFinite(minX) || !Double.isFinite(minY) || !Double.isFinite(minZ)
                || !Double.isFinite(maxX) || !Double.isFinite(maxY) || !Double.isFinite(maxZ)) {
            return filterEntities(world, filter);
        }
        // Native overlap is strict, while point and shape predicates can accept a touching boundary.
        BoundingBox queryBounds = new BoundingBox(minX, minY, minZ, maxX, maxY, maxZ);
        String normalizedFilter = filter.toLowerCase(Locale.ROOT);
        return world.getNearbyEntities(queryBounds, entity -> entity instanceof LivingEntity).stream()
                .map(entity -> (LivingEntity) entity)
                .filter(entity -> switch (normalizedFilter) {
                    case "player", "players" -> entity instanceof Player;
                    case "elite", "elites" -> EntityTracker.getEliteMobEntity(entity) != null;
                    case "mob", "mobs" -> !(entity instanceof Player);
                    default -> true;
                })
                .toList();
    }

    void applyVectorOptions(Vector vector, LuaTable options) {
        if (options.get("normalize").optboolean(false) && vector.lengthSquared() > 0) {
            vector.normalize();
        }
        vector.multiply(options.get("multiplier").optdouble(1.0));
        Vector offset = toVector(options.get("offset"));
        if (offset != null) {
            vector.add(offset);
        }
    }

    Vector rotateVector(Vector original, double pitchDegrees, double yawDegrees) {
        Vector rotated = original.clone();
        rotated.rotateAroundX(Math.toRadians(pitchDegrees));
        rotated.rotateAroundY(Math.toRadians(yawDegrees));
        return rotated;
    }

    <T extends Enum<T>> T parseEnum(String rawValue, Class<T> enumClass, T fallback) {
        try {
            return Enum.valueOf(enumClass, rawValue.toUpperCase(Locale.ROOT));
        } catch (Exception exception) {
            return fallback;
        }
    }



    void applyTag(LivingEntity livingEntity, String tag, boolean add) {
        EliteEntity targetElite = EntityTracker.getEliteMobEntity(livingEntity);
        if (targetElite != null) {
            if (add) {
                targetElite.addTag(tag);
            } else {
                targetElite.removeTag(tag);
            }
        }
        if (livingEntity instanceof Player player) {
            ElitePlayerInventory inventory = ElitePlayerInventory.getPlayer(player);
            if (inventory != null) {
                if (add) {
                    inventory.addTags(List.of(tag));
                } else {
                    inventory.removeTags(List.of(tag));
                }
            }
        }
    }

    boolean hasTag(LivingEntity livingEntity, String tag) {
        EliteEntity targetElite = EntityTracker.getEliteMobEntity(livingEntity);
        if (targetElite != null && targetElite.hasTag(tag)) {
            return true;
        }
        if (livingEntity instanceof Player player) {
            ElitePlayerInventory inventory = ElitePlayerInventory.getPlayer(player);
            return inventory != null && inventory.hasTag(tag);
        }
        return false;
    }

    Firework spawnFirework(Location location, LuaTable spec) {
        if (location == null || location.getWorld() == null) {
            return null;
        }
        Firework firework = location.getWorld().spawn(location, Firework.class);
        firework.setPersistent(false);
        FireworkMeta meta = firework.getFireworkMeta();
        if (spec.get("effects").istable()) {
            LuaTable effects = spec.get("effects").checktable();
            LuaValue key = LuaValue.NIL;
            while (true) {
                Varargs next = effects.next(key);
                key = next.arg1();
                if (key.isnil()) {
                    break;
                }
                if (next.arg(2).istable()) {
                    meta.addEffect(buildFireworkEffect(next.arg(2).checktable()));
                }
            }
        } else {
            meta.addEffect(buildFireworkEffect(spec));
        }
        meta.setPower(spec.get("power").optint(1));
        firework.setFireworkMeta(meta);
        Vector velocity = toVector(spec.get("velocity"));
        if (velocity != null) {
            firework.setVelocity(velocity);
            firework.setShotAtAngle(spec.get("shot_at_angle").optboolean(true));
        }
        return firework;
    }

    /**
     * The splash potion entity type. Spigot 1.21.5 and newer refuse to spawn the abstract {@link ThrownPotion} and
     * need {@code SPLASH_POTION}; older servers only know {@code POTION}.
     */
    private static final org.bukkit.entity.EntityType SPLASH_POTION_TYPE = splashPotionType();

    private static org.bukkit.entity.EntityType splashPotionType() {
        try {
            return org.bukkit.entity.EntityType.valueOf("SPLASH_POTION");
        } catch (IllegalArgumentException olderServer) {
            return org.bukkit.entity.EntityType.valueOf("POTION");
        }
    }

    ThrownPotion spawnSplashPotion(Location location, LuaTable spec) {
        if (location == null || location.getWorld() == null) {
            return null;
        }

        ItemStack itemStack = new ItemStack(Material.SPLASH_POTION);
        PotionMeta potionMeta = (PotionMeta) itemStack.getItemMeta();
        if (potionMeta == null) {
            return null;
        }

        if (spec.get("effects").istable()) {
            LuaTable effects = spec.get("effects").checktable();
            LuaValue key = LuaValue.NIL;
            while (true) {
                Varargs next = effects.next(key);
                key = next.arg1();
                if (key.isnil()) {
                    break;
                }
                if (!next.arg(2).istable()) {
                    continue;
                }
                LuaTable effectSpec = next.arg(2).checktable();
                String effectKey = effectSpec.get("type").optjstring("").toUpperCase(Locale.ROOT);
                PotionEffectType effectType = PotionEffectType.getByName(effectKey);
                if (effectType == null) {
                    Logger.warn("Unknown potion effect " + effectKey + " in Lua power " + definition.getFileName() + ".");
                    continue;
                }
                potionMeta.addCustomEffect(
                        new PotionEffect(
                                effectType,
                                effectSpec.get("duration").optint(0),
                                effectSpec.get("amplifier").optint(0)),
                        effectSpec.get("overwrite").optboolean(true));
            }
        }

        itemStack.setItemMeta(potionMeta);

        ThrownPotion thrownPotion = (ThrownPotion) location.getWorld().spawn(location, SPLASH_POTION_TYPE.getEntityClass());
        thrownPotion.setItem(itemStack);

        Vector velocity = toVector(spec.get("velocity"));
        if (velocity != null) {
            thrownPotion.setVelocity(velocity);
        }
        return thrownPotion;
    }

    float getBlastResistance(Location location) {
        if (location == null || location.getWorld() == null) {
            return 0f;
        }
        return location.getBlock().getType().getBlastResistance();
    }

    void generateFakeExplosion(List<Location> blockLocations, Location explosionSourceLocation) {
        LivingEntity body = bossBody();
        if (body == null || blockLocations == null || blockLocations.isEmpty()) {
            return;
        }
        List<Block> blocks = new ArrayList<>();
        for (Location blockLocation : blockLocations) {
            if (blockLocation == null || blockLocation.getWorld() == null) {
                continue;
            }
            blocks.add(blockLocation.getBlock());
        }
        PowersConfigFields powersConfigFields = PowersConfig.getPower(definition.getFileName());
        Explosion.generateFakeExplosion(blocks, body, powersConfigFields, explosionSourceLocation);
    }

    void runGoldNuggetDamage(List<ProjectileDamage.FakeProjectile> projectiles) {
        if (projectiles == null || projectiles.isEmpty()) {
            return;
        }
        ProjectileDamage.doGoldNuggetDamage(projectiles, eliteEntity);
    }

    void generatePlayerLoot(int times) {
        for (int i = 0; i < times; i++) {
            LootTables.generatePlayerLoot(eliteEntity);
        }
    }

    void dropBonusCoins(double coinMultiplier) {
        if (eliteEntity.getUnsyncedLivingEntity() == null) {
            return;
        }
        for (Player player : eliteEntity.getDamagers().keySet()) {
            if (player.hasMetadata("NPC") || !PlayerData.isInMemory(player.getUniqueId())) {
                continue;
            }
            if (eliteEntity.getDamagers().get(player) / eliteEntity.getEncounterMaxHealth() <= 0.1) {
                continue;
            }
            int rewardLevel = ScaledCombatRewardResolver.getRewardLevel(eliteEntity, player);
            new ItemLootShower(rewardLevel * coinMultiplier, rewardLevel, eliteEntity.getUnsyncedLivingEntity().getLocation(), player);
        }
    }

    private FireworkEffect buildFireworkEffect(LuaTable spec) {
        String typeName = spec.get("type").optjstring("BALL_LARGE");
        FireworkEffect.Type type = parseEnum(typeName, FireworkEffect.Type.class, FireworkEffect.Type.BALL_LARGE);
        FireworkEffect.Builder builder = FireworkEffect.builder()
                .with(type)
                .flicker(spec.get("flicker").optboolean(true))
                .trail(spec.get("trail").optboolean(true));
        List<Color> colors = parseColors(spec.get("colors"));
        if (!colors.isEmpty()) {
            builder.withColor(colors);
        }
        List<Color> fadeColors = parseColors(spec.get("fade_colors"));
        if (!fadeColors.isEmpty()) {
            builder.withFade(fadeColors);
        }
        return builder.build();
    }

    private List<Color> parseColors(LuaValue colorsValue) {
        List<Color> parsedColors = new ArrayList<>();
        if (!colorsValue.istable()) {
            return parsedColors;
        }
        LuaTable colors = colorsValue.checktable();
        LuaValue key = LuaValue.NIL;
        while (true) {
            Varargs next = colors.next(key);
            key = next.arg1();
            if (key.isnil()) {
                break;
            }
            parsedColors.add(parseColor(next.arg(2)));
        }
        return parsedColors;
    }

    Color parseColor(LuaValue value) {
        if (value.isstring()) {
            return switch (value.tojstring().toUpperCase(Locale.ROOT)) {
                case "WHITE" -> Color.WHITE;
                case "SILVER" -> Color.SILVER;
                case "GRAY" -> Color.GRAY;
                case "BLACK" -> Color.BLACK;
                case "RED" -> Color.RED;
                case "MAROON" -> Color.MAROON;
                case "YELLOW" -> Color.YELLOW;
                case "OLIVE" -> Color.OLIVE;
                case "LIME" -> Color.LIME;
                case "GREEN" -> Color.GREEN;
                case "AQUA" -> Color.AQUA;
                case "TEAL" -> Color.TEAL;
                case "BLUE" -> Color.BLUE;
                case "NAVY" -> Color.NAVY;
                case "FUCHSIA" -> Color.FUCHSIA;
                case "PURPLE" -> Color.PURPLE;
                case "ORANGE" -> Color.ORANGE;
                default -> Color.WHITE;
            };
        }
        if (value.istable()) {
            LuaTable table = value.checktable();
            return Color.fromRGB(table.get("red").optint(255), table.get("green").optint(255), table.get("blue").optint(255));
        }
        return Color.WHITE;
    }

    Entity resolveEntityReference(LuaValue value) {
        if (value == null || value.isnil() || !value.istable()) {
            return null;
        }
        LuaTable table = value.checktable();
        LuaValue uuidValue = table.rawget("__bukkit_uuid");
        if (!uuidValue.isstring()) {
            uuidValue = table.get("uuid");
        }
        if (!uuidValue.isstring()) {
            return null;
        }
        try {
            return Bukkit.getEntity(UUID.fromString(uuidValue.tojstring()));
        } catch (Exception exception) {
            return null;
        }
    }

    LivingEntity resolveLivingEntityReference(LuaValue value) {
        Entity entity = resolveEntityReference(value);
        return entity instanceof LivingEntity livingEntity ? livingEntity : null;
    }

    Player resolvePlayerReference(LuaValue value) {
        Entity entity = resolveEntityReference(value);
        if (entity instanceof Player player) {
            return player;
        }
        if (value != null && value.istable()) {
            LuaValue uuidValue = value.checktable().get("uuid");
            if (uuidValue.isstring()) {
                try {
                    return Bukkit.getPlayer(UUID.fromString(uuidValue.tojstring()));
                } catch (Exception ignored) {
                }
            }
        }
        return null;
    }

    String resolveZoneFilter(LuaValue optionsValue) {
        if (optionsValue != null && optionsValue.istable()) {
            return optionsValue.checktable().get("filter").optjstring("living");
        }
        return "living";
    }

    boolean resolveZoneMode(LuaValue optionsValue) {
        if (optionsValue != null && optionsValue.istable()) {
            return "border".equalsIgnoreCase(optionsValue.checktable().get("mode").optjstring("full"));
        }
        return false;
    }

    String getString(LuaTable table, String... keys) {
        for (String key : keys) {
            LuaValue value = table.get(key);
            if (value.isstring()) {
                return value.tojstring();
            }
        }
        return "";
    }

    double getDouble(LuaTable table, double fallback, String... keys) {
        for (String key : keys) {
            LuaValue value = table.get(key);
            if (value.isnumber()) {
                return value.todouble();
            }
        }
        return fallback;
    }

    int getInt(LuaTable table, int fallback, String... keys) {
        for (String key : keys) {
            LuaValue value = table.get(key);
            if (value.isnumber()) {
                return value.toint();
            }
        }
        return fallback;
    }

    boolean getBoolean(LuaTable table, boolean fallback, String... keys) {
        for (String key : keys) {
            LuaValue value = table.get(key);
            if (value.isboolean()) {
                return value.toboolean();
            }
        }
        return fallback;
    }

    Shape createShape(LuaValue zoneDefinition) {
        Location bossLocation = bossLocation();
        if (!zoneDefinition.istable() || bossLocation == null) return null;
        LuaTable table = zoneDefinition.checktable();
        String kind = getString(table, "kind", "type");
        Location center = resolveLocation(table.get("origin"));
        if (center == null) {
            center = bossLocation;
        }
        // A length replaces the destination: that far ahead of where the origin faces.
        double length = getDouble(table, 0, "length");
        Location destination = table.get("destination").isnil() && length > 0
                ? center.clone().add(center.getDirection().multiply(length))
                : resolveLocation(table.get("destination"));
        // Without an end location that endpoint stays where it starts.
        Location originEnd = table.get("origin_end").isnil() ? null : resolveLocation(table.get("origin_end"));
        Location destinationEnd = table.get("destination_end").isnil() ? null : resolveLocation(table.get("destination_end"));
        double radius = getDouble(table, 0, "radius");
        double borderRadius = getDouble(table, 1, "border_radius", "borderRadius");
        double height = getDouble(table, 0, "height");
        double pointRadius = getDouble(table, 0.5, "point_radius", "pointRadius", "thickness");
        double x = getDouble(table, 0, "x");
        double y = getDouble(table, 0, "y");
        double z = getDouble(table, 0, "z");
        double xBorder = getDouble(table, 1, "x_border", "xBorder");
        double yBorder = getDouble(table, 1, "y_border", "yBorder");
        double zBorder = getDouble(table, 1, "z_border", "zBorder");
        double pitchPreRotation = getDouble(table, 0, "pitch_pre_rotation", "pitchPreRotation");
        double yawPreRotation = getDouble(table, 0, "yaw_pre_rotation", "yawPreRotation");
        double pitchRotation = getDouble(table, 0, "pitch_rotation", "pitchRotation");
        double yawRotation = getDouble(table, 0, "yaw_rotation", "yawRotation");
        int animationDuration = getInt(table, 0, "animation_duration", "animationDuration");
        boolean ignoresSolidBlocks = getBoolean(table, true, "ignores_solid_blocks", "ignoresSolidBlocks");
        return switch (kind) {
            case "sphere" -> new Sphere(radius, center, borderRadius);
            case "dome" -> new Dome(radius, center, borderRadius);
            case "cylinder" -> new Cylinder(center, radius, height, borderRadius);
            case "cuboid" -> new Cuboid((float) x, (float) y, (float) z, (float) xBorder, (float) yBorder, (float) zBorder, center);
            case "cone" -> destination == null ? null : new Cone(center.clone(), destination, radius, borderRadius);
            case "static_ray" -> destination == null ? null : new StaticRay(ignoresSolidBlocks, pointRadius, center.clone(), destination);
            case "rotating_ray" -> destination == null ? null : new RotatingRay(
                    ignoresSolidBlocks,
                    pointRadius,
                    center.clone(),
                    destination,
                    pitchPreRotation,
                    yawPreRotation,
                    pitchRotation,
                    yawRotation,
                    animationDuration);
            case "translating_ray" -> destination == null ? null : new TranslatingRay(
                    ignoresSolidBlocks,
                    pointRadius,
                    center.clone(),
                    originEnd,
                    destination,
                    destinationEnd,
                    animationDuration);
            default -> null;
        };
    }

    LuaTable toParticleSpec(Varargs args) {
        LuaTable particle = new LuaTable();
        particle.set("particle", args.arg(2).isstring() ? args.arg(2) : args.arg(1));
        particle.set("amount", LuaValue.valueOf(args.narg() >= 3 ? args.arg(3).optint(1) : 1));
        particle.set("x", LuaValue.valueOf(args.narg() >= 4 ? args.arg(4).optdouble(0) : 0));
        particle.set("y", LuaValue.valueOf(args.narg() >= 5 ? args.arg(5).optdouble(0) : 0));
        particle.set("z", LuaValue.valueOf(args.narg() >= 6 ? args.arg(6).optdouble(0) : 0));
        particle.set("speed", LuaValue.valueOf(args.narg() >= 7 ? args.arg(7).optdouble(0) : 0));
        return particle;
    }

    private Location resolveLocation(LuaValue value) {
        return toLocation(value);
    }
}
