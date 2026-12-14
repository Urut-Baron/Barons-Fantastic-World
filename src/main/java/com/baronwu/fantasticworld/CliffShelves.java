package com.baronwu.fantasticworld;

import java.lang.ref.WeakReference;
import java.util.Arrays;
import net.minecraft.world.level.levelgen.DensityFunction.FunctionContext;
import net.minecraft.world.level.levelgen.DensityFunction.SinglePointContext;

final class CliffShelves {
    private CliffShelves() {}

    // 一片崖肩只选一个高度；相邻候选区之间留出整段裸崖。
    private static final int CELL = 64;
    private static final int[] DX = {1, 1, 0, -1, -1, -1, 0, 1};
    private static final int[] DZ = {0, 1, 1, 1, 0, -1, -1, -1};
    private static final ThreadLocal<Patches> PATCHES = ThreadLocal.withInitial(Patches::new);

    static boolean contains(Strata strata, FunctionContext p) {
        int cx = Math.floorDiv(p.blockX(), CELL), cz = Math.floorDiv(p.blockZ(), CELL);
        Patch patch = PATCHES.get().at(strata, cx, cz);
        return patch != Patch.EMPTY && patch.contains(p.blockX(), p.blockY(), p.blockZ());
    }

    private static final class Patches {
        private final Patch[] values = new Patch[64];
        private final long[] keys = new long[64];
        private WeakReference<Strata> source = new WeakReference<>(null);
        private AtlasSettings settings;

        Patch at(Strata strata, int cx, int cz) {
            if (source.get() != strata || settings != AtlasSettings.active) {
                source = new WeakReference<>(strata);
                settings = AtlasSettings.active;
                Arrays.fill(values, null);
            }
            int index = (cx & 7) + 8 * (cz & 7);
            long key = ((long)cx << 32) | Integer.toUnsignedLong(cz);
            if (values[index] == null || keys[index] != key) {
                values[index] = locate(strata, cx, cz);
                keys[index] = key;
            }
            return values[index];
        }
    }

    private static Patch locate(Strata strata, int cx, int cz) {
        long mix = ((long)cx * 341873128712L) ^ ((long)cz * 132897987541L);
        mix = (mix ^ (mix >>> 29)) * 0x9e3779b97f4a7c15L;
        int x = cx * CELL + 32 + (int)((mix >>> 33) & 15) - 8;
        int z = cz * CELL + 32 + (int)((mix >>> 49) & 15) - 8;
        // alpha.53 只在冷海岸山带挑选岩鳞，避免高原山腰和温暖海岸重复出现。
        var planet=AtlasSettings.active.planet();
        if(planet!=null && planet.zones()!=null && planet.zones().fjord(x,z)<.24)return Patch.EMPTY;
        var column = new SinglePointContext(x, 0, z);
        double region = strata.mask().isPresent() ? strata.mask().get().compute(column) : 1.0;
        if (region < 0.22) return Patch.EMPTY;

        // 找到朝天的岩面，再核对岩面两侧。单凭抬升梯度无法分辨崖肩和整面斜坡。
        int lo = strata.minY() + 12, hi = strata.maxY() - 4;
        if (lo >= hi || solid(strata, x, hi, z)) return Patch.EMPTY;
        int y = hi - 12;
        while (y >= lo && !solid(strata, x, y, z)) y -= 12;
        if (y < lo) return Patch.EMPTY;
        int air = y + 12;
        while (air - y > 1) {
            int mid = y + (air - y) / 2;
            if (solid(strata, x, mid, z)) y = mid;
            else air = mid;
        }
        double phase = strata.phase().isPresent() ? strata.phase().get().compute(column) : 0.0;
        int start = Math.floorMod((int)(mix >>> 16), 8);
        for (int i = 0; i < 8; i++) {
            int k = (start + i) & 7;
            double length = Math.hypot(DX[k], DZ[k]);
            double nx = DX[k] / length, nz = DZ[k] / length;
            int bx = x - (int)Math.round(9 * nx), bz = z - (int)Math.round(9 * nz);
            int fx = x + (int)Math.round(9 * nx), fz = z + (int)Math.round(9 * nz);
            if (!solid(strata, bx, y - 3, bz) || solid(strata, bx, y + 5, bz)
                    || solid(strata, fx, y - 14, fz) || solid(strata, fx, y, fz)) continue;
            if (!solid(strata, x, y - 3, z)) continue;
            int side = phase >= 0 ? 1 : -1;
            int sx = x - (int)Math.round(side * 7 * nz), sz = z + (int)Math.round(side * 7 * nx);
            boolean second = solid(strata, sx, y - 7, sz);
            return new Patch(x, y - 2, z, nx, nz, 12 + 3 * Math.min(1, Math.abs(phase)),
                    8 + 4 * Math.min(1, region), side, second);
        }
        return Patch.EMPTY;
    }

    private static boolean solid(Strata strata, int x, int y, int z) {
        return strata.argument().compute(new SinglePointContext(x, y, z)) > 0;
    }

    private record Patch(int x, int y, int z, double nx, double nz,
                         double halfWidth, double reach, int side, boolean second) {
        static final Patch EMPTY = new Patch(0, 0, 0, 0, 0, 0, 0, 0, false);

        boolean contains(int px, int py, int pz) {
            int dy = py - y;
            if (dy > 1 || dy < -9) return false;
            int dx = px - x, dz = pz - z;
            double out = dx * nx + dz * nz, along = -dx * nz + dz * nx;
            return plate(out, along, dy, halfWidth, reach)
                    || (second && plate(out, along - side * 7, dy + 5, 8, reach * 0.75));
        }

        private boolean plate(double out, double along, int dy, double width, double length) {
            if (out < -3 || Math.abs(along) >= width) return false;
            double t = along / width;
            double edge = length * (1 - t * t) * (1 + 0.12 * side * t);
            if (out > edge) return false;
            int top = (int)Math.round(side * t);
            int thickness = 1 + (int)(3 * Math.clamp((edge - out) / length, 0.0, 1.0));
            return dy <= top && dy > top - thickness;
        }
    }
}
