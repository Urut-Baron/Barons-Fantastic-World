package com.baronwu.fantasticworld;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * alpha.97 风蚀沙漠结构性地貌层（纯数学，供专项检查直接采样）。
 * 参考莱格《风蚀沙漠》(BV15y4y1976J) 截图量化目标：大跨度贯通拱门（跨度 10–18、洞高 8–16、
 * 半椭圆洞口、粗拱腿、≥3 格岩帽）、结构性蘑菇石（颈半径 2–3.5、头半径 3–4.5 倍颈、平顶戴沙）、
 * 以及低地圆丘群。噪声侵蚀（AeolianCarveField）只做层理凹槽，结构性悬空由本层显式几何保证。
 * 拱门在沟壑夹持的窄脊上选址，沿脊窄轴掏通；蘑菇石在低地以「细颈 + 宽帽 + 环沟」密度造型，
 * 帽体用 max(base, SOLID) 在空气中也能实体化（真悬空）。选址懒验证 + 线程局部直接映射缓存。
 */
final class AeolianStructures {
    private AeolianStructures() {}

    // 拱门选址网格边长：每片沙漠约 (2r/96)² 个候选，验证通过率约一成 → 数十座拱门。
    private static final int ARCH_CELL = 96;
    // 蘑菇石选址网格边长：低地每 56 格一个候选，约四成通过 → 成片蘑菇石群。
    private static final int MUSH_CELL = 56;
    // 选址抖动幅度（格比例）：打破网格规则感。
    private static final double JITTER = .38;
    // 实体密度：高于沙漠实心密度上限约 0.46，保证蘑菇体在空气中也是岩石。
    private static final double SOLID = .5;
    // 掏蚀量：与 AeolianCarveField.MAX_CARVE 同源，2.0 保证被掏处密度必为负（空气）。
    private static final double CARVE = 2.0;
    // 与 AeolianCarveField 一致的低地参考基底与掏蚀下限。
    private static final double SURFACE_BASE = 70;
    private static final int MIN_Y = 66;
    // 8 方向单位向量（对角归一化），反向索引差 4，与 AeolianCarveField 方向表一致。
    private static final double S = Math.sqrt(.5);
    private static final double[] UX = {1,-1,0,0,S,S,-S,-S}, UZ = {0,0,1,-1,S,-S,S,-S};

    /** 结构场地：kind 1=拱门 2=蘑菇石 0=空。拱门用 ax/az（洞口宽度方向）与 nx/nz（脊厚方向）；
     *  蘑菇石用 rn/rc/hn/tc/ground。seed 供边缘噪声。 */
    record Site(int kind, int cx, int cz, double ax, double az, double nx, double nz,
                double span, double spring, double wall, double rise, double through,
                double rn, double rc, double hn, double tc, double ground, long seed) {
        static final Site NONE = new Site(0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0);
    }

    private static final ThreadLocal<Cache> CACHE = ThreadLocal.withInitial(Cache::new);

    /** 线程局部选址缓存：拱门/蘑菇石各 2048 槽直接映射，键为网格坐标，冲突重算。 */
    private static final class Cache {
        AtlasSettings settings;
        final Site[] arch = new Site[2048];
        final long[] archKey = new long[2048];
        final Site[] mush = new Site[2048];
        final long[] mushKey = new long[2048];

        Site arch(int gx, int gz, AeolianDesert d, ReliefZones zones) {
            int slot = (gx * 73856093 ^ gz * 19349663) & 2047;
            long key = ((long)gx << 32) | Integer.toUnsignedLong(gz);
            if (arch[slot] != null && archKey[slot] == key) return arch[slot];
            Site s = buildArch(gx, gz, d, zones);
            arch[slot] = s; archKey[slot] = key;
            return s;
        }
        Site mush(int gx, int gz, AeolianDesert d, ReliefZones zones) {
            int slot = (gx * 83492791 ^ gz * 297121507) & 2047;
            long key = ((long)gx << 32) | Integer.toUnsignedLong(gz);
            if (mush[slot] != null && mushKey[slot] == key) return mush[slot];
            Site s = buildMush(gx, gz, d, zones);
            mush[slot] = s; mushKey[slot] = key;
            return s;
        }
    }

    private static double height(ReliefZones zones, int x, int z) {
        return SURFACE_BASE + zones.lift(x, z, 0);
    }

    /** 拱门选址：窄脊判定（对向两侧 18 格内地面均低 ≥10）+ 脊宽 8–32 + 长轴两侧有锚 + 岩帽 ≥3。
     *  与邻座拱门保持 ≥44 格间距（洞口 + 岩帽保护区不重叠），哈希小者留存。 */
    private static Site buildArch(int gx, int gz, AeolianDesert d, ReliefZones zones) {
        long seed = d.seed() ^ 0xAE70L;
        if (Planet.point(gx, gz, seed ^ 2) < -.1) return Site.NONE; // 约 55% 候选存在
        int cx = (int)Math.floor((gx + .5 + JITTER * Planet.point(gx, gz, seed)) * ARCH_CELL);
        int cz = (int)Math.floor((gz + .5 + JITTER * Planet.point(gx, gz, seed ^ 1)) * ARCH_CELL);
        double myHash = Planet.point(gx, gz, seed ^ 7);
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
            if (a == 0 && b == 0) continue;
            int nx = gx + a, nz = gz + b;
            if (Planet.point(nx, nz, seed ^ 2) < -.1) continue;
            int ncx = (int)Math.floor((nx + .5 + JITTER * Planet.point(nx, nz, seed)) * ARCH_CELL);
            int ncz = (int)Math.floor((nz + .5 + JITTER * Planet.point(nx, nz, seed ^ 1)) * ARCH_CELL);
            if (Math.hypot(cx - ncx, cz - ncz) < 44 && Planet.point(nx, nz, seed ^ 7) < myHash) return Site.NONE;
        }
        if (zones.dominant(cx, cz) != d) return Site.NONE;
        if (d.weight(cx, cz) < .45 || d.corridor(cx, cz) < .35) return Site.NONE;
        double h0 = height(zones, cx, cz);
        if (h0 < 80) return Site.NONE; // 太低没有可掏的崖体
        double[] drop = new double[8];
        for (int k = 0; k < 8; k++)
            drop[k] = h0 - height(zones, (int)Math.round(cx + UX[k] * 18), (int)Math.round(cz + UZ[k] * 18));
        double best = 0; int bk = -1;
        for (int k = 0; k < 4; k++) {
            double m = Math.min(drop[k], drop[k + 4]);
            if (m > best) { best = m; bk = k; }
        }
        if (best < 10 || bk < 0) return Site.NONE; // 两侧须是沟壑
        double nx = UX[bk], nz = UZ[bk];
        int wHalf = 0;
        for (int r = 2; r <= 26; r += 2) {
            if (h0 - height(zones, (int)Math.round(cx + nx * r), (int)Math.round(cz + nz * r)) >= 8) { wHalf = r; break; }
        }
        if (wHalf < 4 || wHalf > 16) return Site.NONE; // 脊宽 8–32 格
        double ax = -nz, az = nx; // 长轴垂直窄轴
        double span = 10 + 8 * (Planet.point(gx, gz, seed ^ 3) * .5 + .5);
        double legReach = span / 2 + 5;
        if (h0 - height(zones, (int)Math.round(cx + ax * legReach), (int)Math.round(cz + az * legReach)) > 8
                || h0 - height(zones, (int)Math.round(cx - ax * legReach), (int)Math.round(cz - az * legReach)) > 8)
            return Site.NONE; // 拱腿两侧须锚进岩体
        double floor = Math.min(
                height(zones, (int)Math.round(cx + nx * (wHalf + 8)), (int)Math.round(cz + nz * (wHalf + 8))),
                height(zones, (int)Math.round(cx - nx * (wHalf + 8)), (int)Math.round(cz - nz * (wHalf + 8))));
        double spring = floor + 1 + 2 * (Planet.point(gx, gz, seed ^ 4) * .5 + .5);
        double wall = 3 + 3 * (Planet.point(gx, gz, seed ^ 5) * .5 + .5);
        double rise = 5 + 5 * (Planet.point(gx, gz, seed ^ 6) * .5 + .5);
        if (spring + wall + rise + 3 > h0) {
            double room = h0 - 3 - spring;
            if (room < 6) return Site.NONE; // 压不出足够洞口
            double s = room / (wall + rise);
            wall *= s; rise *= s;
        }
        return new Site(1, cx, cz, ax, az, nx, nz, span, spring, wall, rise, wHalf + 3,
                0, 0, 0, 0, 0, seed ^ 0xAE71L);
    }

    /** 蘑菇石选址：低地（crest<起伏 20%）、平坦（±6 格高差 ≤5）、避开走廊中央。 */
    private static Site buildMush(int gx, int gz, AeolianDesert d, ReliefZones zones) {
        long seed = d.seed() ^ 0xAE80L;
        if (Planet.point(gx, gz, seed ^ 2) < .15) return Site.NONE; // 约 42% 候选存在
        int cx = (int)Math.floor((gx + .5 + .4 * Planet.point(gx, gz, seed)) * MUSH_CELL);
        int cz = (int)Math.floor((gz + .5 + .4 * Planet.point(gx, gz, seed ^ 1)) * MUSH_CELL);
        if (zones.dominant(cx, cz) != d) return Site.NONE;
        if (d.weight(cx, cz) < .4 || d.corridor(cx, cz) < .35) return Site.NONE;
        if (d.crest(cx, cz) > d.relief() * .2) return Site.NONE; // 只立在低地，不压台地顶
        double h0 = height(zones, cx, cz);
        if (h0 < MIN_Y + 2) return Site.NONE;
        for (int k = 0; k < 4; k++)
            if (Math.abs(h0 - height(zones, cx + (int)(UX[k] * 6), cz + (int)(UZ[k] * 6))) > 5) return Site.NONE;
        double rn = 2 + 1.5 * (Planet.point(gx, gz, seed ^ 3) * .5 + .5);
        double rc = rn * (3 + 1.5 * (Planet.point(gx, gz, seed ^ 4) * .5 + .5));
        double hn = 8 + 8 * (Planet.point(gx, gz, seed ^ 5) * .5 + .5);
        double tc = 3 + 2 * (Planet.point(gx, gz, seed ^ 6) * .5 + .5);
        // 与邻座蘑菇石保持 ≥34 格（最大帽径和 +2），与拱门候选保持 ≥rc+24（环沟不掏拱腿/岩帽）。
        double myHash = Planet.point(gx, gz, seed ^ 7);
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
            if (a == 0 && b == 0) continue;
            int nx = gx + a, nz = gz + b;
            if (Planet.point(nx, nz, seed ^ 2) < .15) continue;
            int ncx = (int)Math.floor((nx + .5 + .4 * Planet.point(nx, nz, seed)) * MUSH_CELL);
            int ncz = (int)Math.floor((nz + .5 + .4 * Planet.point(nx, nz, seed ^ 1)) * MUSH_CELL);
            if (Math.hypot(cx - ncx, cz - ncz) < 34 && Planet.point(nx, nz, seed ^ 7) < myHash) return Site.NONE;
        }
        int agx = (int)Math.floor((double)cx / ARCH_CELL), agz = (int)Math.floor((double)cz / ARCH_CELL);
        long as = d.seed() ^ 0xAE70L;
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
            int nx = agx + a, nz = agz + b;
            if (Planet.point(nx, nz, as ^ 2) < -.1) continue;
            int ncx = (int)Math.floor((nx + .5 + JITTER * Planet.point(nx, nz, as)) * ARCH_CELL);
            int ncz = (int)Math.floor((nz + .5 + JITTER * Planet.point(nx, nz, as ^ 1)) * ARCH_CELL);
            if (Math.hypot(cx - ncx, cz - ncz) < rc + 24) return Site.NONE;
        }
        return new Site(2, cx, cz, 0, 0, 0, 0, 0, 0, 0, 0, 0, rn, rc, hn, tc, Math.round(h0), seed ^ 0xAE81L);
    }

    /** 收集列附近 3×3 网格内的有效场地（拱门 + 蘑菇石），供逐体素求值。 */
    static Site[] near(int x, int z, AeolianDesert d, ReliefZones zones) {
        Cache cache = CACHE.get();
        AtlasSettings s = AtlasSettings.active;
        if (cache.settings != s) {
            cache.settings = s;
            Arrays.fill(cache.arch, null);
            Arrays.fill(cache.mush, null);
        }
        List<Site> out = null;
        int agx = (int)Math.floor((double)x / ARCH_CELL), agz = (int)Math.floor((double)z / ARCH_CELL);
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
            Site site = cache.arch(agx + a, agz + b, d, zones);
            if (site.kind == 1) { if (out == null) out = new ArrayList<>(4); out.add(site); }
        }
        int mgx = (int)Math.floor((double)x / MUSH_CELL), mgz = (int)Math.floor((double)z / MUSH_CELL);
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
            Site site = cache.mush(mgx + a, mgz + b, d, zones);
            if (site.kind == 2) { if (out == null) out = new ArrayList<>(4); out.add(site); }
        }
        return out == null ? EMPTY_SITES : out.toArray(new Site[0]);
    }
    static final Site[] EMPTY_SITES = new Site[0];

    /** 列是否落在某结构影响范围内（专项检查的顶部保护断言用）。 */
    static boolean activeAt(int x, int z, AeolianDesert d, ReliefZones zones) {
        for (Site s : near(x, z, d, zones)) {
            if (s.kind == 1) {
                double dx = x - s.cx, dz = z - s.cz;
                if (Math.abs(dx * s.ax + dz * s.az) <= s.span / 2 + 2
                        && Math.abs(dx * s.nx + dz * s.nz) <= s.through) return true;
            } else if (Math.hypot(x - s.cx, z - s.cz) <= s.rc + 2) return true;
        }
        return false;
    }

    /** 枚举足迹内全部有效场地（专项检查用）。 */
    static List<Site> debugSites(AeolianDesert d, ReliefZones zones) {
        List<Site> out = new ArrayList<>();
        int r = (int)Math.ceil(d.radius() * 1.1);
        for (int gx = (d.x() - r) / ARCH_CELL - 1; gx <= (d.x() + r) / ARCH_CELL + 1; gx++)
            for (int gz = (d.z() - r) / ARCH_CELL - 1; gz <= (d.z() + r) / ARCH_CELL + 1; gz++) {
                Site s = buildArch(gx, gz, d, zones);
                if (s.kind == 1) out.add(s);
            }
        for (int gx = (d.x() - r) / MUSH_CELL - 1; gx <= (d.x() + r) / MUSH_CELL + 1; gx++)
            for (int gz = (d.z() - r) / MUSH_CELL - 1; gz <= (d.z() + r) / MUSH_CELL + 1; gz++) {
                Site s = buildMush(gx, gz, d, zones);
                if (s.kind == 2) out.add(s);
            }
        return out;
    }

    /** 逐体素应用结构密度：拱门减 2.0 掏通，蘑菇石 max(base,SOLID) 实体化 + 环沟隔离。 */
    static double apply(int x, int y, int z, double base, Site[] sites) {
        double out = base;
        for (Site s : sites) out = s.kind == 1 ? arch(s, x, y, z, out) : mush(s, x, y, z, out);
        return out;
    }

    /** 拱门：半椭圆洞口（直墙段 + 椭圆拱冠），沿脊窄轴掏通，崖面处洞口略外扩，边缘噪声破碎。 */
    private static double arch(Site s, int x, int y, int z, double base) {
        if (y < MIN_Y) return base;
        double dx = x - s.cx, dz = z - s.cz;
        double t = dx * s.nx + dz * s.nz;
        if (Math.abs(t) > s.through) return base;
        double a = Math.abs(dx * s.ax + dz * s.az);
        // 崖面附近洞口外扩 1.5 格：自然喇叭口，避免洞口像规整隧道。
        double flare = 1.5 * PeakHeight.fade(Math.abs(t), s.through - 4, s.through);
        double half = s.span / 2;
        double aa = a - flare;
        if (aa > half) return base;
        double u = Math.clamp(aa / half, 0, 1);
        double top = s.spring + s.wall + s.rise * Math.sqrt(Math.max(0, 1 - u * u));
        // 块级边缘噪声 ±0.8：洞口轮廓参差，非光滑几何。
        top += .8 * Planet.noise(x / 6. + y / 9., z / 6. - y / 9., s.seed);
        if (y < s.spring - .5 || y > top) return base;
        return base - CARVE;
    }

    /** 蘑菇石：凹颈（中部细两端粗）+ 平顶宽帽 + 颈周环沟。帽檐下方是空气 → 真悬空。 */
    private static double mush(Site s, int x, int y, int z, double base) {
        double g = s.ground;
        if (y < g - 2 || y > g + s.hn + s.tc + 1) return base;
        double dist = Math.hypot(x - s.cx, z - s.cz);
        if (y <= g + s.hn) {
            double t = Math.clamp((y - g) / s.hn, 0, 1);
            double r = s.rn * (1.12 - .42 * Math.sin(Math.PI * t));
            r += .3 * Planet.noise(x / 5., z / 5., s.seed);
            if (dist <= r) return Math.max(base, SOLID);
            // 环沟：把颈周岩体掏掉，让帽檐悬空；只动颈部高度以下、帽半径 +2 以内。
            if (y >= g - 1 && dist < s.rc + 2) {
                double moat = PeakHeight.fade(dist, r + .5, s.rc + 2);
                return base - CARVE * .5 * moat;
            }
            return base;
        }
        double u = (y - (g + s.hn)) / s.tc;
        // 帽缘：下缘略收、上缘微收，顶面 70% 保持全宽平顶（戴沙）。
        double r = s.rc * (u > .7 ? 1 - .2 * (u - .7) / .3 : (u < .15 ? .8 + 1.33 * u : 1));
        r += .4 * Planet.noise(x / 7., z / 7., s.seed ^ 7);
        if (dist <= r) return Math.max(base, SOLID);
        return base;
    }
}