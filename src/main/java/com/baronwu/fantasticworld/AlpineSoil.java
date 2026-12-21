package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.PeakHeight.fade;

/** 下部连续草甸在较高处收束为数条土带，延伸到积雪下面。 */
record AlpineSoil(int depth, double temperature, SnowDrift snow) {
    // alpha.75 坡脚有连续风化土。沿沟加厚，陡坎减薄，雪线附近才大面积露出基岩。
    AlpineSoil weathered(int y,double slope,double hollow,double grain,int face) {
        // 维护提示：补土要保留高处裸岩和积雪。若下坡无法长树，先检查土层厚度，再调整植被落点。
        if(y>=880 || face>=5 || snow.depth()>0)return this;
        double edge=796+39*grain+24*hollow;
        double cover=(1-fade(y,edge-92,edge))*(1-fade(slope-.23*grain,1.08,2.46));
        int soil=(int)Math.round(cover*(3.6+1.4*hollow+.8*grain));
        return soil>depth ? new AlpineSoil(soil,temperature,snow) : this;
    }

    static AlpineSoil sample(int y,double slope,double hollow,double shade,double chute,double trail,
                             double warmth,double wind,double grain,double rib) {
        return sample(y,slope,hollow,shade,chute,trail,warmth,wind,grain,rib,false,false,false);
    }

    static AlpineSoil sample(int y,double slope,double hollow,double shade,double chute,double trail,
                             double warmth,double wind,double grain,double rib,boolean snowy,boolean detail,boolean bands) {
        double temp=warmth-.0029*(y-595)-.16*shade;
        double shoulder=Math.sqrt(trail)*(1-fade(slope,1.24,2.13));
        double stable=1-fade(slope,.34,1.65);
        double line=695+65*stable+32*warmth+28*wind-21*shade+12*grain
                +shoulder*(226+27*stable)+16*hollow-(148-93*shoulder)*fade(slope,.93,1.95);
        double soil=fade(line-y,-8,81)*(1-fade(slope,1.14,1.96));
        int depth=soil<.025 ? 0 : 1+(int)Math.round(soil*(2+3*stable+2*shoulder));
        // 让草带沿背风沟逐步埋入雪中。冰沟仍可下切到较低处，台面不积雪。
        double gully=Math.max(chute,shoulder*.48*fade(y,836,962));
        double edge=684+fade(shoulder,.22,.88)*(196+48*warmth-34*shade+15*wind-41*chute);
        if(snowy) {
            var snow=SnowDrift.snowfield(y,slope,hollow,shade,chute,warmth,wind,grain,rib,detail,bands);
            // 高处无雪的风蚀脊露出原岩，草甸不能沿旧山道一直爬到峰顶。
            return new AlpineSoil(y>768+35*wind+26*shoulder?0:depth,temp,snow);
        }
        var snow=SnowDrift.sample(y,slope,hollow,shade,gully,warmth,wind,grain,rib,edge);
        return new AlpineSoil(depth,temp,snow);
    }
}
