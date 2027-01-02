package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.114 谷壁的侧蚀沟、倾斜岩槛与坡脚堆积。由 Buttress 在水床定高前调用。
 * 用归一化顺谷 a、横谷 b 和相对高度，沿同一沟向下展宽，不采样邻区块。
 */
final class AlpineErosion {
    private AlpineErosion() {}

    // 用沟顶到沟底的距离压缓一段坡，余下落差留给短岩坎。
    private static double shelf(double distance,double radius) {
        double k=distance/radius;
        return Math.abs(k)>=1?0:-distance*(1-k*k)*(1-k*k);
    }

    static double wall(Site s,AlpineDivide r,double a,double b,double d,double high,double prior) {
        double mid=r.center(s,a,0),across=b-mid;
        double main=1-fade(Math.abs(across),334,603);
        // 主槽两岸的支沟从峰肩向下游偏折，向外过渡到侧谷原来的分脊。
        if(main==0)return prior;
        double side=Math.tanh(across/90);
        double drag=24*s.noise(a/140,b/196,11410)+9*s.noise(a/60,b/78,11411);
        double down=a+.52*d+.23*high+drag;
        double valley=down+31*s.noise(down/127,d/129,11412);
        double ridge=s.noise(valley/102,b/329,11413);
        double branch=s.noise((down-.34*high+side*b*.32)/58,high/253,11414);
        // 粗沟宽约 32 至 84 格。沟头分成两支，底部弯向同一股冲积扇。
        double split=fade(high,190,528);
        double notch=valley+26*branch+14*side;
        double width=32+16*(1-split);
        double throat=Math.min(Math.abs(notch+156-51*split),Math.abs(notch+156+77*split));
        double chute=1-fade(throat,3,width);
        double spur=1-fade(Math.abs(notch+62+58*split),8,83);
        double rubble=fade(high,47,144)*(1-fade(high,169,329));
        // 一个山组内各壁有独立的岩层倾向，承雪面与侧蚀沟交错，避免连续的水平纹。
        double tilt=high-.23*down+.16*side*b+22*branch;
        double ledges=shelf(tilt-214-35*ridge,75)+shelf(tilt-388+29*ridge,112)
                +shelf(tilt-643-45*branch,94);
        double strength=fade(d,60,95)*fade(high,86,201);
        double gouge=(19+58*split)*chute+17*Math.max(0,-branch);
        double vertical=45*ridge+23*branch+43*spur-1.19*gouge;
        double rough=6*s.noise((down+.32*b)/25,high/73,11415);
        double shape=prior*.52+vertical+rough;
        // 先雕出粗糙分脊，再沿不同倾向用平缓雪肩截短长壁。
        double drop=high+.81*shape;
        double lower=drop-201+.17*down-38*ridge-38*branch;
        double upper=drop-477-.19*down+27*ridge+18*branch;
        double apron=1-fade(Math.abs(down+121-39*branch),72,311);
        double shelf=1.06*shelf(lower,112)*(1-fade(Math.abs(down+75),39,187))+1.11*shelf(upper,148);
        double basin=fade(high,247,481)*(1-fade(high,591,739));
        shape+=shelf+.38*ledges+rubble*(6+23*chute)
                -basin*(12+48*apron+26*chute);
        return prior+main*strength*(shape-prior);
    }

    // alpha.114 风雪在岩槛中段搭出斜坡，把剩余的落差留给两侧岩坎。
    // 在最后一次高度变形之后计算，避免后续分脊重新拉陡承雪面。
    static double apron(Site s,double a,double b,double d,double h) {
        if(h<=155 || h>=810 || d<83 || d>=560 || a<=-1200 || a>=-178)return 0;
        double w=fade(h,155,296)*(1-fade(h,724,810))*fade(d,83,139)*(1-fade(d,378,560))
                *fade(a,-1200,-861)*(1-fade(a,-308,-178));
        double side=Math.tanh((b-s.relief().massif().traverse.middle())/183);
        double wind=31*s.noise(a/185,b/159,11447)+9*s.noise(a/68,b/77,11448);
        double tilt=.27*(a+590)-.21*side*b+wind;
        double bend=s.noise((b+.27*a)/147,a/247,11449);
        double middle=h-381+tilt+51*bend;
        double top=h-638-.48*tilt+39*bend;
        double gap=fade(bend,-.39,.49);
        return w*((.56+.46*gap)*shelf(middle,157)+(1.04-.46*gap)*shelf(top,124));
    }

    // 长肩沿自然分水线伸出，侧边用同一方向的一条支沟截短。避免把整个山组等距放大。
    static double flank(AlpineMassif.Peak q,int i,double u,double v,double length,double warp) {
        if(length<24 || length>534)return 0;
        double w=fade(length,24,147)*(1-fade(length,282,534));
        double run=v-(q.lean()+.28*Math.signum(q.b()))*u+.69*warp;
        double width=28+.23*length;
        double crest=1-fade(Math.abs(run),0,width);
        double outcrop=1-fade(Math.abs(run+.42*u-45),9,.72*width);
        double gulley=1-fade(Math.abs(run-.41*u-21),3,.55*width);
        double front=fade(u,-197,128);
        return w*((i==0?48:32)*crest+front*(31*outcrop-28*gulley)+6);
    }
}
