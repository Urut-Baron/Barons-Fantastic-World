package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.71 共用一条高原边界。u 沿下山方向，正 v 是宽坡，中央冰崖只占一段。
 * CliffProfile 只在崖唇下方雕刻。坡侧从台面一直填到地基，不生成拱脚或隧道。
 */
record MountainApron(double surface,double influence) {
    // 约 470 格落差分摊到 1555 格纵深，最陡的一段仍能用方块台阶上下山。
    static final int START=-425, END=1130, VIEW=273, LOOK_IN=228, LAKE=108;
    // 在湖盆外的林隙落地，朝向留在谷内，避免正对临近坡肩。
    static final int GROVE_U=420, GROVE_V=163, LOOK_U=315, LOOK_V=86;

    // 沿外弯先绕过崖肩，再转向林地。轴线是缓坡的等高线参考，不单独堆一条路。
    static double axis(Site s,double u) {
        double t=Math.clamp((u-START)/(END-START),0,1);
        return 524+(290+49*Planet.point(3,19,s.seed()))*Math.sin(Math.PI*t)-253*t
                +20*s.noise(u/252,1,1200);
    }

    // 崖脚积湿沿谷口散开。高原背面和独立峡湾使用原有气候。
    static double damp(Site s,double u,double v) {
        // 维护提示：当前山前草甸跟随分水岭坐标，修改旧版坡脚范围不会改变新版河岸的分布。
        if(s.divided())return s.divide().meadow(s,u,v)*fade(u/s.divide().scale(),210,1600);
        if(u< -148 || u>1210 || Math.abs(v)>960)return 0;
        if(s.valley())return fade(u,-148,227)*(1-fade(u,830,1210))
                *(1-fade(Math.abs(v-MountainValley.axis(s,u)),107,480));
        double valley=v+64*s.noise(u/320,v/387,1201);
        return fade(u,-148,86)*(1-fade(u,438,1210))*(1-fade(Math.abs(valley),190,885));
    }

    // 侧向观景处接到下山路线。林隙的边缘不与等高线平行。
    private static double viewpoint(double u,double offset) {
        return Math.hypot((u-VIEW+.12*(offset+LOOK_IN))/46,(offset+162)/196);
    }

    // 保留一条宽窄变化的林隙。观景处只在朝向平地的扇形范围内减少高树。
    static boolean open(Site s,double u,double v) {
        if(s.valley())return MountainValley.clearing(s,u,v);
        if(Math.hypot(u-GROVE_U,v-GROVE_V)<6)return true;
        if(u<START-38 || u>END+62)return false;
        double offset=v-axis(s,u);
        double width=8+2.5*s.noise(u/62,v/37,1202)+1.4*s.noise(u/17,v/15,1203);
        double gap=fade(u,START-38,START)*(1-fade(u,END,END+62));
        if(Math.abs(offset)<width*gap)return true;
        return viewpoint(u,offset)<.64+.038*width;
    }

    // alpha.75 在冰崖向外的冲积地上选闭合洼地。大湖旁的水潭避开原湖岸，
    // 干谷另有一处宽浅水面。统一用地形坐标，跨区块保持同一水位。
    static double pond(Site s,double u,double v,double stone,double fine) {
        if(u<110 || u>580 || v< -250 || v>100)return 2;
        double a=u-465-13*Planet.point(1,1,s.seed());
        double b=v+138-17*Planet.point(1,2,s.seed());
        double shore=Math.hypot(a/(33+8*Planet.point(1,3,s.seed())),(b+.23*a)/22);
        if(!s.lake()) {
            double du=u-264-26*Planet.point(2,1,s.seed());
            double dv=v+49-24*Planet.point(2,2,s.seed());
            shore=Math.min(shore,Math.hypot(du/64,(dv-.22*du)/41));
        }
        return shore+.19*stone+.095*fine+.07*s.noise(u/10,v/12,1240);
    }

    static CliffProfile profile(Site s,double u,double v) {
        if(u<=-790 || u>=1620 || v<=-1260 || v>=1280)return null;
        double axis=axis(s,u);
        double shoulder=fade(v,202,480);
        // 主峰与山腰交接的位置随山肩回退。横向外缘用数百格交还给原地形。
        double apronEdge=fade(u,1130,1620);
        double flank=Math.max(fade(v,822,1280),1-fade(v,-1260,-667));
        double border=Math.min(1,Math.hypot(apronEdge,flank));
        double meander=.62*s.noise(u/378,v/251,1210)+.28*s.noise(u/106,v/80,1211);
        border+=border*(1-border)*meander;
        double influence=fade(u,-360-430*shoulder,-70-350*shoulder)*(1-border);
        // 核心冰崖的范围保持不变，弧坡侧在 top 内逐渐弯折。
        double wallWidth=Math.abs(v);
        double cliff=(1-fade(wallWidth,221,378))*fade(u,-369,-143)*(1-fade(u,492,750));
        influence=Math.max(influence,cliff);
        if(influence<=0)return null;

        double broad=s.noise(u/225,v/198,1204), stone=s.noise(u/89,v/106,1205);
        double fine=s.noise(u/32,v/31,1206), groove=s.noise(u/16,v/17,1207);
        double front=CliffProfile.front(s,v), wall=u-front;
        // 崖脚是一整片起伏很小的冲积平原，湖形地貌只在局部凹地蓄水。
        double plain=113+8*broad+3.4*stone+1.5*fine+.65*groove;
        double floor=plain+(1-fade(wall,-12,113))*(18+8*stone+3*fine);
        double shore=2;
        if(s.lake()) {
            shore=Math.hypot((u-266)/147,(v+22)/99)+.12*stone+.039*fine;
            double bowl=LAKE-22+34*fade(shore,.24,1.20);
            floor+=(bowl-floor)*(1-fade(shore,1.12,1.49));
        }
        if(s.natural()) {
            double pond=pond(s,u,v,stone,fine);
            if(pond<1.55) {
                // 水边至少抬高六格再交还原地表，低洼地也不会从岸边溢水。
                double depth=6+2*stone;
                double bowl=LAKE-depth+(depth+6)*fade(pond,.25,1.18);
                floor+=(bowl-floor)*(1-fade(pond,1.16,1.55));
                shore=Math.min(shore,pond);
            }
        }
        double offset=v-axis;
        double rough=fade(Math.abs(offset),9,138);
        double grade=586-473*fade(u,START,END)+5*s.noise(u/182,1,1208)+2*s.noise(u/63,1,1209);
        // 朝谷口的短坡保留远景，局部减小横向褶皱，避免近处土丘正好挡住视线。
        double folds=rough*(.09+.91*fade(viewpoint(u,offset),.94,2.75));
        double turn=fade(v+folds*(34*broad+13*stone),138,axis-24);
        // 越靠内弯越早抵达平原。外侧继续接到高原，不会在另一侧突然掉回谷底。
        double fan=turn+(1-turn)*(1-fade(u,-371,80));
        double outer=fade(offset,20,360)*(1-fade(u,660,1150));
        double bank=plain+(grade-plain)*fan+outer*(53+20*broad);
        double hills=fade(Math.abs(v),208,530)*(1-fade(u,830,1180));
        bank+=folds*hills*(16*broad+7*stone+3*fine+1.4*groove);
        // 背离缓坡的山脚保留宽岩肋和短支脊，避免整段山缘都是垂直断面。
        double spur=fade(-v,242,819);
        bank+=spur*(1-fade(u+87*broad,-56,804))*(593-bank);
        bank+=fade(u,880,END)*(plain-bank);
        if(s.natural() && shore<1.55)bank+=(floor-bank)*(1-fade(shore,1.17,1.55));
        return new CliffProfile(s,u,v,front,wallWidth,cliff,floor,shore,CliffProfile.lip(s,v),groove,
                0,null,null,new MountainApron(bank,influence));
    }

    double top(CliffProfile c,double old) {
        double back=fade(-c.u(),104,334)*(1-fade(Math.abs(c.v()),267,517));
        double hill=surface+back*(old-surface);
        if(c.weight()>0) {
            double lip=c.lip()+9*c.groove();
            double cap=lip+(old-lip)*fade(-c.wall(),0,264);
            // 只在中央保留冰锥需要的岩檐。两端随权重下降持续加宽坡脚。
            double width=196*(1-c.weight());
            double wall=c.wall();
            // alpha.75 仅正 v 一侧接弧坡。由崖唇后方开始收坡，逐渐向前伸展坡脚，
            // 中心保留悬挑，外侧压低峰肩。宽度受过渡配置影响，避开中央冰晶。
            if(c.site().natural() && c.v()>82) {
                double bend=fade(c.v(),82,360);
                double spread=236*Math.pow(c.site().transition()/1.5,.22);
                width=Math.max(width,spread*bend);
                wall+=width*(1-fade(c.v(),136,265));
            }
            double cut=width<.01?(wall>=0?1:0):fade(wall,-width,width);
            double rock=cap+cut*(c.floor()-cap);
            hill+=c.weight()*(rock-hill);
        }
        return old+influence*(hill-old);
    }
}
