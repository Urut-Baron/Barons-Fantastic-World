package com.baronwu.cobbleconfig;

import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.registries.Registries;

/**
 * 1.0.0 附属独立加载。客户端管理本机配置，独立服务器仅加载自己的野生规则。
 * 只有方块宝可梦已启用才订阅事件。启动时不创建或覆盖其原生配置。
 */
@Mod(CobbleConfig.ID)
public final class CobbleConfig {
    public static final String ID = "cobbleconfig";
    static volatile SpawnRules rules = SpawnRules.EMPTY;
    static volatile Set<String> biomes = Set.of();
    static volatile Set<String> species = Set.of();

    public CobbleConfig(IEventBus bus, ModContainer mod) {
        if (FMLEnvironment.dist.isClient()) DeskScreen.register(mod);
        if (!enabled()) return;
        bus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> {
            reload();
            WildHook.subscribe();
        }));
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> {
            reload();
            biomes = e.getServer().registryAccess().registryOrThrow(Registries.BIOME).keySet()
                    .stream().map(Object::toString).collect(Collectors.toUnmodifiableSet());
            species = WildHook.identifiers();
        });
    }

    static boolean enabled() { return ModList.get().isLoaded("cobblemon"); }

    static ConfigFile config(ConfigFile.Kind kind) {
        return new ConfigFile(FMLPaths.CONFIGDIR.get(), kind);
    }

    private static void reload() {
        try {
            var file = config(ConfigFile.Kind.RULES);
            file.initializeRules();
            rules = SpawnRules.compile(file.open());
        } catch (Exception ex) {
            rules = SpawnRules.EMPTY;
            LogUtils.getLogger().warn("无法读取 spawn-rules.json，本次不限制生成，保留原文件", ex);
        }
    }
}
