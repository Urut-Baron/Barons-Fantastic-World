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
        if(s.valleyScale().snowfields())crest-=hollow(a);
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
        double pitch=.94+.06*Math.min(1,r.scale()/r.rise());
        double sweep=27*s.noise(a/191,b/216,11116)+9*s.noise(a/77,b/93,11117);
        double folds=AlpineMassif.rib(s,a,b);
        double roof=0,near=684;
        double ribs=AlpineSpur.flute(s,a,b);
        // 冰斗由几条斜向雪槽和短岩坎切开。坡度在每道岩坎两端自然变缓，能留下堆雪。
        double cut=14*s.noise((b+.29*a)/54,a/153,11118)+6*s.noise((b-.21*a)/29,a/87,11119);
        // 顺山脊的折面长，垂直于它的岩壁短。在冰斗上缘收拢，让下方的雪舌有空间展开。
        for(int i=0;i<8;i++) {
            var q=m.peak(i);
            double u=a-q.a(),v=b-q.b();
            if(Math.abs(u)>702 || Math.abs(v)>705)continue;
            double length=Math.hypot(u,v);
            near=Math.min(length,near);
            double shift=fade(length,0,181);
            double cross=Math.abs(v-u*q.lean()+.55*sweep*shift);
            double run=Math.abs(u+.13*v);
            double span=Math.max(1.02*run+.29*cross,cross+.34*run);
            double tongue=fade(u,-80,220);
            double ramp=span+81*(folds-.5)+cut+.45*sweep+64*q.lean();
            double drop=19*fade(ramp,130,162)+29*fade(ramp,275,321)+24*fade(ramp,440,485);
            double loss=pitch*(.91*span+drop)+Math.max(0,span-420)*.24;
            double sculpt=shift*(17*(folds-.55)+.15*sweep+9*ribs+.71*cut+13*tongue);
            // 原有侧峰带约四十格雪帽。逐步接出雪肩，避免每个侧峰只露一个岩锥。
            double cap=(i<2?18:38)*(1-fade(length,35,275));
            // alpha.112 主峰向谷地伸出最长的肩。两侧用各峰已有的展宽率与倾角，
            // 把落差从上部斜面移向坡脚，避免对八个峰统一加高或横向缩放山组。
            if(s.valleyScale().snowfields()) {
                double scale=i==0?1.28:i==1?1.05:.58+.57*q.spread();
                double branch=Math.abs(v-u*(q.lean()+.24*Math.signum(q.b()))+.65*sweep);
                double spur=(1-fade(branch,26,191))*fade(u,0,215);
                double reach=(.16+.055*tongue+.12*spur)*scale;
                double toe=1-fade(span,242+67*spur,507+82*spur);
                // 同机位发现短峰变平。让峰尖先按旧斜率下降，肩宽在约 150 格处才完全展开。
                loss-=reach*span*toe*fade(length,41,155);
            }
            // alpha.113 让峰尖先收拢成不对称的刃脊，再向谷内分出有高差的支撑脊。
            if(s.valleyScale().buttresses())
                sculpt+=Buttress.crest(s,q,i,u,v,length,sweep);
            // alpha.114 长肩有明确的分水线，保持峰心与雪鞍的相对高差。
            if(s.valleyScale().drifts())
                sculpt+=AlpineErosion.flank(q,i,u,v,length,sweep);
            roof=Math.max(roof,q.height()+cap-loss+sculpt);
        }
        double shape=fade(near,5,68)*(1-fade(near,384,662));
        double target=r.head()+r.rise()*roof;
        double y=old+.94*shape*(target-old);
        // 山腰的雪台随斜向岩层弯折。将一段长壁的落差集中到短岩坎上，
        // 坎上方保持可积雪的缓坡，坎脚沿凹槽向谷口逐步消失。
        double h=(y-r.head())/r.rise();
        double bench=fade(h,93,208)*(1-fade(h,271,489))*fade(near,86,212);
        y=old+mix*(y-old);
        if(bench<=0)return protectRim(r,old,y);
        double rise=(y-r.head())/r.rise();
        double tilt=.36*a+.30*b+1.86*sweep+16*(folds-.5)+.42*cut;
        double phase=(rise+tilt+14*ribs)/107;
        double step=phase-Math.floor(phase);
        // 让同一冰斗中约四分之一的坡长承担主要落差，雪台顺着肋部的侧倾转弯。
        double shift=107*(fade(step,.35,.65)-step);
        double wall=fade(d,58,156)+(1-fade(d,58,156))*fade(-a,707,862);
        // alpha.112 低雪坡让出大半岩坎振幅给宽浅雪槽，高处仍保留原来的层理。
        if(s.valleyScale().snowfields())bench*=1-.76*SnowShoulder.belt(a,b,h);
        y+=bench*wall*ring*r.rise()*(.49*shift+7*(folds-.5)+.28*cut);
        return protectRim(r,old,y);
    }

    // alpha.112 水道留下完整河岸，坡脚仍在原位。迎谷孤立丘顶消去约三成相对高差。
    static double foothills(AlpineDivide r,double a,double b,double d,double y) {
        if(a<=-395 || a>=1300 || d<=82 || Math.abs(b)>=2040 || r.rise()<=0)return y;
        double h=(y-r.head())/r.rise();
        double front=fade(a,-395,62)*(1-fade(a,847,1300))*(1-fade(Math.abs(b),1380,2040));
        return y-front*fade(d,82,197)*fade(h,-64,109)*.32*Math.max(0,h+41)*r.rise();
    }

    // 向谷底打开视线时，两条分水脊的起点、雪鞍和岩团不动。缓长的纵坡避免多出高台阶。
    static double hollow(double a) {
        return 39*fade(a,-568,77)*(1-fade(a,241,883));
    }

    // 外翼岩面向谷头收束时，不能把原来的台缘分水岭一同压低。
    // 以山组本身的高差在低肩回到原高度，避免出现截平的等高线。
    private static double protectRim(AlpineDivide r,double old,double y) {
        if(y>=old)return y;
        return old+fade((y-r.head())/r.rise(),205,352)*(y-old);
    }

    // 雪原后缘由两峰向内延长。让天际线高过近鞍，峰间仍能看到弯曲冰碛和后坡。
    private static double headwall(Site s,AlpineDivide r,double a,double b,double old) {
        if(a>=-1160 || a<=-1830)return old;
        var t=s.relief().massif().traverse;
        double u=(b-t.middle())/t.halfGap();
        if(Math.abs(u)>1.58)return old;
        double spine=-1442+94*u*u+26*s.noise(b/204,0,11106);
        double tooth=38*Math.abs(s.noise(b/117,1,11107))+24*Math.abs(s.noise(b/49,1,11108));
        double offset=a-spine;
        double prominence=769-46*Math.abs(u+.19*t.side())-.74*tooth
                -Math.abs(offset)*(offset>0?.69:1.04)+8*AlpineSpur.flute(s,a,b);
        double rim=r.head()+r.rise()*prominence;
        double blend=fade(-a,1160,1350)*(1-fade(-a,1520,1830))*(1-fade(Math.abs(u),.82,1.58));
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
