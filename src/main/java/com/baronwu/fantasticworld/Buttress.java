package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.113 雪峰分脊与谷壁侵蚀。局部 a 顺谷、b 横谷，输入来自 AlpineShoulder 与 CascadeValley。
 * 峰心和双侧雪鞍沿用旧高度。每条肋沿坡展宽，不在相同高度整圈削切。
 */
final class Buttress {
    private Buttress() {}

    static double crest(Site s,AlpineMassif.Peak q,int index,double u,double v,double length,double warp) {
        if(length<6 || length>545)return 0;
        // 峰向独立，长脊沿山体的倾角向下游延伸。刃脊以外多掉一部分高度，破除平顶。
        double side=Math.signum(q.b());
        double axis=v-(q.lean()+.38*side)*u+.72*warp;
        double span=24+.42*length;
        double fin=1-fade(Math.abs(axis),.12*span,span);
        double branch=1-fade(Math.abs(axis+side*(.76*u-29)),10,.86*span);
        double form=Math.max(fin,branch*fade(u,36,185)*.84);
        double notch=s.noise((q.a()+u)/105,(q.b()+v)/47,11300);
        double shoulder=fade(length,45,210);
        double rise=(index==0?1.14:1)*form*(22+27*shoulder)-21+16*shoulder+12*notch;
        // 两座内峰顶缘的短刃向谷口偏转，陡面与承雪面错开，避免高处连续一圈平肩。
        if(index<2) {
            double rim=Math.abs(v+.64*side*u+warp);
            double crown=fade(rim,4,91)*(1-fade(length,143,254));
            rise-=crown*(index==0?30:44);
            // 仰望时首先露出的是近侧 100 至 350 格的坡肩。只压这一侧，让后面的峰尖越过肩线。
            double front=fade(u,22,137)*(1-fade(u,243,432))*(1-fade(Math.abs(v),152,321));
            double saddle=fade(Math.abs(v-.21*side*u+.48*warp),12,119);
            rise-=front*((index==0?71:83)-38*saddle+12*notch);
        }
        return fade(length,6,91)*(1-fade(length,291,545))*rise;
    }

    static double wall(Site s,AlpineDivide r,double a,double b,double d,double y) {
        if(a<=-1220 || a>=-98 || d<58 || r.rise()<=0 || Math.abs(b)>=2030)return y;
        double high=(y-r.head())/r.rise();
        if(high<86)return y;
        var t=s.relief().massif().traverse;
        double margin=Math.min(Math.abs(b-t.ridge(s,r,a)),Math.abs(b-AlpineShoulder.ridge(s,r,a)));
        boolean drift=s.valleyScale().drifts();
        double blend=fade(a,-1220,-865)*(1-fade(a,drift?-321:-375,-98))*fade(high,86,drift?206:330)
                *fade(d,58,drift?110:142)*fade(margin*r.scale(),16,74)*(1-fade(Math.abs(b),1720,2030))
                *AlpineShoulder.release(s,a,b);
        if(blend<=0)return y;
        // 两组切向不同的山槽在半山交汇。贴着谷底的那面向坡脚流动，避免连续光面。
        double across=b-t.middle(),side=Math.tanh(across/113);
        double wind=31*s.noise(a/171,b/141,11301)+10*s.noise(a/57,b/72,11302);
        double face=a-.49*side*across+wind;
        double ravine=s.noise(face/94,b/275,11303)+.21*s.noise(face/51,b/119,11304);
        double branch=s.noise(a/174,(b+.34*a*side-wind)/57,11305);
        double veins=1-fade(Math.abs(branch+.53*ravine),.03,.53);
        double relief=30*ravine+12*(veins-.51)+4*s.noise(a/37,b/47,11306);
        // 主冰槽两侧的长壁沿节理分段。几道倾斜岩坎局部外伸，外侧被雪槽截断。
        double inner=1-fade(Math.abs(across),355,576);
        if(inner>0) {
            double cut=a+wind+.38*side*across;
            double rib=s.noise(cut/71,b/210,11307)+.3*s.noise(cut/35,b/125,11308);
            double level=high+.33*a+.19*b+wind+41*branch;
            double shelf=fade(level,-19,78)-fade(level,78,125)
                    +fade(level,184,279)-fade(level,279,330);
            double open=fade(high,180,492);
            relief+=inner*((28+28*open)*rib+(shelf-.42)*(27+23*open+16*ravine));
        }
        // 当外侧旧陡壁比近侧峰肩还高，视线只会撞上近壁。顺着峰头放出几股长肋，
        // 把悬在坡脚之上的多余高度分散到中坡，低肩不再用同一条直线截断。
        var group=s.relief().massif();
        for(int i=0;i<2;i++) {
            var peak=group.peak(i);
            double u=a-peak.a(),v=b-peak.b();
            if(u<139 || u>580 || Math.abs(v)>329)continue;
            double rib=v+Math.signum(peak.b())*(.25*u+wind*.52);
            double root=fade(u,139,315)*(1-fade(u,420,580))*(1-fade(Math.abs(v),191,329));
            double divide=1-fade(Math.abs(rib),7,73);
            double flank=1-fade(Math.abs(rib+.35*u),14,87);
            double crest=peak.height()-.96*u-.36*Math.abs(v)+.61*wind;
            double excess=Math.max(0,high-crest);
            // 从一面长壁分出倾斜的承雪平台，沿外伸的支脊错开高度。
            double tilt=high-.24*u+.48*v+wind+22*ravine;
            double terrace=fade(tilt,167,253)-fade(tilt,253,304)
                    +fade(tilt,364,457)-fade(tilt,457,513);
            relief+=root*(26*flank+31*divide-30*(1-veins)-.81*excess+51*(terrace-.38));
        }
        // alpha.114 以分支冲沟和错位坡肩替换主槽长壁的部分旧起伏。
        if(s.valleyScale().drifts())relief=AlpineErosion.wall(s,r,a,b,d,high,relief);
        // 登山一侧前缘已由两道雪鞍抬高。再次叠加高肋会在缓坡上冒出孤立尖包。
        double approach=fade(a,-613,-341)*fade(across*t.side(),51,166)*(1-fade(Math.abs(across),431,722));
        relief*=1-.86*approach;
        // 小尺度世界等比收敛。高处逐步交给分峰轮廓，不在峰心另起山尖。
        return y+blend*Math.min(r.rise(),1.25*r.scale())*(1-fade(high,590,825))*relief;
    }
}
