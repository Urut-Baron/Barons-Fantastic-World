package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.91 风蚀沙漠：独立局部地貌，仿 IcecrownRift 的「种子选址 + weight/lift」架构。
 * 选址在 ReliefZones 的气候网格上完成（炎热、干旱、内陆低地）；本记录只保存不可变几何。
 * weight/lift/corridor/crest 被 ReliefZones.lift、PlateauBiome.choose、AeolianSurface、TerrainLocator 读取，全程不读区块。
 * 形态参照莱格《风蚀沙漠》(BV15y4y1976J) 附件实测：块状残丘群、陡壁微平顶、深切沟壑、中央沙地走廊，
 * 而非平行雅丹垄脊（原图方向性各向异性仅 0.06）。
 */
record AeolianDesert(int x, int z, double cos, double sin, double radius, double relief, double strength, long seed) {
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
    // 残丘网格边长 radius/7：直径约 14 个格子，与参考图「十几个残丘并列」的密度一致。
    private static final double CELL_DIV=7;
    // 剖面指数 3.2：d=0.5 处仍保留约 90% 高度，形成微平顶 + 陡壁；参考图 39% 的列顶面 3×3 高差 ≤1。
    private static final double PROFILE_POW=3.2;
    // 沟壑用脊状噪声（1-|noise| 的高次幂）切出窄深沟，深度取起伏的 18%（参考图局部起伏 p95/中位 ≈ 2.3）。
    private static final double GULLY_DEPTH=.18, GULLY_POW=2.2;

    double along(int bx,int bz) {return (bx-x)*cos+(bz-z)*sin;}
    double across(int bx,int bz) {return (bz-z)*cos-(bx-x)*sin;}

    /** 包围盒粗判：区块中心加 margin 仍在足迹椭圆外时，装饰 feature 直接跳过。 */
    boolean near(int bx,int bz,int margin) {
        return Math.abs(along(bx,bz))<=radius*ALONG+margin && Math.abs(across(bx,bz))<=radius*ACROSS+margin;
    }

    /** 足迹权重 0..1，边缘淡出。群系覆盖与装饰门控共用。 */
    double weight(int bx,int bz) {
        double u=along(bx,bz)/(radius*ALONG), v=across(bx,bz)/(radius*ACROSS);
        double q=u*u+v*v;
        if(q>=1)return 0;
        return 1-fade(q,.55,1);
    }

    /** 中央沙地走廊：0=走廊中心，1=走廊外。走廊随弯道摆动，参考图中央低地散布孤立小丘。 */
    double corridor(int bx,int bz) {
        double d=Math.abs(across(bx,bz)-corridorPath(along(bx,bz))), half=radius*.17;
        return fade((d-half*.55)/(half*1.3),0,1);
    }

    /** 走廊中心线：给定 along 距离 u，返回 across 坐标 v。定位观景点与装饰共用，避免两处公式漂移。 */
    double corridorPath(double u) {
        double phase=Math.PI*Planet.point(11,3,seed);
        return radius*(.16*Math.sin(u/(radius*.62)+phase)+.07*Math.sin(u/(radius*.23)+2.3*phase));
    }

    /** 残丘高度分量（已含走廊衰减）。装饰 feature 用它识别丘顶。 */
    double crest(int bx,int bz) {
        double u=along(bx,bz), v=across(bx,bz);
        double cell=radius/CELL_DIV;
        int ci=(int)Math.floor(u/cell), cj=(int)Math.floor(v/cell);
        double best=0;
        // 3×3 邻域：残丘中心带抖动，可能越过本格边界。
        for(int a=-1;a<=1;a++)for(int b=-1;b<=1;b++) {
            int i=ci+a, j=cj+b;
            double exist=Planet.point(i,j,seed^0xAE01L);
            if(exist<-.30)continue; // 约 35% 的格子留空，形成沟壑与空地
            double ox=(Planet.point(i,j,seed^0xAE02L)-.5)*.62*cell;
            double oy=(Planet.point(i,j,seed^0xAE03L)-.5)*.62*cell;
            double rb=cell*(.24+.20*Planet.point(i,j,seed^0xAE04L));
            double hb=relief*(.42+.58*Planet.point(i,j,seed^0xAE05L));
            double ang=Math.PI*Planet.point(i,j,seed^0xAE06L);
            double ca=Math.cos(ang), sa=Math.sin(ang);
            double du=u-(i*cell+ox), dv=v-(j*cell+oy);
            // 旋转 + 1.22 倍拉长：残丘呈不规则椭圆，避免整齐圆丘阵列。
            double d=Math.hypot((du*ca+dv*sa)/(rb*1.22),(dv*ca-du*sa)/rb);
            double prof=Math.clamp(1-Math.pow(d,PROFILE_POW),0,1);
            best=Math.max(best,hb*prof);
        }
        // 走廊内残丘衰减到 4%：保留参考图中央低地的孤立小丘（最高约 18 格），不阻断沙地走廊。
        return best*(.04+.96*corridor(bx,bz));
    }

    /** 相对周围低地的抬升贡献（可为负：沟壑下切）。边缘随 weight 淡出，保证与原地形无缝衔接。 */
    double lift(int bx,int bz) {
        double w=weight(bx,bz);
        if(w<=0)return 0;
        double u=along(bx,bz), v=across(bx,bz);
        double cell=radius/CELL_DIV;
        double gully=Math.pow(Math.max(0,1-Math.abs(Planet.noise(u/(cell*.34),v/(cell*.34),seed^0xAE07L))),GULLY_POW);
        // 走廊内沟壑衰减到 8%：中央沙地保持平坦，沟壑主要发育在残丘之间。
        double cut=relief*GULLY_DEPTH*gully*(.08+.92*corridor(bx,bz));
        // 短波细节让沟底与坡面不呈数学光滑面；丘顶按高度衰减细节，保留参考图的微平顶。
        double crest=crest(bx,bz);
        double detail=(2.6*Planet.noise(u/31,v/31,seed^0xAE08L)+1.2*Planet.noise(u/11,v/11,seed^0xAE09L))
                *(1-.55*Math.min(1,crest/relief));
        double amp=Math.min(1,strength);
        return w*amp*(crest-cut+detail-2.5*(1-corridor(bx,bz)));
    }
}