package com.baronwu.fantasticworld;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Properties;
import static com.baronwu.fantasticworld.HangingValleys.Site;

/**
 * alpha.109 在实际扇形坐标上检查登山脊，比较缺键旧世界的峰位、占地、水床和迎谷雪线。
 * 只检查几何连通，雪层及植被后的碰撞另由独立 GameTest 实测。
 */
public final class AlpineTraverseCheck {
    private static void check(boolean ok,String note) {
        if(!ok)throw new AssertionError(note);
    }

    private static TerrainOptions legacy() {
        var props=new Properties();
        TerrainOptions.DEFAULT.write(props);
        check(TerrainOptions.read(props,true).equals(TerrainOptions.DEFAULT),"round trip");
        props.remove("alpineTraverse");
        var old=TerrainOptions.read(props,true);
        check(old.valley().passes() && !old.valley().traverse(),"legacy selection");
        check(TerrainOptions.read(props,false).valley().traverse(),"new default");
        props.setProperty("alpineTraverse","true");
        props.setProperty("alpinePasses","false");
        check(!TerrainOptions.read(props,true).valley().traverse(),"parent");
        return old;
    }

    private record Cell(int x,int z) {
        int ground(Site s) {
            var c=CliffProfile.at(s,x,z);
            return c==null || c.waterBasin() || c.blend()!=1?-10000:(int)Math.ceil(c.floor())-1;
        }
    }

    // 四邻步行，只允许一格台阶。限制搜索带宽，防止绕到谷底或另一道山脊蒙混过关。
    private static int walk(Site s) {return walk(s,false);}

    // alpha.111 两座垭口分别验证，走出各自的窄带即判失败。
    static int walk(Site s,boolean outer) {
        var r=s.divide();
        var t=s.relief().massif().traverse;
        double k=r.scale();
        var allowed=new HashMap<Cell,Integer>();
        Cell start=null,end=null;
        for(int a=outer?AlpineShoulder.START:AlpineTraverse.START;a>=(outer?AlpineShoulder.PASS:AlpineTraverse.PASS);a--) {
            double u=a*k,v=(outer?AlpineShoulder.ridge(s,r,a):t.ridge(s,r,a))*k;
            end=new Cell(s.x(u,v),s.z(u,v));
            if(start==null)start=end;
            for(int i=-8;i<=8;i++)for(int j=-8;j<=8;j++)
                allowed.putIfAbsent(new Cell(end.x+i,end.z+j),0);
        }
        check(end.ground(s)-start.ground(s)>375*r.rise(),"low relief");
        var queue=new ArrayDeque<Cell>();
        queue.add(start);
        allowed.put(start,1);
        while(!queue.isEmpty()) {
            var c=queue.removeFirst();
            int prev=allowed.get(c),y=c.ground(s);
            if(c.equals(end))return prev-1;
            for(int dir=0;dir<4;dir++) {
                var next=new Cell(c.x+(dir==0?1:dir==1?-1:0),c.z+(dir==2?1:dir==3?-1:0));
                if(allowed.getOrDefault(next,-1)!=0 || Math.abs(next.ground(s)-y)>1)continue;
                allowed.put(next,prev+1);
                queue.add(next);
            }
        }
        throw new AssertionError("broken ridge "+s.x()+","+s.z());
    }

    private int groups,peaks,beds,changed,points,oldFoot,newFoot,oldUpper,newUpper,walked;
    private double peakDelta;
    private void compare(Planet p,Site s,Site old) {
        var r=s.divide();
        var t=s.relief().massif().traverse;
        double k=r.scale();
        check(s.x()==old.x() && s.z()==old.z() && r.scale()==old.divide().scale()
                && s.length()==old.length() && r.rise()==old.divide().rise() && r.width()==old.divide().width(),"resized range");
        check(old.relief().massif().traverse==null,"legacy plan");
        for(int i=0;i<8;i++) {
            var q=s.relief().massif().peak(i);
            check(q.equals(old.relief().massif().peak(i)),"moved peak");
            double h=r.profile(s,q.a()*k,q.b()*k).floor();
            double h0=old.divide().profile(old,q.a()*k,q.b()*k).floor();
            peakDelta=Math.max(peakDelta,Math.abs(h-h0));
            peaks++;
        }
        for(int a=-680;a<=3150;a+=23)for(int arm=-1;arm<=1;arm++) {
            double b=r.center(s,a,arm);
            var w=CascadeValley.water(r,s,a,b);
            if(w==null || w.bank()>=.98)continue;
            var h=r.profile(s,a*k,b*k);
            var h0=old.divide().profile(old,a*k,b*k);
            check(h.floor()==h0.floor() && h.waterline()==h0.waterline(),"raised river");
            beds++;
        }
        // 同网格抽样，避免把固定的峰位误当成山脉总体积不变的证据。
        for(int a=-1800;a<=0;a+=40)for(int b=-1850;b<=1850;b+=40) {
            double y=(r.profile(s,a*k,b*k,false).floor()-r.head())/r.rise();
            double z=(old.divide().profile(old,a*k,b*k,false).floor()-r.head())/r.rise();
            if(y>155)newFoot++;
            if(z>155)oldFoot++;
            if(y>555)newUpper++;
            if(z>555)oldUpper++;
            if(Math.abs(y-z)>15)changed++;
            points++;
        }
        int bands=0;
        for(int a=-1340;a<=-950;a+=30) {
            double b=t.axis(a);
            int x=s.x(a*k,b*k),z=s.z(a*k,b*k);
            var c=CliffProfile.at(s,x,z);
            check(!c.waterBasin() && c.floor()>r.head()+340*r.rise(),"low snowfield");
            check(c.floor()>AlpineClimate.line(s,p.pole(),x,z)+125*r.rise(),"warm snowfield");
            int dark=0;
            for(int db=-125;db<=125;db++)if(t.debris(s,a,b+db))dark++;
            if(dark>3 && dark<100)bands++;
        }
        check(bands>8,"missing or overwide debris");
        int distance=walk(s);
        if(groups==0)System.out.println("seed="+p.seed()+" first ascent steps="+distance);
        walked+=distance;
        groups++;
    }

    public static void main(String[] args) {
        var old=legacy();
        var test=new AlpineTraverseCheck();
        for(long seed:new long[]{487361,0,20261230,12029}) {
            var before=Planet.create(seed,Geography.DEFAULT,old);
            var now=Planet.create(seed,Geography.DEFAULT,TerrainOptions.DEFAULT);
            check(before.valleys().size()==now.valleys().size(),"group count");
            for(int i=0;i<now.valleys().size();i++)test.compare(now,now.valleys().get(i),before.valleys().get(i));
        }
        int green=0x86b65d;
        check(ValleyWeather.tint(green,ValleyWeather.meadow(135,510,600,590,1))==0xafe2bf,"meadow colour");
        check(ValleyWeather.tint(green,ValleyWeather.meadow(3400,510,600,590,1))==green,"outside valley");
        check(ValleyWeather.tint(0x953eac,1)==0x953eac,"modded palette");
        System.out.printf("groups=%d peaks=%d maxPeakDelta=%.3f beds=%d foot=%d..%d upper=%d..%d changed=%d/%d steps=%d%n",
                test.groups,test.peaks,test.peakDelta,test.beds,test.oldFoot,test.newFoot,
                test.oldUpper,test.newUpper,test.changed,test.points,test.walked);
        check(test.peakDelta<.001,"peak height changed");
        check(test.groups>=20 && test.beds>5000 && test.changed>.17*test.points,"missing coverage or new faces");
        check(Math.abs(test.newFoot-test.oldFoot)<.06*test.oldFoot,"resized mountain footprint");
    }
}
