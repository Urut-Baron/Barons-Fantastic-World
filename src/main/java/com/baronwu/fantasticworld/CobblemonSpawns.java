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
import java.util.HashSet;
import com.cobblemon.mod.common.api.spawning.position.SpawnablePosition;
import com.cobblemon.mod.common.api.spawning.position.SubmergedSpawnablePosition;
import com.cobblemon.mod.common.api.spawning.position.GroundedSpawnablePosition;
import com.cobblemon.mod.common.api.spawning.detail.SpawnDetail;
import net.minecraft.tags.FluidTags;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.biome.Biome;

/**
 * alpha.108 建索引前把原版群系条件映射到 BFW，保留原来的时间、地面、稀有度等。
 * 实体事件用最终物种检查单体和群体。只接入玩家身边的野生个体，不碰队伍、钓鱼和指令。
 */
public final class CobblemonSpawns {
    private static CobblemonConfig config;
    private static volatile CobblemonAdditions live;

    private CobblemonSpawns() {}

    static void listen(CobblemonConfig options) {
        config = options;
        CobblemonEvents.POKEMON_ENTITY_SPAWN.subscribe(event -> {
            if (event.isCanceled() || !(event.getSpawner() instanceof PlayerSpawner)
                    || !event.getEntity().getPokemon().isWild()) return;
            var position = event.getSpawnablePosition();
            var habitat = CobblemonHabitat.find(position.getBiomeName());
            var current = live;
            if (habitat == null || current == null) return;
            var pokemon = event.getEntity().getPokemon();
            var key = CobblemonForms.variant(CobblemonSpeciesRules.key(pokemon.getSpecies()
                    .getResourceIdentifier().getPath()), pokemon.getForm().getAspects());
            var settings = current.settings;
            var rule = settings.biomes().get(habitat).rule(key);
            int threshold = settings.threshold(habitat, key);
            // 混合群体按最终个体再检查一次。满概率不消耗世界随机数。
            if (threshold == 0 || (rule != null && !allows(rule, position))
                    || (threshold < CobblemonSpeciesRules.SCALE
                    && ThreadLocalRandom.current().nextInt(CobblemonSpeciesRules.SCALE) >= threshold)) {
                event.cancel();
                return;
            }
            if (rule == null) return;
            if (rule.minLevel() > 0 && (pokemon.getLevel() < rule.minLevel() || pokemon.getLevel() > rule.maxLevel()))
                pokemon.setLevel(ThreadLocalRandom.current().nextInt(rule.minLevel(), rule.maxLevel() + 1));
            if (rule.shiny() >= 0) pokemon.setShiny(CobblemonRule.roll(rule.shiny()));
            if (rule.alpha() >= 0) pokemon.setAlpha(CobblemonRule.roll(rule.alpha()));
        });
    }

    static boolean allows(CobblemonRule rule, SpawnablePosition p) {
        if (rule.mode() != CobblemonRule.Mode.KEEP) {
            boolean water = rule.addsWater() && p instanceof SubmergedSpawnablePosition under
                    && under.getFluid().is(FluidTags.WATER);
            if (!water && !(rule.addsLand() && p instanceof GroundedSpawnablePosition)) return false;
        }
        var world = p.getWorld();
        var weather = CobblemonRule.Weather.CLEAR;
        if (rule.weather() != CobblemonRule.Weather.ANY && world.isRaining()) {
            weather = switch (p.getBiome().getPrecipitationAt(p.getPosition())) {
                case RAIN -> CobblemonRule.Weather.RAIN;
                case SNOW -> CobblemonRule.Weather.SNOW;
                default -> CobblemonRule.Weather.CLEAR;
            };
        }
        return rule.matches(p.getPosition().getY(), world.getDayTime(), weather, world.isThundering());
    }

    public static float weight(float original, SpawnablePosition p, SpawnDetail detail) {
        var current = live;
        if (original <= 0 || current == null || !(p.getSpawner() instanceof PlayerSpawner)) return original;
        return current.weight(original, p, detail);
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
        Set<String> names = new HashSet<>();
        for (var species : PokemonSpecies.getImplemented()) {
            String name = CobblemonSpeciesRules.key(species.getResourceIdentifier().getPath());
            names.add(name);
            for (var form : species.getForms()) CobblemonForms.register(names, name, form.getAspects());
        }
        var additions = new CobblemonAdditions(pool, server, config.read(names), names);
        live = additions;
        return additions;
    }

    static void clear() { live = null; }
}
