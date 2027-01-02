package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.82 分水岭前的汇水盆地。a 顺流，b 横穿山谷，均以完整山组为单位。
 * AlpineDivide 和 Meltwater 共用此剖面，地表、岸线和水柱按同一局部坐标生成。
 */
final class CascadeValley {
    private CascadeValley() {}
    static final int FINAL=2550;
    static int upper(int arm){return 790+235*arm;}
    // 总落差由缓降、各自的上瀑和汇流后的大瀑共同承担。最后一段仍有坡降。
    // 维护提示：两级瀑布按源头到出口的总高差分配，余量交给缓坡。调整占比时要给上下游都留出下降空间。
    private static final double FIRST=.19, LAST=.30;

    static double trail(AlpineDivide r,Site s,double a,int arm) {
        double bend=18*s.noise(a/165,arm,8200)+6*s.noise(a/70,arm,8201);
        double fan=fade(a,2080,2370)*(1-fade(a,2680,3000));
        double margin=148+bend+92*fan+36*fade(a,970,1920)*Math.abs(arm);
        return r.center(s,a,arm)+(arm<0?-margin:margin);
    }

    // 新谷将大部分落差分给连续纵坡，保留支流的独立上瀑和汇流后的下瀑。
    static double first(Site s){return s.watersheds()?.066:FIRST;}
    // alpha.105 把纵坡的一部分留给主瀑。狭谷保留约百格总落差，宽谷可容纳
    // 约一百五十格的巨瀑。只重新分配落差，台面、出口高度和上瀑比例保持不变。
    static double last(Site s) {return last(s,s.divide());}
    private static double last(Site s,AlpineDivide r) {
        if(!s.valleyScale().passes())return s.watersheds()?.098:LAST;
        return .218+.084*fade(r.scale(),.38,.90);
    }
    static double base(AlpineDivide r,Site s,double a) {
        double progress=MountainValley.descent(a/AlpineDivide.PLAIN);
        double grade=(r.head()-91)*(1-first(s)-last(s,r));
        double y=r.head()-grade*progress;
        if(!s.crests())return y;
        // alpha.101 中游降约 52 格，出口抬 48 格，缩小两处落差。河床、岸边、步道
        // 和水面都走同一纵坡。弯曲量限制在剩余坡降的 30%，低倍率下也不会出现逆流。
        double raise=Math.min(48,.27*grade);
        double sag=Math.min(76,.30*(grade-raise));
        return y+raise*progress-sag*fade(progress,0,.5)*(1-fade(progress,.5,1));
    }

    // 同一横断面共用水位。水道靠近时已越过全部上瀑，切换到另一支流也不会跳高。
    private static double line(AlpineDivide r,Site s,double a,boolean below,double run) {
        double drop=(run>=0?first(s):0)+(below?last(s):0);
        return base(r,s,a)-9+228*r.rise()*fade(-a,0,750)-(r.head()-91)*drop;
    }

    // 支流瀑唇沿同一条弧线切岩、落水。离开河心后两翼逐渐摊入缓坡。
    private static double run(AlpineDivide r,Site s,double a,double b,int arm) {
        double offset=a-upper(arm);
        if(!s.watersheds() || Math.abs(offset)>250)return offset;
        double side=b-r.center(s,upper(arm),arm);
        return offset-fade(Math.abs(side),2,34)*(8*Math.sin(side/19+r.phase())+4*s.noise(side/11,arm,8907));
    }

    static double lip(AlpineDivide r,Site s,double b) {
        double d=b-r.center(s,FINAL,0);
        double edge=FINAL+14*Math.sin(d/47+r.phase())+6*s.noise(d/29,1,8202);
        // alpha.103 瀑唇切穿长短不同的节理。跌水前后都用固定的横坐标，防止斜瀑回折。
        if(r.runoff()==null || Math.abs(d)>220)return edge;
        double joint=5.8*Math.sin(d/13+r.phase())+3.7*s.noise(d/8,1,10316)+1.5*s.noise(d/4,1,10317);
        // 急流中心向上游冲退约 32 格，两边的岩肩向潭面包拢。两级共用同一条凹弧。
        double active=1-fade(Math.abs(d),129,220);
        if(s.valleyScale().passes()) {
            // 节理合成振幅限在八格内，避免一侧的随机尖角抵消凹弧。边缘连续接回旧山肩。
            double recess=FINAL-32*(1-fade(Math.abs(d),0,98))
                    +.43*joint+2.1*Math.sin(d/36+r.phase())+1.1*s.noise(d/31,1,8202);
            return edge+active*(recess-edge);
        }
        return edge+joint*active;
    }

    static boolean spillway(double a,Meltwater w) {
        if(w.bank()>.93)return false;
        if(Math.abs(a-FINAL)<38)return true;
        for(int arm=-1;arm<=1;arm++)if(Math.abs(a-upper(arm))<12)return true;
        return false;
    }

    static Meltwater water(AlpineDivide r,Site s,double a,double b) {
        if(a< -803 || a>3320 || Math.abs(b)>1610)return null;
        int arm=r.arm(s,a,b);
        return water(r,s,a,b,arm,b-r.center(s,a,arm));
    }

    private static Meltwater water(AlpineDivide r,Site s,double a,double b,int arm,double d) {
        if(a< -803 || a>3320 || Math.abs(b)>1610)return null;
        // alpha.110 湖盆在原河道净距之外。地表、定位、预览和两遍铺水共用本入口。
        if(s.valleyScale().cirques() && a> -510 && a<1370 && Math.abs(d)>176) {
            var group=s.relief().massif();
            var lake=a<80?group.tarn:group.lowLake;
            var w=lake.basin(s,a,b,Math.abs(d));
            // alpha.111 只有两湖之间的分水坡允许出现新瀑布。
            if(s.valleyScale().expedition())w=HangingFalls.join(s,a,b,w);
            if(w!=null)return w;
        }
        var flowPlan=r.runoff();
        // alpha.103 山路按三条谷线布置，水道只找有补给的河心。不能在干谷的等距线截断主河。
        if(flowPlan!=null && (a>=2200 || !flowPlan.wet(arm))) {
            arm=0;
            d=b-r.center(s,a,0);
        }
        if(Math.abs(d)>201)return null;
        double broad=s.noise(a/123,b/92,8203);
        double confluence=fade(a,1410,1720)+fade(a,1800,2070);
        double width=19-(arm==0?0:4*(1-fade(a,1080,1350)))+3*broad+7*confluence;
        if(s.watersheds() && a>0)
            width+=fade(a,0,350)*(4+3*s.noise(a/154,arm,8905)+2*s.noise(a/59,arm,8906));
        // 山前冰舌在槽内变宽，融水出口和外侧斜坡保持原位。
        if(s.watersheds() && a< -125)width*=1+.69*fade(-a,125,397);
        if(flowPlan!=null)width=flowPlan.width(s,a,arm,width);
        double start=arm==0?-675:-539;
        double end=Math.max(0,Math.max(start-a,a-3130));
        double bank=Math.hypot(d/width,end/72);
        double first=run(r,s,a,b,arm);
        double last=a-lip(r,s,b);
        // 支谷的小湖和消能潭。汇流后先展成湖，再被两条岩肋分开，崖下合为一潭。
        double pool=Math.min(Math.hypot((first+99)/111,d/46),Math.hypot((first-51)/66,d/38));
        pool=Math.min(pool,Math.hypot((a-3040)/154,d/57)+.09*broad);
        // 浅岩台两侧的溢流槽在第二道水帘下方才重新展开；保持两道唇口水源相接。
        double shelf=flowPlan==null || Math.abs(last)>400?0:flowPlan.bench(s,b);
        double tail=last-shelf;
        double fan=fade(last,-173,-35)*(1-fade(tail,13,108));
        double lake=Math.hypot((last+149)/142,d/113)+.08*broad;
        double plunge=Math.hypot((tail-85)/102,d/108)+.07*broad;
        pool=Math.min(pool,Math.min(lake,plunge));
        bank=Math.min(bank,pool);
        if(fan>0) {
            double bankRock=s.noise(a/47,b/13,8213);
            double channel=flowPlan!=null?flowPlan.channel(s,d,broad,bankRock):Math.min(Math.abs(d)/(25+5*broad+4*bankRock),
                    Math.abs(Math.abs(d)-67)/((d<0?17:13)+3*broad+3*bankRock));
            bank=Math.min(bank,Math.hypot(channel,(1-fan)*2.6));
            // 两侧溢流口从湖里分出，在潭边重新张开。
            double split=fade(last,-68,-26)*(1-fade(tail,9,60));
            bank+=split*(channel-bank);
        }
        // alpha.103 岩肋只推开岸线，真正的岩体由同一列河床生成，不能往帘中悬空塞石块。
        if(flowPlan!=null && last> -58 && tail<74)
            bank=flowPlan.ledge(s,last,tail,d,bank);
        // alpha.105 宽河在汇流末段和出潭后绕过冲积岛。保持主河心与两侧步道不动。
        if(s.valleyScale().passes() && arm==0 && a>2180 && a<3040)
            bank=flowPlan.braid(s,a,d,width,bank);
        double nearest=Math.abs(first)<Math.abs(tail)?first:tail;
        if(flowPlan!=null)bank=flowPlan.shoal(s,nearest,d,bank);
        if(bank>=2)return null;
        boolean below=last>=0;
        double y=line(r,s,a,below,first);
        double step=first>=0 && first*r.scale()<1.85 ? first(s) : below && last*r.scale()<2.15 ? last(s) : 0;
        if(flowPlan!=null && below && tail<12) {
            // 以总落差反推岩台水位；两唇间距在最小山组中也要大于帘厚。
            double lowerShare=flowPlan.lowerShare(s,b);
            if(tail<0)y+=lowerShare*last(s)*(r.head()-91);
            double distance=tail<0?last:tail;
            double fraction=tail<0?1-lowerShare:lowerShare;
            // 缝隙留薄水，水量集中的槽心加厚。随横向岩性错落，避免整面等厚水墙。
            double thickness=2.15+2.25*(1-Math.min(bank,1))+.78*s.noise(b/7,1,10310);
            // 第一帘厚度小于岩台的实际投影长度，最窄山组也要留一段能见天光的浅槽。
            if(tail<0)thickness=Math.min(thickness,Math.max(1.8,shelf*r.scale()-1));
            step=distance*r.scale()<thickness?fraction*last(s):0;
        }
        // 维护提示：这里存水帘顶端的绝对高度，零表示没有水帘。Meltwater.place 从下游水面向上补齐落差。
        double curtain=flowPlan==null || step==0?.79:.81+.095*s.noise(b/8,0,10311);
        int fall=step>0 && bank<curtain ? (int)Math.floor(y+step*(r.head()-91)):0;
        double depth=5+8*(1-fade(pool,.29,1));
        if(flowPlan!=null && a>0) {
            // 缓流段深浅交替，槽心留出至少三格水。中间的岩台有浅水通过，瀑底冲刷成深潭。
            double texture=s.noise(a/53,b/21,10312)+.47*s.noise(a/17,b/9,10313);
            depth=Math.max(3,depth+1.45*texture);
            if(below && tail<0)depth=3.5+.68*texture;
            else depth+=3*(1-fade(Math.abs(nearest-13),1,38))*(1-fade(bank,.26,.89));
        }
        // alpha.96 用原版八档水量表示出山缓坡。水流向下，LEVEL 从 0 增到 7 后落入下一格。
        // 只按距各自河心的横距错开水纹，用山组横坐标会让弯道的河心在缓坡上逆流。
        double frost=fade(-a,104,545);
        // alpha.112 只改变上游冻结轮廓。瀑口、两湖及下游暖水沿用原来水位和流量。
        if(s.valleyScale().snowfields() && a< -145 && a> -565)
            frost=AlpineGlacier.tongue(s,a,b,bank,frost);
        if(!s.rim() || a<=-104 || fall!=0)
            return new Meltwater(bank,(int)Math.floor(y),depth,frost,fall,0);
        double flow=fade(a,-104,0)*fade(Math.abs(first)*r.scale(),3,21)*fade(Math.abs(last)*r.scale(),4,24);
        if(flowPlan!=null)flow*=fade(Math.abs(tail)*r.scale(),4,22);
        // 汇合区停用横向扰动，等三条中线重合才逐渐恢复，避免最近支流切换时水面断开。
        double lateral=(1-fade(a,1110,1380)+fade(a,2200,2350))*d;
        double cross=.34*Math.sin(lateral/13)+.13*Math.sin(lateral/7)*s.noise(b/52,0,9610);
        double surface=y+flow*cross;
        int level=(int)Math.floor(surface);
        int liquid=(int)Math.round(flow*(7-(int)((surface-level)*8)));
        return new Meltwater(bank,level,depth,frost,fall,liquid);
    }

    // 谷山由错开的矮山簇和宽缓山肩构成。顺流的基面及相对高度分别降低。
    // 维护提示：山谷的小山叠在逐渐下降的谷底上。调整山丘起伏时不要连河床一起抬升，也不要复用雪山峰高。
    private static double hills(AlpineDivide r,Site s,double a,double b,double d,double path) {
        double warp=s.noise(a/381,b/429,8204);
        double x=a+.26*b+133*warp, z=b+106*s.noise(a/360,b/296,8205);
        double h=1-fade(Math.abs(Math.sin(x/188+r.phase()+.44*Math.sin(z/127))),.02,1);
        double spur=1-fade(Math.abs(Math.sin(z/141-x/413+warp)),0,1);
        // alpha.84 只缩小两岸小峰间距。把两组高度渐混，若直接渐变周期，越远的山脚相位跳得越大。
        if(s.massifs() && d>200) {
            double mix=fade(d,200,356)*fade(path,24,116);
            double shortH=1-fade(Math.abs(Math.sin(x/173+r.phase()+.44*Math.sin(z/127))),.02,1);
            double shortSpur=1-fade(Math.abs(Math.sin(z/130-x/413+warp)),0,1);
            h+=mix*(shortH-h);
            spur+=mix*(shortSpur-spur);
        }
        double mound=fade(s.noise(x/235,z/196,8206),-.59,.65);
        double stone=15*s.noise(x/74,z/88,8207)+6*s.noise(x/34,z/46,8208);
        double size=s.valleyScale().width();
        // 山脚随宽度设置靠拢或后退，河岸和水位不动。
        double land=fade(d,45+21*size,195+131*size+38*warp);
        double height=(.60+.40*s.valleyScale().height())*r.rise();
        double decay=1-fade(a+117*warp,-40,3420);
        // 汇流以后两边仍是错落的低山。将远端的山脚延成一排排十几格高的草丘。
        double toe=fade(a,1250,2320)*(1-fade(a+97*warp,2180,3380));
        double lower=toe*(47*spur+62*mound+38*h+stone)*fade(d,186,571);
        // alpha.83 两翼展开后，谷口宽丘更易挡住后方的雪脊。主瀑下游随河流收尾逐渐消去山肩。
        if(r.fan()!=null)height*=1-fade(a,FINAL+180,3420);
        double original=decay*(60+99*h+54*spur+76*mound+stone)+lower;
        // alpha.88 仅替换河岸以外的谷坡起伏。先生成谷侧山肩，再让原有的谷头支峰接回主脊。
        if(s.shoulders() && a>0 && a<3200 && d>200 && path>46) {
            double mix=fade(a,0,390)*(1-fade(a,2710,3200))*fade(d,200,338)*fade(path,46,136);
            original=s.relief().massif().shoulders.relief(s,a,b,original,mix,warp,stone);
        }
        // alpha.85 只在谷头上方接入山肩。保留干岸、小径、两级落差和下游所有起伏。
        if(s.snowBelts() && a<920 && d>228 && path>46) {
            double blend=fade(d,228,328)*fade(path,46,137)*(1-fade(a,430,920));
            double shoulder=s.relief().massif().foreland(s,a,b,original);
            original+=blend*(shoulder-original);
        }
        if(s.crests()) {
            // 谷头由下方的斜向小雪脊取代圆丘。中段削低孤立的高包，保留低坡和岸边。
            double soften=1-fade(a,170,970);
            original*=1-.48*soften-.19*fade(a,640,1310)*(1-fade(a,2200,3020));
        }
        return height*land*original;
    }

    // 两岸距水越远，落差摊开的距离越长。只有瀑口保留竖直的断面。
    private static double descent(double run,double d,double span,double radius) {
        double spread=span*fade(d,radius,radius+92);
        if(spread<.5)return run<0?0:1;
        return fade(run,-spread,spread);
    }

    private static double valley(AlpineDivide r,Site s,double a,double b,double d,double grain) {
        double mid=r.center(s,a,0);
        int side=b<mid?-1:1;
        double sep=Math.abs(r.center(s,a,side)-mid);
        double weight=fade(Math.abs(b-mid)/Math.max(1,sep),.29,.71);
        double radius=s.watersheds()?20:45;
        double main=descent(run(r,s,a,b,0),d,228,radius);
        double outer=descent(run(r,s,a,b,side),d,228,radius);
        // alpha.103 缺水的支谷以一段较长缓坡消化原来的上瀑落差。
        var flowPlan=r.runoff();
        if(flowPlan!=null && !flowPlan.wet(side))outer=fade(a-upper(side),-228,228);
        double drop=first(s)*(main+(outer-main)*weight);
        // 瀑布两侧的山路绕过瀑唇，从更早的上游开始下坡。
        // 主瀑以外的落差向两侧摊入弯曲的谷山，避免在整个平原前横起一道墙。
        double edge=fade(d,139,637);
        double shoulder=224+273*s.noise(b/427,a/650,8214)+135*Math.sin(b/238+r.phase());
        double last=descent(a-lip(r,s,b)+edge*shoulder,d,365+edge*561,s.watersheds()?72:95);
        if(flowPlan!=null && Math.abs(a-FINAL)<400 && d<200) {
            // 岸坡按与水面相同的两道唇线分配落差，在远岸淡出以免步道形成横坎。
            double run=a-lip(r,s,b)-flowPlan.bench(s,b);
            double lower=descent(run,d,365,72);
            last+=flowPlan.lowerShare(s,b)*(lower-last)*(1-fade(d,92,190));
        }
        drop+=last(s)*last;
        double floor=base(r,s,a)-(r.head()-91)*drop;
        double path=Math.min(Math.abs(b-trail(r,s,a,side)),Math.abs(b-trail(r,s,a,0)));
        double h=hills(r,s,a,b,d,path);
        double open=fade(path,9,82);
        double texture=1.35*grain+4*s.noise(a/248,b/171,8209)*open;
        // 外岸步道跟随山肩，越过瀑口时保留连续的下坡面。
        double shelf=fade(d,148,319);
        // 两道残余岩嘴分开水帘。迎水一面低，离开潭岸逐步露出岩根。
        double buttress=0;
        if(a>2190 && a<2840 && d<200) {
            double ridge=1-fade(Math.abs(d-44),0,21);
            double face=fade(d,81,126)*(1-fade(d,128,195));
            double crag=fade(a,2190,2495)*(1-fade(a,2560,2840));
            buttress=crag*(ridge*34+face*56)*(.81+.41*grain+.18*s.noise(a/34,b/19,8215));
            if(flowPlan!=null) {
                // 不成对复制两座岩嘴。边槽有水时抬出中间的分流岩，干侧并入侵蚀坡。
                double rock=flowPlan.wet(side)?1:.36;
                double back=1-fade(a,2545,2635);
                buttress*=rock*(.52+.4*back+.31*s.noise(a/29,b/21,10314));
                // 峡口两壁高低错开，外侧留出缓坡观景道，潭面向下游敞开。
                if(s.valleyScale().passes()) {
                    double wall=fade(d,69,120)*(1-fade(d,138,195));
                    double arc=1-fade(Math.abs(a-2530-.52*d),31,172);
                    buttress+=wall*arc*fade(path,8,45)*(54+19*grain+14*s.noise(a/38,b/31,10502));
                }
            }
        }
        // alpha.101 支峰越过旧草甸起点，必须从冰槽过渡区开始参与混合，不能在旧边界切出竖墙。
        if(!s.watersheds() || a<=-180 && !s.crests())return floor+h*(.115+.885*shelf)*(.51+.49*open)+texture+buttress;
        double relief=h*(.115+.885*shelf)*(.51+.49*open)+texture;
        double surface=a<=-180?floor+relief+buttress:
                RiverPlain.height(s,r,a,b,d,path,grain,floor,relief,buttress);
        if(s.crests() && a<1320 && d>73)
            surface=s.relief().massif().shoulders.headwall(s,r,a,b,d,path,floor,surface);
        if(s.crests() && a>0 && a<2850 && d>140 && path>32 && surface>floor+27) {
            // alpha.101 按与地表相同的层面塑造软岩退台。离开谷壁前收束，不改变河唇和步道。
            double face=fade(d,140,242)*fade(path,32,96)*fade(surface-floor,27,84)
                    *fade(a,0,220)*(1-fade(a,2310,2850));
            var beds=MountainBeds.folded(s,a,b);
            surface-=face*(s.valleyScale().cirques()?beds.weathering(surface):beds.recess(surface,surface<r.head()+92));
        }
        return surface;
    }

    // alpha.105 两股水帘之间留下向潭边倾斜的岩脚。壁面在两层硬岩处缓下来，
    // 给水雾带的苔藓与杜鹃留出落脚处。只抬高原有干岸，不能挡水或填浅消能潭。
    private static double apron(AlpineDivide r,Site s,double a,double b,Meltwater w,double ground) {
        if(w!=null && w.bank()<=1.08)return ground;
        double side=b-r.center(s,FINAL,0);
        if(Math.abs(side)>=145)return ground;
        double run=a-lip(r,s,b)-r.runoff().bench(s,b);
        if(run<0 || run>=52)return ground;
        // 各道节理伸出 18 到 52 个局部单位，沿用实际瀑口的弧度。外缘收回到原山肩以内。
        double joint=s.noise(side/16,run/25,10514);
        double reach=35+17*joint;
        double t=run/reach;
        if(t>=1)return ground;
        double dry=w==null?1:fade(w.bank(),1.08,1.81);
        double spread=fade(Math.abs(side),5,12)*(1-fade(Math.abs(side),88,145));
        // 两道缓台错开，使不同宽度的岩脚不连成水平石阶。
        double shape=1-.48*fade(t,0,.24)-.30*fade(t,.31,.56)-.22*fade(t,.67,1);
        double relief=(.41+.15*joint+.07*s.noise(side/6,run/9,10515))*(r.head()-91)*last(s);
        return Math.max(ground,line(r,s,a,true,a-upper(0))+dry*spread*shape*relief);
    }

    static CliffProfile profile(AlpineDivide r,Site s,double a,double b,double rock,double mix,boolean drape) {
        double k=r.scale(),grain=s.noise(a/76,b/94,8210);
        int arm=r.arm(s,a,b);
        double offsetToRiver=b-r.center(s,a,arm);
        double d=Math.abs(offsetToRiver);
        double height=rock+fade(Math.abs(a-r.spine(s,b)),17,142)*(11*s.noise(a/271,b/247,8211)+5*grain);
        // 冰槽两侧同用雪山上的宽缓谷底，允许切低山坡也允许整体抬升低洼地。
        // 避免只垫高河床，在山谷上方留下狭长石坝。
        if(a< -1090) {
            double offset=Math.abs(b-Meltwater.inlet(s,a,b<0?-1:1));
            double inner=fade(a,-2530,-2250)*(1-fade(a,-1340,-1204));
            double bed=r.table()-6+404*r.rise()*fade(a,s.watersheds()?-2090:-2230,-1220);
            height+=inner*(1-fade(offset,42,289))*(bed-height);
            height+= (1-fade(Math.hypot((a-AlpineDivide.LAKE)/292,b/399)/Meltwater.lakeScale(s),1.24,1.88))
                    *(1-fade(a,s.watersheds()?-2180:-2340,s.watersheds()?-2070:-2220))*(r.table()-6+2*grain-height);
        } else if(a<0) {
            double cut=fade(a,arm==0?-864:-744,arm==0?-752:-616)*(1-fade(d,49,337));
            // alpha.84 冰槽上缘提早收坡，沿槽腰逐渐张开。保住河床及其两侧的 49 格平台。
            if(s.massifs()) {
                double head=arm==0?-752:-616;
                double shoulder=fade(a,head-220,head);
                double border=237+100*fade(a,head-60,-395);
                if(s.faces())border+=AlpineFaces.bank(s,a,b)*fade(a,head-164,head+51);
                cut=shoulder*(1-fade(d,49,border));
            }
            double bed=line(r,s,a,false,a-upper(arm))+9;
            double raw=height;
            height+=cut*(bed-height);
            if(s.saddles() && d>49 && a< -180)
                height=AlpineFaces.apron(s,r,a,b,d,arm,raw,bed,height);
            if(s.valleyScale().cirques() && a< -120) {
                double slope=AlpineFaces.cirque(s,r,a,b,arm,d,raw,bed,height);
                // 保留原来的水床与支流头部，沿河岸和谷口接回旧坡脚。
                double blend=fade(-a,120,386)*(1-fade(-a,955,1090))
                        *Math.max(fade(d,49,97),fade(-a,arm==0?744:611,arm==0?795:662));
                height+=blend*(slope-height);
            }
        }
        if(s.faces() && a<0)
            height+=AlpineFaces.erosion(s,r,a,b,d,height);
        if(a> -575) {
            double valley=valley(r,s,a,b,d,grain);
            // 在雪槽内部保留冰源剖面，外部逐步换成一层层低山。
            double start=fade(a,-575,0);
            height+=start*(valley+228*r.rise()*fade(-a,0,750)-height);
        }
        if(r.rim()!=null) {
            // alpha.96 雪线前的坡脚原来只随顺谷距离变化。让浅雪垄横向错位，保留水道和步道。
            double drift=fade(a,-880,-570)*(1-fade(a,-138,75))*fade(d,45,96)*(1-fade(d,214,382));
            if(drift>0) {
                double roll=s.noise((a+.38*b)/73,(b-.26*a)/61,9606);
                double patch=s.noise((a-.61*b)/29,(b+.33*a)/34,9607);
                height+=drift*r.rise()*(6.5*roll+2.1*patch);
            }
            height=r.rim().join(s,r,a,b,height);
        }
        var w=a< -1090 ? Meltwater.at(r,s,a,b) : water(r,s,a,b,arm,offsetToRiver);
        // alpha.109 谷肩和翼脊都定高后再接入高鞍。先塑山后铺水，避免新脊抬高河床。
        if(s.valleyScale().expedition())height=AlpineShoulder.crowns(s,r,a,b,d,height);
        // alpha.112 在两条步行脊与湖岸定高之前收低挡住远峰的前山。
        if(s.valleyScale().snowfields())height=AlpineShoulder.foothills(r,a,b,d,height);
        if(s.valleyScale().traverse() && AlpineTraverse.inRange(a,b))
            height=s.relief().massif().traverse.shape(s,r,a,b,d,height);
        // alpha.111 加上后峰和外侧雪鞍后再刻湖岸，保持原河床及两座湖水位。
        if(s.valleyScale().expedition())height=AlpineShoulder.shape(s,r,a,b,d,height);
        // alpha.112 起伏在湖岸与水床之前定形，不能在水面上另堆雪丘。
        if(s.valleyScale().snowfields())height=SnowShoulder.relief(s,r,a,b,d,height);
        // alpha.113 在双脊和冰斗接合之后刻出有宽度的支肋，河床与湖岸仍最后定高。
        if(s.valleyScale().buttresses())height=Buttress.wall(s,r,a,b,d,height);
        if(s.valleyScale().cirques() && a> -663 && a<1710 && d>112) {
            var group=s.relief().massif();
            height=group.tarn.bankSlope(s,a,b,d,height);
            height=group.lowLake.bankSlope(s,a,b,d,height);
        }
        if(w!=null)height=w.bed(s,a,height);
        else if(drape && s.saddles() && AlpineSaddles.inRange(a,b)) {
            // 雪枕只在侧缘略微隆起。老鞍道中心、裸岩和谷底不抬升，也不铲平鞍底。
            height+=s.relief().massif().saddles(s).lift(s,a,b);
        }
        if(w==null && drape && s.valleyScale().expedition())
            height+=AlpineGlacier.deposit(s,r,a,b,d,height);
        if(s.valleyScale().passes() && a>FINAL-66 && a<FINAL+160)
            height=apron(r,s,a,b,w,height);
        height=TerrainScale.cap(height);
        return new CliffProfile(s,a*k,b*k,0,d,0,height,w==null?2:w.bank(),w==null?0:w.level(),
                grain,0,null,null,new MountainApron(height,mix));
    }
}
