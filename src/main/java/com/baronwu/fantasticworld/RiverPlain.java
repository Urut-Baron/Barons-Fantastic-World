package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/** alpha.89 同一河曲决定水道、内侧草滩和外侧山脚。距离均为山组缩放前的局部坐标。 */
final class RiverPlain {
    private RiverPlain() {}

    static double bend(Site s,double a,double phase) {
        // 让长弯上有短曲流，汇合后同用主河的相位。上游冰槽和谷尾保持原位置。
        double wave=73*Math.sin(a/194+phase)+33*Math.sin(a/97+.47*phase)
                +27*s.noise(a/158,phase,8900);
        return wave*fade(a,0,447)*(1-fade(a,2700,3160));
    }

    // 随河曲换岸。一岸贴近坡脚时，另一岸留出连续平地。林带复用草滩边界。
    static double meadow(Site s,AlpineDivide r,double a,double b) {
        int arm=r.arm(s,a,b);
        double side=b-r.center(s,a,arm);
        double bend=Math.sin(a/194+r.phase()+arm*2.3)+.52*s.noise(a/276,b/428,8901);
        double patch=s.noise(a/408,b/257,8902);
        // 大弯的内岸堆积，外岸的山脚更靠近河道。两条支流各用自己的弯曲方向。
        return (147+51*patch-41*Math.tanh(side/87)*bend)
                *(.72+.28*s.valleyScale().width());
    }

    static double height(Site s,AlpineDivide r,double a,double b,double d,double path,double grain,
                         double floor,double relief,double buttress) {
        double width=meadow(s,r,a,b);
        double transition=fade(a,-180,0)*(1-fade(a,3070,3320));
        double river=fade(d,25,103);
        double rim=fade(d,width*.65,width+125);
        // 沿用平滑的谷底纵坡。水位低于原基面九格，让陆地逐步降到水边上方一至两格。
        // 瀑布的高度差只在河槽内部保留，两岸步道继续走缓坡。
        double flat=-7.25+river*(2.6+1.25*grain+1.55*s.noise(a/124,b/143,8903));
        double target=flat+rim*(relief-flat);
        // 山脚由草坡转成局部岩台，山顶仍取原来错落的八条支脊。
        double foot=fade(relief,21,73)*(1-fade(relief,100,168))*fade(path,43,118);
        double step=relief+17*s.noise(a/118,b/162,8904);
        target+=rim*foot*(15*fade(step,43,65)-11*fade(step,69,108));
        return floor+relief+transition*(target-relief)+buttress;
    }
}
