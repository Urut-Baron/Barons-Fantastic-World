package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.85 群系、积雪和植被共用一条随山组升降的雪线。参数是方块坐标，不是四格群系坐标。
 * 雪线边缘留薄雪草坡，以上由风蚀决定岩石或积雪。寒冷与有无积雪分开判断。
 */
final class AlpineClimate {
    private AlpineClimate() {}
    // 过渡带在雪线下方 22 格开始。群系再向外留出几格，覆盖原版群系边界的错位采样。
    static final int FRINGE=22;
    static final double MIN_COLD=42, EDGE_RISE=920;
    static double valleyEdge(double a){return fade(a,270,1480);}
    static double line(Site s,int pole,int x,int z) {
        if(s==null || !s.snowBelts())return Double.POSITIVE_INFINITY;
        var r=s.divide();
        double a=s.along(x,z)/r.scale(),b=s.across(x,z)/r.scale();
        if(a<=-2630 || a>=1560 || Math.abs(b)>=2650)return Double.POSITIVE_INFINITY;
        // 暖岸、湖盆和通往平原的低山不整片降温。纬度越高，雪线越靠近谷头台面。
        double latitude=Math.min(1,Math.abs((double)z)/pole);
        double wind=31*s.noise(a/179,b/226,8510)+12*s.noise(a/57,b/65,8511);
        double cold=Math.max(MIN_COLD,106-78*latitude+wind);
        // alpha.101 谷头支峰仍按同一雪线覆雪，沿河下行后才逐步转为岩壁、针叶林和草甸。
        double edge=(s.crests()?fade(a,468,1560):valleyEdge(a))+fade(-a,1940,2630)+fade(Math.abs(b),1970,2650);
        double snow=r.head()+r.rise()*cold+EDGE_RISE*edge;
        // alpha.109 前山保留绿脊，逐级进入碎石和残雪。只沿两河之间的高肩抬雪线，
        // 原冰舌在河心按原雪线消融，主脊和高原湖也保持原冷暖边界。
        if(s.valleyScale().traverse() && a> -640 && a<1160) {
            double mid=r.center(s,a,0);
            double outer=r.center(s,a,b<mid?-1:1);
            double flank=fade(Math.min(Math.abs(b-mid),Math.abs(b-outer)),73,217);
            double reach=fade(a,-640,112)*(1-fade(a,674,1160))*(1-fade(Math.abs(b),1050,1710));
            // alpha.112 仅在后段侧坡让残雪沿浅槽下探；前山草坡和谷底暖区上限仍独立。
            double retreat=s.valleyScale().snowfields()?fade(-a,12,308)*(1-fade(-a,490,640)):0;
            double pocket=retreat==0?0:retreat*(64-21*SnowShoulder.fold(s,a,b));
            snow+=r.rise()*flank*reach*((s.valleyScale().cirques()?218:265)+38*s.noise(a/163,b/211,10920)-pocket);
        }
        // 与客户端的避风谷底共用暖区上限，不能让同一列既盖上永久积雪又被判成雨区。
        return s.crests()?Math.max(snow,r.head()+MIN_COLD*r.rise()+Math.min(275,EDGE_RISE*valleyEdge(a))):snow;
    }

    static double above(Planet p,Site s,int x,int y,int z) {
        if(y<210 || p==null || p.zones()==null || !p.zones().snowy())return Double.NEGATIVE_INFINITY;
        return y-line(s,p.pole(),x,z);
    }

    // 群系只贴着这列实际存在的山坡延伸。谷底上空、深层洞穴不被垂直投影成冰冠峰脊。
    static int biomeFloor(Planet p,int x,int z) {
        if(!p.options().valley().snowBelts() || !p.zones().snowy())return Integer.MAX_VALUE;
        var s=HangingValleys.at(p.valleys(),x,z);
        double line=line(s,p.pole(),x,z);
        if(!Double.isFinite(line))return Integer.MAX_VALUE;
        var c=CliffProfile.at(s,x,z);
        if(c==null || c.blend()<.90 || c.waterBasin() || c.floor()<line-FRINGE-10)return Integer.MAX_VALUE;
        return (int)Math.floor(c.floor())-42;
    }

    // 这里只限制群系噪声的暖端。气候采样值不是 Biome 的降雪阈值，不能代替实际的寒带群系。
    static double temperature(double normal,double excess) {
        double cold=fade(excess,-FRINGE-18,100);
        return normal+cold*(Math.min(normal,-.88)-normal);
    }

    static AlpineSoil surface(Site s,int x,int y,int z,double excess,double slope,
                              double hollow,double shade,double grain,double wind,int face) {
        var r=s.divide();
        double a=s.along(x,z)/r.scale(),b=s.across(x,z)/r.scale();
        double high=(y-r.head())/Math.max(.05,r.rise());
        // alpha.111 同等海拔的陡壁和缓坡分别控制。零度线以下保留原有融雪与草根。
        if(s.valleyScale().expedition() && excess>=0)
            return AlpineGlacier.surface(s,r,a,b,high,excess,slope,hollow,shade,grain,wind,face);
        // alpha.110 在山组坐标里比较陡度，避免小大陆把同一雪肩整片判成岩墙。
        // 冰舌、薄雪和低位融雪仍走原生成路径，山腰以上沿长沟连续堆雪。
        if(s.valleyScale().cirques() && excess>0 && high>104 && a<675) {
            var t=s.relief().massif().traverse;
            if(t.debris(s,a,b))return new AlpineSoil(0,-1,new SnowDrift(0,0,0,false));
            double steep=slope*r.scale()/Math.max(.12,r.rise());
            double chute=b+.34*a+23*s.noise(b/141,a/211,11001);
            double flow=s.noise(chute/91,a/243,11002)+.27*s.noise(chute/38,a/121,11003);
            double windward=AlpineMassif.rib(s,a,b)-.5;
            double scar=.52*fade(steep,.46,1.64)+.33*windward-.23*Math.abs(flow)
                    +.25*s.noise(chute/43,a/96,11004)-.39*hollow-.17*shade+.13*grain+.10*wind;
            double cap=.32+.135*fade(high,237,582)+.21*fade(high,628,806)+.085*fade(excess,0,127)
                    +.18*fade(steep,1.3,2.4)
                    +.075*fade(high,238,365)*(1-fade(high,594,706));
            if(steep>.58 && scar>cap)return new AlpineSoil(0,-1,new SnowDrift(0,0,0,false));
            double shelter=fade(hollow+.43*Math.abs(flow)+.26*shade,.02,.8);
            var pack=SnowDrift.snowfield((int)Math.round(734+excess),steep,hollow,shade,shelter,
                    0,wind,grain,windward,true,true);
            int depth=Math.max(Math.min(24,face+2),Math.max(3,pack.depth()));
            // 冰层留在雪下，只有背阴深沟出现冰窗。
            boolean window=hollow>.26 && shade>.11 && shelter>.79 && high<625 && high>211;
            int ice=window?0:pack.iceStart()<pack.depth()?Math.max(face+1,pack.iceStart()):depth;
            return new AlpineSoil(0,-1,new SnowDrift(Math.max(pack.reserve(),depth),depth,Math.min(depth,ice),pack.blue()));
        }
        double rib=AlpineMassif.rib(s,a,b);
        double groove=AlpineSpur.flute(s,a,b);
        // 山腰朝外的岩肋要连成面。让陡度、坡向和雪沟控制裸岩宽度，避开按 Y 划出的固定腰带。
        double scarp=fade(slope,.66,2.14)+.19*fade(face,1,5);
        double exposure=.44*(rib-.5)+.19*groove-.43*hollow-.26*shade+.16*grain+.11*wind;
        double waist=fade(high,48,168)*(1-fade(high,340,610));
        double crest=fade(high,554,722);
        // 横切主脊和临谷支峰的雪沟方向不同。凹处的积雪沿沟延长，支峰顶部比山腰更易留雪。
        double satellite=fade(a,-510,-120)*(1-fade(a,457,865))*(1-fade(Math.abs(b),746,982));
        double grooves=satellite==0?0:s.relief().massif().spur(b).gullies(s,a,b);
        double upper=fade(high,284,415)*satellite;
        double seams=s.noise((a-.38*b)/24,(b+.28*a)/38,8515);
        double bare=.82*scarp+exposure+.14*waist-.43*crest-.40*upper
                +satellite*.41*grooves+.22*seams+.28*AlpineSpur.ledge(s,a,b);
        // 凸脊失雪后只露原岩。峰顶和坡度缓的雪台保留一层完整的雪冠。
        if(s.faces()) {
            // 斜向节理切断长直的雪岩边界。山腰凹槽聚雪，带棱的凸坡保留向峰顶延伸的碎岩。
            double x1=a+.35*b,z1=b-.35*a;
            double fracture=s.noise((x1+.72*z1)/7,(z1-.72*x1)/13,8618);
            double fleck=s.noise((x1-.37*z1)/3.8,(z1+.37*x1)/6.3,8619);
            double fine=s.noise(x1/11,z1/17,8617);
            double bedding=s.noise((x1+z1)/19,(high+.37*z1-.19*x1)/6.5,8621);
            double seamsFine=s.noise((x1+z1)/3,(x1-z1)/2.7,8622);
            double crag=fade(high,40,163)*(1-fade(high,663,752));
            bare+=crag*(.26*fracture+.31*fleck+.25*fine+.24*grain-.56*hollow
                    +.27*crest+.30*bedding+.22*seamsFine-.14);
        }
        if(s.saddles()) {
            double pass=AlpineSaddles.inRange(a,b)?s.relief().massif().saddles(s).cover(s,a,b):0;
            double chute=fade(.48*hollow-.32*groove+.25*shade+.21*grain+.16*wind,-.02,.69);
            // alpha.87 让旧的背风积雪/压实冰沿当地雪线工作，不能又套一次旧版绝对海拔雪线。
            double shelter=Math.max(pass*(1-fade(slope,.31,.67)),chute);
            var pack=SnowDrift.snowfield((int)Math.round(734+excess),slope,hollow,shade,shelter,
                    0,wind,grain,rib-.5,true,true);
            // 增厚雪缘，仍然在陡峭的迎风岩肋留出风蚀窗口。
            double retention=s.watersheds()?.115+.045*chute:0;
            // alpha.109 高鞍上露岩沿汇雪方向弯曲，旁边为厚雪。两侧陡峰按长雪沟留白，
            // 只调整积雪能否留住，厚度、背风冰层和融雪边缘继续由原函数决定。
            if(s.valleyScale().traverse() && high>195 && a< -246) {
                var saddle=s.relief().massif().traverse;
                if(saddle.debris(s,a,b))
                    return new AlpineSoil(0,-1,new SnowDrift(0,0,0,false));
                double blanket=fade(high,195,472)*fade(-a,246,467)*(1-fade(slope,1.25,2.28));
                double drift=s.noise((b+.27*a)/82,a/261,10921)+.35*s.noise(b/27,a/151,10922);
                retention+=blanket*(.43+.23*drift);
            }
            if(s.crests() && pass<.13 && high<741) {
                // alpha.101 凸肋和有厚度的迎风壁露出成片岩层，背风雪沟和最高峰冠不剥雪。
                double sweep=.73*scarp+.50*rib+.24*groove+.14*wind-.34*hollow-.17*shade;
                double shoulder=fade(high,10,180)*(1-fade(high,580,741));
                // alpha.105 高处只让迎风凸棱露出整片岩面，保留雪沟和鞍部的白色覆层。
                double blade=s.valleyScale().passes()?.16*fade(high,235,545)*fade(slope,.65,1.26):0;
                if(s.valleyScale().traverse() && a< -246)sweep-=retention-.115-.045*chute;
                if(slope>.55 && sweep>1.03-.29*shoulder+.20*shelter-blade)
                    return new AlpineSoil(0,-1,new SnowDrift(0,0,0,false));
            }
            boolean wall=bare>.91+.28*shelter+retention && slope>(s.watersheds()?.74:.68) && high<733;
            if(wall && (shelter<.62 || pack.depth()<6 || slope>2.25))
                return new AlpineSoil(0,-1,new SnowDrift(0,0,0,false));
            int drift=(int)Math.round(5*pass*(1-fade(slope,.31,.75)));
            int depth=Math.max(2,pack.depth()+drift);
            int ice=pack.iceStart()<pack.depth()?Math.min(depth,pack.iceStart()+drift/2):depth;
            // 深雪凹槽在破口处露出冰，鞍背上保留连续白雪。
            if(pass<.1 && high>220) {
                double opening=s.watersheds()?1+.36*s.noise((b+.24*a)/42,a/118,8911):0;
                if(chute>.76-.07*opening && groove<-.45+.095*opening && hollow>.26-.048*opening
                        && shade>.08-.045*opening)ice=0;
            }
            return new AlpineSoil(0,-1,new SnowDrift(pack.reserve(),depth,ice,pack.blue()));
        }
        if(bare>.92 && slope>.68 && high<733)
            return new AlpineSoil(0,-1,new SnowDrift(0,0,0,false));
        int depth=2+(int)Math.round((3+6*fade(excess,0,212)+3*Math.max(0,hollow))*(1-.59*scarp));
        // 冰只在深阴槽里露头。平坦冰湖和出水口交给 Meltwater。
        boolean ice=high>236 && high<604 && hollow>.30 && groove<-.53 && shade>.12;
        return new AlpineSoil(0,-1,new SnowDrift(depth,depth,ice?0:depth,ice && hollow>.63));
    }
}
