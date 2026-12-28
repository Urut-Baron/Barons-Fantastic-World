package com.baronwu.fantasticworld;

import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.api.spawning.condition.SpawningCondition;
import com.cobblemon.mod.common.api.spawning.detail.SpawnPool;
import com.cobblemon.mod.common.api.spawning.spawner.PlayerSpawner;
import com.cobblemon.mod.common.registry.BiomeIdentifierCondition;
import com.cobblemon.mod.common.registry.BiomeTagCondition;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.biome.Biome;

/**
 * alpha.107 建索引前把原版群系条件映射到 BFW，保留原来的时间、地面、稀有度等。
 * 实体事件用最终物种检查单体和群体。只接入玩家身边的野生个体，不碰队伍、钓鱼和指令。
 */
public final class CobblemonSpawns {
    private static CobblemonConfig config;
    private static volatile CobblemonConfig.Settings settings;

    private CobblemonSpawns() {}

    static void listen(CobblemonConfig options) {
        config = options;
        CobblemonEvents.POKEMON_ENTITY_SPAWN.subscribe(event -> {
            if (event.isCanceled() || !(event.getSpawner() instanceof PlayerSpawner)
                    || !event.getEntity().getPokemon().isWild()) return;
            var habitat = CobblemonHabitat.find(event.getSpawnablePosition().getBiomeName());
            var current = settings;
            if (habitat == null || current == null) return;
            var species = event.getEntity().getPokemon().getSpecies().getResourceIdentifier().getPath();
            int threshold = options.threshold(current, habitat, CobblemonSpeciesRules.key(species));
            // 不改变世界随机序列。满概率和禁用均无需抽取随机数。
            if (threshold == 0 || (threshold < CobblemonSpeciesRules.SCALE
                    && ThreadLocalRandom.current().nextInt(CobblemonSpeciesRules.SCALE) >= threshold)) event.cancel();
        });
    }

    public static void prepare(SpawnPool pool, MinecraftServer server) {
        if (!"world".equals(pool.getName())) return;
        var registry = server.registryAccess().registryOrThrow(Registries.BIOME);
        var sources = new EnumMap<CobblemonHabitat, List<Holder.Reference<Biome>>>(CobblemonHabitat.class);
        for (var h : CobblemonHabitat.values()) {
            sources.put(h, h.references.stream().map(id -> ResourceKey.create(Registries.BIOME, id))
                    .flatMap(key -> registry.getHolder(key).stream()).toList());
        }
        for (var detail : pool.getDetails()) {
            if (!"pokemon".equals(detail.getType()) && !"pokemon-herd".equals(detail.getType())) continue;
            if ("fishing".equals(detail.getSpawnablePositionType().getName())) continue;
            extend(detail.getConditions(), sources, false);
            extend(detail.getAnticonditions(), sources, true);
            var composite = detail.getCompositeCondition();
            if (composite != null) {
                extend(composite.getConditions(), sources, false);
                extend(composite.getAnticonditions(), sources, true);
            }
            for (var multiplier : detail.getWeightMultipliers()) {
                extend(multiplier.getConditions(), sources, false);
                extend(multiplier.getAnticonditions(), sources, true);
            }
        }
    }

    private static void extend(List<SpawningCondition<?>> conditions,
                               Map<CobblemonHabitat, List<Holder.Reference<Biome>>> sources, boolean exclusion) {
        for (var condition : conditions) {
            var rules = condition.getBiomes();
            if (rules == null || rules.isEmpty()) continue;
            var additions = EnumSet.noneOf(CobblemonHabitat.class);
            // 合并多个参考环境时，任一允许即可进入。只有每个参考环境都排除时才追加排除。
            // 例如雪坡不允许、冰封山峰允许的物种仍要在冰冠峰脊保留。
            for (var entry : sources.entrySet()) {
                int matched = 0;
                for (var source : entry.getValue()) {
                    for (var rule : rules) {
                        if ((rule instanceof BiomeTagCondition tag && source.is(tag.getTag()))
                                || (rule instanceof BiomeIdentifierCondition id
                                && source.key().location().equals(id.getIdentifier()))) {
                            matched++;
                            break;
                        }
                    }
                }
                if (matched > 0 && (!exclusion || matched == entry.getValue().size())) additions.add(entry.getKey());
            }
            // 条件可能共享或重载。按需复制，已有 ID 不重复插入，不改全局群系标签。
            for (var rule : rules)
                if (rule instanceof BiomeIdentifierCondition id)
                    additions.remove(CobblemonHabitat.find(id.getIdentifier()));
            if (additions.isEmpty()) continue;
            var expanded = new LinkedHashSet<>(rules);
            for (var habitat : additions) expanded.add(new BiomeIdentifierCondition(habitat.id));
            condition.setBiomes(expanded);
        }
    }

    public static CobblemonAdditions loaded(SpawnPool pool, MinecraftServer server) {
        if (!"world".equals(pool.getName()) || config == null) return null;
        Set<String> names = PokemonSpecies.getImplemented().stream()
                .map(s -> CobblemonSpeciesRules.key(s.getResourceIdentifier().getPath())).collect(Collectors.toSet());
        var current = config.read(names);
        var additions = new CobblemonAdditions(pool, server, current, names);
        settings = current;
        return additions;
    }
}
