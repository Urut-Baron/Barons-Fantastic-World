package com.baronwu.fantasticworld;

import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 离线地形渲染器（开发用）。
 *
 * <p>高度图：{@code -Dbfw.render.out=/tmp/map.png}，可选
 * {@code bfw.render.size}（默认 512）、{@code bfw.render.step}（默认 8）、
 * {@code bfw.render.x} / {@code bfw.render.z}。
 *
 * <p>剖面图：{@code -Dbfw.section.out=/tmp/section.png}，可选
 * {@code bfw.section.z}（固定 Z）、{@code bfw.section.x}（起点 X）、
 * {@code bfw.section.width}（列数，默认 512）、{@code bfw.section.step}（每像素方块，默认 2）。
 * 剖面画的是密度本身的实心/空气，所以悬挑、镂空、洞穴都看得见。
 *
 * <p>渲染完自动停服。
 */
final class AtlasExport {
    private static final Logger LOG = LoggerFactory.getLogger("BFW-Render");

    static void renderIfRequested(ServerStartedEvent event) {
        MinecraftServer server = event.getServer();
        String mapOut = System.getProperty("bfw.render.out");
        String sectionOut = System.getProperty("bfw.section.out");
        boolean map = mapOut != null && !mapOut.isBlank();
        boolean section = sectionOut != null && !sectionOut.isBlank();
        // alpha.105 独立测试服直接调用正式地球仪管线，便于核对地图与实地河床。
        String globeOut=System.getProperty("bfw.globe.out");
        boolean globe=globeOut!=null && !globeOut.isBlank();
        if (!map && !section && !globe) return;
        long started = System.currentTimeMillis();
        try {
            ServerLevel level = server.overworld();
            var generator = (NoiseBasedChunkGenerator) level.getChunkSource().getGenerator();
            var random = level.getChunkSource().randomState();
            if (map) renderMap(level, generator, random, mapOut);
            if (section) renderSection(level, generator, random, sectionOut);
            if (globe) renderGlobe(level,random,globeOut);
            LOG.info("BFW render finished in {} ms", System.currentTimeMillis() - started);
        } catch (Throwable t) {
            LOG.error("BFW render failed", t);
        }
        server.halt(false);
    }

    // 与 GlobeScreen 静止后的本地地势图同分辨率、同光照，不把调试标记写进图像。
    private static void renderGlobe(ServerLevel level,net.minecraft.world.level.levelgen.RandomState state,
                                    String out) throws Exception {
        int pole=AtlasSettings.active.geography().pole();
        int x=Integer.getInteger("bfw.globe.x",0),z=Integer.getInteger("bfw.globe.z",0);
        int zoom=Math.clamp(Integer.getInteger("bfw.globe.zoom",4),1,16);
        int size=320;
        var center=GlobeView.center(pole,-2*pole,4*pole,x,z);
        var view=center.move(center.lon(),center.lat(),zoom);
        var pixels=GlobeTile.render(view,AtlasRelief.Layer.TERRAIN,size,state,null,
                level.getMinBuildHeight(),level.getHeight(),level.getSeaLevel());
        var img=new BufferedImage(size,size,BufferedImage.TYPE_INT_ARGB);
        for(int j=0;j<size;j++)for(int i=0;i<size;i++) {
            double u=((2*i+1.)/size-1)/zoom,v=(1-(2*j+1.)/size)/zoom;
            if(u*u+v*v>=1)continue;
            int at=3*(j*size+i);
            int rgb=(pixels[at]&255)<<16 | (pixels[at+1]&255)<<8 | (pixels[at+2]&255);
            img.setRGB(i,j,0xff000000|GlobeTile.light(rgb,u,v,true));
        }
        ImageIO.write(img,"png",new File(out));
        LOG.info("BFW globe: centre ({}, {}) zoom {} -> {}",x,z,zoom,out);
    }

    // ---- 高度图 ----

    private static void renderMap(ServerLevel level, NoiseBasedChunkGenerator generator,
                                  net.minecraft.world.level.levelgen.RandomState random, String out) throws Exception {
        long started = System.currentTimeMillis();
        int size = Integer.getInteger("bfw.render.size", 512);
        int step = Integer.getInteger("bfw.render.step", 8);
        int cx = Integer.getInteger("bfw.render.x", 0);
        int cz = Integer.getInteger("bfw.render.z", 0);
        int sea = level.getSeaLevel();
        int[] heights = new int[size * size];
        var bounds = net.minecraft.world.level.LevelHeightAccessor.create(level.getMinBuildHeight(), level.getHeight());
        try (var batch = new AtlasBatch()) {
            batch.run(size, py -> {
                int z = cz + (py - size / 2) * step;
                for (int px = 0; px < size; px++) {
                    int x = cx + (px - size / 2) * step;
                    heights[py * size + px] = generator.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, bounds, random);
                }
            });
        }
        int[] sorted = heights.clone();
        java.util.Arrays.sort(sorted);
        LOG.info("BFW heights: min {} p50 {} p90 {} max {}",
                sorted[0], sorted[sorted.length / 2], sorted[sorted.length * 9 / 10], sorted[sorted.length - 1]);
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        for (int py = 0; py < size; py++) {
            for (int px = 0; px < size; px++) {
                int h = heights[py * size + px];
                int west = heights[py * size + Math.max(0, px - 1)];
                int north = heights[Math.max(0, py - 1) * size + px];
                img.setRGB(px, py, terrainColor(h, sea, west, north));
            }
        }
        write(img, out);
        LOG.info("BFW render: {}x{} @{} blocks/px centre ({}, {}) -> {} ({} ms)",
                size, size, step, cx, cz, out, System.currentTimeMillis() - started);
    }

    private static int terrainColor(int h, int sea, int west, int north) {
        if (h < sea) {
            int d = sea - h;
            if (d < 8) return 0x6fb3b8;
            if (d < 20) return 0x3f7f97;
            if (d < 40) return 0x2a5675;
            return 0x1c3a52;
        }
        double t = Math.clamp((h - sea) / (double)(PeakHeight.LIMIT - sea), 0, 1);
        int r, g, b;
        if (t < 0.25) { double k = t / 0.25; r = lerp(0x6f, 0x9a, k); g = lerp(0x94, 0xb5, k); b = lerp(0x64, 0x8a, k); }
        else if (t < 0.45) { double k = (t - 0.25) / 0.2; r = lerp(0x9a, 0xb3, k); g = lerp(0xb5, 0xa5, k); b = lerp(0x8a, 0x8b, k); }
        else if (t < 0.7) { double k = (t - 0.45) / 0.25; r = lerp(0xb3, 0x8f, k); g = lerp(0xa5, 0x85, k); b = lerp(0x8b, 0x79, k); }
        else { double k = (t - 0.7) / 0.3; r = lerp(0x8f, 0xf2, k); g = lerp(0x85, 0xf4, k); b = lerp(0x79, 0xf2, k); }
        double slope = ((west - h) * 0.7 + (north - h) * 0.5);
        double light = 1 + 0.35 * Math.tanh(slope * 0.5);
        return 0xff000000 | (clamp255(r * light) << 16) | (clamp255(g * light) << 8) | clamp255(b * light);
    }

    // ---- 剖面图 ----

    // alpha.27 诊断：把预览的群系链路搬到服务端做等价测试。
    // 对比「预览用的 lookup」和「真实 biome source」在同一批坐标上的结果，输出一致率。
    static void probeBiomesIfRequested(ServerStartedEvent event) {
        String out = System.getProperty("bfw.probe.biomes");
        if (out == null || out.isBlank()) return;
        MinecraftServer server = event.getServer();
        try {
            var level = server.overworld();
            var generator = (NoiseBasedChunkGenerator) level.getChunkSource().getGenerator();
            var random = level.getChunkSource().randomState();
            var preview = AtlasBiomes.preview(generator.getBiomeSource(), random.sampler(), level.registryAccess(), level.getSeed());
            var actual = generator.getBiomeSource();
            var sampler = random.sampler();
            int tbAgree = 0, plainAgree = 0, total = 0;
            var sb = new StringBuilder("x,z,previewPath,preview,actual,plain\n");
            for (int i = 0; i < 120; i++) {
                int x = -1400 + (i % 12) * 230;
                int z = 900 + (i / 12) * 230;
                int y = generator.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, random) + 1;
                int qx = x >> 2, qy = y >> 2, qz = z >> 2;
                var p = preview.lookup().sample(qx, qy, qz);
                var a = actual.getNoiseBiome(qx, qy, qz, sampler);
                var plain = actual.getNoiseBiome(qx, qy, qz, sampler);
                String pk = p.unwrapKey().map(k -> k.location().toString()).orElse("?");
                String ak = a.unwrapKey().map(k -> k.location().toString()).orElse("?");
                if (pk.equals(ak)) tbAgree++;
                if (ak.equals(plain.unwrapKey().map(k -> k.location().toString()).orElse("?"))) plainAgree++;
                total++;
                sb.append(x).append(',').append(z).append(',').append(preview.path()).append(',')
                  .append(pk).append(',').append(ak).append(',').append(ak).append('\n');
            }
            // alpha.28: 在真实区块的同一 XYZ 核对方块群系，覆盖预览的地表高度与群系边界查询。
            sb.append("\n# block comparison: x,y,z,preview,live,baseSurfaceY,liveSurfaceY\n");
            for (int i=0;i<8;i++) {
                int x=-334+i*31, z=-224+i*19;
                var sample=AtlasSurface.sample(generator,level,random,preview,x,z);
                var pos=new net.minecraft.core.BlockPos(x,sample.y(),z);
                level.getChunk(x >> 4,z >> 4);
                int liveY=level.getHeight(Heightmap.Types.WORLD_SURFACE,x,z);
                sb.append(x).append(',').append(sample.y()).append(',').append(z).append(',')
                  .append(sample.biome().unwrapKey()).append(',').append(level.getBiome(pos).unwrapKey())
                  .append(',').append(sample.y()).append(',').append(liveY).append('\n');
            }
            sb.append("\n# path=").append(preview.path()).append(" total=").append(total)
              .append(" tbAgree=").append(tbAgree).append("\n");
            java.nio.file.Files.writeString(java.nio.file.Path.of(out), sb.toString());
            LOG.info("BFW biome probe: path={} total={} previewMatchesActual={}/{}", preview.path(), total, tbAgree, total);
        } catch (Throwable t) {
            LOG.error("BFW biome probe failed", t);
        }
        server.halt(false);
    }

    // alpha.27 诊断：对比“预览用的初始密度高度”和“真实方块地表高度”。
    static void probeHeightsIfRequested(ServerStartedEvent event) {
        String out = System.getProperty("bfw.probe.out");
        if (out == null || out.isBlank()) return;
        MinecraftServer server = event.getServer();
        try {
            var level = server.overworld();
            var generator = (NoiseBasedChunkGenerator) level.getChunkSource().getGenerator();
            var random = level.getChunkSource().randomState();
            var sb = new StringBuilder("x,z,initialHeight,actualTop\n");
            for (int i = 0; i < 24; i++) {
                int x = -1024 + i * 53;
                int z = 1387 + (i % 5) * 41;
                int initial = generator.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, random);
                var column = generator.getBaseColumn(x, z, level, random);
                int actual = level.getMinBuildHeight();
                for (int y = level.getMaxBuildHeight() - 1; y >= level.getMinBuildHeight(); y--) {
                    if (!column.getBlock(y).isAir()) { actual = y; break; }
                }
                sb.append(x).append(',').append(z).append(',').append(initial).append(',').append(actual).append('\n');
            }
            java.nio.file.Files.writeString(java.nio.file.Path.of(out), sb.toString());
            LOG.info("BFW probe written to {}", out);
        } catch (Throwable t) {
            LOG.error("BFW probe failed", t);
        }
        server.halt(false);
    }

    // 用 locate 自身的三维搜索，并读取生成后的区块，才能发现“群系是海洋、脚下却是山”的回归。
    static void probeOceansIfRequested(ServerStartedEvent event) {
        String out = System.getProperty("bfw.probe.oceans");
        if (out == null || out.isBlank()) return;
        var server = event.getServer();
        var level = server.overworld();
        int sea = level.getSeaLevel();
        var csv = new StringBuilder("seed,startX,startZ,target,found,x,y,z,biomeAtSea,surfaceY,seaBlock,waterOrIce\n");
        try {
            for (var target : java.util.List.of(Biomes.OCEAN, Biomes.DEEP_OCEAN)) {
                for (int offset : new int[]{-2048, 0, 2048}) {
                    var start = new BlockPos(offset, sea, -offset);
                    var hit = level.findClosestBiome3d(b -> b.is(target), start, 6400, 32, 64);
                    csv.append(level.getSeed()).append(',').append(offset).append(',').append(-offset)
                            .append(',').append(target.location()).append(',');
                    if (hit == null) {
                        csv.append("false,,,,,,,\n");
                        continue;
                    }
                    var pos = hit.getFirst();
                    var atSea = new BlockPos(pos.getX(), sea - 1, pos.getZ());
                    var state = level.getBlockState(atSea);
                    int surfaceY = level.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ()) - 1;
                    csv.append("true,").append(pos.getX()).append(',').append(pos.getY()).append(',')
                            .append(pos.getZ()).append(',').append(level.getBiome(atSea).unwrapKey().orElseThrow().location())
                            .append(',').append(surfaceY).append(',').append(BuiltInRegistries.BLOCK.getKey(state.getBlock()))
                            .append(',').append(state.getFluidState().is(FluidTags.WATER) || state.is(BlockTags.ICE)).append('\n');
                }
            }
            java.nio.file.Files.writeString(java.nio.file.Path.of(out), csv.toString());
            LOG.info("BFW ocean probe written to {}", out);
        } catch (Exception e) {
            LOG.error("BFW ocean probe failed", e);
        } finally {
            server.halt(false);
        }
    }

    private static void renderSection(ServerLevel level, NoiseBasedChunkGenerator generator,
                                      net.minecraft.world.level.levelgen.RandomState random, String out) throws Exception {
        long started = System.currentTimeMillis();
        int width = Integer.getInteger("bfw.section.width", 512);
        int step = Integer.getInteger("bfw.section.step", 2);
        int x0 = Integer.getInteger("bfw.section.x", 0);
        int z = Integer.getInteger("bfw.section.z", 0);
        int minY = level.getMinBuildHeight();
        int maxY = level.getMaxBuildHeight();
        int yStep = 4;
        int rows = (maxY - minY) / yStep;
        int sea = level.getSeaLevel();
        BufferedImage img = new BufferedImage(width, rows, BufferedImage.TYPE_INT_RGB);
        for (int px = 0; px < width; px++) {
            int x = x0 + px * step;
            var column = generator.getBaseColumn(x, z, level, random);
            for (int py = 0; py < rows; py++) {
                int y = maxY - 1 - py * yStep;
                var state = column.getBlock(y);
                int rgb;
                if (state.isAir()) {
                    rgb = skyColor(y, maxY);
                } else if (!state.getFluidState().isEmpty()) {
                    rgb = 0x2f5d8a;
                } else {
                    // 岩石：按高度做一点明暗，海平面附近偏暖
                    double t = Math.clamp((y - minY) / (double)(maxY - minY), 0, 1);
                    rgb = ((int)(0x6a + 40 * t) << 16) | ((int)(0x62 + 30 * t) << 8) | (int)(0x5a + 20 * t);
                }
                img.setRGB(px, py, rgb);
            }
        }
        // 海平面标记线
        int seaRow = (maxY - sea) / yStep;
        if (seaRow >= 0 && seaRow < rows) {
            for (int px = 0; px < width; px += 4) img.setRGB(px, seaRow, 0x66ccff);
        }
        write(img, out);
        LOG.info("BFW section: {}x{} @{} blocks/px z={} x0={} -> {} ({} ms)",
                width, rows, step, z, x0, out, System.currentTimeMillis() - started);
    }

    private static int skyColor(int y, int maxY) {
        double t = Math.clamp((double) y / maxY, 0, 1);
        int r = (int)(0x14 + 40 * t), g = (int)(0x1c + 60 * t), b = (int)(0x28 + 90 * t);
        return (r << 16) | (g << 8) | b;
    }

    // ---- 工具 ----

    private static void write(BufferedImage img, String out) throws Exception {
        File file = new File(out);
        File parent = file.getParentFile();
        if (parent != null) parent.mkdirs();
        ImageIO.write(img, "png", file);
    }

    private static int lerp(int a, int b, double t) { return (int)Math.round(a + (b - a) * Math.clamp(t, 0, 1)); }
    private static int clamp255(double v) { return (int)Math.clamp(Math.round(v), 0, 255); }
}
