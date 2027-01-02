package com.baronwu.fantasticworld;

import java.io.IOException;
import java.nio.file.*;
import java.util.Properties;
import net.neoforged.fml.loading.FMLPaths;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

/**
 * 全局预览与世界配置的读写入口。alpha.104 风蚀版依次读 terrain.aeolianMesas 和 aeolianGardens，
 * alpha.105 alpinePasses 和 aeolianGalleries 随 terrain 保存，
 * alpha.111 alpineExpedition 在双湖山组启用双脊、风积雪、冰川与分层湖色。
 * alpha.114 alpineDrifts 在新世界记录谷壁、雪堆和林线版本。草色沿用客户端同步的谷地轮廓。
 * alpha.113 alpineButtresses 独立记录山体分脊和侧谷岩桥。
 * alpha.112 alpineSnowfields 将分水岭雪肩、低坡雪林与冰河作为同一代地形保存。
 * alpha.110 alpineCirques 控制宽雪肩、两级湖盆和厚岩肋，仅新世界默认打开。
 * alpha.109 terrain.valley().traverse() 随山组保存，缺键的旧存档保留原来的剖面。
 * 与其他地貌一起由 TerrainOptions 读写，预览和服务端用各自世界的配置创建 Planet。
 */
record AtlasSettings(double biomeSize, Geography geography, boolean enabled, boolean regionalContinents, double coldWeight, double biomeOverride, boolean singleContinent, boolean fixedPoles, IcecrownRift rift, boolean planetLayout, TerrainOptions terrain, Planet planet, boolean globeTravel, boolean climateHabitats) {
    private static final String FILE = "barons-fantastic-world.properties";
    static final AtlasSettings DEFAULT = new AtlasSettings(1, Geography.DEFAULT, true, true, 1, 4, true, true, null,true,TerrainOptions.DEFAULT,null,false,true);
    static volatile AtlasSettings active = DEFAULT;

    int poleDistance() { return geography.pole(); }
    double continentSize() { return geography.size(); }
    double islandFrequency() { return geography.islands(); }
    record ClimateChoice(long seed, double weight, double biomeSize, TerrainOptions terrain, boolean travel, Geography geography) {}
    static volatile ClimateChoice choice;

    AtlasSettings withChoice(double weight,boolean travel,Geography geography) {
        return climate(weight,biomeSize,travel,geography);
    }

    private AtlasSettings climate(double weight,double size,boolean travel,Geography geography) {
        return new AtlasSettings(size,geography,enabled,regionalContinents,
                weight,biomeOverride,singleContinent,fixedPoles,rift,planetLayout,terrain,planet,travel,climateHabitats);
    }

    // alpha.77 界面预览与新世界启动共用同一份数据，尤其是原来遗漏的群系尺度。
    AtlasSettings withChoice(ClimateChoice selection) {
        return climate(selection.weight(),selection.biomeSize(),selection.travel(),selection.geography())
                .layout(selection.seed(),selection.terrain());
    }

    AtlasSettings layout(long seed,TerrainOptions options) {
        boolean single=enabled && singleContinent;
        var map=single && fixedPoles && planetLayout ? Planet.create(seed,geography,options) : null;
        var canyon=map!=null ? map.rift() : single ? IcecrownRift.place(seed,geography.size()) : null;
        return new AtlasSettings(biomeSize,geography,enabled,regionalContinents,
                coldWeight,biomeOverride,singleContinent,fixedPoles,canyon,planetLayout,options,map,globeTravel,climateHabitats);
    }

    boolean travelEnabled() {
        return planet!=null && globeTravel && !PlanetTravel.external();
    }

    static AtlasSettings forSeed(long seed) {
        AtlasSettings settings=preview();
        ClimateChoice current=choice;
        if (current!=null && current.seed()==seed)
            return settings.withChoice(current);
        return settings.layout(seed,settings.terrain());
    }

    static AtlasSettings preview() {
        return readOrCreate(FMLPaths.CONFIGDIR.get().resolve(FILE), DEFAULT, false);
    }

    static void start(MinecraftServer server) {
        Path world = server.getWorldPath(LevelResource.ROOT).normalize();
        AtlasSettings defaults = server.isDedicatedServer() ? preview() : forSeed(server.getWorldData().worldGenOptions().seed());
        choice=null;
        if (server.getWorldData().overworldData().isInitialized())
            defaults = new AtlasSettings(1, Geography.LEGACY, false, false, 1, 0, false, false, null,false,TerrainOptions.LEGACY,null,false,false);
        var stored = readOrCreate(world.resolve("serverconfig").resolve(FILE), defaults, true);
        active = stored.layout(server.getWorldData().worldGenOptions().seed(),stored.terrain());
    }

    // 维护提示：区分已有世界与新建世界的默认值。调全局设置后先确认实际加载的是哪份配置。
    static AtlasSettings readOrCreate(Path path, AtlasSettings defaults, boolean world) {
        try {
            Properties p = new Properties();
            if (!Files.exists(path)) {
                Files.createDirectories(path.getParent());
                p.setProperty("biomeSize", Double.toString(defaults.biomeSize));
                defaults.geography.write(p);
                p.setProperty("regionalContinents", Boolean.toString(defaults.regionalContinents));
                p.setProperty("fixedPoles", Boolean.toString(defaults.fixedPoles));
                p.setProperty("singleContinent", Boolean.toString(defaults.singleContinent));
                p.setProperty("coldBiomeWeight", Double.toString(defaults.coldWeight));
                p.setProperty("biomeOverrideWeight", Double.toString(defaults.biomeOverride));
                p.setProperty("planetLayout",Boolean.toString(defaults.planetLayout));
                p.setProperty("globeTravel",Boolean.toString(defaults.globeTravel));
                // alpha.103 新世界继承预览的群系选择。已建世界缺键时绝不改写上次生成的群系边界。
                p.setProperty("climateHabitats",Boolean.toString(defaults.climateHabitats));
                defaults.terrain.write(p);
                p.setProperty("enabled", Boolean.toString(defaults.enabled));
                Path tmp = Files.createTempFile(path.getParent(), "bfw-", ".tmp");
                try {
                    try (var out = Files.newOutputStream(tmp)) {
                        p.store(out,"biomeSize/continentSize: 0.25..8; islandFrequency: 0..4; equatorToPoleBlocks: 1000..1000000; terrain heights: 0.5..1.5");
                    }
                    Files.move(tmp, path);
                } finally { Files.deleteIfExists(tmp); }
            }
            try (var in = Files.newInputStream(path)) { p.load(in); }
            return new AtlasSettings(number(p,"biomeSize",defaults.biomeSize,.25,8),
                    Geography.read(p,world,defaults.geography),
                    Boolean.parseBoolean(p.getProperty("enabled",Boolean.toString(defaults.enabled))),
                    Boolean.parseBoolean(p.getProperty("regionalContinents", world ? "false" : "true")),
                    number(p,"coldBiomeWeight",1,.25,4),
                    // alpha.92 第三方群系覆盖权重：新世界默认 4（沙漠群系保证），旧存档缺键 0 保留原兼容行为。
                    number(p,"biomeOverrideWeight",world?0:defaults.biomeOverride,0,4),
                    Boolean.parseBoolean(p.getProperty("singleContinent",world ? "false" : "true")),
                    // 已生成世界的旧配置沿用循环纬度，避免新旧区块交界突然变成冻洋。
                    Boolean.parseBoolean(p.getProperty("fixedPoles",world ? "false" : "true")),null,
                    Boolean.parseBoolean(p.getProperty("planetLayout",world ? "false" : "true")),
                    TerrainOptions.read(p,world),null,Boolean.parseBoolean(p.getProperty("globeTravel","false")),
                    Boolean.parseBoolean(p.getProperty("climateHabitats",world?"false":"true")));
        } catch (IOException | IllegalArgumentException ex) {
            throw new IllegalStateException("Cannot read atlas settings: " + path, ex);
        }
    }

    static double number(Properties p,String key,double fallback,double min,double max) {
        double v = Double.parseDouble(p.getProperty(key,Double.toString(fallback)).trim());
        if (!Double.isFinite(v) || v<min || v>max) throw new IllegalArgumentException(key+" outside "+min+".."+max);
        return v;
    }
}
