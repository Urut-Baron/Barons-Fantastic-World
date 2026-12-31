package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.84 从三条融水槽反推分水岭上各峰的位置。a 向平原，b 横过山谷，单位为未缩放的格。
 * ValleyRelief 在选址时建一次峰群。AlpineDivide 与地表覆雪共用同一组斜向山肋。
 */
final class AlpineMassif {
    private final Peak[] peaks;
    private final AlpineSpur[] spurs;
    private final AlpineFaces faces;
    final ValleyShoulders shoulders;
    // alpha.109 用原先排好的两座内峰定雪鞍和登山方向，不重抽峰位。
    final AlpineTraverse traverse;
    // alpha.110 仅新生成方案按山组规划两座迎谷湖，不改变高原旧湖的选址。
    final AlpineLake tarn,lowLake;
    // 山组第一次采样高鞍时生成一份不可变的选址结果。仅用本山组的几何，不读区块。
    private volatile AlpineSaddles passes;
    // 在地表装饰或定位时才查询副峰高度。不可在建山或鞍部采样中递归求峰顶。
    // alpha.111 高度场建成后才选岩桥及孤峰。不可在 CascadeValley.profile 中触发。
    private volatile AlpineLandmarks landmarks;
    AlpineLandmarks landmarks(Site s) {
        var result=landmarks;
        if(result!=null)return result;
        synchronized(this) {
            if(landmarks==null)landmarks=AlpineLandmarks.plan(s);
            return landmarks;
        }
    }
    private volatile IcePinnacle ice;
    IcePinnacle pinnacle(Site s) {
        var value=ice;
        if(value!=null)return value;
        synchronized(this) {
            if(ice==null)ice=IcePinnacle.plan(s,peaks[1]);
            return ice;
        }
    }

    AlpineSaddles saddles(Site s) {
        var value=passes;
        if(value!=null)return value;
        synchronized(this) {
            if(passes==null)passes=AlpineSaddles.plan(s);
            return passes;
        }
    }
    private AlpineMassif(Peak[] peaks,AlpineSpur[] spurs,AlpineFaces faces,ValleyShoulders shoulders,AlpineTraverse traverse,
                          AlpineLake tarn,AlpineLake lowLake) {
        this.peaks=peaks;
        this.spurs=spurs;
        this.faces=faces;
        this.shoulders=shoulders;
        this.traverse=traverse;
        this.tarn=tarn;
        this.lowLake=lowLake;
    }

    // alpha.85 从岸边仰望时，较低的近峰也会占据大部分视野。左右两岸各接一条支脊。
    AlpineSpur spur(double b) {return b<0?spurs[0]:spurs[1];}

    double foreland(Site s,double a,double b,double old) {
        return spur(b).height(s,a,b,old);
    }

    // 高度是相对台面的高差。峰顶两侧坡度不同，随下坡方向逐渐分成两条斜脊。
    record Peak(double a,double b,double height,double lean,double spread) {
        double relief(double a,double b,double warp,double width) {
            double run=a-this.a;
            // 顶部保留折线，迎谷一面的脊延伸约 800 格。越往下，横向越舒缓。
            double front=Math.max(0,run);
            double axis=b-this.b-run*lean+warp*fade(Math.abs(run),0,188);
            double side=Math.abs(axis)/width;
            double fall=(run<0?-run*1.36:run*.74);
            double flank=side*(1.08-.38*fade(front,0,510));
            // 支脊从同一峰头岔开，避开中间的汇雪槽。两坡相接取高面，不把峰高相加。
            double branch=front*spread;
            double rib=Math.abs(side-branch)*.89+branch*.51;
            return height-fall-Math.min(flank,rib);
        }
    }

    Peak main() {return peaks[0];}
    Peak peak(int i) {return peaks[i];}

    static AlpineMassif plan(Site s,AlpineDivide r) {
        // 两道内脊夹着主谷。主峰落在其中一条脊上，留约三成谷距给主冰槽。
        int lead=Planet.point(0,0,s.seed()^8400)<0?-1:1;
        double mid=r.center(s,-650,0);
        var peaks=new Peak[8];
        for(int i=0;i<2;i++) {
            int side=i==0?lead:-lead;
            double outer=r.center(s,-605,side);
            double offset=outer-mid;
            double centre=mid+offset*(.34+.065*Planet.point(i,1,s.seed()^8401));
            // 主谷上端弯向峰脚时，让峰头避开冰槽最宽的 237 格，不让后续切谷把一侧削平。
            double bend=r.center(s,-850,0);
            centre=bend+side*Math.max(275,side*(centre-bend));
            // 一主一副，两旁的小峰前后错开，避免等距的锯齿。谷侧小峰比主脊低一层。
            if(s.crests()) {
                // alpha.101 每侧四个有独立坡面的峰，沿脊展开到两翼。按实际谷宽分配峰距，
                // 第三峰跨过侧河，第四峰接上台缘。高差在峰顶消化，不能再把底座一起吹大。
                double inner=Math.clamp(Math.abs(centre-mid),298,390);
                double gap=Math.clamp(.43*Math.abs(offset),399,525);
                double b=mid+side*inner;
                peaks[i]=peak(s,r,b,216,i==0?851:782,i);
                b+=side*gap;
                peaks[2+i]=peak(s,r,b,177,(side==lead?694:728),2+i);
                b+=side*(gap+44*Planet.point(i,3,s.seed()^10101));
                peaks[4+i]=peak(s,r,b,269,(side==lead?768:720),4+i);
                b+=side*(431+52*Planet.point(i,4,s.seed()^10101));
                peaks[6+i]=peak(s,r,b,187,634,6+i);
                continue;
            }
            peaks[i]=peak(s,r,centre,202,i==0?777:626,i);
            peaks[2+i]=peak(s,r,mid+.78*offset,151,556,2+i);
            peaks[4+i]=peak(s,r,outer+side*(390+96*Planet.point(i,2,s.seed()^8401)),221,597,4+i);
            peaks[6+i]=peak(s,r,mid+.55*offset,434,435,6+i);
        }
        return new AlpineMassif(peaks,s.snowBelts()?new AlpineSpur[]{
                AlpineSpur.plan(s,r,-1),AlpineSpur.plan(s,r,1)}:null,
                s.faces()?new AlpineFaces(s,peaks):null,
                s.shoulders()?new ValleyShoulders(s,r,peaks[0],lead):null,
                s.valleyScale().traverse()?AlpineTraverse.plan(s,peaks[0],peaks[1],-lead):null,
                s.valleyScale().cirques()?AlpineLake.plan(s,r,lead,true):null,
                s.valleyScale().cirques()?AlpineLake.plan(s,r,lead,false):null);
    }

    private static Peak peak(Site s,AlpineDivide r,double b,double offset,double height,int i) {
        // 一次性错开峰位。主峰离鞍背最少约 160 格，给后坡保留爬升距离。
        double a=r.spine(s,b)+offset+41*Planet.point(i,0,s.seed()^8402);
        return new Peak(a,b,height+(i==0?16:39)*Planet.point(i,1,s.seed()^8402),
                .23*Planet.point(i,2,s.seed()^8402),.54+.16*Planet.point(i,3,s.seed()^8402));
    }

    // 约百格宽的弯曲长肋在下方分岔。接近 1 是凸起的岩肋，接近 0 是肋间的雪槽。
    static double rib(Site s,double a,double b) {
        double x=b+.23*a+56*s.noise(b/326,a/402,8403)+12*s.noise(b/107,a/146,8404);
        double fold=s.noise(x/148,a/495,8405)+.27*s.noise((x-.48*a)/77,a/230,8406);
        return 1-fade(Math.abs(fold),-.075,.74);
    }

    double lift(Site s,AlpineDivide r,double a,double b,double axis) {
        double delta=a-axis,side=Math.abs(b);
        double span=(delta<0?axis-AlpineDivide.LAKE:-axis)*(.62+.38*r.width());
        if(Math.abs(delta)>=span || side>=2860)return 0;
        // 鞍背位于各个峰头之后，仍是一条连续可横穿的缓脊。两翼随高原弧线回转。
        double crest=417+r.scale()*(49*Math.cos(b/253+r.phase())+42*s.noise(b/466,0,8121));
        double base=crest*(1-fade(Math.abs(delta),0,span));
        if(s.rim()) {
            // alpha.96 鞍道中线高程不动。向背坡和谷侧拓宽肩部，长缓鞍与短凹口交替。
            double t=Math.abs(delta)/span;
            double belly=fade(t,0,.31)*(1-fade(t,.34,1));
            base+=belly*(s.crests()?23+19*s.noise(b/516,0,9605):94+36*s.noise(b/516,0,9605));
        }
        double detail=fade(Math.abs(delta),15/r.scale(),161);
        double taper=1-fade(side,1880,2860);
        // 新版让峰背跨过旧脊轴，消除贴着主峰的窄深切槽。两端仍还给湖盆及低地。
        if(s.crests())detail=fade(delta,-381,-37);
        if(detail==0)return r.rise()*base*taper;
        if(faces!=null) {
            // 谷侧、横切面和峰背共用同一组支脊。保留可通行的雪鞍及高原一侧湖盆。
            double edge=1-fade(Math.abs(delta)/span,.57,1);
            return r.rise()*faces.height(s,r,a,b,delta,base,detail*edge)*taper;
        }
        double high=base;
        if(delta>0) {
            double warp=49*s.noise(b/249,a/323,8407)+12*s.noise(b/117,a/149,8408);
            for(var peak:peaks) {
                double h=peak.relief(a,b,warp,r.width());
                high=Math.max(high,h);
            }
        }
        double fold=rib(s,a,b);
        // 用长肋定大坡，再以旧版交叉切削收窄宽肩。峰尖、鞍道及冰槽底都不参与二次削低。
        double shoulder=1-fade(high,607,765);
        double rock=shoulder*(78*(fold-.48)+23*s.noise((b-.36*a)/93,a/239,8409));
        // alpha.85 把主峰前方的平直斜面分成上部陡坡、中段岩肩和下部雪槽。
        // 山腰顺着长肋斜向错开，避开峰尖及横越分水岭的鞍道。
        if(s.snowBelts() && delta>0) {
            double mid=fade(high,120,315)*(1-fade(high,540,710));
            double bench=high+79*(fold-.5)+44*s.noise(a/223,b/207,8501);
            double step=fade(bench,292,369)-fade(bench,381,544);
            rock+=mid*(69*(fold-.57)+51*step+21*AlpineSpur.flute(s,a,b));
        }
        double altitude=r.head()+r.rise()*high;
        double cut=altitude<=920 || shoulder==0 ? 0 : AlpineRidges.summitCut(s.seed(),
                s.x(a*r.scale(),b*r.scale()),s.z(a*r.scale(),b*r.scale()),altitude,1,true);
        double edge=1-fade(Math.abs(delta)/span,.57,1);
        double height=base+detail*edge*(high-base+rock-.53*shoulder*cut);
        return r.rise()*Math.max(0,height)*taper;
    }
}
