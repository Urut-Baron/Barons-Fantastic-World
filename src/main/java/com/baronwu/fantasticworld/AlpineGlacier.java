package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.111 积累区、冰舌和风积雪共用顺山的流线。CascadeValley 用它塑出凸起，
 * AlpineClimate 再按实际世界坡度定雪深和压实冰顶。两次查询都不读取邻区块。
 */
final class AlpineGlacier {
    private AlpineGlacier() {}
    private static final AlpineSoil BARE=new AlpineSoil(0,-1,new SnowDrift(0,0,0,false));

    // 主冰川从高鞍向原有冰槽收束。两股支冰从内峰侧下泄，在接入主槽前形成悬冰坎。
    // 有意让两侧末端错开。少量横向起伏沿下游拉长，不能把冰舌切成碎块。
    record Flow(double ice,double lip,double lee) {}
    private static Flow flow(Site s,AlpineDivide r,double a,double b) {
        var t=s.relief().massif().traverse;
        double bend=s.noise(b/114,a/267,11110);
        double longAxis=b+.22*a+34*bend;
        double lee=1-fade(Math.abs(s.noise(longAxis/86,a/226,11111)+.24*s.noise(longAxis/32,a/99,11112)),.04,.49);
        if(a< -1490 || a> -278 || Math.abs(b-t.middle())>710)return new Flow(0,0,lee);
        double approach=fade(a,-1080,-687);
        double center=(1-approach)*t.axis(a)+approach*r.center(s,a,0);
        double width=t.width(a)*(1.26-.41*approach)+13*bend;
        double across=Math.abs(b-center);
        double ice=(1-fade(across/width,.24,1.26))*fade(a,-1490,-1220)*(1-fade(a,-571,-278));
        double lip=0;
        if(a> -1190 && a< -546) {
            var q=s.relief().massif().peak((b-center)*t.side()>0?1:0);
            double side=Math.signum(q.b()-center);
            double end=-669+43*side+26*bend;
            double u=fade(a,-1104,end+65);
            double axis=center+(q.b()-center)*(.81-.66*u)+18*bend;
            double v=Math.abs(b-axis)/(66+21*(1-u));
            // 收口处冰层突然变薄，露出蓝冰断面。陡岩表面不会因这条规则积雪。
            double lobe=(1-fade(v,.19,1.21))*fade(a,-1190,-989);
            lip=lobe*fade(a,end-70,end-7)*(1-fade(a,end,end+11));
            ice=Math.max(ice,lobe*(1-fade(a,end-8,end+14)));
        }
        return new Flow(ice,lip,lee);
    }

    // 雪堆增加实高。仅抬升山内高处，避开两座峰顶、裸岩肋、河床和两条可走的脊顶。
    static double deposit(Site s,AlpineDivide r,double a,double b,double d,double y) {
        if(a>=-161 || a<=-1860 || Math.abs(b)>=2010 || r.rise()<=0)return 0;
        double high=(y-r.head())/r.rise();
        double limit=fade(high,204,382)*(1-fade(high,702,807))*(1-fade(Math.abs(b),1650,2010))
                *fade(a,-1860,-1490)*(1-fade(a,-478,-161));
        if(limit==0)return 0;
        var t=s.relief().massif().traverse;
        if(a> -1190) {
            double near=Math.abs(b-t.ridge(s,r,a));
            if((b-t.middle())*t.side()>0)near=Math.min(near,Math.abs(b-AlpineShoulder.ridge(s,r,a)));
            limit*=1-fade(a,-1190,-1005)*(1-fade(near*r.scale(),14,58));
        }
        // 侧沟岸外才允许抬升，水槽上方的汇雪区可以跨过河心。
        limit*=1-fade(a,-864,-742)*(1-fade(d,68,133));
        if(limit<=0)return 0;
        Flow f=flow(s,r,a,b);
        double roll=1+.23*s.noise(a/83,b/56,11113);
        double drift=8*f.lee*f.lee*roll;
        return limit*AlpineShoulder.release(s,a,b)*r.rise()*(drift+14*f.ice+12*f.lip);
    }

    static AlpineSoil surface(Site s,AlpineDivide r,double a,double b,double high,double excess,double slope,
                              double hollow,double shade,double grain,double wind,int face) {
        if(s.relief().massif().traverse.debris(s,a,b))return BARE;
        Flow f=flow(s,r,a,b);
        // 两格、六格两圈的真实坡度。岩壁有硬上限，背风槽能多留雪，迎风凸棱较早露岩。
        double shelter=fade(.49*f.lee+.65*hollow+.28*shade-.13*wind-.15*grain,-.14,.74);
        double cold=fade(excess,1,152);
        double hold=.78+.33*cold+.36*shelter+.24*fade(high,315,662)+.10*f.ice;
        // 收缩的山组只给积雪缓冲一小段额外坡度，仍然按实际陡度切断积雪。
        hold+=.22*fade(r.rise()/r.scale(),1,1.82)*cold;
        double window=f.lip+.27*f.ice;
        boolean front=window>.62 && slope>.66;
        if(!front && (slope>Math.min(1.72,hold) || face>=4))return BARE;
        // 薄雪接回原融雪带，缓坡三至八格，背风凹地在其上堆成雪包。厚冰里仍有积雪顶。
        double flat=1-fade(slope,.29,1.17);
        double bank=flat*(4+10*shelter)+3*Math.max(0,hollow);
        // alpha.112 低位开阔槽在同一坡度上多存松雪，迎风凸肩只留薄雪供林木扎根。
        if(s.valleyScale().snowfields()) {
            double belt=SnowShoulder.belt(a,b,high);
            if(belt>0)bank+=belt*(1-fade(slope,.55,1.16))*(4-5*SnowShoulder.fold(s,a,b));
        }
        double layers=(2+4*cold+bank)*(1-.62*fade(slope,.78,1.54));
        double ice=f.ice*(18+12*shelter)+9*f.lip;
        int depth=(int)Math.clamp(Math.round((layers+ice)*(.30+.70*fade(excess,0,63))),1,50);
        int snow=depth;
        if(front)snow=0;
        else if(f.ice>.24)snow=Math.min(depth,(int)Math.round(3+flat*(4+6*shelter)));
        else if(depth>11 && shelter>.59)snow=depth-3;
        return new AlpineSoil(0,-1,new SnowDrift(depth,depth,snow,front || f.ice>.71));
    }
}
