package com.baronwu.fantasticworld;

import java.util.Properties;
import static com.baronwu.fantasticworld.HangingValleys.Site;

/**
 * alpha.111 保留原内脊测试，外脊另跑一次窄带四邻搜索。两条路分开验收。
 * 分别测真实坡度上的积雪深度、背墙高度、雪檐和湖色，不能用全山白色比例掩盖岩壁问题。
 */
public final class AlpineExpeditionCheck {
    private int groups,steps,raised,depth,deep,light,exposed,flow,centres;
    private int arches,pillars,islands,streams;
    private double minimum=Double.POSITIVE_INFINITY;
    private static void check(boolean ok,String reason) {
        if(!ok)throw new AssertionError(reason);
    }

    private void sample(Site s,Site old) {
        var r=s.divide();
        var m=s.relief().massif();
        var t=m.traverse;
        var wonders=m.landmarks(s);
        if(wonders.arch()!=null) {
            var arch=wonders.arch();
            var centre=arch.column(s,arch.a()+13,arch.b());
            check(centre!=null && centre.top()-centre.bottom()>=8,"thin arch");
            arches++;
        }
        if(wonders.pillar()!=null)pillars++;
        if(wonders.island()!=null)islands++;
        int level=m.tarn.level(),drops=0;
        for(int a=HangingFalls.START;a<=HangingFalls.END;a++) {
            double b=HangingFalls.axis(s,a);
            var w=Meltwater.at(r,s,a,b);
            check(w!=null && w.level()<=level && w.bed(s,a,w.level())<w.level(),"dry spillway "+a);
            if(level>w.level()) {
                check(w.fall()==level,"incomplete waterfall "+a);
                drops++;
            }
            level=w.level();
        }
        check(level==m.lowLake.level() && drops==3,"missing steps");
        streams+=drops;
        double k=r.scale();
        for(int a=AlpineShoulder.START;a>=AlpineShoulder.PASS;a-=7) {
            double b=AlpineShoulder.ridge(s,r,a),v=t.ridge(s,r,a);
            double gap=Math.hypot(s.x(a*k,b*k)-s.x(a*k,v*k),s.z(a*k,b*k)-s.z(a*k,v*k));
            minimum=Math.min(gap,minimum);
            check(gap>24,"routes converge");
        }
        steps+=AlpineTraverseCheck.walk(s,true);
        groups++;
        // 从前山望向两座内峰之间，背后的雪墙应始终高过近处的低鞍。
        for(double f=-.54;f<=.55;f+=.18) {
            double b=t.middle()+f*t.halfGap(),high=0;
            for(int a=-1520;a<=-1120;a+=17)
                high=Math.max(high,(r.profile(s,k*a,k*b).floor()-r.head())/r.rise());
            check(high>565,"low backdrop "+high);
            centres++;
        }
        for(int a=-1512;a<=-330;a+=19)for(int b=-1680;b<1680;b+=23) {
            int x=s.x(k*a,k*b),z=s.z(k*a,k*b);
            var c=CliffProfile.at(s,x,z);
            if(c==null || c.waterBasin() || c.floor()<r.head()+264*r.rise())continue;
            double d=Math.abs(b-r.center(s,a,r.arm(s,a,b)));
            double drift=AlpineGlacier.deposit(s,r,a,b,d,c.floor());
            if(drift>3)raised++;
            if(drift>13)flow++;
            if(t.debris(s,s.along(x,z)/k,s.across(x,z)/k))continue;
            int y=(int)c.floor();
            var flat=AlpineClimate.surface(s,x,y,z,165,.24,.3,.25,0,0,1).snow();
            var face=AlpineClimate.surface(s,x,y,z,165,2.25,0,0,0,0,4).snow();
            check(flat.depth()>=4 && flat.depth()<=50,"flat cap");
            check(face.depth()==0 || face.iceStart()==0,"white cliff");
            if(face.depth()==0)exposed++;
            if(flat.depth()>=25)deep++;
            if(flat.depth()<22)light++;
            depth++;
        }
        // 在峰肩与旧世界同时取值，检查新形态没有漂移峰位。
        for(int i=0;i<8;i++) {
            var q=m.peak(i);
            check(q.equals(old.relief().massif().peak(i)),"moved peak");
            double u=q.a()*k,v=q.b()*k;
            check(Math.abs(r.profile(s,u,v).floor()-old.divide().profile(old,u,v).floor())<.001,"raised peak");
        }
    }

    public static void main(String[] args) {
        var props=new Properties();
        TerrainOptions.DEFAULT.write(props);
        check(TerrainOptions.read(props,true).equals(TerrainOptions.DEFAULT),"round trip");
        props.remove("alpineExpedition");
        var old=TerrainOptions.read(props,true);
        check(!old.valley().expedition() && old.valley().cirques(),"legacy");
        check(TerrainOptions.read(props,false).valley().expedition(),"new world default");
        props.setProperty("alpineCirques","false");
        props.setProperty("alpineExpedition","true");
        check(!TerrainOptions.read(props,true).valley().expedition(),"parent disabled");
        var test=new AlpineExpeditionCheck();
        for(long seed:new long[]{487361,0,20261230,12029}) {
            var p=Planet.create(seed,Geography.DEFAULT,TerrainOptions.DEFAULT);
            var previous=Planet.create(seed,Geography.DEFAULT,old);
            for(int i=0;i<p.valleys().size();i++)test.sample(p.valleys().get(i),previous.valleys().get(i));
        }
        System.out.printf("expedition groups=%d steps=%d separation=%.1f backdrop=%d deposits=%d flowing=%d flat=%d deep=%d light=%d exposed=%d%n",
                test.groups,test.steps,test.minimum,test.centres,test.raised,test.flow,test.depth,test.deep,test.light,test.exposed);
        System.out.printf("landmarks arches=%d pillars=%d islands=%d falls=%d%n",test.arches,test.pillars,test.islands,test.streams);
        check(test.arches>0 && test.pillars>0 && test.islands>0 && test.streams==test.groups*3,"missing scenery");
        check(test.groups>=20 && test.steps>20000 && test.centres>120,"limited sampling");
        check(test.exposed>.97*test.depth && test.light>500 && test.deep>100,"missing redistribution");
        check(test.raised>test.flow && test.flow>50,"missing relief");
    }
}
