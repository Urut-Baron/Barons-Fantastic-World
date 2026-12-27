package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.105 galleries、gardens 与 mesas 均由 ReliefZones 固化，避免新旧世界切换后串用。
 * alpha.91 风蚀沙漠：独立局部地貌，仿 IcecrownRift 的「种子选址 + weight/lift」架构。
 * 选址在 ReliefZones 的气候网格上完成（炎热、干旱、内陆低地）；本记录只保存不可变几何。
 * weight/lift/corridor/crest 被 ReliefZones.lift、PlateauBiome.choose、AeolianSurface、TerrainLocator 读取，全程不读区块。
 * 形态参照莱格《风蚀沙漠》(BV15y4y1976J) 附件实测：块状残丘群、陡壁微平顶、深切沟壑、中央沙地走廊，
 * 而非平行雅丹垄脊（原图方向性各向异性仅 0.06）。
 */
record AeolianDesert(int x, int z, double cos, double sin, double radius, double relief, double strength, long seed, boolean mesas, boolean gardens, boolean galleries) {
    // 选址纬度上限 .34：SingleContinent.latitude 在此约 0.42，属炎热气候带；裂谷选址在 .45 以上的冷海岸，两者天然不重叠。
    static final double HOT_LAT=.34;
    // 干旱门槛：真实水汽影响 <0.30（MarineClimate 含内陆湖，比仅外海的网格步数更准）。
    static final double DRY_INFLUENCE=.30;
    // 无海洋气候（sculptedCoasts 关闭）时的回退：距外海至少 8 个网格步。
    static final int DRY_COAST=8;
    // 参考图 571×548、高度 13–202：半径 285 对应起伏 190。起伏按 sqrt 缩放，避免超大陆上残丘刺破天空。
    private static final double REF_RADIUS=285, REF_RELIEF=190;
    // 起伏上限 460：基底低地约 65–120，加 460 仍在 lift 的 900 预算内，且残丘顶低于高原台肩视线。
    private static final double MAX_RELIEF=460;
    // 足迹椭圆略 elongated（参考图 571×548 近圆），边缘用与裂谷相同的 smooth(.55,1) 淡出。
    private static final double ALONG=1.12, ACROSS=.92;
    // alpha.94 残丘网格边长 radius/4.5：更少更大的格子，残丘彼此相连成连绵断崖台地（参考图3），而非孤立细塔。
    private static final double CELL_DIV=4.5;
    // alpha.94 平顶台地剖面：d<0.5 为大片平顶，边缘按 2.8 次幂陡落（顶平、身陡）。取代旧圆顶锥 1-d^3.2。
    private static final double MESA_FLAT=.50, MESA_EDGE=2.8;
    // 沟壑用脊状噪声（1-|noise| 的高次幂）切出窄深沟，深度取起伏的 18%（参考图局部起伏 p95/中位 ≈ 2.3）。
    private static final double GULLY_DEPTH=.18, GULLY_POW=2.2;
    // alpha.97 沟壑加密加深（参考图6 网状沟壑：宽 3–7、切穿 3–5 个色带）：波长缩短、幂次提高、深度 22%。
    private static final double GULLY_DEPTH_V2=.22, GULLY_POW_V2=3.2, GULLY_W_V2=.26;
    // alpha.97 圆丘网格边长 34：参考图4 沙海中拔起的馒头状小残丘，半径 5–14、高 ≤24。
    private static final double BUTTE_CELL=34, BUTTE_R_MIN=5, BUTTE_R_SPAN=9, BUTTE_H_CAP=24;

    /** alpha.97 结构性地貌开关：读当前世界配置；依赖 3D 侵蚀总开关，预览/旧存档返回 false。 */
    private static boolean structures() {
        var s=AtlasSettings.active;
        return s!=null && s.terrain()!=null && s.terrain().aeolianErosion3d() && s.terrain().aeolianStructures();
    }

    double along(int bx,int bz) {return (bx-x)*cos+(bz-z)*sin;}
    double across(int bx,int bz) {return (bz-z)*cos-(bx-x)*sin;}

    /** 包围盒粗判：区块中心加 margin 仍在足迹外时，装饰 feature 直接跳过。alpha.95 边界噪声扰动，包围盒放宽到 1.25 倍。 */
    boolean near(int bx,int bz,int margin) {
        return Math.abs(along(bx,bz))<=radius*ALONG*1.25+margin && Math.abs(across(bx,bz))<=radius*ACROSS*1.25+margin;
    }

    /** 足迹权重 0..1，边缘淡出。群系覆盖与装饰门控共用。
     *  alpha.95 用低频噪声扰动 q，边界成不规则自然轮廓，地图上不再显示规则椭圆。 */
    double weight(int bx,int bz) {
        double u=along(bx,bz)/(radius*ALONG), v=across(bx,bz)/(radius*ACROSS);
        double q=u*u+v*v;
        q+=.22*Planet.noise(bx/110.,bz/110.,seed^0xAE0CL);
        if(q>=1)return 0;
        return 1-fade(q,.55,1);
    }

    /** 中央沙地走廊：0=走廊中心，1=走廊外。走廊随弯道摆动，参考图中央低地散布孤立小丘。 */
    double corridor(int bx,int bz) {
        // alpha.102 走廊核心只留给沙路和路肩，近景岩台从两侧生长。
        if(mesas)return fade(Math.abs(AeolianMesa.offset(this,bx,bz)),6,26);
        double d=Math.abs(across(bx,bz)-corridorPath(along(bx,bz))), half=radius*.17;
        return fade((d-half*.55)/(half*1.3),0,1);
    }

    /** 走廊中心线：给定 along 距离 u，返回 across 坐标 v。定位观景点与装饰共用，避免两处公式漂移。 */
    double corridorPath(double u) {
        double phase=Math.PI*Planet.point(11,3,seed);
        return radius*(.16*Math.sin(u/(radius*.62)+phase)+.07*Math.sin(u/(radius*.23)+2.3*phase));
    }

    /** 残丘高度分量（已含走廊衰减）。装饰 feature 用它识别丘顶。alpha.94 宽矮平顶台地。 */
    double crest(int bx,int bz) {
        if(mesas)return AeolianMesa.sample(this,bx,bz).height();
        double u=along(bx,bz), v=across(bx,bz);
        double cell=radius/CELL_DIV;
        int ci=(int)Math.floor(u/cell), cj=(int)Math.floor(v/cell);
        double best=0;
        // 3×3 邻域：残丘中心带抖动且较宽，彼此相连成台地群。
        for(int a=-1;a<=1;a++)for(int b=-1;b<=1;b++) {
            int i=ci+a, j=cj+b;
            double exist=Planet.point(i,j,seed^0xAE01L);
            if(exist<-.22)continue; // 约 39% 的格子留空，形成沟壑与空地
            double ox=(Planet.point(i,j,seed^0xAE02L)-.5)*.55*cell;
            double oy=(Planet.point(i,j,seed^0xAE03L)-.5)*.55*cell;
            // alpha.94 加宽（0.50–0.85 格）、压低（0.28–0.70 起伏）：宽≫高的桌状台地，而非细塔。
            double rb=cell*(.50+.35*Planet.point(i,j,seed^0xAE04L));
            double hb=relief*(.28+.42*Planet.point(i,j,seed^0xAE05L));
            double ang=Math.PI*Planet.point(i,j,seed^0xAE06L);
            double ca=Math.cos(ang), sa=Math.sin(ang);
            double du=u-(i*cell+ox), dv=v-(j*cell+oy);
            // 旋转 + 1.3 倍拉长，再用低频噪声扰动轮廓，避免规则椭圆。
            double d=Math.hypot((du*ca+dv*sa)/(rb*1.3),(dv*ca-du*sa)/rb);
            d/=1+.16*Planet.noise(u/45,v/45,seed^0xAE0AL);
            // 平顶台地剖面：顶部大片平坦，边缘陡落。
            double rim=Math.max(0,d-MESA_FLAT)/(1-MESA_FLAT);
            double prof=Math.clamp(1-Math.pow(rim,MESA_EDGE),0,1);
            best=Math.max(best,hb*prof);
        }
        // alpha.97 低地圆丘群（参考图4）：圆顶小残丘散布沙海，严格水平层理由地表规则统一上色。
        // 只分布在中央走廊之外（corridor>.45），保持走廊平坦沙地与绿洲不受影响。
        if(structures() && corridor(bx,bz)>.45) {
            int bi=(int)Math.floor(u/BUTTE_CELL), bj=(int)Math.floor(v/BUTTE_CELL);
            for(int a=-1;a<=1;a++)for(int b=-1;b<=1;b++) {
                int i=bi+a, j=bj+b;
                if(Planet.point(i,j,seed^0xAE10L)<-.15)continue; // 约 57% 格子有丘
                double ox=(Planet.point(i,j,seed^0xAE11L)-.5)*.6*BUTTE_CELL;
                double oy=(Planet.point(i,j,seed^0xAE12L)-.5)*.6*BUTTE_CELL;
                double rb=BUTTE_R_MIN+BUTTE_R_SPAN*(Planet.point(i,j,seed^0xAE13L)*.5+.5);
                double hb=Math.min(BUTTE_H_CAP,relief*(.035+.075*(Planet.point(i,j,seed^0xAE14L)*.5+.5)));
                double d=Math.hypot(u-(i*BUTTE_CELL+ox),v-(j*BUTTE_CELL+oy))/rb;
                d/=1+.18*Planet.noise(u/23,v/23,seed^0xAE15L);
                if(d<1)best=Math.max(best,hb*Math.pow(1-d*d,1.1));
            }
        }
        // 走廊内残丘衰减到 4%：保留中央低地的孤立小丘，不阻断沙地走廊。
        return best*(.04+.96*corridor(bx,bz));
    }

    /** alpha.94 多倍频程分形噪声（波长 67/24/9），打破光滑坡面量化出的等高规则阶梯。 */
    private double fbm(double u,double v) {
        return .55*Planet.noise(u/67,v/67,seed^0xAE08L)
             + .30*Planet.noise(u/24,v/24,seed^0xAE09L)
             + .15*Planet.noise(u/9,v/9,seed^0xAE0BL);
    }

    /** alpha.99 结构模式崖面平滑版分形：去掉波长 9 的块级高频、压低振幅，
     *  避免坡面被量化成「随机单块凸凹」再被 bandlands 逐块涂色成碎块；
     *  崖面起伏交给 3D 连续层理凹槽，色带才能读成水平连续层理。 */
    private double fbmSmooth(double u,double v) {
        return .7*Planet.noise(u/67,v/67,seed^0xAE08L)
             + .3*Planet.noise(u/24,v/24,seed^0xAE09L);
    }

    /** 相对周围低地的抬升贡献（可为负：沟壑下切）。边缘随 weight 淡出，保证与原地形无缝衔接。 */
    double lift(int bx,int bz) {
        double w=weight(bx,bz);
        if(w<=0)return 0;
        if(mesas)return w*Math.min(1,strength)*crest(bx,bz);
        double u=along(bx,bz), v=across(bx,bz);
        double cell=radius/CELL_DIV;
        // alpha.97 沟壑更窄更深更锐（网状沟壑切穿色带）；旧存档缺键沿用 alpha.94 参数。
        boolean v2=structures();
        double gw=cell*(v2?GULLY_W_V2:.34), gp=v2?GULLY_POW_V2:GULLY_POW, gd=v2?GULLY_DEPTH_V2:GULLY_DEPTH;
        double gully=Math.pow(Math.max(0,1-Math.abs(Planet.noise(u/gw,v/gw,seed^0xAE07L))),gp);
        // 走廊内沟壑衰减到 8%：中央沙地保持平坦，沟壑主要发育在残丘之间。
        double cut=relief*gd*gully*(.08+.92*corridor(bx,bz));
        double crest=crest(bx,bz);
        double cor=corridor(bx,bz);
        // alpha.94 多倍频程噪声打破规则阶梯：崖坡振幅大（±13），平顶与走廊衰减保持平整。
        double flatTop=fade(crest/Math.max(1,relief*.7),.82,1);
        double amp=13*(1-.82*flatTop)*(.22+.78*cor);
        // alpha.99 结构模式：平滑崖面（去块级高频、振幅减半），层理交给 3D 凹槽，避免碎块观感。
        double detail=v2 ? (amp*.5)*fbmSmooth(u,v) : amp*fbm(u,v);
        double strengthAmp=Math.min(1,strength);
        return w*strengthAmp*(crest-cut+detail-2.5*(1-cor));
    }
}