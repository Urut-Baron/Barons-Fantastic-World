package com.baronwu.fantasticworld;

import java.lang.ref.WeakReference;
import java.util.Arrays;

/**
 * alpha.55 供 ColumnLift 使用的连续山面。按世界坐标平滑抬升和原版地基，
 * 再用种子驱动的短波噪声补回坡面细节。每个生成线程只缓存邻近的列。
 */
final class MountainSurface {
    // 普通丘陵保留原版洞口。进入山腰后，地表密度只穿过零点一次。
    static final int SEA = 63; // 与主世界海面共用高度，只削减潮线之上的地形。
    static final int FOOT = 40, SLOPE = 96;
    // 深层不移位，在海平面下方逐渐封顶，避免洞室随抬升量拉伸。
    static final int CAVE_TOP = 10, SEAL = 54;
    // 原版 squeeze 的输出约为 ±0.46，过渡带使用相近量级。
    static final double LIMIT = .45;
    // 12 格覆盖三个气候格。三次样条既能消除四格台阶，又保留峡湾弯道。
    private static final int STEP = 12;
    private static final double[][] WEIGHTS = SummitRelief.weights(STEP);
    private final HorizontalCache.Tile rises = new HorizontalCache.Tile(64);
    private final HorizontalCache.Tile depths = new HorizontalCache.Tile(64);

    private WeakReference<ColumnLift> source = new WeakReference<>(null);
    private AtlasSettings settings;
    private final long[] keys = new long[32*32];
    record Profile(double height, double blend, double shore) {}
    private final Profile[] profiles = new Profile[keys.length];

    Profile profile(ColumnLift column, AtlasSettings active, int x, int z, double raw) {
        if (source.get() != column || settings != active) {
            source = new WeakReference<>(column);
            settings = active;
            Arrays.fill(profiles, null);
        }
        int slot = (x & 31) + (z & 31) * 32;
        long key = ((long)x << 32) | Integer.toUnsignedLong(z);
        if (keys[slot] != key || profiles[slot] == null) {
            profiles[slot] = sample(column, active, x, z, raw);
            keys[slot] = key;
        }
        return profiles[slot];
    }

    private static final Profile UNCHANGED = new Profile(0, 0, 0);

    private Profile sample(ColumnLift column, AtlasSettings active, int x, int z, double raw) {
        Planet planet = active.planet();
        long seed = planet.seed();
        double blend = fade(raw, FOOT, SLOPE);
        // 在裂谷肩部逐渐交还给原有裂谷密度，避免削掉出口和两侧谷肩。
        double rift = active.rift() == null ? 0 : active.rift().weight(x, z);
        double fjord = planet.zones() == null ? 0 : planet.zones().fjord(x, z);
        // 仅在峡湾核心完全启用海岸过渡，关闭山地权重时不干预海岸。
        double coast = fade(fjord, .15, .55) * Math.min(1, active.terrain().mountain().weight());
        if (rift >= .5) return UNCHANGED;
        // alpha.57 谷底按有向水路定高。海岸、峡湾和裂谷交还给原本的地形。
        var zones=planet.zones();
        var valley=zones==null ? ValleyNetwork.NONE : zones.section(x,z);
        double bed=valley.floor()*(1-fjord);
        // 先降到潮线，再交还低地。岸边只能削低，不能把海底填到谷底高度。
        double margin=bed>0 ? planet.earth().margin(x,z) : 0;
        double coastFade=fade(margin,.006,.028);
        double floorMix=bed*fade(margin,-.012,0);
        if (blend==0 && coast==0 && floorMix==0) return UNCHANGED;
        int dx = Math.floorMod(x, STEP), dz = Math.floorMod(z, STEP);
        double[] wx = WEIGHTS[dx], wz = WEIGHTS[dz];
        double rise = 0, base = 0, shoreBase = 0, land = 0;
        var depth = column.mountainDepth().orElseThrow();
        for (int j = 0; j < 4; j++) {
            int v = z - dz + (j-1)*STEP;
            for (int i = 0; i < 4; i++) {
                int u = x - dx + (i-1)*STEP;
                double weight = wx[i] * wz[j];
                double node = rises.at(column.lift(), u, v);
                rise += weight * node;
                // 原版 depth 随 Y 每 128 格减 1。用零点估算地面，不让洞口参与估高。
                double floor = Math.clamp(128 * depths.at(depth, u, v), 60, 180);
                base += weight * floor;
                // 峡湾边缘抬升归零处以潮线为锚点，避免保留地基的四格直坎。
                double inland = weight * fade(node, 0, FOOT);
                land += inland;
                shoreBase += inland * (floor - SEA);
            }
        }
        // 各层旋转不同角度，避免细节与坐标轴平行。峰谷振幅依次为 8、4、1.5 格。
        double folds = 8 * Planet.noise((.8*x+.6*z)/48, (.8*z-.6*x)/48, seed ^ 0xa591L)
                     + 4 * Planet.noise((.8*x-.6*z)/18, (.8*z+.6*x)/18, seed ^ 0xb773L)
                     + 1.5 * Planet.noise((.96*x+.28*z)/7, (.96*z-.28*x)/7, seed ^ 0x1ca9L);
        // 只在山脚附近削低已有岸壁。完全没有抬升的水域禁止加高。
        // 相邻样点带来的抬升不足四格时淡出，避免在海床边缘留下硬截面。
        double shore = coast * fade(rise, 0, 4);
        double inlandHeight = base + folds;
        if (zones!=null && active.geography().openValleys() && active.geography().shapedHighlands() && raw>FOOT) {
            // 降低原版地基和短波噪声对台面、台缘的影响。主峰与峡湾保留岩壁起伏。
            var zone=zones.zone(x,z);
            double calm=fade(zone.plateau(),0,.48)*(1-fade(zone.range(),0,.28))*(1-fjord);
            inlandHeight+=calm*((88-base)*.79-.78*folds);
        }
        double coastalHeight = SEA + shoreBase + land * folds;
        double height = rise + inlandHeight + shore * (coastalHeight - inlandHeight);
        // 谷心留出浅槽，稍远处仍保留可步行的河岸。两端沿同一水路逐渐混合。
        height+=floorMix*(SEA+(6+valley.rise())*coastFade-height);
        blend=Math.max(blend,floorMix*fade(margin,.004,.012)*fade(raw,0,1));
        shore=Math.max(shore,floorMix);
        if (active.geography().tallPeaks()) height = PeakHeight.shape(height);
        blend = Math.max(blend, shore * fade(raw, 0, FOOT));
        double keep = 1 - fade(rift, 0, .5);
        return new Profile(height, keep * blend, keep * shore);
    }

    static double density(double height, int y) {
        // 约十格内过渡到实心，给山脚和结构密度留出混合空间。
        return LIMIT * Math.clamp((height - y) / 10, -1, 1);
    }

    static double fade(double value, double start, double end) {
        double t = Math.clamp((value - start) / (end - start), 0, 1);
        return t*t*(3-2*t);
    }
}
