package com.magmaguy.elitemobs.powers.lua;

import com.magmaguy.elitemobs.api.internal.RemovalReason;
import com.magmaguy.elitemobs.entitytracker.EntityTracker;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.magmacore.scripting.ScriptDefinition;
import com.magmaguy.elitemobs.mobconstructor.custombosses.CustomBossEntity;
import com.magmaguy.elitemobs.pathfinding.Navigation;
import com.magmaguy.elitemobs.pathfinding.patrol.PatrolService;
import com.magmaguy.elitemobs.powers.meta.CustomSummonPower;
import com.magmaguy.elitemobs.powers.meta.ProjectileTagger;
import com.magmaguy.elitemobs.powers.specialpowers.ShieldWallSupport;
import com.magmaguy.elitemobs.powers.specialpowers.SpiritWalkSupport;
import com.magmaguy.elitemobs.powers.specialpowers.TrackingFireballSupport;
import com.magmaguy.elitemobs.powers.specialpowers.ZombieNecronomiconSupport;
import com.magmaguy.elitemobs.utils.GameClock;
import com.magmaguy.magmacore.scripting.zones.Shape;
import com.magmaguy.magmacore.util.ChatColorConverter;
import com.magmaguy.magmacore.shaded.luaj.vm2.LuaFunction;
import com.magmaguy.magmacore.shaded.luaj.vm2.LuaTable;
import com.magmaguy.magmacore.shaded.luaj.vm2.LuaValue;
import com.magmaguy.magmacore.shaded.luaj.vm2.Varargs;
import com.magmaguy.magmacore.shaded.luaj.vm2.lib.VarArgFunction;
import org.bukkit.EntityEffect;
import org.bukkit.Location;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static com.magmaguy.magmacore.scripting.tables.LuaTableSupport.memberName;

/**
 * Builds the Lua table exposed as {@code context.boss} to Lua power scripts.
 * <p>
 * Extracted from {@link LuaPowerEntityTables} for navigability.
 */
final class LuaBossTableBuilder {

    private Integer trackingFireballTask;
    private final ScriptDefinition definition;
    private final EliteEntity eliteEntity;
    private final LuaPowerSupport support;
    private final LuaPowerEntityTables entityTables;
    private final LuaPowerScriptApi.OwnedTaskController taskController;
    private final LuaPowerScriptApi.CallbackInvoker callbackInvoker;

    LuaBossTableBuilder(ScriptDefinition definition,
                        EliteEntity eliteEntity,
                        LuaPowerSupport support,
                        LuaPowerEntityTables entityTables,
                        LuaPowerScriptApi.OwnedTaskController taskController,
                        LuaPowerScriptApi.CallbackInvoker callbackInvoker) {
        this.definition = definition;
        this.eliteEntity = eliteEntity;
        this.support = support;
        this.entityTables = entityTables;
        this.taskController = taskController;
        this.callbackInvoker = callbackInvoker;
        taskController.ownCleanup(this::stopTrackingFireballs);
    }

    private void startTrackingFireballs(Monster monster, double speed) {
        if (trackingFireballTask != null || !monster.isValid()) return;
        if (!Double.isFinite(speed) || speed <= 0) throw new IllegalArgumentException("Fireball speed must be finite and positive");
        trackingFireballTask = taskController.runRepeating(0, 20 * 8, () -> {
            try {
                if (!monster.isValid() || monster.getTarget() == null
                        || eliteEntity.getUnsyncedLivingEntity() != monster) {
                    stopTrackingFireballs();
                    return;
                }
                TrackingFireballSupport.fireAtNearbyPlayers(monster, speed);
            } catch (RuntimeException | Error failure) {
                stopTrackingFireballs();
                throw failure;
            }
        });
    }

    private void stopTrackingFireballs() {
        if (trackingFireballTask == null) return;
        taskController.cancel(trackingFireballTask);
        trackingFireballTask = null;
    }

    LuaTable build() {
        // Start from the living entity base — boss inherits ALL entity methods
        // (push_relative_to, apply_push_vector, set_gravity, set_scale, etc.)
        // During the death phase the table keeps the shape of the body the boss died in, so every
        // method still exists; guardBodyCalls makes the ones acting on that body do nothing.
        LivingEntity baseBody = support.isDeathPhase() ? support.deathBody() : support.bossBody();
        LuaTable boss = baseBody != null
                ? entityTables.createLivingEntityTable(baseBody)
                : new LuaTable();

        // ── Override properties/methods that need EliteEntity-level semantics ──
        String name = bossName();
        boss.set(memberName("name"), LuaValue.valueOf(name == null ? definition.getFileName() : name));
        boss.set(memberName("uuid"), LuaValue.valueOf(eliteEntity.getEliteUUID().toString()));
        boss.set(memberName("health"), LuaValue.valueOf(bossHealth()));
        boss.set(memberName("maximum_health"), LuaValue.valueOf(bossMaximumHealth()));
        boss.set(memberName("current_location"), support.toLocationTable(support.bossLocation()));
        boss.set(memberName("is_alive"), method(boss, args -> LuaValue.valueOf(isAlive(support.bossBody()) && eliteEntity.exists())));
        boss.set(memberName("get_health"), method(boss, args -> LuaValue.valueOf(bossHealth())));
        boss.set(memberName("get_maximum_health"), method(boss, args -> LuaValue.valueOf(bossMaximumHealth())));
        boss.set(memberName("get_location"), method(boss, args -> support.toLocationTable(support.bossLocation())));
        boss.set(memberName("restore_health"), method(boss, args -> {
            eliteEntity.heal(args.checkdouble(1));
            return LuaValue.NIL;
        }));
        boss.set(memberName("add_tag"), method(boss, args -> {
            eliteEntity.addTag(args.checkjstring(1));
            entityTables.scheduleTagRemoval(support.bossBody(), args.optint(2, 0), args.checkjstring(1));
            return LuaValue.NIL;
        }));
        boss.set(memberName("remove_tag"), method(boss, args -> {
            eliteEntity.removeTag(args.checkjstring(1));
            return LuaValue.NIL;
        }));
        boss.set(memberName("has_tag"), method(boss, args -> LuaValue.valueOf(bossHasTag(args.checkjstring(1)))));
        boss.set(memberName("get_nearby_elites"), method(boss,
                args -> nearbyEliteTables(args.checkdouble(1))));
        // Renames the elite itself, so its health boss bar follows; set_custom_name only changes the nametag.
        boss.set(memberName("set_name"), method(boss, args -> LuaValue.valueOf(eliteEntity.rename(args.checkjstring(1)))));
        boss.set(memberName("reset_custom_name"), method(boss, args -> {
            if (support.bossBody() != null) {
                support.bossBody().setCustomName(eliteEntity.getName());
            }
            return LuaValue.NIL;
        }));
        // Override sound/particle to use support.bossLocation() (works even if entity ref is stale)
        boss.set(memberName("play_sound_at_self"), method(boss, args -> {
            support.playSound(support.bossLocation(), args.checkjstring(1), resolveVolume(args), resolvePitch(args));
            return LuaValue.NIL;
        }));
        boss.set(memberName("play_sound_at_entity"), method(boss, args -> {
            support.playSound(support.bossLocation(), args.checkjstring(1), resolveVolume(args), resolvePitch(args));
            return LuaValue.NIL;
        }));
        boss.set(memberName("spawn_particle_at_self"), method(boss, args -> {
            support.spawnParticle(support.bossLocation(), args.arg(1), args.optint(2, 1));
            return LuaValue.NIL;
        }));
        boss.set(memberName("play_model_animation"), method(boss, args -> {
            if (eliteEntity instanceof CustomBossEntity customBossEntity && customBossEntity.getCustomModel() != null) {
                customBossEntity.getCustomModel().playAnimationByName(args.checkjstring(1));
            }
            return LuaValue.NIL;
        }));
        boss.set(memberName("navigate_to_location"), method(boss, args -> {
            if (eliteEntity instanceof CustomBossEntity customBossEntity) {
                Location destination = support.toLocation(args.arg1());
                if (destination != null) {
                    Navigation.navigateTo(customBossEntity, args.optdouble(2, 1.0), destination, args.optboolean(3, false), args.optint(4, 0));
                }
            }
            return LuaValue.NIL;
        }));

        // ── Boss-only properties ──
        boss.set(memberName("level"), LuaValue.valueOf(bossLevel()));
        boss.set(memberName("damager_count"), LuaValue.valueOf(bossDamagerCount()));
        boss.set(memberName("is_in_combat"), LuaValue.valueOf(!support.isDeathPhase() && eliteEntity.isInCombat()));
        boss.set(memberName("exists"), LuaValue.valueOf(!support.isDeathPhase() && eliteEntity.exists()));
        boss.set(memberName("get_damager_count"), method(boss, args -> LuaValue.valueOf(bossDamagerCount())));
        VarArgFunction remove = method(boss, args -> {
            if (!eliteEntity.isDying() && !eliteEntity.isBeingRemoved())
                eliteEntity.remove(RemovalReason.OTHER);
            return LuaValue.NIL;
        });
        boss.set(memberName("despawn"), remove);
        boss.set(memberName("remove"), remove);
        boss.set(memberName("patrol_pause"), method(boss,
                args -> LuaValue.valueOf(PatrolService.pause(eliteEntity))));
        boss.set(memberName("patrol_resume"), method(boss,
                args -> LuaValue.valueOf(PatrolService.resume(eliteEntity))));
        boss.set(memberName("hold"), method(boss, args -> LuaValue.valueOf(
                PatrolService.hold(eliteEntity, patrolOffset(args)))));
        boss.set(memberName("walk_to"), method(boss, args -> LuaValue.valueOf(
                PatrolService.walkTo(eliteEntity, patrolOffset(args)))));
        boss.set(memberName("teleport"), method(boss, args -> LuaValue.valueOf(
                PatrolService.teleport(eliteEntity, patrolOffset(args)))));
        boss.set(memberName("get_ender_dragon_phase"), method(boss, args -> support.bossBody() instanceof EnderDragon enderDragon
                ? LuaValue.valueOf(enderDragon.getPhase().name())
                : LuaValue.NIL));
        boss.set(memberName("set_ender_dragon_phase"), method(boss, args -> {
            if (support.bossBody() instanceof EnderDragon enderDragon) {
                EnderDragon.Phase phase = support.parseEnum(args.checkjstring(1), EnderDragon.Phase.class, null);
                if (phase != null) {
                    enderDragon.setPhase(phase);
                }
            }
            return LuaValue.NIL;
        }));
        boss.set(memberName("has_mount"), method(boss, args -> LuaValue.valueOf(resolveBossMountEntity() != null)));
        boss.set(memberName("get_mount"), method(boss, args -> {
            Entity mountEntity = resolveBossMountEntity();
            LuaValue mountTable = mountEntity == null ? LuaValue.NIL : entityTables.createEntityReferenceTable(mountEntity);
            if (mountTable.istable()) {
                mountTable.checktable().set("is_mount", LuaValue.TRUE);
            }
            return mountTable;
        }));
        boss.set(memberName("set_mount"), method(boss, args -> {
            Entity mountEntity = support.resolveEntityReference(args.arg1());
            return LuaValue.valueOf(entityTables.mountPassenger(mountEntity, support.bossBody()));
        }));
        VarArgFunction clearMount = method(boss, args -> {
            LivingEntity livingEntity = support.bossBody();
            return LuaValue.valueOf(livingEntity != null && livingEntity.leaveVehicle());
        });
        boss.set(memberName("clear_mount"), clearMount);
        boss.set(memberName("dismount"), clearMount);

        // ── Boss-only methods ──
        boss.set(memberName("start_tracking_fireball_system"), method(boss, args -> {
            if (support.bossBody() instanceof Monster monster) {
                startTrackingFireballs(monster, args.optdouble(1, 0.5));
            }
            return LuaValue.NIL;
        }));
        boss.set(memberName("handle_spirit_walk_damage"), method(boss, args -> {
            EntityDamageEvent.DamageCause cause = support.parseEnum(args.checkjstring(1), EntityDamageEvent.DamageCause.class, null);
            SpiritWalkSupport.handleBossDamaged(eliteEntity, cause);
            return LuaValue.NIL;
        }));
        boss.set(memberName("shield_wall_is_active"), method(boss, args -> {
            LuaPowerSupport.DeathState dead = support.deathState();
            return LuaValue.valueOf(dead != null ? dead.shieldWallActive() : ShieldWallSupport.isActive(eliteEntity));
        }));
        boss.set(memberName("initialize_shield_wall"), method(boss, args -> {
            ShieldWallSupport.initialize(eliteEntity, args.optint(1, 1));
            return LuaValue.NIL;
        }));
        boss.set(memberName("shield_wall_absorb_damage"), method(boss, args -> {
            Player player = support.resolvePlayerReference(args.arg1());
            if (player == null) {
                return LuaValue.FALSE;
            }
            return LuaValue.valueOf(ShieldWallSupport.preventDamage(player, eliteEntity, args.checkdouble(2)));
        }));
        boss.set(memberName("deactivate_shield_wall"), method(boss, args -> {
            ShieldWallSupport.deactivate(eliteEntity);
            return LuaValue.NIL;
        }));
        boss.set(memberName("start_zombie_necronomicon"), method(boss, args -> {
            LivingEntity target = support.resolveLivingEntityReference(args.arg1());
            if (target != null) {
                ZombieNecronomiconSupport.handleBossDamagedByPlayer(eliteEntity, target, args.checkjstring(2));
            }
            return LuaValue.NIL;
        }));
        boss.set(memberName("send_message"), method(boss, args -> {
            if (support.bossLocation() == null || support.bossLocation().getWorld() == null) {
                return LuaValue.NIL;
            }
            String message = ChatColorConverter.convert(args.checkjstring(1));
            double range = args.optdouble(2, 20);
            double rangeSquared = range * range;
            for (Player player : support.bossLocation().getWorld().getPlayers()) {
                if (player.getLocation().distanceSquared(support.bossLocation()) <= rangeSquared) {
                    player.sendMessage(message);
                }
            }
            return LuaValue.NIL;
        }));
        boss.set(memberName("get_nearby_players"), method(boss, args -> getNearbyPlayers(args.checkdouble(1))));
        boss.set(memberName("get_target_player"), method(boss, args -> {
            if (support.bossBody() instanceof Mob mob && mob.getTarget() instanceof Player player) {
                return entityTables.createPlayerTable(player);
            }
            return LuaValue.NIL;
        }));
        boss.set(memberName("get_nearby_players_in_zone"), method(boss, args -> getPlayersInZone(args.arg1())));
        boss.set(memberName("spawn_particles_in_zone"), method(boss, args -> {
            spawnParticlesInZone(args.arg1(), false, support.toParticleSpec(args), args.optdouble(8, 1.0));
            return LuaValue.NIL;
        }));
        boss.set(memberName("spawn_particles_in_zone_border"), method(boss, args -> {
            spawnParticlesInZone(args.arg1(), true, support.toParticleSpec(args), args.optdouble(8, 1.0));
            return LuaValue.NIL;
        }));
        boss.set(memberName("get_particles_from_self_toward_zone"), method(boss, args ->
                buildDirectionalParticles(args.arg1(), args.checkjstring(2), support.bossLocation(), false, args.optdouble(3, 0.1))));
        boss.set(memberName("get_particles_toward_self"), method(boss, args ->
                buildDirectionalParticles(args.arg1(), args.checkjstring(2), support.bossLocation(), true, args.optdouble(3, 0.1))));
        boss.set(memberName("spawn_particles_with_vector"), method(boss, args -> {
            spawnDirectionalParticles(args.arg1());
            return LuaValue.NIL;
        }));
        boss.set(memberName("summon_reinforcement"), method(boss, args -> {
            Location location = chooseZoneLocation(args.arg(2));
            if (location == null) {
                location = support.bossLocation();
            }
            CustomBossEntity reinforcement = CustomSummonPower.summonReinforcement(eliteEntity, location, args.checkjstring(1), args.optint(3, 0));
            return reinforcement == null || reinforcement.getLivingEntity() == null
                    ? LuaValue.NIL
                    : entityTables.createEntityTable(reinforcement.getLivingEntity());
        }));
        boss.set(memberName("summon_projectile"), method(boss, args -> {
            Location origin = support.toLocation(args.arg(2));
            Location destination = support.toLocation(args.arg(3));
            if (origin == null || destination == null || origin.getWorld() == null) {
                return LuaValue.NIL;
            }
            EntityType entityType = support.parseEnum(args.checkjstring(1), EntityType.class, null);
            if (entityType == null) {
                return LuaValue.NIL;
            }
            LuaTable options = args.narg() >= 5 && args.arg(5).istable() ? args.arg(5).checktable() : new LuaTable();
            Vector velocity = destination.toVector().subtract(origin.toVector());
            if (velocity.lengthSquared() > 0) {
                velocity.normalize().multiply(args.optdouble(4, 1.0));
            }
            Entity projectile;
            boolean spawnAtOrigin = options.get("spawn_at_origin").optboolean(false);
            boolean directionOnly = options.get("direction_only").optboolean(false);
            Class<? extends Entity> entityClass = entityType.getEntityClass();
            boolean shouldTrack = options.get("track").optboolean(true);
            if (entityClass != null
                    && Projectile.class.isAssignableFrom(entityClass)
                    && support.bossBody() != null
                    && !spawnAtOrigin) {
                projectile = support.bossBody().launchProjectile(entityClass.asSubclass(Projectile.class), velocity);
                ((Projectile) projectile).setShooter(support.bossBody());
                // Tag immediately after creation, before setting direction which could trigger collision
                if (shouldTrack) EntityTracker.registerProjectileEntity((Projectile) projectile);
                if (projectile instanceof Fireball fireball && velocity.lengthSquared() > 0) {
                    fireball.setDirection(velocity);
                }
            } else {
                projectile = origin.getWorld().spawnEntity(origin, entityType);
                if (projectile instanceof Projectile spawnedProjectile && support.bossBody() != null) {
                    spawnedProjectile.setShooter(support.bossBody());
                }
                // Tag immediately after creation, before setting velocity/direction which could trigger collision
                if (projectile instanceof Projectile trackedProjectile && shouldTrack) {
                    EntityTracker.registerProjectileEntity(trackedProjectile);
                }
                if (velocity.lengthSquared() > 0) {
                    if (projectile instanceof Fireball fireball) {
                        fireball.setDirection(velocity);
                        if (!directionOnly) {
                            projectile.setVelocity(velocity);
                        }
                    } else {
                        projectile.setVelocity(velocity);
                    }
                }
            }
            // Tracked power projectiles share the boss's existing reinforcement lifetime.
            // In particular, an arena reset must not leave its arrows alive after the owner.
            if (projectile instanceof Projectile && shouldTrack) eliteEntity.addReinforcement(projectile);
            applyGenericSpawnOptions(projectile, options);
            if (options.get("on_land").isfunction()) {
                monitorEntityLanding(projectile,
                        options.get("on_land").checkfunction(),
                        options.get("max_ticks").optint(20 * 60 * 5));
            }
            return entityTables.createEntityReferenceTable(projectile);
        }));
        // Entity effect methods (potion, equipment, fire ticks, etc.) are inherited from the base entity table.
        // Only add them if the base was empty (null livingEntity case).
        if (baseBody == null) {
            entityTables.addEntityEffectMethods(boss, null);
        }
        guardBodyCalls(boss);
        support.guardShutdownCalls(boss, "summon_reinforcement", "summon_projectile", "start_tracking_fireball_system",
                "start_zombie_necronomicon", "initialize_shield_wall", "handle_spirit_walk_damage", "add_tag");
        return boss;
    }

    private LuaValue nearbyEliteTables(double radius) {
        LivingEntity source = support.bossBody();
        if (!isAlive(source) || source.getWorld() == null) {
            return new LuaTable();
        }
        try {
            NearbyEliteSelectionPolicy.validateRadius(radius);
        } catch (IllegalArgumentException exception) {
            return LuaValue.argerror(1, exception.getMessage());
        }
        Map<UUID, EliteEntity> byId = new HashMap<>();
        List<NearbyEliteSelectionPolicy.Candidate> candidates = new ArrayList<>();
        Location sourceLocation = source.getLocation();
        double radiusSquared = radius * radius;
        for (LivingEntity living : support.filterEntities(sourceLocation, radius, radius, radius, "living")) {
            EliteEntity candidate = EntityTracker.getEliteMobEntity(living);
            if (candidate == null || candidate == eliteEntity || candidate.getLivingEntity() != living
                    || !candidate.exists() || !candidate.isValid() || !isAlive(living)) {
                continue;
            }
            Location location = living.getLocation();
            if (!sourceLocation.getWorld().equals(location.getWorld())) {
                continue;
            }
            UUID candidateId = candidate.getEliteUUID();
            if (EntityTracker.getEliteMobEntities().get(candidateId) != candidate) {
                continue;
            }
            double dx = location.getX() - sourceLocation.getX();
            double dy = location.getY() - sourceLocation.getY();
            double dz = location.getZ() - sourceLocation.getZ();
            double distanceSquared = dx * dx + dy * dy + dz * dz;
            if (distanceSquared > radiusSquared) {
                continue;
            }
            candidates.add(new NearbyEliteSelectionPolicy.Candidate(
                    candidateId,
                    location.getWorld().getUID(),
                    true,
                    true,
                    distanceSquared));
            byId.put(candidateId, candidate);
        }

        List<NearbyEliteSelectionPolicy.Candidate> selected = NearbyEliteSelectionPolicy.select(
                source.getWorld().getUID(), radius, candidates);
        LuaTable result = new LuaTable();
        int index = 1;
        for (NearbyEliteSelectionPolicy.Candidate selectedCandidate : selected) {
            EliteEntity candidate = byId.get(selectedCandidate.entityId());
            LivingEntity living = candidate == null ? null : candidate.getLivingEntity();
            if (candidate != null
                    && EntityTracker.getEliteMobEntities().get(selectedCandidate.entityId()) == candidate
                    && candidate.exists()
                    && candidate.isValid()
                    && isAlive(living)) {
                result.set(index++, entityTables.createLivingEntityTable(living));
            }
        }
        return result;
    }

    // ── Boss-only helpers ──────────────────────────────────────────────

    // During the death phase these read the boss as it was when it died. A regional boss respawns as
    // the same EliteEntity, so reading the live entity would report its next life.
    private String bossName() {
        LuaPowerSupport.DeathState dead = support.deathState();
        return dead != null ? dead.name() : eliteEntity.getName();
    }

    private double bossHealth() {
        return support.isDeathPhase() ? 0D : eliteEntity.getHealth();
    }

    private double bossMaximumHealth() {
        LuaPowerSupport.DeathState dead = support.deathState();
        return dead != null ? dead.maximumHealth() : eliteEntity.getMaxHealth();
    }

    private int bossLevel() {
        LuaPowerSupport.DeathState dead = support.deathState();
        return dead != null ? dead.level() : eliteEntity.getLevel();
    }

    private int bossDamagerCount() {
        LuaPowerSupport.DeathState dead = support.deathState();
        return dead != null ? dead.damagerCount() : eliteEntity.getDamagers().size();
    }

    private boolean bossHasTag(String tag) {
        LuaPowerSupport.DeathState dead = support.deathState();
        return dead != null ? dead.tags().contains(tag) : eliteEntity.hasTag(tag);
    }

    private Entity resolveBossMountEntity() {
        // A dead boss rides nothing; the live entity's mount may belong to a respawned life.
        if (support.isDeathPhase()) return null;
        if (eliteEntity instanceof CustomBossEntity customBossEntity) {
            Entity mountEntity = customBossEntity.getMountEntity();
            if (mountEntity != null && mountEntity.isValid()) {
                return mountEntity;
            }
        }
        LivingEntity livingEntity = support.bossBody();
        if (livingEntity != null && livingEntity.isInsideVehicle()) {
            Entity vehicle = livingEntity.getVehicle();
            if (vehicle != null && vehicle.isValid()) {
                return vehicle;
            }
        }
        return null;
    }

    private LuaValue getNearbyPlayers(double range) {
        LuaTable results = new LuaTable();
        if (support.bossLocation() == null || support.bossLocation().getWorld() == null) {
            return results;
        }
        int index = 1;
        double rangeSquared = range * range;
        for (Player player : support.bossLocation().getWorld().getPlayers()) {
            if (player.getLocation().distanceSquared(support.bossLocation()) <= rangeSquared) {
                results.set(index++, entityTables.createPlayerTable(player));
            }
        }
        return results;
    }

    private LuaValue getPlayersInZone(LuaValue zoneValue) {
        LuaTable results = new LuaTable();
        Shape shape = support.createShape(zoneValue);
        if (shape == null || support.bossLocation() == null || support.bossLocation().getWorld() == null) {
            return results;
        }
        int index = 1;
        for (Player player : support.bossLocation().getWorld().getPlayers()) {
            if (shape.contains(player)) {
                results.set(index++, entityTables.createPlayerTable(player));
            }
        }
        return results;
    }

    private void spawnParticlesInZone(LuaValue zoneValue, boolean border, LuaTable particle, double coverage) {
        Shape shape = support.createShape(zoneValue);
        if (shape == null) {
            return;
        }
        for (Location location : sampleLocations(shape, border, coverage)) {
            support.spawnParticle(location, particle, particle.get("amount").optint(1));
        }
    }

    private LuaTable buildDirectionalParticles(LuaValue zoneValue, String particleKey, Location anchor, boolean towardAnchor, double speed) {
        LuaTable results = new LuaTable();
        Shape shape = support.createShape(zoneValue);
        if (shape == null || anchor == null) {
            return results;
        }
        int index = 1;
        for (Location location : sampleLocations(shape, false, 0.2)) {
            Vector direction = towardAnchor
                    ? anchor.toVector().subtract(location.toVector())
                    : location.toVector().subtract(anchor.toVector());
            if (direction.lengthSquared() <= 0) {
                continue;
            }
            direction.normalize();
            LuaTable particle = new LuaTable();
            particle.set("location", support.toLocationTable(location));
            particle.set("particle", LuaValue.valueOf(particleKey));
            particle.set("amount", LuaValue.ZERO);
            particle.set("x", LuaValue.valueOf(direction.getX()));
            particle.set("y", LuaValue.valueOf(direction.getY()));
            particle.set("z", LuaValue.valueOf(direction.getZ()));
            particle.set("speed", LuaValue.valueOf(speed));
            results.set(index++, particle);
        }
        return results;
    }

    private void spawnDirectionalParticles(LuaValue particlesValue) {
        if (!particlesValue.istable()) {
            return;
        }
        LuaTable particles = particlesValue.checktable();
        LuaValue key = LuaValue.NIL;
        while (true) {
            Varargs next = particles.next(key);
            key = next.arg1();
            if (key.isnil()) {
                break;
            }
            LuaValue particleValue = next.arg(2);
            if (!particleValue.istable()) {
                continue;
            }
            LuaTable particle = particleValue.checktable();
            support.spawnParticle(support.toLocation(particle.get("location")), particle, particle.get("amount").optint(1));
        }
    }

    private List<Location> sampleLocations(Shape shape, boolean border, double coverage) {
        List<Location> source = border ? shape.getEdgeLocations() : shape.getLocations();
        if (source.isEmpty()) {
            return source;
        }
        double normalizedCoverage = Math.max(0.01, Math.min(1.0, coverage));
        List<Location> sampled = new java.util.ArrayList<>();
        for (Location location : source) {
            if (Math.random() <= normalizedCoverage) {
                sampled.add(location);
            }
        }
        if (sampled.isEmpty()) {
            sampled.add(source.get(0));
        }
        return sampled;
    }

    private Location chooseZoneLocation(LuaValue zoneValue) {
        Shape shape = support.createShape(zoneValue);
        if (shape == null) {
            return support.toLocation(zoneValue);
        }
        List<Location> locations = shape.getLocations();
        if (locations.isEmpty()) {
            return shape.getCenter();
        }
        return locations.get((int) (Math.random() * locations.size()));
    }

    private void applyGenericSpawnOptions(Entity entity, LuaTable options) {
        if (entity instanceof Projectile projectile && options.get("custom_damage").isnumber()) {
            ProjectileTagger.tagProjectileWithCustomDamage(projectile, options.get("custom_damage").todouble());
        }
        if (entity instanceof Projectile projectile && options.get("detonation_power").isstring()) {
            com.magmaguy.elitemobs.combatsystem.EliteProjectile.signExplosiveWithPower(projectile, options.get("detonation_power").tojstring());
        }
        if (entity instanceof Fireball fireball) {
            if (options.get("yield").isnumber()) {
                fireball.setYield((float) options.get("yield").todouble());
            }
            if (!options.get("incendiary").isnil()) {
                fireball.setIsIncendiary(options.get("incendiary").optboolean(true));
            }
        }
        if (!options.get("gravity").isnil()) {
            entity.setGravity(options.get("gravity").optboolean(true));
        }
        if (!options.get("glowing").isnil()) {
            entity.setGlowing(options.get("glowing").optboolean(false));
        }
        if (!options.get("invulnerable").isnil()) {
            entity.setInvulnerable(options.get("invulnerable").optboolean(false));
        }
        if (!options.get("persistent").isnil()) {
            entity.setPersistent(options.get("persistent").optboolean(true));
        }
        int duration = options.get("duration").optint(0);
        if (duration > 0) {
            GameClock.scheduleLater(duration, () -> {
                if (entity.isValid()) {
                    entity.remove();
                }
            });
        }
        String effectName = options.get("effect").optjstring(null);
        if (effectName != null) {
            try {
                entity.playEffect(EntityEffect.valueOf(effectName.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private void monitorEntityLanding(Entity entity, LuaFunction callback, int maxTicks) {
        final int[] taskId = new int[1];
        taskId[0] = taskController.runRepeating(1, 1, new Runnable() {
            private int counter = 0;

            @Override
            public void run() {
                if (!entity.isValid() || entity.isOnGround() || counter > maxTicks) {
                    taskController.cancel(taskId[0]);
                    callbackInvoker.invoke("a launched entity landing callback",
                            callback,
                            support.toLocationTable(entity.getLocation()),
                            entityTables.createEntityReferenceTable(entity));
                    return;
                }
                counter++;
            }
        });
    }

    // ── Small copied helpers ───────────────────────────────────────────

    private boolean isAlive(LivingEntity livingEntity) {
        return livingEntity != null && livingEntity.isValid() && !livingEntity.isDead();
    }

    // ── Death phase ────────────────────────────────────────────────────

    /**
     * Calls that still run after the boss died: reads (get_*, is_*, has_*) and calls that act on
     * the world at the boss's location rather than on its body. Every other boss method does
     * nothing during the death phase.
     */
    private static final Set<String> DEATH_PHASE_CALLS = Set.of(
            "overlaps_box_at_location",
            "shield_wall_is_active",
            "play_sound_at_self",
            "play_sound_at_entity",
            "spawn_particle_at_self",
            "spawn_particles_at_location",
            "spawn_particles_in_zone",
            "spawn_particles_in_zone_border",
            "spawn_particles_with_vector",
            "place_temporary_block",
            "send_message",
            "summon_reinforcement",
            "summon_projectile");

    // The answer for each boss member name, which every boss table asks again. Filled before a script sees the table,
    // so it holds only the names our builders set: guardBodyCalls must stay at the end of build().
    private static final Map<LuaValue, Boolean> RUNS_IN_DEATH_PHASE = new ConcurrentHashMap<>();

    static boolean runsInDeathPhase(String key) {
        return key.startsWith("get_") || key.startsWith("is_") || key.startsWith("has_")
                || DEATH_PHASE_CALLS.contains(key);
    }

    /**
     * Wraps every boss method that acts on the boss's own body so it does nothing once the boss
     * died. The check runs at call time, so a table captured in on_death is covered as well.
     */
    private void guardBodyCalls(LuaTable boss) {
        List<LuaValue> keys = new ArrayList<>();
        LuaValue key = LuaValue.NIL;
        while (true) {
            Varargs next = boss.next(key);
            key = next.arg1();
            if (key.isnil()) break;
            if (key.isstring() && next.arg(2).isfunction() && !RUNS_IN_DEATH_PHASE.computeIfAbsent(key, member -> runsInDeathPhase(member.tojstring()))) {
                keys.add(key);
            }
        }
        for (LuaValue bodyCallKey : keys) {
            LuaValue bodyCall = boss.get(bodyCallKey);
            boss.set(bodyCallKey, new VarArgFunction() {
                @Override
                public Varargs invoke(Varargs args) {
                    if (support.isDeathPhase()) return LuaValue.NIL;
                    return bodyCall.invoke(args);
                }
            });
        }
    }

    private float resolveVolume(Varargs args) {
        if (args.narg() >= 2 && args.arg(2).istable()) {
            return (float) args.arg(2).checktable().get("volume").optdouble(1.0);
        }
        return support.getFloat(args, 2, 1f);
    }

    private float resolvePitch(Varargs args) {
        if (args.narg() >= 2 && args.arg(2).istable()) {
            return (float) args.arg(2).checktable().get("pitch").optdouble(1.0);
        }
        return support.getFloat(args, 3, 1f);
    }

    private Vector patrolOffset(Varargs args) {
        return new Vector(args.checkdouble(1), args.checkdouble(2), args.checkdouble(3));
    }

    // ── Lua method-call boilerplate ────────────────────────────────────

    private VarArgFunction method(LuaTable owner, LuaCallback callback) {
        return new VarArgFunction() {
            @Override
            public Varargs invoke(Varargs args) {
                return callback.invoke(stripMethodSelf(args, owner));
            }
        };
    }

    private Varargs stripMethodSelf(Varargs args, LuaTable owner) {
        if (args.narg() == 0 || !args.arg1().raweq(owner)) return args;
        LuaValue[] stripped = new LuaValue[Math.max(0, args.narg() - 1)];
        for (int index = 2; index <= args.narg(); index++) {
            stripped[index - 2] = args.arg(index);
        }
        return LuaValue.varargsOf(stripped);
    }

    @FunctionalInterface
    private interface LuaCallback {
        Varargs invoke(Varargs args);
    }
}
