package com.baronwu.fantasticworld;

import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.spawning.condition.SpawningCondition;
import com.cobblemon.mod.common.api.spawning.detail.SpawnPool;
import com.cobblemon.mod.common.api.spawning.spawner.PlayerSpawner;
import com.cobblemon.mod.common.registry.BiomeIdentifierCondition;
import com.cobblemon.mod.common.registry.BiomeTagCondition;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * alpha.106 Cobblemon 的可选接入点。先补世界生成池的群系条件，再在入世前按配置放行。
 * 通过原池保留时段、稀有度、地面、水深和数量限制。单独隔离所有可选 API 引用。
 */
public final class CobblemonSpawns {
    private CobblemonSpawns() {}

    static void listen(CobblemonConfig config) {
        // 进世界、放出队伍和指令不走玩家周围的自然生成器。钓鱼与零食有独立的生成器。
        CobblemonEvents.POKEMON_ENTITY_SPAWN.subscribe(event -> {
            if (event.isCanceled() || !(event.getSpawner() instanceof PlayerSpawner)
                    || !event.getEntity().getPokemon().isWild()) return;
            var habitat = CobblemonHabitat.find(event.getSpawnablePosition().getBiomeName());
            if (habitat != null && !config.allows(habitat)) event.cancel();
        });
    }

    public static void prepare(SpawnPool pool) {
        if (!"world".equals(pool.getName())) return;
        for (var detail : pool.getDetails()) {
            if (!"pokemon".equals(detail.getType()) && !"pokemon-herd".equals(detail.getType())) continue;
            if ("fishing".equals(detail.getSpawnablePositionType().getName())) continue;
            // 同时处理反条件和倍率条件，避免把本应受限的宝可梦引入某个群系。
            extend(detail.getConditions());
            extend(detail.getAnticonditions());
            var composite = detail.getCompositeCondition();
            if (composite != null) {
                extend(composite.getConditions());
                extend(composite.getAnticonditions());
            }
            for (var multiplier : detail.getWeightMultipliers()) {
                extend(multiplier.getConditions());
                extend(multiplier.getAnticonditions());
            }
        }
    }

    private static void extend(List<SpawningCondition<?>> conditions) {
        for (var condition : conditions) {
            var rules = condition.getBiomes();
            if (rules == null || rules.isEmpty()) continue;
            var additions = EnumSet.noneOf(CobblemonHabitat.class);
            for (var rule : rules) {
                if (rule instanceof BiomeTagCondition tag)
                    for (var habitat : CobblemonHabitat.values())
                        if (habitat.matches(tag.getTag().location())) additions.add(habitat);
            }
            if (additions.isEmpty()) continue;
            // 预设可能共享集合，且重新计算生成池可能重复经过这里。保留显式 ID，集合按需复制。
            for (var rule : rules)
                if (rule instanceof BiomeIdentifierCondition id)
                    additions.remove(CobblemonHabitat.find(id.getIdentifier()));
            if (additions.isEmpty()) continue;
            var expanded = new LinkedHashSet<>(rules);
            for (var habitat : additions) expanded.add(new BiomeIdentifierCondition(habitat.id));
            condition.setBiomes(expanded);
        }
    }
}
