package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.MountainApron.LAKE;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.76 主峰旁的短山谷。u 向平原，v 横穿两翼。密度、地图、植被与定位
 * 共用谷线和岸线，按世界坐标求值，不查找相邻区块，不在谷底下挖拱洞。
 */
final class MountainValley {
    private MountainValley() {}
    static final int START=-465, VIEW=-132, MOUTH=312, POOL=565;

    // 旧世界沿用保存的坡长。新世界只调谷宽与谷肩，出山距离不受影响。
    static double end(Site s) {
        if(s.divided())return AlpineDivide.PLAIN*s.divide().scale();
        return START+750*Math.pow(s.transition()/1.5,.105);
    }

    // 从主峰侧面的鞍部绕出来，在冲积扇上摆向另一侧。每个山组的弯向略有变化。
    static double axis(Site s,double u) {
        if(s.divided())return s.divide().axis(s,u,0);
        if(s.relief()!=null)return ValleyRelief.axis(s,u);
        double bend=1-fade(u,-530,246);
        return 386*bend+61*s.noise(u/286,2,7601)+23*s.noise(u/129,1,7602);
    }

    static double track(Site s,double u) {
        if(s.divided())return s.divide().trail(s,u,0);
        return axis(s,u)+9+69*fade(u,112,383)+8*s.noise(u/74,2,7603)+3*s.noise(u/25,3,7604);
    }

    static boolean clearing(Site s,double u,double v) {
        if(s.divided())return s.divide().clearing(s,u,v);
        double begin=s.relief()==null ? START : ValleyRelief.HEAD;
        if(u<begin-80 || u>946)return false;
        double gap=(6+2.4*s.noise(u/49,v/33,7605))*fade(u,begin-80,begin)*(1-fade(u,852,946));
        return Math.abs(v-track(s,u))<gap;
    }

    // 首尾圆滑，中央近似匀坡。同高度差下比整条 smoothstep 的最大坡度小。
    static double descent(double t) {
        double r=.15;
        t=Math.clamp(t,0,1);
        if(t<r)return t*t/(2*r*(1-r));
        if(t>1-r)return 1-(1-t)*(1-t)/(2*r*(1-r));
        return (t-.5*r)/(1-r);
    }

    // 低地的静水河汊与侧塘都有封闭岸线。限制水面范围，不沿陡坡布置水源。
    static double shore(Site s,double u,double d,double fine,double grain) {
        if(u<298 || u>985 || Math.abs(d)>174)return 2;
        // 主弯的相位和跨度随山组改变，小弯打散节奏。给右岸小径留出干地。
        double bend=-10+27*Math.sin(u/(53+9*Planet.point(1,1,s.seed()))+3*Planet.point(0,1,s.seed()))
                +9*s.noise(u/55,1,7610)+4*s.noise(u/22,2,7611);
        double width=14+(s.lake()?16:6)*fade(u,442,596)+5*s.noise(u/56,3,7612);
        double inlet=Math.max(393,end(s)+78);
        double tip=Math.max(0,Math.max(inlet-u,u-860));
        double stream=Math.hypot((d-bend)/width,tip/59);
        double pool=Math.hypot((u-683-43*Planet.point(0,2,s.seed()))/50,(d+101+8*fine)/25);
        return Math.min(stream,pool)+.14*fine+.085*grain;
    }

    static CliffProfile profile(Site s,double u,double v) {
        // 维护提示：新版先交给分水岭剖面，再按存档开关选择级联山谷。下方旧剖面不会参与新版叠加。
        if(s.divided())return s.divide().profile(s,u,v);
        if(s.relief()!=null)return s.relief().profile(s,u,v);
        if(u<=-784 || u>=1540 || Math.abs(v)>=1190)return null;
        double d=v-axis(s,u),side=Math.abs(d);
        // 先从鞍部切入，远离谷底才开始衔接旧山面，保住台地背面和主峰。
        double outer=fade(side,66,425);
        // 侵蚀沟沿出山方向延伸，分割主峰前沿，避免整片岩层在同一位置折向下坡。
        double start=-784+534*outer;
        double cut=0;
        if(outer>0 && u<411) {
            double cross=v+.23*u+37*s.noise(u/226,v/193,7620);
            double ribs=s.noise(u/304,cross/112,7621);
            double flutes=Math.abs(s.noise(u/130,cross/39,7622));
            cut=outer*(91*ribs+36*flutes-41)*fade(u,-442,-188)*(1-fade(u,193,411));
        }
        double blend=fade(u-cut,start,start+305+187*outer)*(1-fade(u,1060,1540))*(1-fade(Math.abs(v),758,1190));
        if(blend<=0)return null;
        double broad=s.noise(u/186,v/156,7613),fine=s.noise(u/40,v/38,7614);
        double grain=s.noise(u/12,v/10,7615);
        double fan=fade(u,-72,460);
        double base=TerrainScale.FOOT+(TerrainScale.TABLE-TerrainScale.FOOT)*s.tableHeight()
                *(1-descent((u-START)/(end(s)-START)));
        double floor=base+4*s.noise(u/110,1,7616)+.9*s.noise(u/38,3,7617);
        // 中央留下草地。向外从浅缓的坡脚过渡到受侵蚀的山肋，两侧依次退入平原。
        double flat=24+12*fade(u,-398,40)+130*fan+10*broad;
        double out=fade(side,14,85);
        double ribs=side+out*(34*broad+12*fine+3*grain);
        // 谷宽围绕干岸外缘变化，末端完全交还给水道和冲积扇。
        double width=1+(s.valleyScale().width()-1)*(1-fan);
        double slope=fade(ribs,14+(flat-14)*width,14+(flat-14+(d>0?239:303)+35*broad)*width);
        double fadeOut=1-fade(u+68*broad,d>0?105:224,d>0?654:804);
        double height=(d>0?157:228)+56*broad+18*fine+5*grain;
        double ridge=height*slope*fadeOut*(1-fade(side,399,864));
        // 鞍部另一翼留一条较低的错层山脊，峰脚沿小沟分岔，远低于原有雪峰。
        if(d>55 && u<410) {
            double spur=464+69*broad+46*s.noise(u/127,1,7623);
            double envelope=fade(d,55,225)*(1-fade(Math.abs(v-spur),59,388))
                    *fade(u,-552,-243)*(1-fade(u,-81,410));
            double notch=Math.abs(s.noise(u/123,(v+.42*u)/61,7624));
            ridge+=envelope*(176+66*broad+32*fine-59*notch);
        }
        double surface=floor+ridge*s.valleyScale().height()+out*(5*broad+2.6*fine+.75*grain);
        return banks(s,u,v,d,blend,surface,broad,fine,grain);
    }

    static CliffProfile banks(Site s,double u,double v,double d,double blend,double surface,
                              double broad,double fine,double grain) {
        // 冲积扇上的天然堤比水位略高，谷口外的林地仍允许低洼积水。
        double side=Math.abs(d);
        double levee=fade(u,183,358)*(1-fade(u,910,1060))*(1-fade(side,91,168));
        surface+=levee*Math.max(0,LAKE+7-surface);
        // 谷口的浅水先收在比水面高六格的滩地内，滩外才接回起伏的草地。
        double bank=shore(s,u,d,fine,grain);
        if(bank<1.56) {
            double depth=5+2*broad;
            double bed=LAKE-depth+(depth+6)*fade(bank,.34,1.14);
            // 内弯间断的沙砾洲，在水面上方露出一两格。
            bed+=7*fade(fine+.23*grain,.38,.88)*fade(bank,.24,.51)*(1-fade(bank,.54,.84));
            surface+=(bed-surface)*(1-fade(bank,1.14,1.56));
        }
        // 复用原地形的按列混合和水位查询。崖壁权重、岩桥和额外雕刻全部关闭。
        return new CliffProfile(s,u,v,0,side,0,surface,bank,surface,grain,0,null,null,
                new MountainApron(surface,blend));
    }
}
