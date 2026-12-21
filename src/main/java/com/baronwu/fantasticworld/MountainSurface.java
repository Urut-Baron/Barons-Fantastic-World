package com.baronwu.fantasticworld;

import java.lang.ref.WeakReference;
import java.util.Arrays;
import static com.baronwu.fantasticworld.PeakHeight.fade;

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
    // 高原山系平均更宽的邻域，避免把旧版山腰的尖折抬升成峭壁。
    private static final int WIDE = 24;
    private static final double[][] BROAD = SummitRelief.weights(WIDE);
    // 对同一条样条求导，坡度不依赖相邻区块生成顺序，也无需再次调用抬升函数。
    private static final double[][] GRADIENT = gradients();
    private static double[][] gradients() {
        double[][] result=new double[WIDE][4];
        for(int i=0;i<WIDE;i++) {
            double t=(double)i/WIDE, u=1-t;
            result[i][0]=-.5*u*u/WIDE;
            result[i][1]=(1.5*t*t-2*t)/WIDE;
            result[i][2]=(2*u-1.5*u*u)/WIDE;
            result[i][3]=.5*t*t/WIDE;
        }
        return result;
    }
    private final HorizontalCache.Tile rises = new HorizontalCache.Tile(64);
    private final HorizontalCache.Tile depths = new HorizontalCache.Tile(64);

    private WeakReference<ColumnLift> source = new WeakReference<>(null);
    private AtlasSettings settings;
    private final long[] keys = new long[32*32];
    record Profile(double height, double blend, double shore, CliffProfile cliff,Ravine.Gallery gallery,double low,double depth,double spur) {}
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

    private static final Profile UNCHANGED = new Profile(0, 0, 0,null,null,1,1,0);

    private Profile sample(ColumnLift column, AtlasSettings active, int x, int z, double raw) {
        Planet planet = active.planet();
        long seed = planet.seed();
        double blend = fade(raw, FOOT, SLOPE);
        // 在裂谷肩部逐渐交还给原有裂谷密度，避免削掉出口和两侧谷肩。
        double rift = active.rift() == null ? 0 : active.rift().weight(x, z);
        var zones=planet.zones();
        boolean broad=zones!=null && active.geography().broad();
        var profile=broad ? zones.zone(x,z) : null;
        double fjord = zones==null ? 0 : broad ? profile.fjord() : zones.fjord(x,z);
        // 让原版低地起伏在抵达 Y200 前淡出，山麓与台面共用连续地表。
        if (broad && raw>12) {
            double apron=fade(profile.plateau(),0,.155)*(1-fjord);
            blend=Math.max(blend,apron*fade(raw,12,48));
        }
        // 仅在峡湾核心完全启用海岸过渡，关闭山地权重时不干预海岸。
        double coast = fade(fjord, .15, .55) * Math.min(1, active.terrain().mountain().weight());
        if (rift >= .5) return UNCHANGED;
        // alpha.57 谷底按有向水路定高。海岸、峡湾和裂谷交还给原本的地形。
        var valley=zones==null ? ValleyNetwork.NONE : zones.section(x,z);
        var ravine=valley.ravine();
        var site=HangingValleys.at(planet.valleys(),x,z);
        var cliff=site==null ? null : CliffProfile.at(site,x,z);
        // alpha.81 分水岭内部已给出最终山面，无需再为被完全替代的旧山体采样 16 个邻点。
        // 维护提示：完整覆盖区的剖面已含高原基底，再加一次会抬高河床。边缘仍需与外围地形平滑混合。
        if(site!=null && site.divided() && cliff!=null && cliff.blend()==1 && rift==0)
            return new Profile(cliff.floor(),1,0,cliff,null,1,1,0);
        var spurs=site!=null && site.relief()!=null ? site.relief().spurs() : null;
        double spur=spurs==null ? 0 : spurs.top(site,site.along(x,z),site.across(x,z));
        double bed=ravine==null ? valley.floor()*(1-fjord) : 0;
        // 先降到潮线，再交还低地。岸边只能削低，不能把海底填到谷底高度。
        double margin=bed>0 ? planet.earth().margin(x,z) : 0;
        double coastFade=fade(margin,.006,.028);
        double floorMix=bed*fade(margin,-.012,0);
        double low=TerrainScale.lowland(planet,x,z);
        double ocean=TerrainScale.ocean(planet,x,z);
        if (blend==0 && coast==0 && floorMix==0 && ravine==null && (cliff==null||!site.controlsSurface()) && spur<=SEAL)
            return low==1 && ocean==1 ? UNCHANGED : new Profile(0,0,0,null,null,low,ocean,0);
        boolean alpine=active.geography().alpine();
        boolean detailed=alpine && active.geography().detailedSlopes();
        double gx=0, gz=0;
        int step=alpine ? WIDE : STEP;
        double[][] weights=alpine ? BROAD : WEIGHTS;
        int dx = Math.floorMod(x, step), dz = Math.floorMod(z, step);
        double[] wx = weights[dx], wz = weights[dz];
        double rise = 0, base = 0, shoreBase = 0, land = 0;
        var depth = column.mountainDepth().orElseThrow();
        for (int j = 0; j < 4; j++) {
            int v = z - dz + (j-1)*step;
            for (int i = 0; i < 4; i++) {
                int u = x - dx + (i-1)*step;
                double weight = wx[i] * wz[j];
                double node = rises.at(column.lift(), u, v);
                rise += weight * node;
                if (detailed) {
                    gx+=GRADIENT[dx][i]*wz[j]*node;
                    gz+=GRADIENT[dz][j]*wx[i]*node;
                }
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
        double plateau=0;
        if (alpine) {
            // 大尺度褶皱改变坡面方向，较短的侵蚀沟沿褶皱延伸。谷心和低地淡出。
            double body=fade(rise,190,495)*(1-floorMix);
            if (body>0) {
                double u=.87*x+.49*z, v=.87*z-.49*x;
                double warp=34*Planet.noise(u/145,v/128,seed^0x88c1L)
                        +9*Planet.noise(u/44,v/36,seed^0x1981L);
                double broadFold=Planet.noise((u+warp)/88,(v-warp)/132,seed^0xce26L);
                double gullies=Planet.noise((u+warp)/26,v/76,seed^0x27afL);
                folds+=body*(11*broadFold+5*(.34-Math.abs(gullies))-.32*folds);
            }
        }
        if (broad && zones.alpineChains() && profile.range()>.06 && fjord<.1 && Math.abs(z)<.74*planet.pole()) {
            double strength=fade(profile.range(),.06,.46)*(1-floorMix)*(1-fade(fjord,0,.1))
                    *(1-fade(Math.abs((double)z)/planet.pole(),.69,.74))*fade(rise,295,455);
            // 雪坡以宽面为主，避免把细沟放大成遍布山顶的锯齿。
            if(zones.snowy())folds*=1-.48*strength;
            folds+=strength*(zones.snowy()?.50:1)*(6-25*AlpineRidges.chute(seed,x,z));
            if (zones.alpineFlanks()) {
                double bench=zones.trail(x,z)*fade(profile.range(),.06,.17)*(1-fade(profile.range(),.46,.72));
                folds*=1-.68*bench;
            }
        }
        double inlandHeight = base + folds;
        if (zones!=null && (alpine || (active.geography().openValleys()
                && active.geography().shapedHighlands() && raw>FOOT))) {
            // 降低原版地基和短波噪声对台面、台缘的影响。主峰与峡湾保留岩壁起伏。
            var zone=broad ? profile : zones.zone(x,z);
            plateau=zone.plateau()*(1-fjord);
            double calm=fade(zone.plateau(),0,broad?.17:.48)*(1-fade(zone.range(),0,.28))*(1-fjord);
            if (alpine) calm*=broad ? fade(raw,12,48) : fade(raw,FOOT,SLOPE);
            if (broad) inlandHeight+=calm*((88-base)*.94-.89*folds);
            else inlandHeight+=calm*((88-base)*.79-.78*folds);
        }
        double coastalHeight = SEA + shoreBase + land * folds;
        double height = rise + inlandHeight + shore * (coastalHeight - inlandHeight);
        // 谷心留出浅槽，稍远处仍保留可步行的河岸。两端沿同一水路逐渐混合。
        height+=floorMix*(SEA+(6+valley.rise())*coastFade-height);
        blend=Math.max(blend,floorMix*fade(margin,.004,.012)*fade(raw,0,1));
        shore=Math.max(shore,floorMix);
        if (active.geography().tallPeaks())
            height = alpine ? PeakHeight.balanced(height,plateau) : PeakHeight.shape(height);
        if (detailed) {
            double details=FaceNoise.relief(seed,x,height,z,Math.hypot(gx,gz),floorMix);
            if(broad && zones.snowy())details*=1-.56*fade(profile.range(),.07,.48);
            height+=details;
            // 高原背侧的雪峰从原有高度向下收，避开冰崖、弧坡与峡湾。
            if(broad && zones.snowcapDetail() && height>920) {
                double keep=(1-fade(fjord,0,.10))*(cliff==null ? 1 : 1-fade(cliff.blend(),0,.35));
                height-=keep*AlpineRidges.summitCut(seed,x,z,height,profile.range(),zones.alpineBands());
            }
        }
        blend = Math.max(blend, shore * fade(raw, 0, FOOT));
        double keep = 1 - fade(rift, 0, .5);
        if(ravine!=null) {
            double cut=ravine.cut()*(1-fjord);
            height-=cut*Math.max(0,height-ravine.bed());
            blend=Math.max(blend,cut*fade(raw,1,34));
        }
        if(ravine==null && detailed && active.geography().hangingValleys() && valley.weight()>.035 && floorMix<.45) {
            double steep=fade(Math.hypot(gx,gz),.31,1.26);
            double wall=fade(valley.weight(),.035,.24)*(1-fade(floorMix,.02,.45))*(1-fjord);
            height=CanyonRock.sculpt(seed,x,z,height,steep*wall);
        }
        // 先缩放主体，再与自带独立谷肩、固定水位的河谷混合。
        height=TerrainScale.surface(active.terrain(),height,plateau,low);
        if(cliff!=null)height=cliff.top(height);
        // alpha.75 沿层理削蚀山腰，峰顶、雪原、平地和冰锥岩檐不参与。
        if(broad && zones.naturalFoothills() && height>635 && height<1150 && profile.range()>.06 && fjord<.1) {
            double exposed=fade(height,635,784)*(1-fade(height,1020,1150))*fade(profile.range(),.06,.42);
            if(cliff!=null)exposed*=1-cliff.blend();
            if(exposed>0)height-=exposed*MountainBeds.column(seed,x,z,true).erosion(height);
        }
        // alpha.79 先求出完整的旧山面，再补两侧支脉。只抬升，峰顶和干岸无需再开槽。
        if(cliff!=null && site.controlsSurface())blend=Math.max(blend,cliff.blend());
        if(blend>=1 && spur<=height)spur=0;
        return new Profile(height,keep*blend,keep*shore,cliff,ravine==null?null:ravine.gallery(),low,ocean,spur);
    }

    static double density(double height, int y) {
        // 约十格内过渡到实心，给山脚和结构密度留出混合空间。
        return LIMIT * Math.clamp((height - y) / 10, -1, 1);
    }
}
