package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.112 低雪坡。顺谷 a、横谷 b 均在山组缩放前取值。
 * CascadeValley、AlpineGlacier 和 AlpineGardens 共用凸肩与雪槽，不按高度画横带。
 */
final class SnowShoulder {
    private SnowShoulder() {}

    // 坡肩向两侧扇开。长波弯折贯穿低坡，较短的第二道斜脊在交汇处把林缘分叉。
    static double fold(Site s,double a,double b) {
        double side=Math.tanh((b-s.relief().massif().traverse.middle())/265);
        double bend=43*s.noise(a/239,b/181,11201)+12*s.noise(a/93,b/87,11202);
        double v=b-side*.43*a+bend;
        double main=s.noise(v/68,a/292,11203);
        double fork=s.noise((v+side*.31*a)/38,a/177,11204);
        return Math.tanh(1.55*main+.64*fork);
    }

    // 在低位雪肩逐渐减小露岩台阶的振幅。高壁、谷底和山组外缘接回原高度。
    static double belt(double a,double b,double high) {
        if(high<=64 || high>=461 || a<=-1380 || a>=561 || Math.abs(b)>=2080)return 0;
        return fade(high,64,164)*(1-fade(high,317,461))*fade(a,-1380,-915)
                *(1-fade(a,226,561))*(1-fade(Math.abs(b),1730,2080));
    }

    // 雪向槽底一侧偏移，迎风肩偶有小雪包。覆雪厚度与真实高度使用同一套起伏。
    static double drift(Site s,double a,double b,double fold) {
        double bank=s.noise((b-.29*a+17*fold)/49,a/102,11421);
        double curl=s.noise((a+.63*b)/44,b/38,11422);
        return fade(-.67*fold+.67*bank+.34*curl,-.74,.69);
    }

    static double relief(Site s,AlpineDivide r,double a,double b,double d,double y) {
        if(d<=72 || r.rise()<=0)return y;
        double high=(y-r.head())/r.rise();
        double weight=belt(a,b,high)*fade(d,72,148);
        if(weight<=0)return y;
        var t=s.relief().massif().traverse;
        double edge=Math.min(Math.abs(b-t.ridge(s,r,a)),Math.abs(b-AlpineShoulder.ridge(s,r,a)));
        // 至少留下 18 个实际方块给窄脊绕行。缩小山组的起伏也要等比减小。
        double amplitude=16*Math.min(r.rise(),r.scale())*fade(edge*r.scale(),18,73);
        double fold=fold(s,a,b);
        if(!s.valleyScale().drifts())return y+weight*amplitude*fold;
        // 原有低坡带在靠近雪线时过窄，雪堆在首段提前展宽，沿原有岩肩起伏。
        double fill=fade(high,64,110)*(1-fade(high,170,350))*fade(-a,32,171);
        double bank=drift(s,a,b,fold);
        return y+amplitude*(weight*fold+weight*(.65+1.2*fill)*bank*bank);
    }

    // 成片林地留在肩上。宽槽只允许独立的避风小树丛，向林线和陡坡双重退让。
    static double chance(Site s,double a,double b,double excess,double slope) {
        if(excess< -AlpineClimate.FRINGE || excess>=262 || slope>=.94 || a>680)return 0;
        double edge=s.noise(a/27,b/24,11205)+.37*s.noise(a/12,b/11,11206);
        double ridge=fade(fold(s,a,b)+.34*edge,-.04,.63);
        double stand=fade(s.noise(a/116,b/84,11207)+.25*edge,-.64,.31);
        double copse=fade(edge,.58,1.03);
        if(s.valleyScale().drifts()) {
            double trail=s.noise((a+.73*b)/36,b/84,11423);
            double island=fade(.60*edge+.84*trail,.14,.79);
            double spray=fade(edge+.33*trail,-.29,.74);
            return (.00052+.026*island+ridge*(.016+.052*stand+.016*spray))
                    *(1-fade(excess,108,262))*(1-fade(slope,.51,.94));
        }
        // 最密处每约 14 列一次原版树尝试，最终棵数还受原版树冠净空限制。
        return (.00024+.023*copse+ridge*(.024+.046*stand))
                *(1-fade(excess,108,262))*(1-fade(slope,.51,.94));
    }
}
