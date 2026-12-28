package com.baronwu.fantasticworld;

import java.util.EnumMap;
import java.util.concurrent.ThreadLocalRandom;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * alpha.106 单独的 config/bfw-cobblemon.toml，仅在混装时注册。
 * 服务端在自然生成事件中读取总放行率与实际落点群系的放行率，不写入存档地形参数。
 */
final class CobblemonConfig {
    static final int FULL = 100;
    static final int SCALE = FULL * FULL;
    private final ModConfigSpec.IntValue global;
    private final EnumMap<CobblemonHabitat, ModConfigSpec.IntValue> local = new EnumMap<>(CobblemonHabitat.class);

    CobblemonConfig(ModContainer container) {
        var builder = new ModConfigSpec.Builder();
        global = builder.comment("只影响 BFW 群系中玩家附近的野生宝可梦。单人改本机，联机改服务端。",
                "总放行率和群系放行率均为 0 到 100 的整数，100 保持原频率，0 关闭。",
                "两项相乘。例如总放行率 50、风蚀沙漠 40，沙漠放行 20% 的有效尝试。")
                .defineInRange("globalPercent", FULL, 0, FULL);
        builder.push("biomePercent");
        for (var habitat : CobblemonHabitat.values())
            local.put(habitat, builder.comment(habitat.label)
                    .defineInRange(habitat.id.getPath(), FULL, 0, FULL));
        builder.pop();
        container.registerConfig(ModConfig.Type.COMMON, builder.build(), "bfw-cobblemon.toml");
    }

    boolean allows(CobblemonHabitat habitat) {
        int threshold = global.getAsInt() * local.get(habitat).getAsInt();
        // 百分比相乘后按万分位判定，默认配置不抽随机数，也不推进世界生成的随机序列。
        return threshold == SCALE || (threshold > 0 && ThreadLocalRandom.current().nextInt(SCALE) < threshold);
    }
}
