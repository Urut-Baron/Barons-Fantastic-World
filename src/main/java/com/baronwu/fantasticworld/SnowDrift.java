package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.PeakHeight.fade;

/** 以地势决定积雪余量，压实冰只在高处深雪槽内出现。 */
record SnowDrift(double reserve,int depth,int iceStart,boolean blue) {
    // alpha.72 雪线按地区温度和坡向起伏，背风雪舌能越过林线。保留突出岩脊的层理。
    // 在陡坡上累计到足够厚才覆盖，避免整片岩壁刷白。积雪深度有界，下面仍由 MountainBeds 定岩性。
    static SnowDrift snowfield(int y,double slope,double hollow,double shade,double chute,
                              double warmth,double wind,double grain,double rib) {
        return snowfield(y,slope,hollow,shade,chute,warmth,wind,grain,rib,false);
    }

    static SnowDrift snowfield(int y,double slope,double hollow,double shade,double chute,
                              double warmth,double wind,double grain,double rib,boolean detail) {
        double lee=Math.clamp(.55*shade+.32*hollow-.34*rib,-1,1);
        double wall=fade(slope,1.25,3.54);
        double scour=wall*(115+238*fade(rib,-.14,.75))*(1-.72*chute);
        // 峰顶迎风的岩肋仍会失雪，保留局部深色断面。背风的凹沟与平顶不受影响。
        double crest=fade(y,948,1090)*fade(slope,.97,2.13)*fade(rib-.36*shade,.19,.72);
        scour+=crest*485*(1-.86*chute);
        double line=734+48*warmth-65*wind-15*grain-65*lee-92*chute;
        if(detail) {
            // alpha.73 风蚀沿凸出的岩肋连成面，平顶、阴坡与深沟仍存雪。
            double exposure=fade(rib-.47*shade-.21*hollow,-.11,.48)*(1-.91*chute);
            double summit=fade(y,946,1120);
            scour+=summit*fade(slope,.48,1.52)*exposure*482;
            // 小凹槽内的雪能穿过成片裸岩，复用已有岩面噪声，不增加三维采样。
            scour*=1-.60*summit*fade(.45*grain+.36*hollow+.75*chute,.13,.47);
            // 让背风雪舌延伸到林线上方，向阳坡保留草甸，避免统一拉低整条雪线。
            line-=fade(lee+.63*chute,.06,.76)*68;
        }
        double reserve=y-Math.max(656,line+scour-24*hollow);
        if(reserve<=0)return new SnowDrift(reserve,0,0,false);
        double snowpack=fade(reserve,0,158);
        int depth=2+(int)Math.round(snowpack*(6+6*chute+3*Math.max(0,lee))*(1-.67*wall));
        // 冰保留在深槽雪层之下，远处以连续的积雪面为主。
        int ice=chute+.24*lee>.76 && depth>=8 ? (depth+1)/2 : depth;
        return new SnowDrift(reserve,depth,ice,chute>.88 && y>1000);
    }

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
