package com.baronwu.fantasticworld;

import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.util.KeyDispatchDataCodec;

/** Regional overview, sampled before caves, surface blocks and decorations. */
final class AtlasRelief {
    enum Layer { TERRAIN, TEMPERATURE, BIOMES }

    private final DensityFunction surface, temperature, coast;
    private final int bottom, top, sea;

    AtlasRelief(RandomState random, int minY, int depth, int seaLevel) {
        surface = random.router().initialDensityWithoutJaggedness().mapAll(AtlasRelief::cacheColumn);
        coast = random.router().finalDensity();
        temperature = random.sampler().temperature();
        bottom = minY;
        top = minY + depth - 1;
        sea = seaLevel;
    }

    private static final DensityFunctions.MarkerOrMarked FLAT =
            (DensityFunctions.MarkerOrMarked) DensityFunctions.flatCache(DensityFunctions.zero());
    private static final DensityFunctions.MarkerOrMarked COLUMN =
            (DensityFunctions.MarkerOrMarked) DensityFunctions.cache2d(DensityFunctions.zero());

    private static DensityFunction cacheColumn(DensityFunction f) {
        if (f instanceof DensityFunctions.MarkerOrMarked marker
                && (marker.type() == FLAT.type() || marker.type() == COLUMN.type()))
            return new ColumnCache(marker.wrapped());
        return f;
    }

    // The atlas samples several heights in each column outside the chunk generator's own caches.
    private static final class ColumnCache implements DensityFunction.SimpleFunction {
        private final DensityFunction source;
        private long lastKey = Long.MIN_VALUE;
        private double lastValue;
        ColumnCache(DensityFunction source) { this.source = source; }
        public double compute(FunctionContext p) {
            long key = ((long)p.blockX() << 32) | Integer.toUnsignedLong(p.blockZ());
            if (key != lastKey) {
                lastValue = source.compute(p);
                lastKey = key;
            }
            return lastValue;
        }
        public double minValue() { return source.minValue(); }
        public double maxValue() { return source.maxValue(); }
        public KeyDispatchDataCodec<? extends DensityFunction> codec() { return source.codec(); }
    }

    int height(int x, int z) {
        int low = bottom, high = top;
        while (high - low > 1) {
            int y = (low + high) >> 1;
            if (surface.compute(new DensityFunction.SinglePointContext(x, y, z)) > 0) low = y;
            else high = y;
        }
        // Refine the shoreline where small differences in elevation change land into water.
        if (Math.abs(low - sea) < 15) {
            double atSea = coast.compute(new DensityFunction.SinglePointContext(x, sea, z));
            // Keep coastal relief continuous. Density magnitudes describe rock, not water depth.
            int bed = low + (int)Math.round(5 * (1 - Math.abs(low - sea) / 15.0));
            return atSea > 0 ? Math.max(sea, bed) : Math.min(sea - 1, bed);
        }
        return low;
    }

    // At continental zoom a one-pixel cove can span over a hundred blocks.
    // Generalize the relief using neighboring samples at the same map scale.
    static int mapHeight(int[][] heights, int c, int r, int stride, int blocksPerPixel) {
        int center = heights[r][c];
        if (blocksPerPixel <= 32) return center;
        int lastCol = ((heights[r].length - 1) / stride) * stride;
        int lastRow = ((heights.length - 1) / stride) * stride;
        int west = Math.max(0, c-stride), east = Math.min(lastCol, c+stride);
        int north = Math.max(0, r-stride), south = Math.min(lastRow, r+stride);
        double mean = (4.0*center + 2.0*(heights[r][west]+heights[r][east]+heights[north][c]+heights[south][c])
                + heights[north][west]+heights[north][east]+heights[south][west]+heights[south][east])/16.0;
        double blend = Math.clamp((blocksPerPixel-32)/64.0,0,1);
        return (int)Math.round(center + blend*(mean-center));
    }

    // 地形色带：按"高于海平面多少格"分档，每档一个固定颜色。
    // 为什么不用连续渐变：渐变下 5 格与 20 格的高差看起来几乎一样，这正是旧版"看不出地形变化"的原因。
    // 分档后，两处高度差落在不同档位时颜色必然不同，人眼可以直接比较。参考 ReTerraForged 的 HYPSOMETRIC 视图。
    private static int terrainBand(int above) {
        if (above <= 6)   return 0xcfc39a; // 沙岸
        if (above <= 30)  return 0x8fae7a; // 低地绿
        if (above <= 60)  return 0x6f9464; // 平原绿
        if (above <= 95)  return 0x567d55; // 丘陵深绿
        if (above <= 130) return 0x8d9660; // 高地黄绿
        if (above <= 165) return 0xb09a6a; // 台地棕
        if (above <= 200) return 0x8f8579; // 岩壁灰褐
        if (above <= 240) return 0xb9b6ae; // 高山灰
        return 0xf2f4f2;                  // 雪白
    }

    // 水体按深度分档：浅海青 → 深海蓝 → 海盆近黑，海岸线因此更容易辨认。
    private static int waterBand(int depth) {
        if (depth <= 8)  return 0x6fb3b8;
        if (depth <= 20) return 0x3f7f97;
        if (depth <= 40) return 0x2a5675;
        return 0x1c3a52;
    }

    static int color(int sea, int x, int z, int h, int west, int north, int scale, Layer layer, net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> holder,
              int floor, int surfaceY, boolean wet, double surfaceTemperature) {
        // 坡面光照：西、北两个方向的邻接高度差合成一个大致的"西北向光"，用 tanh 压住极端值。
        // 系数从 0.24 提到 0.42，让山脊和谷地在缩略图上也能看出立体感；但上限仍是 ±42%，不会过曝。
        double slope = ((west - h) * .72 + (north - h) * .54) / scale;
        double light = 1 + .42 * Math.tanh(2.1 * slope);
        int rgb;
        if (layer == Layer.TEMPERATURE) {
            // 海上也要读出纬度变化；坡面阴影会使同温度的两面山坡呈现不同色值。
            double t=surfaceTemperature;
            rgb=t < 0 ? mix(0x96bba3,0x6798be,-t) : mix(0x96bba3,0xd7894e,t);
            return 0xff000000 | rgb;
        } else if (wet) {
            rgb=waterBand(surfaceY-1-floor);
        } else if (layer == Layer.BIOMES) {
            var biome=holder.value();
            if(holder.is(net.minecraft.tags.BiomeTags.IS_OCEAN)) rgb=0x417b9c;
            else if(holder.is(net.minecraft.tags.BiomeTags.IS_RIVER)) rgb=0x559eae;
            else if(holder.is(net.minecraft.world.level.biome.Biomes.DESERT)) rgb=0xd9b874;
            else if(holder.is(net.minecraft.tags.BiomeTags.IS_FOREST) || holder.is(net.minecraft.tags.BiomeTags.IS_JUNGLE))
                rgb=0x376e55;
            else rgb=mix(biome.getGrassColor(x,z),biome.getFoliageColor(),.25);
        } else {
            rgb = terrainBand(floor - sea);
        }
        return 0xff000000 | (tone(rgb >> 16, light) << 16) | (tone(rgb >> 8, light) << 8) | tone(rgb, light);
    }

    private static int tone(int component, double light) {
        return Math.clamp((int)Math.round((component & 255) * light), 0, 255);
    }

    private static int mix(int a, int b, double t) {
        t = Math.clamp(t, 0, 1);
        int r = (int)Math.round((a >> 16) * (1-t) + (b >> 16) * t);
        int g = (int)Math.round(((a >> 8) & 255) * (1-t) + ((b >> 8) & 255) * t);
        int blue = (int)Math.round((a & 255) * (1-t) + (b & 255) * t);
        return (r << 16) | (g << 8) | blue;
    }
}
