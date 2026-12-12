package com.baronwu.fantasticworld;

import java.io.IOException;
import java.nio.file.*;
import java.util.Properties;
import net.neoforged.fml.loading.FMLPaths;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

record AtlasSettings(double biomeSize, double continentSize, double islandFrequency, int poleDistance, boolean enabled, boolean regionalContinents, double coldWeight, boolean singleContinent, boolean fixedPoles, IcecrownRift rift, boolean planetLayout, TerrainOptions terrain, Planet planet, boolean globeTravel) {
    private static final String FILE = "barons-fantastic-world.properties";
    static final AtlasSettings DEFAULT = new AtlasSettings(1, 1, 1, 16000, true, true, 1, true, true, null,true,TerrainOptions.DEFAULT,null,false);
    static volatile AtlasSettings active = DEFAULT;

    record ClimateChoice(long seed, double weight, TerrainOptions terrain, boolean travel) {}
    static volatile ClimateChoice choice;

    AtlasSettings withChoice(double weight,boolean travel) {
        return new AtlasSettings(biomeSize,continentSize,islandFrequency,poleDistance,enabled,regionalContinents,
                weight,singleContinent,fixedPoles,rift,planetLayout,terrain,planet,travel);
    }

    AtlasSettings layout(long seed,TerrainOptions options) {
        boolean single=enabled && singleContinent;
        var map=single && fixedPoles && planetLayout ? Planet.create(seed,poleDistance,continentSize,options) : null;
        var canyon=map!=null ? map.rift() : single ? IcecrownRift.place(seed,continentSize) : null;
        return new AtlasSettings(biomeSize,continentSize,islandFrequency,poleDistance,enabled,regionalContinents,
                coldWeight,singleContinent,fixedPoles,canyon,planetLayout,options,map,globeTravel);
    }

    boolean travelEnabled() {
        return planet!=null && globeTravel && !PlanetTravel.external();
    }

    static AtlasSettings forSeed(long seed) {
        AtlasSettings settings=preview();
        ClimateChoice current=choice;
        if (current!=null && current.seed()==seed)
            return settings.withChoice(current.weight(),current.travel()).layout(seed,current.terrain());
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
            defaults = new AtlasSettings(1, 1, 0, 16000, false, false, 1, false, false, null,false,TerrainOptions.DEFAULT,null,false);
        var stored = readOrCreate(world.resolve("serverconfig").resolve(FILE), defaults, true);
        active = stored.layout(server.getWorldData().worldGenOptions().seed(),stored.terrain());
    }

    private static AtlasSettings readOrCreate(Path path, AtlasSettings defaults, boolean world) {
        try {
            Properties p = new Properties();
            if (!Files.exists(path)) {
                Files.createDirectories(path.getParent());
                p.setProperty("biomeSize", Double.toString(defaults.biomeSize));
                p.setProperty("continentSize", Double.toString(defaults.continentSize));
                p.setProperty("islandFrequency", Double.toString(defaults.islandFrequency));
                p.setProperty("equatorToPoleBlocks", Integer.toString(defaults.poleDistance));
                p.setProperty("regionalContinents", Boolean.toString(defaults.regionalContinents));
                p.setProperty("fixedPoles", Boolean.toString(defaults.fixedPoles));
                p.setProperty("singleContinent", Boolean.toString(defaults.singleContinent));
                p.setProperty("coldBiomeWeight", Double.toString(defaults.coldWeight));
                p.setProperty("planetLayout",Boolean.toString(defaults.planetLayout));
                p.setProperty("globeTravel",Boolean.toString(defaults.globeTravel));
                defaults.terrain.write(p);
                p.setProperty("enabled", Boolean.toString(defaults.enabled));
                Path tmp = Files.createTempFile(path.getParent(), "bfw-", ".tmp");
                try {
                    try (var out = Files.newOutputStream(tmp)) {
                        p.store(out,"biomeSize/continentSize: 0.25..8; islandFrequency: 0..4; equatorToPoleBlocks: 1000..1000000");
                    }
                    Files.move(tmp, path);
                } finally { Files.deleteIfExists(tmp); }
            }
            try (var in = Files.newInputStream(path)) { p.load(in); }
            return new AtlasSettings(number(p,"biomeSize",defaults.biomeSize,.25,8),
                    number(p,"continentSize",defaults.continentSize,.25,8),
                    number(p,"islandFrequency",defaults.islandFrequency,0,4),
                    (int)number(p,"equatorToPoleBlocks",defaults.poleDistance,1000,1000000),
                    Boolean.parseBoolean(p.getProperty("enabled",Boolean.toString(defaults.enabled))),
                    Boolean.parseBoolean(p.getProperty("regionalContinents", world ? "false" : "true")),
                    number(p,"coldBiomeWeight",1,.25,4),
                    Boolean.parseBoolean(p.getProperty("singleContinent",world ? "false" : "true")),
                    // 已生成世界的旧配置沿用循环纬度，避免新旧区块交界突然变成冻洋。
                    Boolean.parseBoolean(p.getProperty("fixedPoles",world ? "false" : "true")),null,
                    Boolean.parseBoolean(p.getProperty("planetLayout",world ? "false" : "true")),
                    TerrainOptions.read(p),null,Boolean.parseBoolean(p.getProperty("globeTravel","false")));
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
