package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.PeakHeight.fade;
import com.baronwu.fantasticworld.HangingValleys.Site;

/**
 * alpha.65 支谷轴向 u 从山脊指向老谷，v 为横向。柱缓存保留最高面与谷床，
 * 洞口和岩檐只从最高面下方向内掏，地球仪仍能二分查找最高面。
 */
record CliffProfile(Site site,double u,double v,double front,double side,double weight,
                    double floor,double shore,double lip,double groove,double bridge,Ravine.Gallery gallery,StoneArch.Column arch,MountainApron slope) {
    double blend(){
        if(slope!=null)return slope.influence();
        return arch==null?weight:Math.max(weight,arch.weight());
    }
    static final int LAKE_DEPTH=53;
    int waterline() {return site.divided() ? (int)lip : site.curved()?MountainApron.LAKE:(int)Math.round(site.bed()+78);}
    // 地图在装饰前采样。湖床低于水线才标水，岩檐上方仍按陆地处理。
    static int waterTop(int x,int z,int ground) {
        var planet=AtlasSettings.active.planet();
        if(planet==null||ground<64||ground>1500)return ground;
        var s=HangingValleys.at(planet.valleys(),x,z);
        if(s==null||(!s.lake()&&!s.natural()) || !s.divided() && (ground<80||ground>340))return ground;
        var c=at(s,x,z);
        return c!=null&&c.waterBasin()&&c.floor<=c.waterline()
                ? Math.max(ground,c.waterline()) : ground;
    }
    // 维护提示：当前山谷也使用这份剖面。水面供地图显示，河床供密度计算，两种高度不可互换。
    boolean waterBasin() {
        return shore<1.09 && (site.valley() ? blend()>=.999 : weight>=.85);
    }
    double wall() {return u-front;}

    static CliffProfile at(Site s,int x,int z) {
        double u=s.along(x,z), v=s.across(x,z);
        if(s.valley())return MountainValley.profile(s,u,v);
        if(s.curved())return MountainApron.profile(s,u,v);
        double t=fade(u,0,s.length());
        // 支谷往外舒展，在接入旧谷前收回扰动，避免两条谷线错位。
        double curve=fade(u,100,820)*(1-fade(t,.54,1));
        double axis=curve*(143*s.noise(u/632,4,52)+55*s.noise(u/174,3,53));
        double bend=v-axis;
        double width=425+196*t+63*s.noise(u/278,2,17);
        double fine=s.noise(u/48,v/36,29);
        double side=Math.abs(bend)+fade(Math.abs(bend),80,260)*(29*fine+53*s.noise(u/174,v/137,27));
        // 源头是凹弧形岩壁，两翼有突出岩嘴。支谷两端和两侧都必须平滑收束。
        double front=front(s,v);
        double wall=u-front;
        double weight=(1-fade(side,width*.54,width+130))*fade(wall,-365,-127)
                *(1-fade(u,s.length()-180,s.length()+300));
        var arch=s.arched()?StoneArch.column(s,u,v):null;
        if(weight<=0 && arch==null)return null;
        double g=s.noise(u/118,v/127,31);
        double groove=s.noise(u/26,v/19,33);
        double lip=lip(s,v);
        double rim=s.bed()+78;
        double floor=rim+39-117*t+9*g+4*fine+1.6*groove;
        // 横切面的基岩坡脚在两翼加宽，谷线中间留出可行走的碎石岸。
        floor+=fade(side,95,width)*94;
        double shore=2,bridge=0;
        Ravine.Gallery gallery=null;
        if(s.escarpment()) {
            double outlet=fade(u,s.lake()?535:350,s.length());
            floor+=(81+6*g+3*groove+fade(side,50,width)*30-floor)*outlet;
        }
        if(s.lake()) {
            // 封闭湖盆有连续抬高的岸圈。湖面标高不跟随局部噪声，深处保留水下山脊。
            shore=Math.hypot((u-202)/243,v/169)+.095*g+.038*fine+.014*groove;
            // 水帘下的冲刷潭比普通岸线更靠山内，和主湖在同一水位汇合。
            double plunge=Math.hypot((u-23)/102,(v-6)/65)+.06*fine;
            shore=Math.min(shore,plunge);
            double bowl=rim-LAKE_DEPTH+(LAKE_DEPTH+28)*fade(shore,.19,1.18);
            floor+=(bowl-floor)*(1-fade(shore,1.12,1.48));
        } else if(!s.arched() && s.escarpment()) {
            double progress=Math.clamp(u/s.length(),0,1);
            double lateral=bend-channel(s,u);
            double r=(21+201*progress*(.35+.65*progress))*(1+.07*s.noise(u/97,1,663));
            double d=Math.abs(lateral)+fade(Math.abs(lateral),6,31)*(5*groove+2*fine);
            double edge=d-r;
            double strength=fade(u,-42,59)*(1-fade(u,s.length()*.88,s.length()+145));
            double cut=strength*(1-fade(edge,-.24*r,17+.19*r));
            double ratio=Math.min(1.5,d/r);
            double low=78+(s.bed()-144)*(1-fade(progress,.1,.9))+10*g+6*groove+4*fine
                    +(31*ratio+24*ratio*ratio)*(1-.6*progress);
            floor-=cut*Math.max(0,floor-low);
            gallery=Ravine.Gallery.at(s.seed(),u,lateral,r,progress,strength);
        } else if(!s.arched()) {
            // 主谷下再切一道窄缝，一边是碎石台，一边是落差上百格的苔藓壁。
            double cleft=Math.abs(bend-channel(s,u));
            double broken=cleft+fade(cleft,8,25)*(6*groove+2.3*s.noise(u/8,v/6,612));
            double slot=(1-fade(broken,10+6*g,69+19*fine))*fade(u,-46,49)*(1-fade(u,391,971));
            // 留一道未被水切穿的坚硬岩脉。跨过沟槽，两端都埋回原地面。
            double span=bridgeAxis(s,v);
            double edge=Math.abs(u-span)-7*groove-3*s.noise(u/12,v/9,613);
            double bank=floor;
            floor-=slot*(178+18*g+11*fine);
            double ledges=fade(u,-40,65)*(1-fade(u,576,970));
            if(slot>0) {
                double drift=9*s.noise(u/85,1,614);
                double terrace=CanyonRock.ledge(floor,rim-15+drift,27);
                terrace=CanyonRock.ledge(terrace,rim-89-drift,29);
                floor+=ledges*(terrace-floor);
                if(edge<35)bridge=bank+6*(1-fade(cleft,0,62))-11*fade(edge,18,35);
            }
        }
        // 崖底的护坡在中央让出内凹洞厅，坡两侧保留通向洞口的台地。
        floor+=fade(-wall,20,150)*(82+33*g)*(1-.78*(1-fade(side,65,154)));
        return new CliffProfile(s,u,v,front,side,weight,Math.max(s.escarpment()?69:85,floor),shore,lip,groove,bridge,gallery,arch,null);
    }

    // 支谷源头的裂缝中心。在融水落点附近谷轴的横向摆幅很小。
    static double channel(Site s,double u) {
        return 39*s.noise(u/189,3,54)+12*s.noise(u/61,1,55);
    }

    static double lip(Site s,double v) {
        return 805+100*s.noise(0,v/234,12)+31*s.noise(1,v/86,13)+9*s.noise(2,v/23,14);
    }

    static double bridgeAxis(Site site,double v) {
        return 267+83*Planet.point(9,11,site.seed())+17*site.noise(v/87,7,98)+.19*v;
    }

    static double front(Site s,double v) {
        return 138*fade(Math.abs(v),50,436)+44*s.noise(0,v/123,81)
                +15*s.noise(1,v/44,82)+4*s.noise(2,v/13,83);
    }

    double top(double old) {
        if(site.valley())return old+slope.influence()*(slope.surface()-old);
        if(slope!=null)return slope.top(this,old);
        // 向外最后十余格是悬崖。山背与两翼保留原山峰，岩唇下方才容许额外的空气段。
        double cap=lip+10*groove+(old-lip)*fade(-wall(),0,268);
        // 在崖尖直接切到谷床，防止把薄薄的顶板沿崖口向下拉成悬浮碎片。
        double rim=cap-19*fade(wall(),-21,0);
        // 没有洞厅的两翼不能直接从岩顶跳到谷底，否则会留下一面笔直的石幕。
        double shoulder=1-fade(weight,.38,.93);
        double cut=shoulder==0 ? (wall()>=0 ? 1:0) :
                fade(wall()+shoulder*14*groove,-58*shoulder,46*shoulder);
        double target=rim+cut*(Math.max(floor,bridge)-rim);
        double rock=old+weight*(target-old);
        return arch==null?rock:arch.top(rock);
    }

    // 崖壁和贴壁岩台共用同一收口范围。进入实心坡面后不再向外悬挑。
    double overhang() {
        return site.natural() ? 1-fade(v,79,134) : 1;
    }

    double density(int x,int y,int z,double top,double solid) {
        if(site.valley())return solid;
        if(arch!=null && arch.ceiling()>arch.ground())return arch.carve(y,solid);
        if(gallery!=null)solid=gallery.density(x,y,z,top,solid);
        if(bridge>0 && y>floor && y<top) {
            double arch=top-floor;
            // 两侧拱脚逐渐增厚，中间留出不小于十二格的承重层。
            double thickness=18+5*groove+74*(1-fade(arch,24,177))
                    +4*FaceNoise.field(site.seed()^0xa27L,x,y,z,8,16);
            double gap=Math.min(y-floor,top-thickness-y);
            return Math.min(solid,MountainSurface.LIMIT*Math.clamp(-gap/5,-1,1));
        }
        if(wall() < -172 || wall()>=0 || y<=floor || y>=top-15 || weight<.24)return solid;
        // 上窄下宽的石柱、悬挑和层间凹槽。距地表至少留 15 格顶板，禁止凿穿谷床。
        double power=fade(weight,.24,.95)*fade(top-y,15,90);
        // alpha.75 岩檐在坡侧收口，先于坡脚越过崖线，避免在实心缓坡下切出竖直截面。
        power*=overhang();
        if(power<=0)return solid;
        double recess=38+29*fade(y-floor,46,165)+28*(1-fade(side,118,268));
        double hall=55*(1-fade(side,58,139))*(1-fade(y-floor,24,114));
        double inward=power*(recess+hall);
        if(wall()+inward< -61)return solid;
        double a=FaceNoise.field(site.seed()^0x6103L,x,y,z,47,96);
        double b=FaceNoise.field(site.seed()^0x5109L,x,y,z,18,24);
        double c=FaceNoise.field(site.seed()^0x3165L,x,y,z,6,11);
        double fault=FaceNoise.field(site.seed()^0x68a1L,x+.39*y,y,z-.27*y,11,37);
        double debris=FaceNoise.field(site.seed()^0xb511L,x,y,z,3.1,4.8);
        double cavity=wall()+inward+power*(26*a+12*b+5*c+5*groove
                +9*fade(Math.abs(fault),.42,.8)+2.4*debris);
        return Math.min(solid,MountainSurface.LIMIT*Math.clamp(Math.max(floor-y,-cavity)/5,-1,1));
    }
}
