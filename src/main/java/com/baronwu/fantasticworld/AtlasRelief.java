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

    int color(int x, int z, int h, int west, int north, int scale, Layer layer, AtlasBiomes biomes, int rawHeight) {
        double slope = ((west - h) * .72 + (north - h) * .54) / scale;
        double light = 1 + .24 * Math.tanh(1.9 * slope);
        int rgb;
        if (layer == Layer.BIOMES) {
            var holder=biomes.sample(x, Math.max(sea,rawHeight+1), z);
            var biome=holder.value();
            if(holder.is(net.minecraft.tags.BiomeTags.IS_OCEAN)) rgb=0x417b9c;
            else if(holder.is(net.minecraft.tags.BiomeTags.IS_RIVER)) rgb=0x559eae;
            else if(holder.is(net.minecraft.world.level.biome.Biomes.DESERT)) rgb=0xd9b874;
            else if(holder.is(net.minecraft.tags.BiomeTags.IS_FOREST) || holder.is(net.minecraft.tags.BiomeTags.IS_JUNGLE))
                rgb=mix(0x376e55,biome.getFoliageColor(),.30);
            else rgb=mix(biome.getGrassColor(x,z),biome.getFoliageColor(),.25);
        } else if (h < sea) {
            double depth = sea - h;
            rgb = depth < 9 ? mix(0x75b8b3, 0x448a9a, depth / 9)
                    : mix(0x448a9a, 0x244f70, (depth - 9) / 20);
        } else if (layer == Layer.TEMPERATURE) {
            double t = temperature.compute(new DensityFunction.SinglePointContext(x, h + 1, z));
            rgb = t < 0 ? mix(0x96bba3, 0x6798be, -t) : mix(0x96bba3, 0xd7894e, t);
        } else {
            int above = h - sea;
            rgb = above < 52 ? mix(0x9ab58a, 0x678969, above / 52.0)
                    : above < 145 ? mix(0x678969, 0xb3a58b, (above - 52) / 93.0)
                    : mix(0xb3a58b, 0xe9e6db, (above - 145) / 190.0);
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
