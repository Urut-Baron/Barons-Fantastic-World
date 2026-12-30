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

    // 雪鞍两端微降，侧壁由弧面过渡为陡面。雪面本身有浅风垄和起伏，不挖低处的河谷。
    private double field(Site s,AlpineDivide r,double a,double b,double old) {
        double x=(b-axis(a))/width(a),t=Math.abs(x);
        if(t>=2.17 || a>=-788)return old;
        double blend=fade(a,BACK,-1435)*(1-fade(a,-905,-788))*(1-fade(t,.92,2.17));
        double drift=6*s.noise(a/129,b/104,10903)+1.7*s.noise(a/51,b/32,10904);
        double bed=level-151*fade(-a,1030,1665)-38*fade(a,PASS,-788);
        double turn=9*t*t+40*Math.pow(Math.max(0,t-.77),1.45);
        double surface=r.head()+r.rise()*(bed+turn+drift);
        return old+blend*(surface-old);
    }

    // 雪脊下端仍是草顶前山。两次短回落让玩家站上小峰再过垭口，不铺等宽人工路。
    double grade(Site s,AlpineDivide r,double a) {
        double t=Math.clamp((START-a)/(START-PASS),0,1);
        double rolling=fade(r.scale(),.34,.83);
        double rise=t+.055*rolling*Math.sin(t*Math.TAU*3.1)*fade(t,0,.23)*(1-fade(t,.8,1));
        double crest=level+8;
        double h=-38+(crest+38)*rise;
        double roll=rolling*(12*s.noise(a/158,0,10905)+4*s.noise(a/69,0,10906));
        return r.head()+r.rise()*(h+roll);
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
        double base=grade(s,r,a)-r.rise()*(relief-rib);
        // 最高处靠山一侧保留峰壁，脊线渐渐成为它的凸肩，不能从峰侧切一道长直沟。
        double wall=fade(-a,366,821)*fade(side*distance,21,99);
        base+=wall*Math.max(0,old-base);
        return old+blend*(base-old);
    }
}
