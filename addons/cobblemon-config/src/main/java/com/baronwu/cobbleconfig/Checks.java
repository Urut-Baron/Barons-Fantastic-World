package com.baronwu.cobbleconfig;

import com.google.gson.*;
import java.math.BigDecimal;
import java.util.Set;

/**
 * 1.0.0 数字框和保存按钮共用校验。相互依赖的上下界在整页保存时再检查，
 * 让玩家可以一次将上下限都调到原区间之外。权重无需相加等于 100。
 */
final class Checks {
    static final Set<String> POOLS = Set.of("worldBuckets", "fishingBuckets", "activatedHabitatBuckets",
            "pokeSnackBuckets", "spawnablePositionTypeWeights");
    private static final Set<String> FRACTIONS = Set.of("predationChance", "healPercent",
            "faintAwakenHealthPercent", "baseApricornTreeGenerationChance", "appleLeftoversChance",
            "bigRootPropagationChance", "energyRootChance", "typeGemGrowthChance", "typeGemTickChance");
    // 避免生成器的零间隔、空随机范围及异常大的扫描量。保守上限只约束新输入，不改已有值。
    private static final Set<String> POSITIVE = Set.of("ticksBetweenSpawnAttempts", "maximumSpawnsPerPass",
            "spawningZoneDiameter", "spawningZoneHeight", "maxVerticalSpace", "healTimer",
            "pastureBlockUpdateTicks", "pokemonIntrinsicSizeMin", "pokemonIntrinsicSizeMax",
            "secondsToChargeHealingMachine", "maxHealerCharge", "babyPokemonSizeMultiplier", "minimumRidingScale",
            "monitorAlphaRate", "monitorShinyRate", "fossilMachineAlphaChance", "fossilMachineShinyChance",
            "honeySlatherAlphaChance", "honeySlatherShinyChance", "teraTypeRate");

    static Number number(String key, String value, boolean integer, int min, int max) {
        BigDecimal n;
        try {
            String input = value.strip();
            if (!input.matches("[+-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)(?:[Ee][+-]?\\d{1,3})?"))
                throw new NumberFormatException();
            n = new BigDecimal(input).stripTrailingZeros();
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("请输入数字，使用半角小数点");
        }
        if (integer && n.scale() > 0) throw new IllegalArgumentException("此项需要整数");
        if (FRACTIONS.contains(key)) max = 1;
        if (key.equals("maximumSpawnsPerPass")) max = 256;
        if (key.equals("spawningZoneDiameter") || key.equals("spawningZoneHeight")) max = 256;
        if (key.startsWith("maxNearbyBlocks")) max = 64;
        if (key.equals("ticksBetweenSpawnAttempts")) min = 1;
        if (n.compareTo(BigDecimal.valueOf(min)) < 0 || n.compareTo(BigDecimal.valueOf(max)) > 0)
            throw new IllegalArgumentException("允许范围为 " + min + " 至 " + max);
        if (n.signum() == 0 && POSITIVE.contains(key)) throw new IllegalArgumentException("此项必须大于 0");
        if (n.signum() != 0 && n.floatValue() == 0) throw new IllegalArgumentException("数值太小");
        if (integer) return n.intValueExact();
        return n;
    }

    static void validate(ConfigFile.Kind kind, JsonObject root) {
        switch (kind) {
            case MAIN -> {
                pair(root, "minimumSpawningZoneDistanceFromPlayer", "maximumSpawningZoneDistanceFromPlayer", "生成距离");
                pair(root, "despawnerNearDistance", "despawnerFarDistance", "消失距离");
                pair(root, "despawnerMinAgeTicks", "despawnerMaxAgeTicks", "消失时间");
                pair(root, "pokemonIntrinsicSizeMin", "pokemonIntrinsicSizeMax", "体型");
            }
            case POOL -> {
                for (String key : POOLS) {
                    if (!root.has(key)) continue;
                    double sum = 0;
                    for (var v : root.getAsJsonObject(key).entrySet()) {
                        var item = v.getValue().getAsJsonPrimitive();
                        if (!item.isNumber() || !Float.isFinite(item.getAsFloat()) || item.getAsFloat() < 0)
                            throw new IllegalArgumentException("权重必须是非负数");
                        sum += item.getAsFloat();
                    }
                    if (sum <= 0) throw new IllegalArgumentException("每组至少留一个大于 0 的权重");
                }
            }
            case START -> {
                if (root.getAsJsonArray("starters").isEmpty()) throw new IllegalArgumentException("至少保留一组初始伙伴");
                for (var e : root.getAsJsonArray("starters"))
                    if (e.getAsJsonObject().getAsJsonArray("pokemon").isEmpty())
                        throw new IllegalArgumentException("每组至少保留一个伙伴");
            }
            case RULES -> SpawnRules.compile(root);
        }
    }

    private static void pair(JsonObject root, String low, String high, String label) {
        if (root.has(low) && root.has(high) && root.get(low).getAsDouble() > root.get(high).getAsDouble())
            throw new IllegalArgumentException(label + "的下限不能大于上限");
    }
}
