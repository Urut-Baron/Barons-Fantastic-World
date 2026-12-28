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
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import kotlin.ranges.IntRange;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.FluidTags;
import net.neoforged.fml.loading.FMLPaths;

/**
 * alpha.107 为每次世界池加载建立用户指定的地面和水中条目。只在原池检索时补候选。
 * 不直接创建实体，也不向全局列表追加条目，避免数据重载或切换存档后重复出现。
 */
public final class CobblemonAdditions {
    private final CobblemonConfig.Settings settings;
    private final Map<CobblemonHabitat, Set<SpawnDetail>> hidden = new EnumMap<>(CobblemonHabitat.class);
    private final Map<CobblemonHabitat, List<PokemonSpawnDetail>> extra = new EnumMap<>(CobblemonHabitat.class);

    CobblemonAdditions(SpawnPool pool, MinecraftServer server,
                       CobblemonConfig.Settings settings, Set<String> names) {
        var singles = new IdentityHashMap<SpawnDetail, String>();
        this.settings = settings;
        SpawnablePositionType<?> land = null, water = null;
        for (var detail : pool.getDetails()) {
            if (!(detail instanceof PokemonSpawnDetail single)) continue;
            var type = detail.getSpawnablePositionType();
            if ("fishing".equals(type.getName())) continue;
            if ("grounded".equals(type.getName())) land = type;
            if ("submerged".equals(type.getName())) water = type;
            singles.put(detail, CobblemonSpeciesRules.key(single.getPokemon().getSpecies()));
        }
        for (var h : CobblemonHabitat.values()) {
            var rules = settings.biomes().get(h);
            var list = new ArrayList<PokemonSpawnDetail>();
            if (land != null) for (var name : rules.land()) add(list, name, h, land, new GroundedSpawningCondition(), server);
            if (water != null) for (var name : rules.water()) add(list, name, h, water, new SubmergedSpawningCondition(), server);
            extra.put(h, List.copyOf(list));
            // 每次载入仅做一次物种匹配。默认没有屏蔽项时，检索直接返回原列表，不逐条查配置。
            Set<SpawnDetail> blocked = Collections.newSetFromMap(new IdentityHashMap<>());
            singles.forEach((detail, name) -> {
                var type = detail.getSpawnablePositionType().getName();
                if (disabled(rules, name) || ("grounded".equals(type) && rules.land().contains(name))
                        || ("submerged".equals(type) && rules.water().contains(name))) blocked.add(detail);
            });
            for (var detail : pool.getDetails()) {
                if (detail instanceof PokemonHerdSpawnDetail herd && !"fishing".equals(detail.getSpawnablePositionType().getName())
                        && !herd.getHerdablePokemon().isEmpty() && herd.getHerdablePokemon().stream().allMatch(member ->
                        disabled(rules, CobblemonSpeciesRules.key(member.getPokemon().getSpecies())))) blocked.add(detail);
            }
            hidden.put(h, blocked);
        }
        index(names, singles);
    }

    private boolean disabled(CobblemonSpeciesRules rules, String name) {
        return rules.percent(name) == 0 || settings.all().getOrDefault(name, CobblemonSpeciesRules.FULL) == 0;
    }

    private void add(List<PokemonSpawnDetail> list, String name, CobblemonHabitat h, SpawnablePositionType<?> type,
                     SpawningCondition<?> condition, MinecraftServer server) {
        if (disabled(settings.biomes().get(h), name)) return;
        var pokemon = new PokemonProperties();
        pokemon.setSpecies(name);
        var detail = new PokemonSpawnDetail();
        detail.setId("bfw-" + h.id.getPath() + "-" + type.getName() + "-" + name);
        detail.setPokemon(pokemon);
        detail.setSpawnablePositionType(type);
        condition.setBiomes(Set.of(new BiomeIdentifierCondition(h.id)));
        detail.setConditions(List.of(condition));
        // 仅手填新增项使用普通池、单位权重和 5 至 30 级。原有条目继续使用原始等级和权重。
        detail.setBucket("common");
        detail.setWeight(1.0f);
        detail.setLevelRange(new IntRange(5, 30));
        detail.onServerLoad(server);
        if (detail.isValid()) {
            list.add(detail);
        } else LogUtils.getLogger().warn("bfw-cobblemon.toml 无效的新增条目 {}", detail.getId());
    }

    public List<SpawnDetail> candidates(List<SpawnDetail> original, String bucket, SpawnablePosition position) {
        var h = CobblemonHabitat.find(position.getBiomeName());
        if (h == null || !(position.getCause().getSpawner() instanceof PlayerSpawner)) return original;
        var blocked = hidden.get(h);
        List<SpawnDetail> result = null;
        if (!blocked.isEmpty()) {
            for (int i = 0; i < original.size(); i++) {
                var detail = original.get(i);
                boolean skip = blocked.contains(detail);
                if (skip && result == null) result = new ArrayList<>(original.subList(0, i));
                if (!skip && result != null) result.add(detail);
            }
        }
        var filtered = result == null ? original : result;
        if (!"common".equals(bucket) || extra.get(h).isEmpty()) return filtered;
        // submerged 包括熔岩。只在水中补 addWater，沿用 Cobblemon 的区域快照，不向世界请求区块。
        if (position instanceof SubmergedSpawnablePosition under && !under.getFluid().is(FluidTags.WATER))
            return filtered;
        for (var detail : extra.get(h)) {
            if (!detail.getSpawnablePositionType().getClazz().isInstance(position)) continue;
            if (result == null) result = new ArrayList<>(original);
            result.add(detail);
        }
        return result == null ? original : result;
    }

    private static void index(Set<String> names, Map<SpawnDetail, String> singles) {
        var path = FMLPaths.CONFIGDIR.get().resolve("bfw-cobblemon-names.txt");
        var lines = new ArrayList<String>();
        lines.add("方块宝可梦英文 ID 索引（自动生成，修改请用 bfw-cobblemon.toml）");
        lines.add("全部已实现物种。下方各群系只列通过群系预筛选的单体候选，仍受地面、时间等规则限制。");
        lines.addAll(new TreeSet<>(names));
        for (var h : CobblemonHabitat.values()) {
            lines.add("\n[" + h.id.getPath() + "] " + h.label);
            var nativeNames = new TreeSet<String>();
            singles.forEach((detail, species) -> {
                if (detail.getValidBiomes().contains(h.id)
                        && names.contains(species)) nativeNames.add(species);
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
