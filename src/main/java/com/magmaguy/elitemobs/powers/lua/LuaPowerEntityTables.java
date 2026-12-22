package com.magmaguy.elitemobs.powers.lua;

import com.magmaguy.elitemobs.powers.scripts.TimedScriptStateManager;

import com.magmaguy.easyminecraftgoals.NMSManager;
import com.magmaguy.elitemobs.api.EliteDamageEvent;
import com.magmaguy.elitemobs.api.EliteMobDamagedByEliteMobEvent;
import com.magmaguy.elitemobs.api.EliteMobDamagedByPlayerEvent;
import com.magmaguy.elitemobs.api.EliteMobDamagedEvent;
import com.magmaguy.elitemobs.api.EliteMobSpawnEvent;
import com.magmaguy.elitemobs.api.PlayerDamagedByEliteMobEvent;
import com.magmaguy.elitemobs.api.ScriptZoneEnterEvent;
import com.magmaguy.elitemobs.api.ScriptZoneLeaveEvent;
import com.magmaguy.elitemobs.api.internal.RemovalReason;
import com.magmaguy.elitemobs.combatsystem.antiexploit.PreventMountExploit;
import com.magmaguy.elitemobs.combatsystem.CombatDamageContext;
import com.magmaguy.elitemobs.entitytracker.EntityTracker;
import com.magmaguy.elitemobs.instanced.InstanceEffectPolicy;
import com.magmaguy.elitemobs.events.BossCustomAttackDamage;
import com.magmaguy.elitemobs.mobconstructor.EliteEntity;
import com.magmaguy.magmacore.scripting.ScriptDefinition;
import com.magmaguy.elitemobs.mobconstructor.custombosses.CustomBossEntity;
import com.magmaguy.elitemobs.pathfinding.Navigation;
import com.magmaguy.elitemobs.presentation.actionbar.ActionBarCompositor;
import com.magmaguy.elitemobs.utils.BossBarOrderManager;
import com.magmaguy.elitemobs.utils.GameClock;
import com.magmaguy.magmacore.util.AttributeManager;
import com.magmaguy.magmacore.util.ChatColorConverter;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.Vector;
import com.magmaguy.magmacore.shaded.luaj.vm2.LuaTable;
import com.magmaguy.magmacore.shaded.luaj.vm2.LuaValue;
import com.magmaguy.magmacore.shaded.luaj.vm2.Varargs;
import com.magmaguy.magmacore.shaded.luaj.vm2.lib.VarArgFunction;

import java.util.Objects;
import java.util.IdentityHashMap;
import java.util.Collections;
import java.util.Map;
import java.util.Set;

import static com.magmaguy.magmacore.scripting.tables.LuaTableSupport.memberName;

/**
 * Creates Lua tables for entities (boss, player, living entity, generic entity)
 * and events.
 * <p>
 * The boss table is built by {@link LuaBossTableBuilder} (delegated via
 * {@link #createBossTable()}).
 */
final class LuaPowerEntityTables {

    private final ScriptDefinition definition;
    private final EliteEntity eliteEntity;
    private final LuaPowerSupport support;
    private final LuaPowerScriptApi.OwnedTaskController taskController;
    private final LuaPowerScriptApi.CallbackInvoker callbackInvoker;
    private final LuaBossTableBuilder bossTableBuilder;
    private static final Map<EliteEntity, LuaPowerEntityTables> healingOwners = new IdentityHashMap<>();
    private final Set<EliteEntity> healingTargets = Collections.newSetFromMap(new IdentityHashMap<>());

    LuaPowerEntityTables(ScriptDefinition definition,
                         EliteEntity eliteEntity,
                         LuaPowerSupport support,
                         LuaPowerScriptApi.OwnedTaskController taskController,
                         LuaPowerScriptApi.CallbackInvoker callbackInvoker) {
        this.definition = definition;
        this.eliteEntity = eliteEntity;
        this.support = support;
        this.taskController = taskController;
        this.callbackInvoker = callbackInvoker;
        this.bossTableBuilder = new LuaBossTableBuilder(definition, eliteEntity, support, this, taskController, callbackInvoker);
        taskController.ownCleanup(() -> {
            TimedScriptStateManager.releaseOwner(this);
            for (EliteEntity target : healingTargets) {
                if (healingOwners.remove(target, this)) target.setHealing(false);
            }
            healingTargets.clear();
        });
    }

    // ── Boss table (delegated to LuaBossTableBuilder) ──────────────────

    LuaTable createBossTable() {
        return bossTableBuilder.build();
    }

    // ── Event table ────────────────────────────────────────────────────

    LuaTable createEventTable(Event event) {
        LuaTable eventTable = new LuaTable();
        if (event instanceof EliteMobDamagedByPlayerEvent playerDamage) {
            eventTable.set("entity", createEntityTable(playerDamage.getEliteMobEntity().getLivingEntity()));
            eventTable.set("is_damage_transfer", LuaValue.valueOf(CombatDamageContext.isDamageTransferActive()));
            eventTable.set("transfer_damage", method(eventTable, args -> {
                Entity target = support.resolveEntityReference(args.arg1());
                double amount = args.checkdouble(2);
                if (!Double.isFinite(amount) || amount < 0) throw new IllegalArgumentException("Invalid transferred damage");
                if (CombatDamageContext.isDamageTransferActive() || playerDamage.isCancelled() || amount == 0)
                    return LuaValue.FALSE;
                if (!(target instanceof LivingEntity living) || !isAlive(living)
                        || !InstanceEffectPolicy.canAffect(eliteEntity, living)
                        || target.equals(playerDamage.getEliteMobEntity().getLivingEntity())) return LuaValue.FALSE;
                EliteEntity recipient = EntityTracker.getEliteMobEntity(living);
                if (recipient == null) throw new IllegalArgumentException("Damage transfers require an elite recipient");
                int previousTicks = NMSManager.getAdapter().getDamageCooldownTicks(living);
                double previousDamage = living.getLastDamage();
                try {
                    NMSManager.getAdapter().setDamageCooldownTicks(living, 0);
                    CombatDamageContext.runPlayerToEliteTransfer(() -> living.damage(amount, playerDamage.getPlayer()));
                } finally {
                    if (isAlive(living)) {
                        NMSManager.getAdapter().setDamageCooldownTicks(living, previousTicks);
                        living.setLastDamage(previousDamage);
                    }
                }
                return LuaValue.TRUE;
            }));
        }
        if (event instanceof EliteDamageEvent eliteDamageEvent) {
            eventTable.set("damage_amount", LuaValue.valueOf(eliteDamageEvent.getDamage()));
            eventTable.set("get_damage_amount", new VarArgFunction() {
                @Override public Varargs invoke(Varargs args) { return LuaValue.valueOf(eliteDamageEvent.getDamage()); }
            });
            if (event instanceof EliteMobDamagedEvent eliteMobDamagedEvent) {
                eventTable.set("damage_cause", LuaValue.valueOf(eliteMobDamagedEvent.getEntityDamageEvent().getCause().name()));
            } else if (event instanceof EliteMobDamagedByPlayerEvent eliteMobDamagedByPlayerEvent) {
                eventTable.set("damage_cause", LuaValue.valueOf(eliteMobDamagedByPlayerEvent.getEntityDamageByEntityEvent().getCause().name()));
            } else if (event instanceof EliteMobDamagedByEliteMobEvent eliteMobDamagedByEliteMobEvent) {
                eventTable.set("damage_cause", LuaValue.valueOf(eliteMobDamagedByEliteMobEvent.getEntityDamageByEntityEvent().getCause().name()));
            } else if (event instanceof PlayerDamagedByEliteMobEvent playerDamagedByEliteMobEvent) {
                eventTable.set("damage_cause", LuaValue.valueOf(playerDamagedByEliteMobEvent.getEntityDamageByEntityEvent().getCause().name()));
            }
            eventTable.set("cancel_event", new VarArgFunction() {
                @Override
                public Varargs invoke(Varargs args) {
                    eliteDamageEvent.setCancelled(true);
                    return LuaValue.NIL;
                }
            });
            eventTable.set("set_damage_amount", new VarArgFunction() {
                @Override
                public Varargs invoke(Varargs args) {
                    eliteDamageEvent.setDamage(args.checkdouble(1));
                    return LuaValue.NIL;
                }
            });
            eventTable.set("multiply_damage_amount", new VarArgFunction() {
                @Override
                public Varargs invoke(Varargs args) {
                    eliteDamageEvent.setDamage(eliteDamageEvent.getDamage() * args.checkdouble(1));
                    return LuaValue.NIL;
                }
            });
            EntityDamageByEntityEvent entityDamageByEntityEvent = null;
            if (event instanceof EliteMobDamagedEvent eliteMobDamagedEvent
                    && eliteMobDamagedEvent.getEntityDamageEvent() instanceof EntityDamageByEntityEvent damageByEntityEvent) {
                entityDamageByEntityEvent = damageByEntityEvent;
            } else if (event instanceof EliteMobDamagedByPlayerEvent eliteMobDamagedByPlayerEvent) {
                entityDamageByEntityEvent = eliteMobDamagedByPlayerEvent.getEntityDamageByEntityEvent();
            } else if (event instanceof EliteMobDamagedByEliteMobEvent eliteMobDamagedByEliteMobEvent) {
                entityDamageByEntityEvent = eliteMobDamagedByEliteMobEvent.getEntityDamageByEntityEvent();
            } else if (event instanceof PlayerDamagedByEliteMobEvent playerDamagedByEliteMobEvent) {
                entityDamageByEntityEvent = playerDamagedByEliteMobEvent.getEntityDamageByEntityEvent();
            }
            if (entityDamageByEntityEvent != null) {
                Entity damager = entityDamageByEntityEvent.getDamager();
                eventTable.set("damager", damager == null ? LuaValue.NIL : createEntityReferenceTable(damager));
                if (damager instanceof org.bukkit.entity.Projectile projectile) {
                    eventTable.set("projectile", createEntityReferenceTable(projectile));
                }
            }
        } else if (event instanceof Cancellable cancellable) {
            eventTable.set("cancel_event", new VarArgFunction() {
                @Override
                public Varargs invoke(Varargs args) {
                    cancellable.setCancelled(true);
                    return LuaValue.NIL;
                }
            });
        }
        if (event instanceof EliteMobSpawnEvent spawnEvent) {
            eventTable.set("spawn_reason", LuaValue.valueOf(spawnEvent.getReason().name()));
        }
        if (event instanceof com.magmaguy.elitemobs.api.EliteMobDeathEvent deathEvent) {
            eventTable.set("entity", createEntityReferenceTable(deathEvent.getEntity()));
        }
        if (event instanceof com.magmaguy.elitemobs.api.EliteMobRemoveEvent removeEvent) {
            eventTable.set("reason", LuaValue.valueOf(removeEvent.getRemovalReason().name()));
        }
        if (event instanceof ScriptZoneEnterEvent zoneEnterEvent) {
            eventTable.set("entity", createEntityTable(zoneEnterEvent.getEntity()));
        } else if (event instanceof ScriptZoneLeaveEvent zoneLeaveEvent) {
            eventTable.set("entity", createEntityTable(zoneLeaveEvent.getEntity()));
        }
        return eventTable;
    }

    // ── Entity tables ──────────────────────────────────────────────────

    LuaTable createEntityTable(LivingEntity livingEntity) {
        return livingEntity instanceof Player player ? createPlayerTable(player) : createLivingEntityTable(livingEntity);
    }

    LuaValue createEntityReferenceTable(Entity entity) {
        if (entity instanceof LivingEntity livingEntity) {
            return createEntityTable(livingEntity);
        }
        LuaTable table = new LuaTable();
        table.set(memberName("name"), LuaValue.valueOf(entity.getName()));
        table.set(memberName("uuid"), LuaValue.valueOf(entity.getUniqueId().toString()));
        table.rawset(memberName("__bukkit_uuid"), LuaValue.valueOf(entity.getUniqueId().toString()));
        table.set(memberName("entity_type"), LuaValue.valueOf(entity.getType().name()));
        table.set(memberName("is_player"), LuaValue.FALSE);
        table.set(memberName("is_elite"), LuaValue.FALSE);
        table.set(memberName("is_mount"), LuaValue.FALSE);
        table.set(memberName("is_valid"), method(table, args -> LuaValue.valueOf(entity.isValid())));
        addVehicleMethods(table, entity);
        table.set(memberName("current_location"), support.toLocationTable(entity.getLocation()));
        table.set(memberName("get_location"), method(table, args -> support.toLocationTable(entity.getLocation())));
        table.set(memberName("get_velocity"), method(table, args -> support.toVectorTable(entity.getVelocity())));
        table.set(memberName("is_on_ground"), method(table, args -> LuaValue.valueOf(entity.isOnGround())));
        table.set(memberName("teleport_to_location"), method(table, args -> {
            Location destination = support.toLocation(args.arg1());
            if (destination != null) entity.teleport(destination);
            return LuaValue.NIL;
        }));
        table.set(memberName("set_velocity_vector"), method(table, args -> {
            Vector velocity = support.toVector(args.arg1());
            if (velocity != null) {
                entity.setVelocity(velocity);
            }
            return LuaValue.NIL;
        }));
        table.set(memberName("set_direction_vector"), method(table, args -> {
            Vector direction = support.toVector(args.arg1());
            if (direction != null && entity instanceof org.bukkit.entity.Fireball fireball) {
                fireball.setDirection(direction);
            }
            return LuaValue.NIL;
        }));
        table.set(memberName("set_yield"), method(table, args -> {
            if (entity instanceof org.bukkit.entity.Fireball fireball) {
                fireball.setYield((float) args.checkdouble(1));
            }
            return LuaValue.NIL;
        }));
        table.set(memberName("set_gravity"), method(table, args -> {
            entity.setGravity(args.checkboolean(1));
            return LuaValue.NIL;
        }));
        table.set(memberName("detonate"), method(table, args -> {
            if (entity instanceof org.bukkit.entity.Firework firework) {
                firework.detonate();
            }
            return LuaValue.NIL;
        }));
        table.set(memberName("remove"), method(table, args -> {
            com.magmaguy.elitemobs.powers.scripts.ScriptListener.forgetFallingEntity(entity);
            entity.remove();
            return LuaValue.NIL;
        }));
        table.set(memberName("unregister"), method(table, args -> {
            EntityTracker.unregister(entity,
                    support.parseEnum(args.optjstring(1, "OTHER"), RemovalReason.class, RemovalReason.OTHER));
            return LuaValue.NIL;
        }));
        return table;
    }

    // ── Player table ───────────────────────────────────────────────────

    /**
     * Heals a player or other non-elite up to its current maximum health, which counts gear,
     * effects and other modifiers; the base value alone would cut boosted players down.
     */
    static void restoreNonEliteHealth(LivingEntity livingEntity, double amount) {
        if (!Double.isFinite(amount) || amount <= 0) return;
        AttributeInstance maxHealthAttribute = livingEntity.getAttribute(Attribute.MAX_HEALTH);
        double maxHealth = maxHealthAttribute != null ? maxHealthAttribute.getValue()
                : AttributeManager.getAttributeBaseValue(livingEntity, "generic_max_health");
        double current = livingEntity.getHealth();
        if (Double.isFinite(maxHealth) && current < maxHealth)
            livingEntity.setHealth(Math.min(maxHealth, current + amount));
    }

    private Vector facingDirection(Location location, LuaValue target) {
        // A location also contains its own facing vector. Turn towards its position instead.
        if (target.istable() && (target.get("world").isstring() || target.get("current_location").istable())) {
            Location destination = support.toLocation(target);
            if (destination == null || location.getWorld() == null
                    || !location.getWorld().equals(destination.getWorld())) return null;
            return destination.toVector().subtract(location.toVector());
        }
        return support.toVector(target);
    }

    LuaTable createPlayerTable(Player player) {
        LuaTable table = createLivingEntityTable(player);
        table.set(memberName("teleport_in_match"), method(table, args -> LuaValue.valueOf(support.teleportInMatch(player, args))));
        table.set(memberName("set_match_facing"), method(table, args ->
                LuaValue.valueOf(support.faceInMatch(player, facingDirection(player.getLocation(), args.arg1())))));
        table.set(memberName("send_message"), method(table, args -> {
            player.sendMessage(ChatColorConverter.convert(args.checkjstring(1)));
            return LuaValue.NIL;
        }));
        table.set(memberName("show_action_bar"), method(table, args -> {
            ActionBarCompositor.show(player, ActionBarCompositor.Source.LUA,
                    ChatColorConverter.convert(args.checkjstring(1)));
            return LuaValue.NIL;
        }));
        table.set(memberName("show_title"), method(table, args -> {
            player.sendTitle(ChatColorConverter.convert(args.checkjstring(1)),
                    ChatColorConverter.convert(args.optjstring(2, "")),
                    args.optint(3, 10),
                    args.optint(4, 40),
                    args.optint(5, 10));
            return LuaValue.NIL;
        }));
        VarArgFunction showBossBar = method(table, args -> {
            String title = ChatColorConverter.convert(args.checkjstring(1));
            BarColor color = support.parseEnum(args.optjstring(2, "WHITE"), BarColor.class, BarColor.WHITE);
            BarStyle style = support.parseEnum(args.optjstring(3, "SOLID"), BarStyle.class, BarStyle.SOLID);
            int duration = args.optint(4, 40);
            BossBar bossBar = Bukkit.createBossBar(title, color, style);
            BossBarOrderManager.show(player, bossBar);
            if (duration > 0) {
                GameClock.scheduleLater(duration, () -> {
                    BossBarOrderManager.hide(player, bossBar);
                    bossBar.removeAll();
                });
            }
            return LuaValue.NIL;
        });
        table.set(memberName("show_boss_bar"), showBossBar);
        VarArgFunction runCommand = method(table, args -> {
            player.performCommand(args.checkjstring(1));
            return LuaValue.NIL;
        });
        table.set(memberName("run_command"), runCommand);
        table.set(memberName("game_mode"), LuaValue.valueOf(player.getGameMode().name()));
        support.guardShutdownCalls(table, "run_command", "show_boss_bar");
        return table;
    }

    // ── Living entity table ────────────────────────────────────────────

    LuaTable createLivingEntityTable(LivingEntity livingEntity) {
        LuaTable entity = new LuaTable();
        entity.set(memberName("name"), LuaValue.valueOf(livingEntity.getName()));
        entity.set(memberName("uuid"), LuaValue.valueOf(livingEntity.getUniqueId().toString()));
        entity.rawset(memberName("__bukkit_uuid"), LuaValue.valueOf(livingEntity.getUniqueId().toString()));
        entity.set(memberName("entity_type"), LuaValue.valueOf(livingEntity.getType().name()));
        entity.set(memberName("is_player"), LuaValue.valueOf(livingEntity instanceof Player));
        entity.set(memberName("is_monster"), LuaValue.valueOf(livingEntity instanceof Monster));
        EliteEntity trackedElite = resolveElite(livingEntity);
        entity.set(memberName("is_elite"), LuaValue.valueOf(trackedElite != null));
        entity.set(memberName("is_mount"), LuaValue.valueOf(trackedElite instanceof CustomBossEntity customBossEntity && customBossEntity.isMount()));
        entity.set(memberName("is_valid"), LuaValue.valueOf(livingEntity.isValid()));
        addVehicleMethods(entity, livingEntity);
        entity.set(memberName("is_alive"), method(entity, args -> LuaValue.valueOf(isAlive(livingEntity))));
        entity.set(memberName("is_ai_enabled"), method(entity, args -> {
            EliteEntity elite = resolveElite(livingEntity);
            return LuaValue.valueOf(elite == null ? livingEntity.hasAI() : elite.isAIEnabled());
        }));
        entity.set(memberName("is_frozen"), method(entity, args -> {
            EliteEntity elite = resolveElite(livingEntity);
            if (elite instanceof CustomBossEntity customBoss) {
                return LuaValue.valueOf(customBoss.getCustomBossesConfigFields().isFrozen());
            }
            return LuaValue.FALSE;
        }));
        entity.set(memberName("health"), LuaValue.valueOf(livingEntity.getHealth()));
        entity.set(memberName("maximum_health"), LuaValue.valueOf(Objects.requireNonNull(livingEntity.getAttribute(Attribute.MAX_HEALTH)).getValue()));
        entity.set(memberName("current_location"), support.toLocationTable(livingEntity.getLocation()));
        entity.set(memberName("get_location"), method(entity, args -> support.toLocationTable(livingEntity.getLocation())));
        entity.set(memberName("get_eye_location"), method(entity, args -> support.toLocationTable(livingEntity.getEyeLocation())));
        entity.set(memberName("get_height"), method(entity, args -> LuaValue.valueOf(livingEntity.getHeight())));
        entity.set(memberName("get_health"), method(entity, args -> LuaValue.valueOf(livingEntity.getHealth())));
        entity.set(memberName("get_maximum_health"), method(entity, args -> {
            AttributeInstance maxHealth = livingEntity.getAttribute(Attribute.MAX_HEALTH);
            return LuaValue.valueOf(maxHealth == null ? 0 : maxHealth.getValue());
        }));
        entity.set(memberName("get_velocity"), method(entity, args -> support.toVectorTable(livingEntity.getVelocity())));
        entity.set(memberName("deal_damage"), method(entity, args -> {
            livingEntity.damage(args.checkdouble(1));
            return LuaValue.NIL;
        }));
        entity.set(memberName("deal_custom_damage"), method(entity, args -> {
            if (eliteEntity.getLivingEntity() != null) {
                BossCustomAttackDamage.dealCustomDamage(eliteEntity.getLivingEntity(), livingEntity, args.checkdouble(1));
            }
            return LuaValue.NIL;
        }));
        entity.set(memberName("deal_damage_from_boss"), method(entity, args -> {
            if (eliteEntity.getLivingEntity() != null) {
                livingEntity.damage(args.checkdouble(1), eliteEntity.getLivingEntity());
            }
            return LuaValue.NIL;
        }));
        entity.set(memberName("restore_health"), method(entity, args -> {
            double amount = args.checkdouble(1);
            EliteEntity healTargetElite = EntityTracker.getEliteMobEntity(livingEntity);
            if (healTargetElite != null) {
                healTargetElite.heal(amount);
            } else {
                restoreNonEliteHealth(livingEntity, amount);
            }
            return LuaValue.NIL;
        }));
        entity.set(memberName("play_sound_at_entity"), method(entity, args -> {
            support.playSound(livingEntity.getLocation(), args.checkjstring(1), resolveVolume(args), resolvePitch(args));
            return LuaValue.NIL;
        }));
        entity.set(memberName("play_sound_at_self"), method(entity, args -> {
            support.playSound(livingEntity.getLocation(), args.checkjstring(1), resolveVolume(args), resolvePitch(args));
            return LuaValue.NIL;
        }));
        entity.set(memberName("spawn_particle_at_self"), method(entity, args -> {
            support.spawnParticle(livingEntity.getLocation(), args.arg(1), args.optint(2, 1));
            return LuaValue.NIL;
        }));
        entity.set(memberName("spawn_particles_at_location"), method(entity, args -> {
            support.spawnParticle(support.toLocation(args.arg1()), support.toParticleSpec(args), args.optint(3, 1));
            return LuaValue.NIL;
        }));
        entity.set(memberName("teleport_to_location"), method(entity, args -> {
            Location destination = support.toLocation(args.arg1());
            if (destination != null) livingEntity.teleport(destination);
            return LuaValue.NIL;
        }));
        entity.set(memberName("set_velocity_vector"), method(entity, args -> {
            Vector velocity = support.toVector(args.arg1());
            if (velocity != null) {
                livingEntity.setVelocity(velocity);
            }
            return LuaValue.NIL;
        }));
        entity.set(memberName("set_gravity"), method(entity, args -> {
            livingEntity.setGravity(args.checkboolean(1));
            return LuaValue.NIL;
        }));
        entity.set(memberName("is_on_ground"), method(entity, args -> LuaValue.valueOf(livingEntity.isOnGround())));
        entity.set(memberName("apply_push_vector"), method(entity, args -> {
            Vector velocity = support.toVector(args.arg1());
            boolean additive = args.optboolean(2, false);
            int delay = args.optint(3, 1);
            if (velocity == null) {
                return LuaValue.NIL;
            }
            GameClock.scheduleLater(delay, () -> {
                if (!livingEntity.isValid()) {
                    return;
                }
                livingEntity.setVelocity(additive ? livingEntity.getVelocity().add(velocity) : velocity);
            });
            return LuaValue.NIL;
        }));
        entity.set(memberName("set_custom_name"), method(entity, args -> {
            livingEntity.setCustomName(ChatColorConverter.convert(args.checkjstring(1)));
            return LuaValue.NIL;
        }));
        entity.set(memberName("set_name"), method(entity, args -> {
            EliteEntity namedElite = EntityTracker.getEliteMobEntity(livingEntity);
            if (!livingEntity.isValid() || (namedElite != null && namedElite.getLivingEntity() != livingEntity))
                return LuaValue.NIL;
            if (namedElite != null) return LuaValue.valueOf(namedElite.rename(args.checkjstring(1)));
            String name = ChatColorConverter.convert(args.checkjstring(1));
            livingEntity.setCustomName(name);
            return LuaValue.valueOf(name);
        }));
        entity.set(memberName("reset_custom_name"), method(entity, args -> {
            EliteEntity namedElite = EntityTracker.getEliteMobEntity(livingEntity);
            // Any other mob's name is unknown here, and one without a name must not get one.
            if (namedElite != null) livingEntity.setCustomName(namedElite.getName());
            return LuaValue.NIL;
        }));
        entity.set(memberName("set_custom_name_visible"), method(entity, args -> {
            livingEntity.setCustomNameVisible(args.checkboolean(1));
            return LuaValue.NIL;
        }));
        entity.set(memberName("set_ai_enabled"), method(entity, args -> {
            applyAiState(livingEntity, args.checkboolean(1), args.optint(2, 0));
            return LuaValue.NIL;
        }));
        entity.set(memberName("set_awareness_enabled"), method(entity, args -> {
            if (livingEntity instanceof Mob mob) {
                boolean aware = args.checkboolean(1);
                int duration = args.optint(2, 0);
                if (!aware || !TimedScriptStateManager.releaseProperty(this, mob.getUniqueId(), "mob_aware"))
                    TimedScriptStateManager.applyOwned(this, mob.getUniqueId(), "mob_aware", aware, duration,
                            () -> { EliteEntity owner = resolveElite(mob); return owner == null ? mob.isAware() : owner.isAware(); },
                            value -> setAwarenessState(mob, value));
            }
            return LuaValue.NIL;
        }));
        entity.set(memberName("face_direction_or_location"), method(entity, args -> {
            Location location = livingEntity.getLocation();
            Vector direction = facingDirection(location, args.arg1());
            if (direction != null && direction.lengthSquared() > 0) {
                location.setDirection(direction);
                livingEntity.teleport(location);
            }
            return LuaValue.NIL;
        }));
        entity.set(memberName("play_model_animation"), method(entity, args -> {
            EliteEntity entityRef = EntityTracker.getEliteMobEntity(livingEntity);
            if (entityRef instanceof CustomBossEntity customBossEntity && customBossEntity.getCustomModel() != null) {
                customBossEntity.getCustomModel().playAnimationByName(args.checkjstring(1));
            }
            return LuaValue.NIL;
        }));
        entity.set(memberName("set_scale"), method(entity, args -> {
            double scale = args.checkdouble(1);
            int duration = args.optint(2, 0);
            AttributeInstance attribute = AttributeManager.getAttributeInstance(livingEntity, "generic_scale");
            if (attribute != null) {
                TimedScriptStateManager.applyOwned(this, livingEntity.getUniqueId(), "generic_scale", scale, duration,
                        attribute::getBaseValue, attribute::setBaseValue);
            }
            return LuaValue.NIL;
        }));
        entity.set(memberName("set_invulnerable"), method(entity, args -> {
            TimedScriptStateManager.applyInvulnerability(this, livingEntity, args.checkboolean(1), args.optint(2, 0));
            return LuaValue.NIL;
        }));
        // Plain entities a script spawned; players and elites have their own lifecycles.
        entity.set(memberName("remove"), method(entity, args -> {
            if (livingEntity instanceof Player || EntityTracker.getEliteMobEntity(livingEntity) != null) return LuaValue.FALSE;
            livingEntity.remove();
            return LuaValue.TRUE;
        }));
        entity.set(memberName("set_invisible"), method(entity, args -> {
            livingEntity.setInvisible(args.checkboolean(1));
            return LuaValue.NIL;
        }));
        entity.set(memberName("set_silent"), method(entity, args -> {
            livingEntity.setSilent(args.checkboolean(1));
            return LuaValue.NIL;
        }));
        if (livingEntity instanceof org.bukkit.entity.ArmorStand armorStand) {
            entity.set(memberName("set_marker"), method(entity, args -> {
                armorStand.setMarker(args.checkboolean(1));
                return LuaValue.NIL;
            }));
            entity.set(memberName("set_small"), method(entity, args -> {
                armorStand.setSmall(args.checkboolean(1));
                return LuaValue.NIL;
            }));
            entity.set(memberName("set_base_plate"), method(entity, args -> {
                armorStand.setBasePlate(args.checkboolean(1));
                return LuaValue.NIL;
            }));
            entity.set(memberName("set_arms"), method(entity, args -> {
                armorStand.setArms(args.checkboolean(1));
                return LuaValue.NIL;
            }));
        }
        entity.set(memberName("remove_elite"), method(entity, args -> {
            EliteEntity entityRef = EntityTracker.getEliteMobEntity(livingEntity);
            if (entityRef != null && !entityRef.isDying() && !entityRef.isBeingRemoved()) {
                entityRef.remove(RemovalReason.OTHER);
            }
            return LuaValue.NIL;
        }));
        entity.set(memberName("is_healing"), method(entity, args -> {
            EliteEntity entityRef = resolveElite(livingEntity);
            return LuaValue.valueOf(entityRef != null && entityRef.isHealing());
        }));
        entity.set(memberName("set_healing"), method(entity, args -> {
            EliteEntity entityRef = resolveElite(livingEntity);
            if (entityRef != null) {
                boolean healing = args.checkboolean(1);
                if (healing && !entityRef.isHealing()) {
                    healingOwners.put(entityRef, this);
                    healingTargets.add(entityRef);
                    entityRef.setHealing(true);
                } else if (!healing && healingOwners.remove(entityRef, this)) {
                    healingTargets.remove(entityRef);
                    entityRef.setHealing(false);
                }
            }
            return LuaValue.NIL;
        }));
        entity.set(memberName("navigate_to_location"), method(entity, args -> {
            EliteEntity entityRef = resolveElite(livingEntity);
            if (entityRef instanceof CustomBossEntity customBossEntity) {
                Location destination = support.toLocation(args.arg1());
                if (destination != null) {
                    Navigation.navigateTo(customBossEntity, args.optdouble(2, 1.0), destination, args.optboolean(3, false), args.optint(4, 0));
                }
            }
            return LuaValue.NIL;
        }));
        entity.set(memberName("add_tag"), method(entity, args -> {
            support.applyTag(livingEntity, args.checkjstring(1), true);
            scheduleTagRemoval(livingEntity, args.optint(2, 0), args.checkjstring(1));
            return LuaValue.NIL;
        }));
        entity.set(memberName("remove_tag"), method(entity, args -> {
            support.applyTag(livingEntity, args.checkjstring(1), false);
            return LuaValue.NIL;
        }));
        entity.set(memberName("has_tag"), method(entity, args -> LuaValue.valueOf(support.hasTag(livingEntity, args.checkjstring(1)))));
        entity.set(memberName("push_relative_to"), method(entity, args -> {
            Location source = support.toLocation(args.arg1());
            if (source == null || !livingEntity.isValid()) {
                return LuaValue.NIL;
            }
            Vector relativePush = livingEntity.getLocation().toVector().subtract(source.toVector());
            if (relativePush.lengthSquared() > 0) {
                relativePush.normalize().multiply(args.optdouble(2, 1.0));
            }
            relativePush.add(new Vector(args.optdouble(3, 0), args.optdouble(4, 0), args.optdouble(5, 0)));
            livingEntity.setVelocity(relativePush);
            return LuaValue.NIL;
        }));
        entity.set(memberName("overlaps_box_at_location"), method(entity, args -> {
            Location center = support.toLocation(args.arg1());
            if (center == null) {
                return LuaValue.FALSE;
            }
            double halfX = args.optdouble(2, 0.5);
            double halfY = args.optdouble(3, halfX);
            double halfZ = args.optdouble(4, halfX);
            return LuaValue.valueOf(livingEntity.getBoundingBox().overlaps(
                    new Vector(center.getX() - halfX, center.getY() - halfY, center.getZ() - halfZ),
                    new Vector(center.getX() + halfX, center.getY() + halfY, center.getZ() + halfZ)));
        }));
        addEntityEffectMethods(entity, livingEntity);
        // Mob behaviors, which FreeMinecraftModels runs: override_ai, restore_ai and ai_overridden.
        com.magmaguy.elitemobs.scripting.FreeMinecraftModelsMobBehaviors.addTo(entity, livingEntity);
        support.guardShutdownCalls(entity, "apply_push_vector", "add_tag", "place_temporary_block", "override_ai");
        return entity;
    }

    // ── Shared helpers (package-private for LuaBossTableBuilder) ──────

    private void addVehicleMethods(LuaTable entityTable, Entity entity) {
        entityTable.set(memberName("is_inside_vehicle"), method(entityTable, args -> LuaValue.valueOf(entity.isInsideVehicle())));
        entityTable.set(memberName("has_vehicle"), method(entityTable, args -> LuaValue.valueOf(entity.getVehicle() != null)));
        entityTable.set(memberName("get_vehicle"), method(entityTable, args -> {
            Entity vehicle = entity.getVehicle();
            return vehicle == null ? LuaValue.NIL : createEntityReferenceTable(vehicle);
        }));
        entityTable.set(memberName("set_vehicle"), method(entityTable, args -> {
            Entity vehicle = support.resolveEntityReference(args.arg1());
            return LuaValue.valueOf(mountPassenger(vehicle, entity));
        }));
        entityTable.set(memberName("leave_vehicle"), method(entityTable, args -> LuaValue.valueOf(entity.leaveVehicle())));
        entityTable.set(memberName("has_passengers"), method(entityTable, args -> LuaValue.valueOf(!entity.getPassengers().isEmpty())));
        entityTable.set(memberName("get_passenger_count"), method(entityTable, args -> LuaValue.valueOf(entity.getPassengers().size())));
        entityTable.set(memberName("get_passengers"), method(entityTable, args -> {
            LuaTable passengers = new LuaTable();
            int index = 1;
            for (Entity passenger : entity.getPassengers()) {
                passengers.set(index++, createEntityReferenceTable(passenger));
            }
            return passengers;
        }));
        entityTable.set(memberName("add_passenger"), method(entityTable, args -> {
            Entity passenger = support.resolveEntityReference(args.arg1());
            return LuaValue.valueOf(mountPassenger(entity, passenger));
        }));
        entityTable.set(memberName("remove_passenger"), method(entityTable, args -> {
            Entity passenger = support.resolveEntityReference(args.arg1());
            return LuaValue.valueOf(passenger != null && entity.removePassenger(passenger));
        }));
        entityTable.set(memberName("eject_passengers"), method(entityTable, args -> LuaValue.valueOf(entity.eject())));
    }

    boolean mountPassenger(Entity vehicle, Entity passenger) {
        return PreventMountExploit.addPassenger(vehicle, passenger);
    }

    private boolean isAlive(LivingEntity livingEntity) {
        return livingEntity != null && livingEntity.isValid() && !livingEntity.isDead();
    }

    void applyAiState(LivingEntity livingEntity, boolean targetValue, int duration) {
        if (livingEntity == null) return;
        if (targetValue && TimedScriptStateManager.releaseProperty(this, livingEntity.getUniqueId(), "mob_ai")) return;
        TimedScriptStateManager.applyOwned(this, livingEntity.getUniqueId(), "mob_ai", targetValue, duration,
                () -> { EliteEntity owner = resolveElite(livingEntity); return owner == null ? livingEntity.hasAI() : owner.isAIEnabled(); },
                value -> setAiState(livingEntity, value));
    }

    private void setAiState(LivingEntity livingEntity, boolean enabled) {
        EliteEntity elite = resolveElite(livingEntity);
        if (elite == null) livingEntity.setAI(enabled);
        else elite.setAIEnabled(enabled);
    }

    private void setAwarenessState(Mob mob, boolean aware) {
        EliteEntity elite = resolveElite(mob);
        if (elite == null) mob.setAware(aware);
        else elite.setAware(aware);
    }

    private EliteEntity resolveElite(LivingEntity body) {
        // Bootstrap and on_spawn run before the accepted actor enters EntityTracker.
        if (eliteEntity.getLivingEntity() == body || eliteEntity.getUnsyncedLivingEntity() == body)
            return eliteEntity;
        return EntityTracker.getEliteMobEntity(body);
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

    void scheduleTagRemoval(LivingEntity livingEntity, int duration, String tag) {
        if (livingEntity == null || duration <= 0) {
            return;
        }
        GameClock.scheduleLater(duration, () -> {
            if (livingEntity.isValid()) {
                support.applyTag(livingEntity, tag, false);
            }
        });
    }

    void addEntityEffectMethods(LuaTable entityTable, LivingEntity livingEntity) {
        entityTable.set(memberName("apply_potion_effect"), method(entityTable, args -> {
            support.applyPotionEffect(livingEntity, args.checkjstring(1), args.checkint(2), args.optint(3, 0));
            return LuaValue.NIL;
        }));
        entityTable.set(memberName("set_equipment"), method(entityTable, args -> {
            if (livingEntity == null || livingEntity.getEquipment() == null) {
                return LuaValue.NIL;
            }
            EquipmentSlot slot = support.parseEnum(args.checkjstring(1), EquipmentSlot.class, null);
            Material material = support.parseMaterial(args.checkjstring(2));
            if (slot == null || material == null) {
                return LuaValue.NIL;
            }
            ItemStack itemStack = new ItemStack(material);
            LuaTable options = args.narg() >= 3 && args.arg(3).istable() ? args.arg(3).checktable() : new LuaTable();
            if (options.get("enchantments").istable()) {
                LuaTable enchantments = options.get("enchantments").checktable();
                LuaValue key = LuaValue.NIL;
                while (true) {
                    Varargs next = enchantments.next(key);
                    key = next.arg1();
                    if (key.isnil()) {
                        break;
                    }
                    if (!next.arg(2).istable()) {
                        continue;
                    }
                    LuaTable enchantmentSpec = next.arg(2).checktable();
                    Enchantment enchantment = Enchantment.getByName(enchantmentSpec.get("type").optjstring("").toUpperCase(java.util.Locale.ROOT));
                    if (enchantment != null) {
                        itemStack.addUnsafeEnchantment(enchantment, enchantmentSpec.get("level").optint(1));
                    }
                }
            }
            ItemMeta itemMeta = itemStack.getItemMeta();
            if (itemMeta != null) {
                itemMeta.setUnbreakable(options.get("unbreakable").optboolean(false));
                itemStack.setItemMeta(itemMeta);
            }
            switch (slot) {
                case HEAD -> livingEntity.getEquipment().setHelmet(itemStack);
                case CHEST -> livingEntity.getEquipment().setChestplate(itemStack);
                case LEGS -> livingEntity.getEquipment().setLeggings(itemStack);
                case FEET -> livingEntity.getEquipment().setBoots(itemStack);
                case HAND -> livingEntity.getEquipment().setItemInMainHand(itemStack);
                case OFF_HAND -> livingEntity.getEquipment().setItemInOffHand(itemStack);
                default -> {
                }
            }
            return LuaValue.NIL;
        }));
        entityTable.set(memberName("damage_equipment"), method(entityTable, args -> {
            EquipmentSlot slot;
            try {
                slot = EquipmentDamagePolicy.parseSlot(args.checkjstring(1));
            } catch (IllegalArgumentException exception) {
                return LuaValue.argerror(1, exception.getMessage());
            }
            int amount = args.checkint(2);
            try {
                EquipmentDamagePolicy.requireRequestedDamage(amount);
            } catch (IllegalArgumentException exception) {
                return LuaValue.argerror(2, exception.getMessage());
            }
            return LuaValue.valueOf(EquipmentDamageRuntime.damage(livingEntity, slot, amount));
        }));
        entityTable.set(memberName("set_fire_ticks"), method(entityTable, args -> {
            if (InstanceEffectPolicy.canAffect(eliteEntity, livingEntity)) {
                livingEntity.setFireTicks(args.checkint(1));
            }
            return LuaValue.NIL;
        }));
        entityTable.set(memberName("add_visual_freeze_ticks"), method(entityTable, args -> {
            if (InstanceEffectPolicy.canAffect(eliteEntity, livingEntity)) {
                livingEntity.setFreezeTicks(livingEntity.getFreezeTicks() + args.optint(1, 1));
            }
            return LuaValue.NIL;
        }));
        entityTable.set(memberName("place_temporary_block"), method(entityTable, args -> {
            support.placeTemporaryBlock(livingEntity == null ? null : livingEntity.getLocation(),
                    args.checkjstring(1),
                    args.optint(2, 0),
                    args.optboolean(3, false));
            return LuaValue.NIL;
        }));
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
