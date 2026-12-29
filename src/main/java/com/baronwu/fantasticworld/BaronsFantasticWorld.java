package com.baronwu.fantasticworld;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 注册 BFW 地形、网络和可选兼容。模组构造时确定依赖，公共初始化完成后再接入外部事件。
 * 地形选项从 AtlasSettings 加载，宝可梦生成率由服务端独立读取。
 */
@Mod(BaronsFantasticWorld.ID)
public final class BaronsFantasticWorld {
    public static final String ID = "barons_fantastic_world";

    public BaronsFantasticWorld(IEventBus modBus, ModContainer container) {
        // alpha.106 每个游戏进程只订阅一次。返回标题再进世界时不能重复扣减概率。
        var config = ModList.get().isLoaded("cobblemon") ? new CobblemonConfig(container) : null;
        // alpha.108 客户端菜单在未安装时也能说明依赖。独立服务端不加载界面类。
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) CobblemonScreen.register(container, config);
        if (config != null) {
            modBus.addListener((FMLCommonSetupEvent event) ->
                    event.enqueueWork(() -> CobblemonSpawns.listen(config)));
        }
        AtlasSettings.preview();
        modBus.addListener(AtlasProtocol::register);
        modBus.addListener(ValleyWeather::register);
        modBus.addListener(VoyageProtocol::register);
        DeferredRegister<MapCodec<? extends DensityFunction>> types =
                DeferredRegister.create(Registries.DENSITY_FUNCTION_TYPE, ID);
        types.register("rift_profile", () -> RiftProfileDensity.CODEC.codec());
        types.register("regional_rift", () -> RegionalRift.CODEC.codec());
        types.register("atlas_field", () -> AtlasField.CODEC.codec());
        types.register("horizontal_cache", () -> HorizontalCache.CODEC.codec());
        types.register("column_lift", () -> ColumnLift.CODEC.codec());
        // alpha.96 风蚀沙漠真 3D 差异侵蚀，包在 column_lift 外层（final_density 与预估密度共用）。
        types.register("aeolian_carve", () -> AeolianCarve.CODEC.codec());
        types.register("summit_relief", () -> SummitRelief.CODEC.codec());
        types.register("strata", () -> Strata.CODEC.codec());
        types.register(modBus);
        var placements = DeferredRegister.create(Registries.PLACEMENT_MODIFIER_TYPE, ID);
        placements.register("foothill_trees", () -> FoothillTrees.TYPE);
        placements.register(modBus);
        var features = DeferredRegister.create(Registries.FEATURE, ID);
        features.register("icecrown_cap", IcecrownCap::new);
        features.register("alpine_surface", AlpineSurface::new);
        // alpha.91 风蚀沙漠地表装饰，与 alpine_surface 同样按足迹内部门控。
        features.register("aeolian_surface", AeolianSurface::new);
        features.register(modBus);
        var modifiers = DeferredRegister.create(net.neoforged.neoforge.registries.NeoForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, ID);
        modifiers.register("icecrown_cap", () -> IcecrownCap.Modifier.CODEC);
        modifiers.register(modBus);
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.addListener(ValleyWeather::login);
        bus.addListener((net.neoforged.neoforge.event.server.ServerAboutToStartEvent event) -> {
            AtlasSettings.start(event.getServer());
            AtlasProtocol.start();
        });
        bus.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent event) -> {
            if (config != null) CobblemonSpawns.clear();
            AtlasSettings.active = AtlasSettings.DEFAULT;
            AtlasSpawn.clear();
            AtlasProtocol.stop();
        });
        bus.addListener(AtlasExport::renderIfRequested);
        bus.addListener(AtlasExport::probeHeightsIfRequested);
        bus.addListener(AtlasExport::probeBiomesIfRequested);
        bus.addListener(AtlasExport::probeOceansIfRequested);
        bus.addListener(PlanetTravel::tick);
        bus.addListener(AtlasTeleport::tick);
        bus.addListener(BoatVoyage::paired);
        // 维护提示：地形定位按当前世界布局计算。改变山谷投影时同时检查 TerrainLocator 的落点。
        bus.addListener(TerrainLocator::register);
        bus.addListener(AlpineFeatures::finishSnowPlants);
        bus.addListener(AtlasSpawn::onCreate);
        bus.addListener(AtlasSpawn::onStarted);
    }
}
