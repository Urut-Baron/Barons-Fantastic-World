package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.109 在既有内峰之间留出弯曲高鞍，再沿副峰一岸的分水脊接向草坡。
 * 坐标为未缩放的 a、b。CascadeValley、地表与定位共用本山组的脊线，不读区块。
 */
record AlpineTraverse(double middle, double halfGap, int side, double skew, double level) {
    // 两端在现有汇流区与冰湖水源前收口。登山起点以下仍有一段接回原前山的缓坡。
    static final int START=960, PASS=-975, BACK=-1690, END=1230;

    static AlpineTraverse plan(Site s,AlpineMassif.Peak main,AlpineMassif.Peak other,int side) {
        // 鞍面比原来的台缘长脊高约八十格，比主峰低三百多格。小大陆沿用自身的缩放。
        return new AlpineTraverse((main.b()+other.b())*.5,Math.abs(main.b()-other.b())*.5,side,
                55+22*Planet.point(0,0,s.seed()^10901),493+21*Planet.point(1,0,s.seed()^10901));
    }

    static boolean inRange(double a,double b) {
        return a>BACK && a<END && Math.abs(b)<1390;
    }

    // 高处的积雪沿峰间缺口转向高原，弯曲半径远大于一条岩带，远看能读出整个雪鞍。
    double axis(double a) {
        return middle+side*skew*(.9*fade(-a,928,1248)-1.48*fade(-a,1200,1620));
    }

    double width(double a) {
        return halfGap*(.29+.085*fade(-a,850,1220)-.062*fade(-a,1340,1650));
    }

    // 从下游两河之间出发，靠近雪线时转向内峰，最后在冰舌源头上方绕入雪鞍。
    double ridge(Site s,AlpineDivide r,double a) {
        double mid=r.center(s,a,0),gap=Math.abs(r.center(s,a,side)-mid);
        double arc=.43+.063*Math.sin(a/174+r.phase())+.047*s.noise(a/256,side,10902);
        double spur=mid+side*gap*arc;
        double turn=fade(a,-755,-55);
        double shoulder=mid+side*(187+45*fade(a,-700,-265));
        double high=axis(a)+side*(width(a)*.78+28*fade(a,PASS,-751));
        double split=shoulder+turn*(spur-shoulder);
        return high+fade(a,PASS,-644)*(split-high);
    }

    // alpha.109 林带沿脊两侧向上伸。林窗宽度在世界格计算，小山组也能容纳树冠外沿。
    // 仅让补植选址避开开阔带，不把整段山脊换成小径材质，不清除原版和模组树木。
    static boolean opening(Site s,double u,double v) {
        if(!s.crests() || !s.valleyScale().traverse())return false;
        var r=s.divide();
        double k=r.scale(),a=u/k,b=v/k;
        if(a< -850 || a>1090 || Math.abs(b)>1300)return false;
        double gap=17+6*s.noise(a/140,b/111,10923)+3*s.noise(a/39,b/31,10924);
        // alpha.111 外侧林窗随坡向转弯，允许两侧树冠伸入。
        return Math.abs(b-s.relief().massif().traverse.ridge(s,r,a))*k<gap
                || s.valleyScale().expedition() && Math.abs(b-AlpineShoulder.ridge(s,r,a))*k<gap;
    }

    // 雪鞍两端微降，侧壁由弧面过渡为陡面。雪面本身有浅风垄和起伏，不挖低处的河谷。
    private double field(Site s,AlpineDivide r,double a,double b,double old) {
        double x=(b-axis(a))/width(a),t=Math.abs(x);
        if(t>=4.6 || a>=-788)return old;
        // alpha.109 从鞍肩回望时，近坡要能框住远处的雪面。两岸的岩鼻长短不同，
        // 向主峰渐收，不动峰心和高原冰湖的两股来水。
        if(t>1 && a< -980) {
            double along=fade(-a,980,1190)*(1-fade(-a,1470,1690));
            double bank=fade(t,1,1.95)*(1-fade(t,3.12,4.6));
            double center=side*x>0?-1364:-1185;
            double rib=2.30+.32*s.noise(a/141,Math.signum(x),10915);
            double crest=624-.57*Math.abs(a-center)-109*Math.abs(t-rib);
            double wall=r.head()+r.rise()*(crest+22*AlpineSpur.flute(s,a,b));
            old+=along*bank*Math.max(0,wall-old);
        }
        if(t>=2.17)return old;
        double blend=fade(a,BACK,-1435)*(1-fade(a,-905,-788))*(1-fade(t,.92,2.17));
        double drift=6*s.noise(a/129,b/104,10903)+1.7*s.noise(a/51,b/32,10904);
        double bed=level-159*fade(-a,932,1658)-38*fade(a,PASS,-788);
        double turn=9*t*t+40*Math.pow(Math.max(0,t-.77),1.45);
        double surface=r.head()+r.rise()*(bed+turn+drift);
        return old+blend*(surface-old);
    }

    // 风吹雪间歇露出两列岩屑。分汊从一侧雪壁并入，末端变窄，不能画成平行轨道。
    boolean debris(Site s,double a,double b) {
        if(a<=-1555 || a>=-839 || Math.abs(b-middle)>296)return false;
        double drift=side*(b-axis(a))/width(a);
        double flow=fade(-a,839,1555);
        double joint=s.noise(a/65,b/72,10916);
        double grit=s.noise(a/5,b/4,10917)+.38*s.noise(a/17,b/15,10918);
        double line=.39-.48*flow+.054*joint+.11*Math.sin(a/106);
        double fork=line-.52-.44*(1-fade(flow,0,.47))+.21*fade(flow,.55,1);
        double margin=fade(-a,839,1002)*(1-fade(-a,1382,1555));
        double width=margin*(.105+.047*joint+.066*grit);
        return Math.min(Math.abs(drift-line),1.23*Math.abs(drift-fork))<width;
    }

    // 雪脊下端仍是草顶前山。两次短回落让玩家站上小峰再过垭口，不铺等宽人工路。
    double grade(Site s,AlpineDivide r,double a) {
        double t=Math.clamp((START-a)/(START-PASS),0,1);
        double rolling=fade(r.scale(),.34,.83);
        double rise=t+.055*rolling*Math.sin(t*Math.TAU*3.1)*fade(t,0,.23)*(1-fade(t,.8,1));
        double crest=level+8;
        // 起点再向草谷缓降，避免在起点以下形成抬头的反坡。
        double h=-38+(crest+38)*rise-.18*Math.max(0,a-START);
        // alpha.112 与外脊等量缓降，保持两条路线的起终点和横向绕行半径。
        if(s.valleyScale().snowfields())h-=AlpineShoulder.hollow(a);
        double roll=rolling*(12*s.noise(a/158,0,10905)+4*s.noise(a/69,0,10906));
        return r.head()+r.rise()*(h+roll);
    }

    // alpha.110 横向用世界格定厚度，避免小山组将石肋再缩成一列。每段从一侧
    // 向内伸，部分越过脊心，另一侧留绕行空间。宽度上限由当地林窗、草脊宽度共同限制。
    static double outcrop(Site s,double a,double lateral) {
        if(a< -543 || a>881 || Math.abs(lateral)>64)return 0;
        double along=a*s.divide().scale();
        int cell=(int)Math.floor(along/83);
        long key=s.seed()^11010;
        double shift=Planet.point(cell,0,key);
        double size=Planet.point(cell,1,key);
        int side=Planet.point(cell,2,key)>0?1:-1;
        double u=along-83*(cell+.5)-9*shift;
        if(Math.abs(u)>=32)return 0;
        double cross=lateral*side;
        double opening=17+5*s.noise(a/140,side,11011);
        double offset=shift>.19?-1.6:opening*(.85+.63*shift);
        double width=Math.min(2*opening,13+5*size+4*shift);
        double v=cross-offset-width*.5;
        double reach=10+5*Planet.point(cell,3,key);
        // 短分叉沿两种节理贴住母块。两侧缓收，岩核的半宽至少 3 格。
        double lean=.44*size;
        double x=Math.abs(u-lean*v);
        double z=Math.abs(v+.18*u*shift);
        double block=(1-fade(x,reach*.65,reach+5))*(1-fade(z,Math.max(3,width*.28),width*.5+2));
        double fork=(1-fade(Math.abs(u+lean*v+6),3.5,9))*(1-fade(Math.abs(cross-offset-width*.88),3,width*.49+3));
        double edge=1-fade(Math.abs(cross-offset-width*.5),opening-3,opening);
        double shape=edge*Math.max(block,.67*fork)*(1-fade(Math.abs(u),23,32));
        if(shape==0)return 0;
        double rough=1.5*s.noise(along/8,cross/9,11012)+.61*s.noise(along/4,cross/6,11013);
        return shape*(8+3*size+rough)*fade(a,-543,-425)*(1-fade(a,743,881));
    }

    double shape(Site s,AlpineDivide r,double a,double b,double d,double old) {
        if(r.rise()<=0)return old;
        if(a< -788)old=field(s,r,a,b,old);
        if(a<=PASS-110)return old;
        double axis=ridge(s,r,a),distance=b-axis,t=Math.abs(distance);
        // 两道水源之间留下宽脊，雪鞍口收窄，远离主峰后再往两侧分出次级岩肩。
        double open=fade(a,-800,-132);
        double breadth=137+247*open+44*open*s.noise(a/234,b/307,10907);
        if(t>=breadth)return old;
        double dry=1-fade(a,-848,-620)*(1-fade(d,61,149));
        double blend=dry*fade(a,PASS-110,PASS)*(1-fade(a,START,END))
                *(1-fade(t,breadth*.31,breadth))*(1-fade(Math.abs(b),1180,1390));
        if(blend<=0)return old;
        double roll=fade(r.scale(),.30,.78);
        double radius=26+18*s.noise(a/179,side,10908)+21*(1-roll);
        double fall=Math.sqrt(distance*distance+radius*radius)-radius;
        // 左右坡面不对称。护住中心一段可行走的缓弧，外围岩带逐渐接回老山肩的分叉。
        double rib=fade(t,28,144)*(27*AlpineSpur.flute(s,a,b)+9*s.noise(a/67,b/43,10909));
        double pitch=.74+.13*side*Math.tanh(distance/85)+.09*s.noise(a/220,0,10910);
        double relief=fall*pitch*fade(t,0,55);
        boolean broad=s.valleyScale().cirques();
        if(broad) {
            // 宽肩保留连贯的分水脊。原有的碎岩纹理由窄槽改为相连的厚石台。
            double width=Math.min(1,r.scale()/Math.max(.1,r.rise()));
            relief*=.56+.21*width;
            rib=fade(t,36,153)*(9*AlpineSpur.flute(s,a,b)+14*s.noise(a/96,b/68,11014));
        }
        double base=grade(s,r,a)-r.rise()*(relief-rib);
        // 最高处靠山一侧保留峰壁，脊线渐渐成为它的凸肩，不能从峰侧切一道长直沟。
        double wall=fade(-a,366,821)*fade(side*distance,21,99);
        // 尾部的旧支峰偶尔比新山肩高，逐步将凸起移到两侧，避免出现切口。
        if(a>510)base+=fade(a,510,START)*fade(t,17,133)*.7*Math.max(0,old-base);
        base+=wall*Math.max(0,old-base);
        if(broad)base+=outcrop(s,a,distance*r.scale());
        return old+blend*(base-old);
    }
}
