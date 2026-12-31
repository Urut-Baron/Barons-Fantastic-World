package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.111 在上湖的外侧岩槛开出三段溢流，潭与潭之间保留横向河曲。
 * CascadeValley 和 Meltwater 共用实际水位。只连接两座迎谷湖，不拦截旧的三条融水河。
 */
final class HangingFalls {
    private HangingFalls() {}
    static final int START=-132, END=537;

    static double axis(Site s,double a) {
        var m=s.relief().massif();
        var r=s.divide();
        // 两端都伸进开阔水面。草脊在对岸，中间沿宽缓的分水坡走，避让原有三条河床。
        double t=fade(a,START,END);
        double u=m.tarn.axis(Math.min(a,-63)),v=m.lowLake.axis(Math.max(a,447));
        double bend=Math.sin(t*Math.PI)*(42*Math.sin(a/61+r.phase())+24*s.noise(a/109,0,11131));
        int sign=-m.traverse.side();
        double low=sign*r.center(s,a,0)+248,high=sign*r.center(s,a,sign)-248;
        return sign*Math.clamp(sign*(u+t*(v-u)+bend),low,Math.max(low,high));
    }

    static double lip(Site s,int i,double offset) {
        // 鞍形瀑唇的中部先跌落。三帘不等距，岸边稍向潭心突出。
        double a=switch(i){case 0->-10;case 1->119;default->291;};
        return a+12*Planet.point(i,0,s.seed()^11132)+4*fade(Math.abs(offset),0,18)
                +2.2*s.noise(offset/16,i,11133);
    }

    static Meltwater join(Site s,double a,double b,Meltwater basin) {
        var m=s.relief().massif();
        int first=m.tarn.level(),last=m.lowLake.level();
        if(a<START || a>END || first-last<42)return basin;
        double offset=b-axis(s,a);
        if(Math.abs(offset)>94)return basin;
        double k=s.divide().scale();
        int level=first,fall=0;
        double plunge=0,neck=0;
        for(int i=0;i<3;i++) {
            double delta=a-lip(s,i,offset);
            // 第一帘和尾帘较高，小台地中间的第二帘较矮。水帘保持至少两列实宽。
            int target=last+(int)Math.round((first-last)*(i==0?.53:i==1?.34:0));
            if(delta>=0) {
                if(delta*k<2.1)fall=level;
                level=target;
            }
            neck=Math.max(neck,1-fade(Math.abs(delta),6,29));
            plunge=Math.max(plunge,fade(delta,1,24)*(1-fade(delta,36,83)));
        }
        double radius=Math.max(6/k,17+5*s.noise(a/80,0,11134)+17*plunge-4*neck);
        double bank=Math.abs(offset)/radius;
        if(bank>=2)return basin;
        // 湖和溢流道重叠时取更深的床，并将连接处的外岸平滑接回原湖岸。
        double depth=5+5*plunge;
        if(basin!=null && basin.level()==level) {
            double bed=basin.bed(s,a,level);
            double floor=level-depth+(depth+4)*fade(bank,.31,1.12);
            if(bed<=floor || bank>=1.12)return basin;
            if(basin.bank()<1.12)
                return new Meltwater(Math.min(bank,basin.bank()),level,level-Math.min(bed,floor),0,0,0,null,true);
        }
        return new Meltwater(bank,level,depth,0,bank<.78?fall:0,0,null,true);
    }
}
