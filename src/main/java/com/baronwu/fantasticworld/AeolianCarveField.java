package com.baronwu.fantasticworld;

import java.util.Arrays;

/**
 * alpha.96 风蚀沙漠真 3D 差异侵蚀场（纯数学，不引用密度函数接口，供专项检查直接采样）。
 * 读 AtlasSettings.active（terrain.aeolianErosion3d 与 planet.zones）；被 AeolianCarve 逐体素调用。
 * 侵蚀场 = 软岩层（与装饰风化同源的水平地层）× 伪 3D 斑块噪声 × 邻域空气侧暴露度，
 * 软岩掏空、硬岩保留 → 蘑菇石悬空、凹槽；窄残丘两侧掏通 → 贯通拱门。足迹外原样返回。
 */
final class AeolianCarveField {
    private AeolianCarveField() {}

    // 沙漠位于低地基底，column_lift 输出经 squeeze/山面后实心密度上限约 0.46（见 MountainSurface.LIMIT 注释）。
    // 2.0 留足余量：乘积 ≥0.23 即必为空气，避免临界掏蚀量在密度上限附近留下岩墙封死洞室；
    // 部分值只削薄近地表密度，形成破碎过渡。
    static final double MAX_CARVE = 2.0;
    // 掏蚀只发生在 Y66 以上：沙漠沟底约 Y67（alpha.91 钳制），高于海平面 63 避免含水层倒灌洞室。
    private static final int MIN_Y = 66;
    // 沙漠贡献上限 460×1.5 加基底约 70，抬升钳制 900；Y1000 以上直接透传，省去缓存查询。
    private static final int MAX_Y = 1000;
    // 低地原版地表约 Y63–75，取 70 作参考基底：只用于掏蚀窗口与邻侧空气估算，实际岩体由输入密度判定。
    private static final double SURFACE_BASE = 70;
    // 顶部保留 2 格并在 7 格内淡入：台地平顶轮廓不被破坏，蘑菇头由硬岩层自身决定。
    private static final double TOP_KEEP = 2, TOP_FADE = 7;
    // 掏蚀深度窗 52–64 格：软岩波长 13，可容 3–4 个差异层；再深交给原版洞穴，避免大面积地下空洞。
    private static final double DEEP_START = 52, DEEP_END = 64;
    // 三档邻域采样半径：近崖掏蚀强、远侧弱；40 格能识别两条沟壑间的宽残丘，雕出贯通廊道。
    private static final int[] RADII = {10, 22, 40};
    private static final double[] RADIUS_WEIGHT = {1.0, .85, .65};
    // alpha.97 层理凹槽的距离采样：首个「邻侧地面 ≥ y+1」的半径即距崖面距离，
    // 凹槽只发育在崖面 2–4 格内（参考图5 软岩凹槽深度 2–3），宽台地内部不受影响。
    // 近崖加密到 1/2/3 格，避免距离量化把浅凹槽整档跳过。
    private static final int[] RADII2 = {1, 2, 3, 5, 8, 13, 21, 34};
    // 凹槽深度窗：1.5 格内全强度，4.2 格外归零（空气凹槽约 3 格深）；逐列 ±0.4 抖动避免机械切割感。
    private static final double RECESS_IN = 1.5, RECESS_OUT = 4.2;
    // 8 方向，反向索引差 4，用于「两侧皆空气」的贯通判定（与 ReliefZones 的方向表一致）。
    private static final int[] DX = {1,-1,0,0,1,1,-1,-1}, DZ = {0,0,1,-1,1,-1,1,-1};
    // 单侧崖面掏蚀强度 0.62：凹槽/蘑菇头弱于贯通拱门，避免整面崖壁被均匀掏空。
    private static final double SIDE_STRENGTH = .62;
    // 软岩带门控：与 AeolianSurface.weather 的 soft 噪声同源（seed^0xAE53，波长 13），
    // 装饰风化与 3D 掏蚀落在同一套水平地层上，硬岩层保留成檐口/蘑菇头。
    private static final double SOFT_START = .42, SOFT_END = .78;
    // 伪 3D 斑块噪声门控：打破水平一致性，只留下离散洞口而非整层通槽。
    private static final double PATCH_START = 0, PATCH_END = .45;
    // 足迹权重门控：边缘随权重淡出，掏蚀与原地形无缝衔接，不产生悬崖环。
    private static final double WEIGHT_START = .15, WEIGHT_END = .5;
    // 走廊中央不掏蚀：那里是平坦沙地与绿洲，残丘已衰减到 4%。
    private static final double CORRIDOR_KEEP = .2;
    // 允许掏到邻侧最低地面以下 4 格：崖脚轻微 undercut 形成悬空，但不会挖穿沟底。
    private static final double FLOOR_UNDERCUT = 4;

    private static final ThreadLocal<Columns> COLUMNS = ThreadLocal.withInitial(Columns::new);

    /** 每线程列缓存：表面高度与列几何分开存，相邻列共享邻域采样，避免重复求 lift。 */
    private static final class Columns {
        AtlasSettings settings;
        final double[] heights = new double[1024];
        final long[] hkeys = new long[1024];
        final boolean[] hhas = new boolean[1024];
        final Col[] cols = new Col[1024];
        final long[] ckeys = new long[1024];
        final double[] open = new double[8];

        void reset(AtlasSettings s) {
            settings = s;
            Arrays.fill(hhas, false);
            Arrays.fill(cols, null);
        }

        double height(int x, int z) {
            int slot = (x & 31) + ((z & 31) << 5);
            long key = ((long)x << 32) | Integer.toUnsignedLong(z);
            if (!hhas[slot] || hkeys[slot] != key) {
                heights[slot] = SURFACE_BASE + settings.planet().zones().lift(x, z, 0);
                hkeys[slot] = key;
                hhas[slot] = true;
            }
            return heights[slot];
        }

        Col col(int x, int z) {
            int slot = (x & 31) + ((z & 31) << 5);
            long key = ((long)x << 32) | Integer.toUnsignedLong(z);
            if (cols[slot] != null && ckeys[slot] == key) return cols[slot] == Col.NONE ? null : cols[slot];
            Col c = build(x, z);
            cols[slot] = c;
            ckeys[slot] = key;
            return c == Col.NONE ? null : c;
        }

        private Col build(int x, int z) {
            var zones = settings.planet().zones();
            var desert = zones.dominant(x, z);
            if (desert == null) return Col.NONE;
            // alpha.102 沙路和岩颈共用地基。先选版本，避免旧版走廊门控把新拱门截成两段。
            if (desert.mesas()) {
                var section = AeolianMesa.section(desert, settings.planet(), x, z);
                return section == null ? Col.NONE : new Col(section);
            }
            double gate = PeakHeight.fade(desert.weight(x, z), WEIGHT_START, WEIGHT_END);
            if (gate <= 0 || desert.corridor(x, z) < CORRIDOR_KEEP) return Col.NONE;
            double h0 = height(x, z);
            // 区域侵蚀强度与装饰风化同源（seed^0xAE50），同一崖面两处掏蚀强度一致。
            double erosion = Planet.noise(x / 19., z / 19., desert.seed() ^ 0xAE50L) * .5 + .5;
            double amp = .75 + .45 * erosion;
            // alpha.97 结构性地貌层：连续层理凹槽 + 显式拱门/蘑菇石。旧存档缺键沿用 alpha.96 噪声侵蚀。
            if (settings.terrain().aeolianStructures()) {
                double[] hn2 = new double[DX.length * RADII2.length];
                double floor = h0;
                for (int k = 0; k < DX.length; k++) for (int r = 0; r < RADII2.length; r++) {
                    double h = height(x + DX[k] * RADII2[r], z + DZ[k] * RADII2[r]);
                    hn2[k * RADII2.length + r] = h;
                    floor = Math.min(floor, h);
                }
                var sites = AeolianStructures.near(x, z, desert, zones);
                double jit = .4 * Planet.point(x, z, desert.seed() ^ 0xAE55L);
                return new Col(desert.seed(), x, z, gate, h0, Math.max(MIN_Y, floor - FLOOR_UNDERCUT),
                        amp, 0, null, true, sites, hn2, jit, null);
            }
            double[] hn = new double[DX.length * RADII.length];
            double floor = h0;
            for (int k = 0; k < DX.length; k++) for (int r = 0; r < RADII.length; r++) {
                double h = height(x + DX[k] * RADII[r], z + DZ[k] * RADII[r]);
                hn[k * RADII.length + r] = h;
                floor = Math.min(floor, h);
            }
            // 窄脊判定：对向两侧 22 格内地面都显著低于本列（沟壑夹持的残丘脊）。
            // 只有窄脊才允许连续掏通；宽台地边缘只留斑块凹槽，避免整面崖壁被掏空。
            double fin = 0;
            for (int k = 0; k < 4; k++) {
                double dropA = h0 - hn[k * RADII.length + 1];
                double dropB = h0 - hn[(k + 4) * RADII.length + 1];
                fin = Math.max(fin, PeakHeight.fade(Math.min(dropA, dropB), 8, 20));
            }
            return new Col(desert.seed(), x, z, gate, h0, Math.max(MIN_Y, floor - FLOOR_UNDERCUT),
                    amp, fin, hn, false, AeolianStructures.EMPTY_SITES, null, 0, null);
        }
    }

    /** 单列几何：种子、门控、表面估计、掏蚀下限、区域强度、窄脊标志与邻域表面高度。
     *  alpha.97 v2 列另存结构场地、48 个距离采样与凹槽深度抖动。 */
    private record Col(long seed, int x, int z, double gate, double h0, double floor, double amp, double fin, double[] hn,
                       boolean v2, AeolianStructures.Site[] sites, double[] hn2, double jit, AeolianMesa.Section mesa) {
        static final Col NONE = new Col(null);
        Col(AeolianMesa.Section mesa) {
            this(0, 0, 0, 0, 0, 0, 0, 0, null, false, AeolianStructures.EMPTY_SITES, null, 0, mesa);
        }

        double carve(int y, double[] open) {
            double depth = h0 - y;
            if (depth < TOP_KEEP || depth > DEEP_END || y < floor) return 0;
            if (v2) return carveV2(y, depth);
            double soft = Planet.noise(y / 13., 0, seed ^ 0xAE53L) * .5 + .5;
            double band = PeakHeight.fade(soft, SOFT_START, SOFT_END);
            if (band <= 0) return 0;
            // 逐方向空气侧强度：邻域表面低于 y 即该侧在此高度是空气，高出 6 格后完全暴露。
            double single = 0;
            for (int k = 0; k < DX.length; k++) {
                double o = 0;
                for (int r = 0; r < RADII.length; r++)
                    o = Math.max(o, RADIUS_WEIGHT[r] * PeakHeight.fade(y - hn[k * RADII.length + r], 0, 6));
                open[k] = o;
                single = Math.max(single, o);
            }
            double opp = 0;
            for (int k = 0; k < 4; k++) opp = Math.max(opp, Math.min(open[k], open[k + 4]));
            // 伪 3D 斑块：两层 2D 噪声沿 Y 斜向平移。水平波长 40/15 大于窄残丘宽度，
            // 同一洞口在脊两侧近似同相位，避免两侧开口错位成互不相通的孤龛。
            double n3 = .6 * Planet.noise(x / 40. + y / 34., z / 40. - y / 34., seed ^ 0xAE60L)
                      + .4 * Planet.noise(x / 15. - y / 17., z / 15. + y / 17., seed ^ 0xAE61L);
            // 两侧贯通暴露时放宽斑块门槛：软岩带更容易被整体掏通成拱门。
            double patch = PeakHeight.fade(n3, PATCH_START - .15 * opp, PATCH_END);
            // 单侧崖面：斑块噪声造离散凹槽/蘑菇头。两侧贯通：改用低频拱位噪声选点，
            // 软岩带内连续掏通（不加斑块门控），否则洞室会被斑块岩墙封死成孤龛。
            double sidePart = SIDE_STRENGTH * single * patch;
            double archGate = PeakHeight.fade(Planet.noise(x / 60., z / 60., seed ^ 0xAE62L), 0, .4);
            double oppPart = opp * opp * archGate;
            // 窄脊列：单侧暴露也连续掏通。opp 在崖面附近因远侧超出采样半径归零，
            // 只靠 oppPart 会让通道停在脊中；窄脊标志把通道一直延伸到两侧崖面。
            double finPart = fin * single * archGate;
            double exposure = Math.max(sidePart, Math.max(oppPart, finPart));
            if (exposure <= 0) return 0;
            double window = PeakHeight.fade(depth, TOP_KEEP, TOP_FADE) * (1 - PeakHeight.fade(depth, DEEP_START, DEEP_END));
            return MAX_CARVE * band * exposure * window * amp * gate;
        }

        /**
         * alpha.97 连续层理凹槽（参考图5「千层饼」崖面）：软岩带沿所有暴露崖面连续掏蚀 2–3.5 格深，
         * 硬岩带保留成突出檐口。距崖面距离用「首个邻侧地面高于 y 的采样半径」估算，
         * 宽台地内部（34 格内无崖面）不掏蚀。结构性拱门/蘑菇石由 AeolianStructures 显式几何负责。
         */
        private double carveV2(int y, double depth) {
            // alpha.97 结构保护：拱门岩帽、蘑菇帽与颈是结构要素，不参与层理凹槽，
            // 否则凹槽会掏穿岩帽/掏断细颈，留下无支撑的悬浮帽。
            for (var s : sites) {
                double dx = x - s.cx(), dz = z - s.cz();
                if (s.kind() == 1) {
                    if (Math.abs(dx * s.ax() + dz * s.az()) <= s.span() / 2 + 2
                            && Math.abs(dx * s.nx() + dz * s.nz()) <= s.through()
                            && y >= s.spring() + s.wall() + s.rise() - 1) return 0;
                } else {
                    double dist = Math.hypot(dx, dz);
                    if (dist <= s.rc() + 1 && y >= s.ground() + s.hn() - 1) return 0;
                    if (dist <= s.rn() + 1 && y <= s.ground() + s.hn()) return 0;
                }
            }
            // 地层边界随列轻微起伏（±0.12 波长），色带仍近水平但不像尺子画出来。
            double soft = Planet.noise(y / 13. + .12 * Planet.noise(x / 31., z / 31., seed ^ 0xAE57L),
                    0, seed ^ 0xAE53L) * .5 + .5;
            double band = PeakHeight.fade(soft, SOFT_START, SOFT_END);
            if (band <= 0) return 0;
            double prox = 0;
            for (int k = 0; k < DX.length; k++) {
                // 距崖面距离 = 该方向首个「邻侧地面低于 y（此高度是空气）」的采样半径；
                // 34 格内都是岩体 →  interior，不掏蚀。方向取反会把岩体内部误判为近崖。
                double dist = 35;
                for (int r = 0; r < RADII2.length; r++) {
                    if (hn2[k * RADII2.length + r] < y) { dist = RADII2[r]; break; }
                }
                prox = Math.max(prox, 1 - PeakHeight.fade(dist, RECESS_IN + jit, RECESS_OUT + jit));
            }
            if (prox <= 0) return 0;
            double window = PeakHeight.fade(depth, TOP_KEEP, TOP_FADE) * (1 - PeakHeight.fade(depth, DEEP_START, DEEP_END));
            return MAX_CARVE * band * prox * window * amp * gate;
        }
    }

    /** 从输入密度中减去掏蚀量、叠加结构密度；空气、足迹外、开关关闭或超出高度窗时原样返回。
     *  alpha.97 蘑菇石帽体要在空气中实体化，故 base≤0 时仍走结构层（掏蚀只作用于 base>0）。 */
    static double sculpt(int x, int y, int z, double base) {
        if (y < MIN_Y || y > MAX_Y) return base;
        AtlasSettings s = AtlasSettings.active;
        if (!s.terrain().aeolianErosion3d() || s.planet() == null || s.planet().zones() == null) return base;
        Columns cache = COLUMNS.get();
        if (cache.settings != s) cache.reset(s);
        Col c = cache.col(x, z);
        if (c == null) return base;
        if (c.mesa != null) return c.mesa.density(y, base);
        double out = base;
        if (base > 0) {
            double cut = c.carve(y, cache.open);
            if (cut > 0) out = base - cut;
        }
        if (c.v2 && c.sites.length > 0) out = AeolianStructures.apply(x, y, z, out, c.sites);
        return out;
    }
}
