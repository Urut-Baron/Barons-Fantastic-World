package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.PeakHeight.fade;
import static com.baronwu.fantasticworld.FaceNoise.field;

/** 沿谷壁错开的断层。用层位压出可步行的缓台，不将整座山按等距台阶量化。 */
final class CanyonRock {
    private CanyonRock() {}

    static double ledge(double h,double level,double radius) {
        double d=h-level;
        return h-d*(1-fade(Math.abs(d),radius*.49,radius));
    }

    // 维护提示：这里处理岩壁局部形状。高原到平原的整体落差应由纵剖面分配，避免靠局部侵蚀修正谷底。
    static double sculpt(long seed,int x,int z,double h,double mask) {
        if(mask<=0 || h<=108)return h;
        double tilt=18*Planet.noise(x/192.,z/192.,seed^0x7761);
        double joint=field(seed^0x6331,x+.27*h,h,z-.13*h,19,39);
        double chip=field(seed^0x8721,x,h,z,5.6,8);
        double relief=12*joint-9*fade(Math.abs(joint),.52,.89)+4.2*chip;
        double level=h<235 ? 182+tilt : h<343 ? 291-tilt*.66 :
                h<460 ? 397+tilt*.64 : h<613 ? 536-tilt : 706+tilt;
        double y=ledge(h+relief,level,32+6*joint);
        return h+mask*fade(h,108,170)*(y-h);
    }
}
