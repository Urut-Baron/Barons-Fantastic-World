package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.PeakHeight.fade;

/** 山带决定山在哪里。带内交叉的褶皱决定独立峰、山肩、汇雪沟的位置。 */
final class AlpineRidges {
    private AlpineRidges() {}

    // 使用地球周期噪声。坐标偏移保持换日线两侧连续，支脊和主脊共用同一弯折。
    static double relief(EarthLayout earth,int pole,int x,int z,double r,double peak) {
        double u=(double)x/pole,v=(double)z/pole;
        double a=u+.00086*earth.noise(u,v,386,260)+.00031*earth.noise(u,v,1053,261);
        double b=v+.00086*earth.noise(u,v,386,262)+.00031*earth.noise(u,v,1053,263);
        double spine=Math.abs(earth.noise(a,b,472,264)+.26*earth.noise(a,b,915,265));
        double spur=Math.abs(earth.noise(a,b,934,266)+.29*earth.noise(a,b,1818,267));
        double shoulder=earth.noise(a,b,303,268);
        double rough=fade(r,.04,.55);
        // 狭长的尖脊在交汇处形成高峰。只抬升山带中心，鞍部与山脚保留高差。
        double mass=r+.26*(1-r)*fade(r,.3,.9);
        double crest=551+69*peak+44*shoulder;
        double cut=181*(.29-spine)+85*(.30-spur);
        return Math.max(0,mass*crest+rough*cut);
    }

    // alpha.72 新山群已经远离换日线。按方块确定峰距，小世界也保留几百格宽的雪坡。
    // 宽脊和侧脊在交点抬高，交点之间形成鞍部。只处理原有山带，不移动冰崖和台面。
    // 维护提示：这里塑造山脊起伏。新版相邻主峰的连接高度还要核对 AlpineDivide 中的鞍部。
    static double snowRange(long seed,int pole,int x,int z,double r,double peak) {
        // 以小世界为下限。极距变大时拉开峰距，大陆继续扩大也不让一条脊占满山带。
        double scale=Math.clamp(.4+.6*pole/16000.,1,3.2);
        double u=(.8*x+.6*z)/scale, v=(.8*z-.6*x)/scale;
        double a=u+56*Planet.noise(u/341,v/244,seed^0x7200L);
        double b=v+42*Planet.noise(u/227,v/319,seed^0x7201L);
        double spine=Math.abs(Planet.noise(a/292,b/216,seed^0x7202L)
                +.21*Planet.noise(b/97,a/158,seed^0x7203L));
        double spur=Math.abs(Planet.noise((b+.54*a)/138,(a-.54*b)/254,seed^0x7204L));
        double shoulder=Planet.noise(a/394,b/348,seed^0x7205L);
        double mass=r+.17*(1-r)*fade(r,.29,.89);
        double crest=536+53*peak+63*shoulder;
        double cut=204*(.32-spine)+73*(.34-spur);
        return Math.max(0,mass*crest+fade(r,.13,.74)*cut);
    }

    // alpha.73 高度曲线压平了相邻的峰肩。仅在雪山上部沿斜交的岩脊收窄山顶，
    // 两脊交汇点保留原高，向山肩逐渐侵蚀。限制切深，避免出现第二条陡坎。
    static double summitCut(long seed,int x,int z,double y,double range) {
        return summitCut(seed,x,z,y,range,false);
    }

    static double summitCut(long seed,int x,int z,double y,double range,boolean bands) {
        if(y<=920 || range<=.35)return 0;
        double a=.8*x+.6*z, b=.8*z-.6*x;
        double rib=Planet.noise(a/179,b/135,seed^0x7301L);
        double spur=Planet.noise((a+.6*b)/91,(b-.6*a)/154,seed^0x7302L);
        double flank=Math.abs(rib+.24*spur);
        double cut=68*flank+22*Math.abs(spur);
        // alpha.74 脊线交点不动，宽峰肩多退让约半数剩余切深，避免相邻峰顶连成平桌。
        if(bands)cut+=.51*(78-cut)*fade(flank,0,.46);
        return Math.min(78,cut)*fade(y,920,1200)*fade(range,.35,.80);
    }

    // 复用同一个凹槽场来侵蚀岩床、引导积雪。两级沟槽在交点处汇合。
    static double chute(long seed,int x,int z) {
        double a=x+26*FaceNoise.field(seed^0xc254L,x,0,z,143,1)
                +6*FaceNoise.field(seed^0xfd73L,x,0,z,39,1);
        double b=z+29*FaceNoise.field(seed^0x8251L,x,0,z,117,1)
                +5*FaceNoise.field(seed^0x5228L,x,0,z,41,1);
        double main=FaceNoise.field(seed^0xb258L,a,0,b,164,1);
        double fork=FaceNoise.field(seed^0xf431L,a,0,b,87,1);
        double g=1-fade(Math.abs(main+.19*fork),.012,.20);
        double side=1-fade(Math.abs(fork),.01,.14);
        return Math.max(g,.80*side*(1-fade(Math.abs(main),.10,.54)));
    }
}
