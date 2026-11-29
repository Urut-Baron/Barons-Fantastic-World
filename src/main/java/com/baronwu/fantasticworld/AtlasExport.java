package com.baronwu.fantasticworld;

import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * alpha.18: 离线地形渲染器（开发用）。
 *
 * <p>用 {@code -Dbfw.render.out=/tmp/map.png} 启动服务器，服务器会在世界加载完成后
 * 采样一片区域的地表高度、写成 PNG，然后自动停服。这样不用开客户端也能看山形。
 *
 * <p>可调参数：{@code bfw.render.size}（像素，默认 512）、{@code bfw.render.step}
 * （每像素多少方块，默认 8）、{@code bfw.render.x} / {@code bfw.render.z}（中心，默认 0,0）。
 */
final class AtlasExport {
    private static final Logger LOG = LoggerFactory.getLogger("BFW-Render");

    static void renderIfRequested(ServerStartedEvent event) {
        MinecraftServer server = event.getServer();
        String out = System.getProperty("bfw.render.out");
        if (out == null || out.isBlank()) return;
        long started = System.currentTimeMillis();
        try {
            ServerLevel level = server.overworld();
            var generator = (NoiseBasedChunkGenerator) level.getChunkSource().getGenerator();
            var random = level.getChunkSource().randomState();
            int size = Integer.getInteger("bfw.render.size", 512);
            int step = Integer.getInteger("bfw.render.step", 8);
            int cx = Integer.getInteger("bfw.render.x", 0);
            int cz = Integer.getInteger("bfw.render.z", 0);
            int sea = level.getSeaLevel();
            int[] heights = new int[size * size];
            for (int py = 0; py < size; py++) {
                int z = cz + (py - size / 2) * step;
                for (int px = 0; px < size; px++) {
                    int x = cx + (px - size / 2) * step;
                    heights[py * size + px] = generator.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, random);
                }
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
                    img.setRGB(px, py, color(h, sea, west, north));
                }
            }
            File file = new File(out);
            File parent = file.getParentFile();
            if (parent != null) parent.mkdirs();
            ImageIO.write(img, "png", file);
            LOG.info("BFW render: {}x{} @{} blocks/px centre ({}, {}) -> {} ({} ms)",
                    size, size, step, cx, cz, out, System.currentTimeMillis() - started);
        } catch (Throwable t) {
            LOG.error("BFW render failed", t);
        }
        server.halt(false);
    }

    private static int color(int h, int sea, int west, int north) {
        if (h < sea) {
            int d = sea - h;
            if (d < 8) return 0x6fb3b8;
            if (d < 20) return 0x3f7f97;
            if (d < 40) return 0x2a5675;
            return 0x1c3a52;
        }
        // 连续色带：绿 -> 黄 -> 褐 -> 灰 -> 白，按 0..960 拉伸，高差一眼可见。
        double t = Math.clamp((h - sea) / 960.0, 0, 1);
        int r, g, b;
        if (t < 0.25) { double k = t / 0.25; r = lerp(0x6f, 0x9a, k); g = lerp(0x94, 0xb5, k); b = lerp(0x64, 0x8a, k); }
        else if (t < 0.45) { double k = (t - 0.25) / 0.2; r = lerp(0x9a, 0xb3, k); g = lerp(0xb5, 0xa5, k); b = lerp(0x8a, 0x8b, k); }
        else if (t < 0.7) { double k = (t - 0.45) / 0.25; r = lerp(0xb3, 0x8f, k); g = lerp(0xa5, 0x85, k); b = lerp(0x8b, 0x79, k); }
        else { double k = (t - 0.7) / 0.3; r = lerp(0x8f, 0xf2, k); g = lerp(0x85, 0xf4, k); b = lerp(0x79, 0xf2, k); }
        // 西北向光照
        double slope = ((west - h) * 0.7 + (north - h) * 0.5);
        double light = 1 + 0.35 * Math.tanh(slope * 0.5);
        return 0xff000000 | (clamp255(r * light) << 16) | (clamp255(g * light) << 8) | clamp255(b * light);
    }

    private static int lerp(int a, int b, double t) { return (int)Math.round(a + (b - a) * Math.clamp(t, 0, 1)); }
    private static int clamp255(double v) { return (int)Math.clamp(Math.round(v), 0, 255); }
}
