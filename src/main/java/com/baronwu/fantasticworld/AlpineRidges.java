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
