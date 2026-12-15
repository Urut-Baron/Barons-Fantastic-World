package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.PeakHeight.fade;

/** 以地势决定积雪余量，压实冰只在高处深雪槽内出现。 */
record SnowDrift(double reserve,int depth,int iceStart,boolean blue) {
    static SnowDrift sample(int y,double slope,double hollow,double shade,double chute,
                            double warmth,double wind,double grain,double rib) {
        return sample(y,slope,hollow,shade,chute,warmth,wind,grain,rib,684);
    }

    static SnowDrift sample(int y,double slope,double hollow,double shade,double chute,
                            double warmth,double wind,double grain,double rib,double snowFloor) {
        double wall=fade(slope,.79,2.65);
        double lee=Math.clamp(.63*shade+.62*hollow-.26*rib,-1,1);
        double shelf=(1-fade(slope,.35,1.16))*fade(y,690,865);
        // 雪线以下只在凹槽和背风坡积雪。陡壁高处仍能露出分隔雪田的黑岩。
        double line=930+48*warmth-57*wind-18*grain-54*lee-51*shelf;
        double scour=wall*(248+98*fade(rib,-.35,.53))*(1-.57*chute)*(1-.43*fade(y,1170,1290));
        double reserve=y-Math.max(snowFloor,line+scour-188*chute-39*hollow);
        if(reserve<=0) return new SnowDrift(reserve,0,0,false);
        double packed=fade(reserve,0,188);
        int depth=3+(int)Math.round((7+9*chute+4*shelf+4*Math.max(0,lee))*packed*(1-.70*wall));
        double pressure=chute+.30*lee+.14*wind+.11*grain;
        // 沟槽中段可露冰，平缓区的压实冰上保留白色积雪。零星小雪块不单独结冰。
        int iceStart=depth;
        if (y>905 && reserve>45 && pressure>.74 && depth>=7) {
            double exposure=fade(slope,.30,1.24)*fade(pressure,.77,1.06);
            iceStart=(int)Math.round((1-exposure)*(.27*depth+1));
        }
        return new SnowDrift(reserve,depth,iceStart,pressure>1.05 && y>1010);
    }
}
