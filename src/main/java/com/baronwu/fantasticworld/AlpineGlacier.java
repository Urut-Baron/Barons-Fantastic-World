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
    static Flow flow(Site s,AlpineDivide r,double a,double b) {
        var t=s.relief().massif().traverse;
        double bend=s.noise(b/114,a/267,11110);
        double longAxis=b+.22*a+34*bend;
        double lee=1-fade(Math.abs(s.noise(longAxis/86,a/226,11111)+.24*s.noise(longAxis/32,a/99,11112)),.04,.49);
        if(a< -1490 || a> -278 || Math.abs(b-t.middle())>710)return new Flow(0,0,lee);
        if(s.valleyScale().snowfields())return tributaries(s,r,t,a,b,bend,lee);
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

    // alpha.112 两侧冰流在不同高度并进同一条弯曲中线。支流收窄前已经与干流重叠，
    // 冰坎仅在汇流的外侧露头，不用高频噪声把整条冰河打断。
    private static Flow tributaries(Site s,AlpineDivide r,AlpineTraverse t,double a,double b,double bend,double lee) {
        double turn=fade(a,-1088,-747);
        double center=t.axis(a)+turn*(r.center(s,a,0)-t.axis(a));
        double width=t.width(a)*(1.22-.55*turn)+10*bend;
        double v=b-center;
        if(s.valleyScale().drifts()) {
            double lobe=s.noise(a/82,v/47,11431);
            width*=1.06+.09*lobe+.06*Math.tanh(v/77);
        }
        double trunk=(1-fade(Math.abs(v)/width,.36,1.24))*fade(a,-1490,-1200)*(1-fade(a,-555,-278));
        if(a< -1240 || a> -584)return new Flow(trunk,0,lee);
        double side=v*t.side()>0?t.side():-t.side();
        double end=-734+57*side;
        double merge=fade(a,-1128,end);
        double offset=(.83*t.halfGap()+43*bend+21*s.noise(a/115,side,11214))*(1-merge);
        double apron=0;
        if(s.valleyScale().drifts()) {
            apron=merge*(1-merge)*(64+34*s.noise(a/83,b/75,11432));
            offset+=apron*.57;
        }
        double lateral=Math.abs(side*v-offset)/(84-30*merge+apron);
        double branch=fade(a,-1240,-1050)*(1-fade(lateral,.27,1.23))*(1-fade(a,end-37,end+63));
        double rim=branch*fade(a,end-223,end-119)*(1-fade(a,end-88,end-36));
        double breakage=fade(Math.abs(v)/width,.59,1.13);
        return new Flow(Math.max(trunk,branch),rim*breakage,lee);
    }

    // 河床与水位不变。冰舌中段伸得更远，边缘提前露水，融化端只留零散薄冰。
    static double tongue(Site s,double a,double b,double bank,double frost) {
        double reach=fade(-a,145,298)*(1-fade(-a,420,565));
        double edge=fade(bank,.24,.89);
        if(s.valleyScale().drifts()) {
            // 舌端中央的冰脊伸进水面，侧缘由弯曲浅湾咬入，保持谷底原水位。
            double bay=s.noise((b+.24*a)/22,a/51,11433);
            return frost+reach*(.21-.42*edge+.16*bay+.075*s.noise(a/58,b/33,11211));
        }
        return frost+reach*(.16-.32*edge+.086*s.noise(a/58,b/33,11211));
    }

    // alpha.114 旧雪堆避开整个峰冠，缩小的山组反而在这里最陡。让背风肩分担落差，
    // 只填峰头下方的空缺，按径向距离封顶，避免抬升原峰点或堆出平顶。
    private static double cornice(Site s,AlpineDivide r,double a,double b,double d,double high) {
        if(high<=415 || a< -1450 || a> -330 || d<=91)return 0;
        var group=s.relief().massif();
        double compact=fade(r.rise()/r.scale(),1,1.63);
        double cap=0;
        for(int i=0;i<8;i++) {
            var q=group.peak(i);
            double u=a-q.a(),v=b-q.b();
            if(Math.abs(u)>=251 || Math.abs(v)>=251)continue;
            double length=Math.hypot(u,v);
            if(length>=251 || length<=5)continue;
            // 降雪集中在长轴两边的斜面。向外淡出时形成伸向冰斗的雪檐和岩鼻。
            double rib=v-(q.lean()+.34*Math.signum(q.b()))*u;
            double flank=1-fade(Math.abs(rib+13*s.noise(a/37,b/62,11435)),9,38+.47*length);
            double room=Math.max(0,q.height()+16-high-.39*length);
            double fill=Math.min(room,length*(.21+.33*compact+.18*flank));
            cap=Math.max(cap,fill*fade(length,5,25)*(1-fade(length,69+46*flank,251)));
        }
        if(cap==0)return 0;
        double margin=Math.min(Math.abs(b-group.traverse.ridge(s,r,a)),Math.abs(b-AlpineShoulder.ridge(s,r,a)));
        return cap*fade(high,415,602)*fade(d,91,172)*fade(margin*r.scale(),25,95)
                *fade(-a,330,501)*(1-fade(-a,1250,1450))*r.rise();
    }

    // 雪堆增加实高。仅抬升山内高处，避开两座峰顶、裸岩肋、河床和两条可走的脊顶。
    static double deposit(Site s,AlpineDivide r,double a,double b,double d,double y) {
        if(a>=-161 || a<=-1860 || Math.abs(b)>=2010 || r.rise()<=0)return 0;
        double high=(y-r.head())/r.rise();
        double limit=fade(high,204,382)*(1-fade(high,702,807))*(1-fade(Math.abs(b),1650,2010))
                *fade(a,-1860,-1490)*(1-fade(a,-478,-161));
        double crown=s.valleyScale().drifts()?cornice(s,r,a,b,d,high):0;
        if(limit==0)return crown;
        var t=s.relief().massif().traverse;
        if(a> -1190) {
            double near=Math.abs(b-t.ridge(s,r,a));
            if((b-t.middle())*t.side()>0)near=Math.min(near,Math.abs(b-AlpineShoulder.ridge(s,r,a)));
            limit*=1-fade(a,-1190,-1005)*(1-fade(near*r.scale(),14,58));
        }
        // 侧沟岸外才允许抬升，水槽上方的汇雪区可以跨过河心。
        limit*=1-fade(a,-864,-742)*(1-fade(d,68,133));
        if(limit<=0)return crown;
        Flow f=flow(s,r,a,b);
        double roll=1+.23*s.noise(a/83,b/56,11113);
        double drift=8*f.lee*f.lee*roll;
        if(s.valleyScale().drifts()) {
            double cap=fade(high,377,661);
            double bank=SnowShoulder.drift(s,a,b,SnowShoulder.fold(s,a,b));
            drift+=bank*(5+9*cap)+f.ice*(4+4*f.lee);
        }
        double release=AlpineShoulder.release(s,a,b);
        double cover=crown+limit*release*r.rise()*(drift+14*f.ice+12*f.lip);
        if(s.valleyScale().drifts()) {
            double apron=AlpineErosion.apron(s,a,b,d,high+cover/r.rise());
            cover+=Math.min(1,limit*1.35)*release*apron*r.rise();
        }
        return cover;
    }

    static AlpineSoil surface(Site s,AlpineDivide r,double a,double b,double high,double excess,double slope,
                              double hollow,double shade,double grain,double wind,int face) {
        if(s.relief().massif().traverse.debris(s,a,b))return BARE;
        Flow f=flow(s,r,a,b);
        // 两格、六格两圈的真实坡度。岩壁有硬上限，背风槽能多留雪，迎风凸棱较早露岩。
        double shelter=fade(.49*f.lee+.65*hollow+.28*shade-.13*wind-.15*grain,-.14,.74);
        double cold=fade(excess,1,152);
        double hold=.78+.33*cold+.36*shelter+.24*fade(high,315,662)+.10*f.ice;
        // alpha.112 宽峰肩在原有冰斗下方更陡。斜槽多留雪，凸肋仍露岩，硬上限不变。
        if(s.valleyScale().snowfields() && high>240 && a<0) {
            double chute=s.noise((b+.32*a+23*f.lee)/67,a/192,11213);
            hold+=fade(high,240,431)*(.23+.19*chute);
        }
        // 收缩的山组只给积雪缓冲一小段额外坡度，仍然按实际陡度切断积雪。
        hold+=.22*fade(r.rise()/r.scale(),1,1.82)*cold;
        double window=f.lip+.27*f.ice;
        boolean front=window>.62 && slope>.66;
        // 汇流处的压实冰沿流向成束外露，鞍面上方仍让积雪与冰碛占主导。
        if(s.valleyScale().snowfields() && f.ice>.62 && a> -994) {
            double slit=s.noise(a/121,(b+.21*a)/23,11212);
            front|=slope>.38 && f.ice+.24*slit+.19*fade(a,-994,-804)>1.05;
        }
        // 缩小的高峰沿凹槽留住压实雪，迎风岩肋仍露头。四格以上的断壁不挂雪。
        double ceiling=1.72;
        if(s.valleyScale().drifts() && high>282 && a<0) {
            double rib=s.noise((b+.27*a+17*f.lee)/36,a/155,11437);
            double crag=s.noise((a-.46*b)/39,b/126,11438);
            double chute=fade(.48*rib+.34*crag+.48*shelter+.38*hollow,-.23,.67);
            double shoulder=fade(high,282,660)*chute;
            ceiling+=.46*shoulder;
            hold+=.62*shoulder;
        }
        if(!front && (slope>Math.min(ceiling,hold) || face>=4))return BARE;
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
        double cover=.30+.70*fade(excess,0,63);
        if(s.valleyScale().drifts()) {
            double drift=SnowShoulder.drift(s,a,b,SnowShoulder.fold(s,a,b));
            // 保持零度边界的薄雪。冷侧约二十格内，凹槽先填满，凸肋较晚压实。
            double onset=fade(excess,0,31-15*drift);
            cover+=onset*(1-cover)*(.72+.28*drift);
            // 高处岩槛能压实更多层，临近裸岩阈值时保留原有的薄边。
            layers+=fade(high,435,683)*(1-fade(slope,1.15,1.69))*(6+6*shelter);
            layers+=(1-fade(slope,.38,1.26))*drift*(7+6*flat+5*cold);
        }
        int depth=(int)Math.clamp(Math.round((layers+ice)*cover),1,50);
        int snow=depth;
        if(front)snow=0;
        else if(f.ice>.24)snow=Math.min(depth,(int)Math.round(3+flat*(4+6*shelter)));
        else if(depth>11 && shelter>.59 && (!s.valleyScale().drifts() || high>=371))snow=depth-3;
        return new AlpineSoil(0,-1,new SnowDrift(depth,depth,snow,front || f.ice>.71));
    }
}
