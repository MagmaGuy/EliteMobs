package com.magmaguy.elitemobs.skills;

import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/** One player's weapon contributions to one encounter, grouped by the class active at each hit. */
public final class WeaponXpAttribution {
    private final EnumMap<SkillType, Double> individual = new EnumMap<>(SkillType.class);
    private Map<List<SkillType>, EnumMap<SkillType, Double>> paired;

    public void record(SkillType source, double damage, List<SkillType> affinities) {
        // The form's immutable affinity list can differ from its foundations (Paladin), and
        // Adventurer accepts every weapon. Only an actual two-weapon affinity shares XP.
        if (affinities.size() == 2 && affinities.contains(source)) {
            if (paired == null) paired = new HashMap<>();
            paired.computeIfAbsent(List.copyOf(affinities), ignored -> new EnumMap<>(SkillType.class))
                    .merge(source, damage, Double::sum);
        } else {
            individual.merge(source, damage, Double::sum);
        }
    }

    /** Raw damage belongs to the weapon used, even when its XP will be shared. */
    public Map<SkillType, Double> contributions() {
        EnumMap<SkillType, Double> all = new EnumMap<>(individual);
        if (paired != null)
            for (var group : paired.values())
                group.forEach((source, damage) -> all.merge(source, damage, Double::sum));
        return Collections.unmodifiableMap(all);
    }

    public Map<SkillType, Long> distribute(long earnedXp, double totalPlayerDamage) {
        Map<SkillType, Long> solo = distribute(earnedXp, totalPlayerDamage, individual);
        if (paired == null || earnedXp <= 0L || !Double.isFinite(totalPlayerDamage) || totalPlayerDamage <= 0D)
            return solo;

        EnumMap<SkillType, Long> shares = new EnumMap<>(SkillType.class);
        shares.putAll(solo);
        for (var entry : paired.entrySet()) {
            SkillType first = entry.getKey().getFirst();
            SkillType second = entry.getKey().getLast();
            var group = entry.getValue();
            double damage = group.getOrDefault(first, 0D) + group.getOrDefault(second, 0D);
            // Pool before rounding so switching weapons cannot cost a point. A one-XP kill
            // must still pay out, without always favoring the first skill in the definition.
            long pool = share(earnedXp, totalPlayerDamage, damage);
            long firstXp = pool / 2;
            if ((pool & 1L) != 0 && ThreadLocalRandom.current().nextBoolean()) firstXp++;
            if (firstXp > 0) shares.merge(first, firstXp, Long::sum);
            if (pool > firstXp) shares.merge(second, pool - firstXp, Long::sum);
        }
        return Map.copyOf(shares);
    }

    static Map<SkillType, Long> distribute(
            long earnedXp,
            double totalPlayerDamage,
            Map<SkillType, Double> contributions) {
        if (earnedXp <= 0L || !Double.isFinite(totalPlayerDamage)
                || totalPlayerDamage <= 0D || contributions == null || contributions.isEmpty())
            return Map.of();

        EnumMap<SkillType, Long> shares = new EnumMap<>(SkillType.class);
        for (Map.Entry<SkillType, Double> entry : contributions.entrySet()) {
            SkillType skill = entry.getKey();
            Double attributed = entry.getValue();
            if (skill == null || !skill.isWeaponSkill() || attributed == null
                    || !Double.isFinite(attributed) || attributed <= 0D)
                continue;
            long share = share(earnedXp, totalPlayerDamage, attributed);
            if (share > 0L) shares.put(skill, share);
        }
        return Map.copyOf(shares);
    }

    private static long share(long earnedXp, double totalPlayerDamage, double attributed) {
        return (long) Math.floor(earnedXp * Math.min(1D, attributed / totalPlayerDamage));
    }
}
