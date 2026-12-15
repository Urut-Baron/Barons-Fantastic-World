package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.PeakHeight.fade;

/** 同一组缓坡贯穿外峰和山肩。经向噪声遵守地球周期，避免沿区块或等高线画路。 */
final class AlpineFlanks {
    private AlpineFlanks() {}

    static double trail(EarthLayout earth,int pole,int x,int z) {
        double u=(double)x/pole,v=(double)z/pole;
        double a=u+.00139*earth.noise(u,v,391,273)+.00032*earth.noise(u,v,1183,274);
        double b=v+.00129*earth.noise(u,v,447,275)+.00029*earth.noise(u,v,1329,276);
        double main=earth.noise(a,b,489,277)+.32*earth.noise(a,b,923,278);
        double fork=earth.noise(a,b,679,279)+.25*earth.noise(a,b,1223,280);
        double width=1+.35*earth.noise(a,b,583,281);
        double first=1-fade(Math.abs(main)/width,.027,.23);
        double second=(1-fade(Math.abs(fork)/width,.017,.16))*(1-fade(Math.abs(main),.21,.64));
        return Math.max(first,.9*second);
    }

    static double relief(EarthLayout earth,int pole,int x,int z,double r,double ridge) {
        if (r<=0 || r>=.72) return ridge;
        double u=(double)x/pole,v=(double)z/pole;
        double a=u+.0012*earth.noise(u,v,411,282);
        double b=v+.0014*earth.noise(u,v,389,283);
        double flank=earth.noise(a,b,551,284)+.27*earth.noise(a,b,1047,285);
        double spine=1-Math.abs(earth.noise(a,b,752,286));
        double hill=fade(flank+.53*spine,-.08,1.38);
        // 低峰错落地附着在山脚，坡道穿过鞍部时逐渐过渡到主脊的平均坡度。
        double spur=fade(r,.004,.10)*(1-fade(r,.19,.42))*hill*(89+76*spine);
        double shoulder=fade(r,.012,.15)*(1-fade(r,.46,.72))*trail(earth,pole,x,z);
        return ridge+spur+shoulder*(.73*(565*r-ridge)-.58*spur);
    }
}
