package com.baronwu.fantasticworld;

import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.api.spawning.condition.GroundedSpawningCondition;
import com.cobblemon.mod.common.api.spawning.condition.SpawningCondition;
import com.cobblemon.mod.common.api.spawning.condition.SubmergedSpawningCondition;
import com.cobblemon.mod.common.api.spawning.detail.PokemonHerdSpawnDetail;
import com.cobblemon.mod.common.api.spawning.detail.PokemonSpawnDetail;
import com.cobblemon.mod.common.api.spawning.detail.SpawnDetail;
import com.cobblemon.mod.common.api.spawning.detail.SpawnPool;
import com.cobblemon.mod.common.api.spawning.position.SpawnablePosition;
import com.cobblemon.mod.common.api.spawning.position.SpawnablePositionType;
import com.cobblemon.mod.common.api.spawning.position.SubmergedSpawnablePosition;
import com.cobblemon.mod.common.api.spawning.spawner.PlayerSpawner;
import com.cobblemon.mod.common.registry.BiomeIdentifierCondition;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.TreeMap;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import kotlin.ranges.IntRange;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.loading.FMLPaths;

/**
 * alpha.108 在世界池加载时为每个 BFW 群系标记屏蔽、时间、天气和权重。
 * 抽选只读取落点已有的环境，不查邻区块，不重复解析配置，不修改全局池或原始候选列表。
 */
public final class CobblemonAdditions {
    final CobblemonConfig.Settings settings;
    private record Filters(Set<SpawnDetail> blocked, Map<SpawnDetail, CobblemonRule> overrides,
                           List<PokemonSpawnDetail> land, List<PokemonSpawnDetail> water) {}
    private final Map<CobblemonHabitat, Filters> filters = new EnumMap<>(CobblemonHabitat.class);

    private static String key(PokemonProperties props) {
        return CobblemonForms.variant(CobblemonSpeciesRules.key(props.getSpecies()), props.getAspects());
    }

    CobblemonAdditions(SpawnPool pool, MinecraftServer server,
                       CobblemonConfig.Settings settings, Set<String> names) {
        this.settings = settings;
        var singles = new IdentityHashMap<SpawnDetail, String>();
        var herds = new IdentityHashMap<SpawnDetail, List<String>>();
        SpawnablePositionType<?> land = null, water = null;
        for (var detail : pool.getDetails()) {
            var type = detail.getSpawnablePositionType();
            if ("fishing".equals(type.getName())) continue;
            if (detail instanceof PokemonHerdSpawnDetail herd) {
                herds.put(detail, herd.getHerdablePokemon().stream().map(m -> key(m.getPokemon())).toList());
            }
            if (!(detail instanceof PokemonSpawnDetail single)) continue;
            if ("grounded".equals(type.getName())) land = type;
            if ("submerged".equals(type.getName())) water = type;
            singles.put(detail, key(single.getPokemon()));
        }
        var variants = new TreeMap<String, List<String>>();
        for (String id : names) if (id.contains("@"))
            variants.computeIfAbsent(CobblemonForms.base(id), ignored -> new ArrayList<>()).add(id);
        for (var h : CobblemonHabitat.values()) {
            var rules = settings.biomes().get(h);
            var onLand = new ArrayList<PokemonSpawnDetail>();
            var inWater = new ArrayList<PokemonSpawnDetail>();
            var overrides = new IdentityHashMap<SpawnDetail, CobblemonRule>();
            Set<SpawnDetail> blocked = Collections.newSetFromMap(new IdentityHashMap<>());
            singles.forEach((detail, name) -> {
                var type = detail.getSpawnablePositionType().getName();
                var rule = rules.rule(name);
                if (settings.threshold(h, name) == 0 || (rule != null && rule.mode() != CobblemonRule.Mode.KEEP)
                        || (rule == null && (("grounded".equals(type) && legacy(rules.land(), name))
                        || ("submerged".equals(type) && legacy(rules.water(), name))))) blocked.add(detail);
                else if (rule != null) overrides.put(detail, rule);
            });
            herds.forEach((detail, members) -> {
                if (!members.isEmpty() && members.stream().allMatch(name -> settings.threshold(h, name) == 0))
                    blocked.add(detail);
            });
            if (land != null) addAll(onLand, overrides, h, land, false, server, variants);
            if (water != null) addAll(inWater, overrides, h, water, true, server, variants);
            filters.put(h, new Filters(blocked, overrides, List.copyOf(onLand), List.copyOf(inWater)));
        }
        index(names, singles);
    }

    private static boolean legacy(Set<String> list, String key) {
        return list.contains(key) || (key.endsWith("@normal") && list.contains(CobblemonForms.base(key)));
    }

    private void addAll(List<PokemonSpawnDetail> out, Map<SpawnDetail, CobblemonRule> overrides,
                        CobblemonHabitat h, SpawnablePositionType<?> type, boolean water, MinecraftServer server,
                        Map<String, List<String>> variants) {
        var rules = settings.biomes().get(h);
        var choices = new TreeMap<String, CobblemonRule>();
        for (String id : water ? rules.water() : rules.land()) {
            String key = id.contains("@") ? id : id + "@normal";
            if (rules.rule(key) == null) choices.put(key, CobblemonRule.simple(id,
                    water ? CobblemonRule.Mode.WATER : CobblemonRule.Mode.LAND, rules.percent(key)));
        }
        for (var rule : rules.custom().values()) {
            if (!(water ? rule.addsWater() : rule.addsLand())) continue;
            // 新界面的全形态新增会展开为每个可用形态。旧 add 继续只创建普通形态。
            var keys = variants.getOrDefault(rule.id(), List.of(rule.id().contains("@") ? rule.id() : rule.id() + "@normal"));
            for (String key : keys) if (rules.rule(key) == rule) choices.put(key, rule);
        }
        choices.forEach((key, rule) -> {
            if (settings.threshold(h, key) == 0) return;
            String id = variants.containsKey(rule.id()) && rules.custom().get(rule.id()) == rule ? key : rule.id();
            var pokemon = PokemonProperties.Companion.parse(CobblemonForms.properties(id));
            if (!key(pokemon).equals(key)) {
                LogUtils.getLogger().warn("跳过无法解析的地区形态 {}", key);
                return;
            }
            var detail = new PokemonSpawnDetail();
            detail.setId("bfw-" + h.id.getPath() + "-" + type.getName() + "-" + id.replace('@', '-'));
            detail.setPokemon(pokemon);
            detail.setSpawnablePositionType(type);
            SpawningCondition<?> condition = water ? new SubmergedSpawningCondition() : new GroundedSpawningCondition();
            condition.setBiomes(Set.of(new BiomeIdentifierCondition(h.id)));
            detail.setConditions(List.of(condition));
            detail.setBucket("common");
            detail.setWeight(rule.weight() > 0 ? rule.weight() : 1f);
            detail.setLevelRange(rule.minLevel() < 0 ? new IntRange(CobblemonRule.DEFAULT_MIN, CobblemonRule.DEFAULT_MAX)
                    : new IntRange(rule.minLevel(), rule.maxLevel()));
            detail.onServerLoad(server);
            if (detail.isValid()) {
                out.add(detail);
                overrides.put(detail, rule);
            } else LogUtils.getLogger().warn("bfw-cobblemon.toml 无效的新增条目 {}", detail.getId());
        });
    }

    // 按原始权重换算，保留时段倍率及其他模组施加的影响。混合群体不调整整群权重。
    float weight(float original, SpawnablePosition p, SpawnDetail detail) {
        var f = filters.get(CobblemonHabitat.find(p.getBiomeName()));
        if (f == null) return original;
        var rule = f.overrides.get(detail);
        if (rule == null || rule.weight() < 0 || detail.getWeight() <= 0) return original;
        return original * (rule.weight() / detail.getWeight());
    }

    public List<SpawnDetail> candidates(List<SpawnDetail> original, String bucket, SpawnablePosition position) {
        var f = filters.get(CobblemonHabitat.find(position.getBiomeName()));
        if (f == null || !(position.getSpawner() instanceof PlayerSpawner)) return original;
        List<SpawnDetail> result = null;
        if (!f.blocked.isEmpty() || !f.overrides.isEmpty()) {
            for (int i = 0; i < original.size(); i++) {
                var detail = original.get(i);
                var rule = f.overrides.get(detail);
                boolean skip = f.blocked.contains(detail) || (rule != null && !CobblemonSpawns.allows(rule, position));
                if (skip && result == null) result = new ArrayList<>(original.subList(0, i));
                if (!skip && result != null) result.add(detail);
            }
        }
        if ("common".equals(bucket)) {
            var extra = position instanceof SubmergedSpawnablePosition ? f.water : f.land;
            for (var detail : extra) {
                if (!CobblemonSpawns.allows(f.overrides.get(detail), position)) continue;
                if (result == null) result = new ArrayList<>(original);
                result.add(detail);
            }
        }
        return result == null ? original : result;
    }

    private static void index(Set<String> names, Map<SpawnDetail, String> singles) {
        var path = FMLPaths.CONFIGDIR.get().resolve("bfw-cobblemon-names.txt");
        var lines = new ArrayList<String>();
        lines.add("方块宝可梦英文 ID 索引（自动生成，修改请用 bfw-cobblemon.toml）");
        lines.add("全部已实现物种。下方各群系只列通过群系预筛选的单体候选，仍受地面、时间等规则限制。");
        var ordered = new TreeSet<>(names);
        ordered.stream().filter(name -> !name.contains("@")).forEach(lines::add);
        lines.add("\n[forms] @normal 为普通形态，以下键可用于 rules、rates、add 和 addWater。");
        ordered.stream().filter(name -> name.contains("@")).forEach(name ->
                lines.add(name + "  " + CobblemonForms.label(name)));
        for (var h : CobblemonHabitat.values()) {
            lines.add("\n[" + h.id.getPath() + "] " + h.label);
            var nativeNames = new TreeSet<String>();
            singles.forEach((detail, species) -> {
                if (detail.getValidBiomes().contains(h.id)) {
                    var id = names.contains(species) ? species : CobblemonForms.base(species);
                    if (names.contains(id)) nativeNames.add(id);
                }
            });
            lines.addAll(nativeNames);
        }
        try {
            Files.write(path, lines);
        } catch (IOException error) {
            LogUtils.getLogger().warn("无法写入 BFW 物种参考表 {}", path, error);
        }
    }
}
