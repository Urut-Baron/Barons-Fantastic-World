package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.111 依据原来的副峰和外峰定位第二处雪鞍，保留内峰之间的雪原。
 * CascadeValley 读取未缩放的顺谷、横谷坐标。林窗、定位和步行检查复用同一分水脊。
 */
final class AlpineShoulder {
    // 起点在左支流开始汇合之前，终点位于侧峰长轴，和旧路线错开一段。
    static final int START=902, PASS=-907;
    private AlpineShoulder() {}

    static double ridge(Site s,AlpineDivide r,double a) {
        var m=s.relief().massif();
        var t=m.traverse;
        int side=t.side();
        // 从两道河谷之间较外侧的草肩起步。拐弯时既不能压到原路线，也不能切进侧河。
        double outer=side*r.center(s,a,side),inner=side*t.ridge(s,r,a);
        double split=.48+.11*Math.sin(a/206+r.phase())+.06*s.noise(a/170,side,11101);
        double lower=inner+Math.max(126,Math.min(outer-inner-139,(outer-inner)*split));
        double pass=side*(m.peak(1).b()+m.peak(3).b())*.5;
        double upper=pass+52*Math.sin((a-PASS)/137)*fade(a,PASS,-681);
        return side*(upper+fade(a,-703,-128)*(lower-upper));
    }

    // 岩肋用同一厚度规则，错开节理、方向和伸入草脊的位置。
    static double rocks(Site s,double a,double lateral) {
        return AlpineTraverse.outcrop(s,a+47/s.divide().scale(),-lateral);
    }

    private static double slope(Site s,AlpineDivide r,double a,double b,double d,double old) {
        if(a<=PASS-194 || a>=START+298 || d<56)return old;
        var t=s.relief().massif().traverse;
        if(t.side()*(b-t.ridge(s,r,a))<38)return old;
        double axis=ridge(s,r,a),v=b-axis,x=Math.abs(v);
        double open=fade(a,-780,-133);
        double breadth=208+103*open+32*s.noise(a/245,b/208,11102);
        if(x>=breadth)return old;
        // 最高肩在副峰壁之间，过鞍后接回背坡。陡壁沿两侧抬升，脊顶保留圆弧。
        double rolling=fade(r.scale(),.36,.89);
        double p=Math.clamp((START-a)/(START-PASS),0,1);
        double rise=p+.042*rolling*Math.sin(5*Math.PI*p)*fade(p,0,.18)*(1-fade(p,.8,1));
        double crest=-56+588*rise+rolling*(14*s.noise(a/201,1,11103)+6*s.noise(a/86,1,11104))
                -.22*Math.max(0,a-START);
        double shoulder=Math.sqrt(v*v+48*48)-48;
        double edge=fade(x,30,154);
        double breaks=edge*(18*AlpineSpur.flute(s,a,b)+15*s.noise(a/93,b/71,11105));
        double target=r.head()+r.rise()*(crest+breaks-shoulder*(.42+.12*open)*fade(x,0,60));
        double carry=fade(x,30,168)*(.62+.38*fade(-a,247,721));
        target+=carry*Math.max(0,old-target)+rocks(s,a,v*r.scale());
        double blend=fade(a,PASS-194,PASS)*(1-fade(a,START,START+298))*(1-fade(x,62,breadth))
                *fade(d,56,108)*fade(t.side()*(b-t.ridge(s,r,a)),38,86);
        return old+blend*(target-old);
    }

    // 从原来八个峰心分别伸出雪肩。将一部分落差留给冰斗下沿，顶部展开能存雪的斜面。
    // 保持低处轮廓、上游水口和峰顶，不能让峰间变为一整块水平平台。
    static double crowns(Site s,AlpineDivide r,double a,double b,double d,double old) {
        if(a>=-222 || a<=-1800 || Math.abs(b)>2240 || r.rise()<=0)return old;
        double ring=fade(a,-1800,-1430)*(1-fade(a,-511,-222))*(1-fade(Math.abs(b),1900,2240));
        double channel=(1-fade(-a,678,944))*(1-fade(d,66,241));
        if(a< -1090)channel=fade(-a,1220,1410)*(1-fade(Math.abs(b-Meltwater.inlet(s,a,b<0?-1:1)),64,252));
        double mix=ring*(1-channel);
        if(mix<=0)return old;
        var m=s.relief().massif();
        double pitch=.86+.14*Math.min(1,r.scale()/r.rise());
        double sweep=32*s.noise(a/191,b/216,11116)+11*s.noise(a/77,b/93,11117);
        double folds=AlpineMassif.rib(s,a,b);
        double roof=0,near=512;
        double ribs=AlpineSpur.flute(s,a,b);
        // 冰斗由几条斜向雪槽和短岩坎切开。坡度在每道岩坎两端自然变缓，能留下堆雪。
        double cut=19*s.noise((b+.29*a)/54,a/153,11118)+9*s.noise((b-.21*a)/29,a/87,11119);
        // 顺山脊的折面长，垂直于它的岩壁短。在冰斗上缘收拢，让下方的雪舌有空间展开。
        for(int i=0;i<8;i++) {
            var q=m.peak(i);
            double u=a-q.a(),v=b-q.b();
            if(Math.abs(u)>550 || Math.abs(v)>590)continue;
            double length=Math.hypot(u,v);
            near=Math.min(length,near);
            double shift=fade(length,0,181);
            double cross=Math.abs(v-u*q.lean()+sweep*shift);
            double run=Math.abs(u+.13*v);
            double span=Math.max(.89*run+.34*cross,cross+.23*run);
            double tongue=fade(u,-80,220);
            double ramp=span+58*(folds-.5)+cut+.58*sweep;
            double drop=44*fade(ramp,106,147)+53*fade(ramp,254,318)+43*fade(ramp,398,472);
            double loss=pitch*(.74*span+drop)+Math.max(0,span-371)*.45;
            double sculpt=shift*(34*(folds-.55)+.36*sweep+14*ribs+cut+24*tongue);
            roof=Math.max(roof,q.height()-loss+sculpt);
        }
        double shape=fade(near,6,67)*(1-fade(near,265,507));
        double target=r.head()+r.rise()*roof;
        return old+.87*mix*shape*(target-old);
    }

    // 雪原后缘由两峰向内延长。让天际线高过近鞍，峰间仍能看到弯曲冰碛和后坡。
    private static double headwall(Site s,AlpineDivide r,double a,double b,double old) {
        if(a>=-1160 || a<=-1830)return old;
        var t=s.relief().massif().traverse;
        double u=(b-t.middle())/t.halfGap();
        if(Math.abs(u)>1.58)return old;
        double spine=-1477+137*u*u+36*s.noise(b/204,0,11106);
        double tooth=38*Math.abs(s.noise(b/117,1,11107))+24*Math.abs(s.noise(b/49,1,11108));
        double offset=a-spine;
        double prominence=761-43*Math.abs(u+.19*t.side())-tooth
                -Math.abs(offset)*(offset>0?.71:1.04)+13*AlpineSpur.flute(s,a,b);
        double rim=r.head()+r.rise()*prominence;
        double blend=fade(-a,1160,1420)*(1-fade(-a,1520,1830))*(1-fade(Math.abs(u),.82,1.58));
        // 避让高原侧汇水槽，绝不把入湖支流抬成悬河。
        double inlet=Math.abs(b-Meltwater.inlet(s,a,b<0?-1:1));
        blend*=1-fade(-a,1230,1390)*(1-fade(inlet,53,216));
        return old+blend*Math.max(0,rim-old);
    }

    static double shape(Site s,AlpineDivide r,double a,double b,double d,double old) {
        if(a<=-1830 || a>=START+298 || Math.abs(b)>1580 || r.rise()<=0)return old;
        double value=headwall(s,r,a,b,slope(s,r,a,b,d,old));
        if(value==old)return old;
        return old+release(s,a,b)*(value-old);
    }

    // 峰尖旁的变形必须逐渐归零。主、次峰坐标和原高度由原有选址规则独占。
    static double release(Site s,double a,double b) {
        if(a< -1350 || a> -376)return 1;
        var group=s.relief().massif();
        double nearest=120*120;
        for(int i=0;i<8;i++) {
            var q=group.peak(i);
            double v=q.b()-b;
            if(Math.abs(v)>=120)continue;
            double u=q.a()-a;
            nearest=Math.min(nearest,u*u+v*v);
        }
        return fade(Math.sqrt(nearest),9,120);
    }
}
