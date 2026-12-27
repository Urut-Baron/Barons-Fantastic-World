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
        // alpha.105 主弯上叠一段偏心反弯。用位置而不是高度驱动，纵坡仍单调下行。
        if(s.valleyScale().passes())wave+=46*Math.sin(a/126+.8*phase)+19*s.noise(a/92,phase,10501);
        return wave*fade(a,0,447)*(1-fade(a,2700,3160));
    }

    // 随河曲换岸。一岸贴近坡脚时，另一岸留出连续平地。林带复用草滩边界。
    static double meadow(Site s,AlpineDivide r,double a,double b) {
        int arm=r.arm(s,a,b);
        double side=b-r.center(s,a,arm);
        double bend=Math.sin(a/194+r.phase()+arm*2.3)+.52*s.noise(a/276,b/428,8901);
        double patch=s.noise(a/408,b/257,8902);
        if(s.front()) {
            // alpha.100 一侧河滩容得下草甸，另一侧贴着山脚。两支流之间不能因最近河心
            // 切换就把高岸换到对面，所以靠近等距线及汇口时让左右差自然消失。
            double mid=r.center(s,a,0);
            double outer=r.center(s,a,b<mid?-1:1);
            double gap=Math.abs(outer-mid);
            double away=Math.abs(Math.abs(b-mid)-Math.abs(b-outer));
            double share=fade(gap,80,240)*fade(away,0,145);
            double lean=Math.tanh(side/75)*bend*share;
            double trunk=Math.tanh((b-mid)/97)*(.8*Math.sin(a/243+r.phase())+.41*patch);
            lean+=trunk*(1-fade(gap,0,80));
            // 在支谷收束期间避免给中线两边套上不同宽度的主谷。
            double converge=fade(a,1120,1450)*(1-fade(a,2200,2410));
            lean+=converge*(trunk-lean);
            double span=164+47*patch-77*Math.tanh(1.35*lean);
            return Math.clamp(span,98,264)*(.64+.36*s.valleyScale().width());
        }
        // 大弯的内岸堆积，外岸的山脚更靠近河道。两条支流各用自己的弯曲方向。
        return (147+51*patch-41*Math.tanh(side/87)*bend)
                *(.72+.28*s.valleyScale().width());
    }

    // alpha.100 从草甸到谷壁依次为堆积坡、岩台和错落支脊。用跨越数个河弯的
    // 岩性场决定哪一段露岩，避免沿着水道两边复制等宽的堤坝。高度均相对当地谷底。
    private static double flank(Site s,AlpineDivide r,double a,double b,double d,double path,
                                double width,double flat,double relief,double grain) {
        double beyond=d-width;
        double terrace=fade(d,58,width+38);
        double rolling=flat+terrace*(5.7+3.5*s.noise(a/134,b/94,9902)+1.6*grain);
        if(beyond< -28)return rolling;
        double spur=s.noise((a+.24*b)/237,b/331,9903);
        double warp=26*spur+11*s.noise(a/72,b/65,9904);
        double t=beyond+warp*fade(beyond,-28,49);
        double ramp=fade(t,-28,192);
        // 内滩宽的一面较缓。岩墙中段保留台面，低处留出绕行的路肩，汇流以后逐步收低。
        double rock=fade(spur+.46*grain-.004*(width-154),-.43,.43);
        double wall=fade(t,47,138-45*rock);
        double ledge=fade(t,133,222);
        double bulk=(.61*ramp+.39*wall);
        double rise=(.60+.40*s.valleyScale().height())*r.rise();
        double decay=fade(a,-120,230)*(1-fade(a,1170,2930));
        double face=(.21*ramp+.58*wall+.21*ledge)*(62+109*rock+17*grain);
        double toe=face*rise*decay*fade(path,19,87)*(1-fade(t,200,478));
        double raw=rolling+bulk*(relief-rolling);
        return Math.max(raw,rolling+toe);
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
        if(s.front() && d>54 && a<3150) {
            // 河床、沿岸 54 格、两级瀑布的水帘及主峰不动，只塑造与这些地形相接的山脚。
            double blend=fade(a,-124,86)*(1-fade(a,2770,3150))*fade(d,54,91);
            if(blend>0)target+=blend*(flank(s,r,a,b,d,path,width,flat,relief,grain)-target);
        }
        return floor+relief+transition*(target-relief)+buttress;
    }
}
