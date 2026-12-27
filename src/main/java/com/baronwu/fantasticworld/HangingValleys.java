package com.baronwu.fantasticworld;

import java.util.*;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.65 在高原主脊和已有主谷之间寻找支谷。只读气候网格和谷底参数，
 * 不读区块。密度、植被和洞穴群系共用同一个不可变的山壁坐标系。
 */
final class HangingValleys {
    private HangingValleys() {}
    record End(int x,int z,double depth,double rise) {}
    record Candidate(int x,int z,End end,double score) {}
    record Site(long seed,int x,int z,double dx,double dz,double length,double bed,boolean lake,boolean escarpment,boolean arched,boolean curved,double transition,boolean valley,
                TerrainOptions.Valley valleyScale,double tableHeight,ValleyRelief relief) {
        boolean divided(){return valley && valleyScale.divides();}
        boolean cascading(){return divided() && valleyScale.cascades();}
        boolean massifs(){return cascading() && valleyScale.massifs();}
        boolean snowBelts(){return massifs() && valleyScale.snowBelts();}
        boolean faces(){return snowBelts() && valleyScale.faces();}
        boolean saddles(){return faces() && valleyScale.saddles();}
        boolean shoulders(){return saddles() && valleyScale.shoulders();}
        boolean watersheds(){return shoulders() && valleyScale.watersheds();}
        boolean rim(){return watersheds() && valleyScale.rim();}
        boolean front(){return rim() && valleyScale.front();}
        boolean crests(){return front() && valleyScale.crests();}
        AlpineDivide divide(){return relief.divide();}
        Site bindTable(ReliefZones zones) {
            if(!valley || !valleyScale.plateauFloor())return this;
            return new Site(seed,x,z,dx,dz,length,bed,lake,escarpment,arched,curved,transition,
                    valley,valleyScale,tableHeight,ValleyRelief.plan(this,zones));
        }
        // 旧版没有针对崖肩的局部过渡。0 是存档兼容标记，不是滑条值。
        boolean natural(){return curved && transition>0;}
        boolean controlsSurface(){return escarpment || valley;}
        boolean linked(){return arched || curved;}
        Site(long seed,int x,int z,double dx,double dz,double length,double bed,boolean lake,boolean escarpment) {
            this(seed,x,z,dx,dz,length,bed,lake,escarpment,false,false,0,false,TerrainOptions.Valley.NORMAL,1,null);
        }
        // alpha.83 坐标在选址绑定后才生效。水系、小径、群系和定位共用曲面，旧山组保留原式。
        // 维护提示：世界坐标反查用 along、across，局部点定位用 x、z。两边必须取同一个扇形变换，河道和地表才能重合。
        private ValleyFan fan(){return relief==null || divide()==null ? null : divide().fan();}
        int x(double u,double v) {
            var f=fan();
            return x+(f==null?(int)Math.round(u*dx-v*dz):f.project(u,v,dx,-dz));
        }
        int z(double u,double v) {
            var f=fan();
            return z+(f==null?(int)Math.round(u*dz+v*dx):f.project(u,v,dz,dx));
        }
        // alpha.105 仅跨换日线的山组在另一侧使用同一份局部坐标。
        int relativeX(int a) {
            int u=a-x;
            int shift=relief==null?0:relief.wrap();
            return shift!=0 && Math.abs(u-shift)<Math.abs(u)?u-shift:u;
        }
        double along(int a,int b) {
            var f=fan();
            double p=relativeX(a)*dx+(b-z)*dz;
            return f==null?p:f.along(p,(b-z)*dx-relativeX(a)*dz);
        }
        double across(int a,int b) {
            var f=fan();
            double q=(b-z)*dx-relativeX(a)*dz;
            return f==null?q:f.across(relativeX(a)*dx+(b-z)*dz,q);
        }
        double noise(double u,double v,long salt) {return Planet.noise(u,v,seed^salt);}
    }

    static List<Site> plan(ReliefZones zones,EarthLayout earth,int pole,long seed,IcecrownRift rift) {
        // 地球网格先排除海岸、极区和腹地。只在台缘一带细查谷底，远离经线接缝。
        if(zones.asymmetric())return fronts(zones,earth,pole,seed,rift);
        int cell=Math.min(1400,Math.max(500,pole/64));
        var valleys=new ArrayList<End>();
        var ridges=new ArrayList<End>();
        for(int i=0;i<ReliefZones.N;i++) {
            int x=(int)Math.round(((i%256+.5)/64-2)*pole),z=(int)Math.round(((i/256+.5)/64-1)*pole);
            if(Math.abs(z)>.69*pole||Math.abs(x)>2*pole-6000)continue;
            double d=zones.edge().inside(x,z);
            if(d< -1800 || d>5500 || earth.margin(x,z)<.055)continue;
            if(d>960&&d<4900&&zones.zone(x,z).range()>.36&&zones.section(x,z).weight()<.05)
                ridges.add(new End(x,z,d,zones.zone(x,z).range()));
            if(d>4200)continue;
            End best=null;
            double floor=.88;
            for(int a=-4;a<=4;a++)for(int b=-4;b<=4;b++) {
                int u=x+a*cell/8,v=z+b*cell/8;
                var s=zones.section(u,v);
                if(s.floor()>floor&&s.rise()<190) {
                    floor=s.floor();
                    best=new End(u,v,zones.edge().inside(u,v),s.rise());
                }
            }
            if(best!=null)valleys.add(best);
        }
        var choices=new ArrayList<Candidate>();
        for(var r:ridges)for(var e:valleys) {
            double length=Math.hypot(r.x-e.x,r.z-e.z);
            // 从主峰向台缘出谷；不横穿整个高原，也不给短谷强塞长湖。
            if(length<1050||length>4400||r.depth-e.depth<.14*length)continue;
            double score=r.rise+.28*(r.depth-e.depth)/length-.00016*length+.16*Planet.point(r.x,e.z,seed);
            choices.add(new Candidate(r.x,r.z,e,score));
        }
        choices.sort(Comparator.comparingDouble(Candidate::score).reversed());
        var sites=new ArrayList<Site>();
        for(var c:choices) {
            double len=Math.hypot(c.end.x-c.x,c.end.z-c.z);
            double dx=(c.end.x-c.x)/len,dz=(c.end.z-c.z)/len;
            long salt=seed^((long)c.x<<32)^Integer.toUnsignedLong(c.z);
            var s=new Site(salt,c.x,c.z,dx,dz,len,69+c.end.rise,Planet.point(3,7,salt)>-.05,false);
            // 整条支谷与其他支谷、老裂谷及海岸留开余量。
            boolean ok=true;
            for(var old:sites)
                if(Math.hypot(c.x-old.x,c.z-old.z)<len+old.length+2000){ok=false;break;}
            if(!ok)continue;
            for(int u=-400;u<len+360 && ok;u+=320)for(int v=-720;v<=720;v+=360) {
                int x=s.x(u,v),z=s.z(u,v);
                if(earth.margin(x,z)<.032||zones.fjord(x,z)>.01||rift.weight(x,z)>0
                        ||(u<520&&zones.section(x,z).weight()>.16)) {ok=false;break;}
            }
            if(ok)sites.add(s);
        }
        return List.copyOf(sites);
    }
    // 冰崖朝近侧平原。只在有足够山体作后背且前方确实降到低地时放置。
    private static List<Site> fronts(ReliefZones zones,EarthLayout earth,int pole,long seed,IcecrownRift rift) {
        var choices=new ArrayList<Candidate>();
        int stride=Math.clamp(pole/64,120,800);
        for(int i=0;i<ReliefZones.N;i++) {
            int x=(int)Math.round(((i%256+.5)/64-2)*pole),z=(int)Math.round(((i/256+.5)/64-1)*pole);
            if(Math.abs(z)>.68*pole||Math.abs(x)>2*pole-900)continue;
            var q=zones.zone(x,z);
            if(q.range()<.46||q.plateau()<.96||q.fjord()>.02||earth.margin(x,z)<.048)continue;
            var edge=zones.edge();
            double dx=edge.inside(x-stride,z)-edge.inside(x+stride,z);
            double dz=edge.inside(x,z-stride)-edge.inside(x,z+stride);
            double len=Math.hypot(dx,dz);
            if(len<1)continue;
            double a=Math.atan2(dz,dx);
            for(int turn=-1;turn<=1;turn++) {
                double ux=Math.cos(a+.48*turn),uz=Math.sin(a+.48*turn);
                double back=zones.zone(x-(int)(ux*260),z-(int)(uz*260)).range();
                if(back<.26)continue;
                for(int u=720;u<=7800;u+=160) {
                    int bx=x+(int)Math.round(u*ux),bz=z+(int)Math.round(u*uz);
                    if(Math.abs(bx)>2*pole-650||Math.abs(bz)>.71*pole||earth.margin(bx,bz)<.032)break;
                    var low=zones.zone(bx,bz);
                    if(low.plateau()>.12||low.range()>.05)continue;
                    double score=q.range()+.57*back-.00009*u-.08*Math.abs(turn)+.09*Planet.point(x,z,seed);
                    choices.add(new Candidate(x,z,new End(bx,bz,0,0),score));
                    break;
                }
            }
        }
        choices.sort(Comparator.comparingDouble(Candidate::score).reversed());
        var result=new ArrayList<Site>();
        next:for(var c:choices) {
            double length=Math.hypot(c.end.x-c.x,c.end.z-c.z);
            double dx=(c.end.x-c.x)/length,dz=(c.end.z-c.z)/length;
            long key=seed^((long)c.x<<32)^Integer.toUnsignedLong(c.z);
            double reach=Math.max(1210,length);
            boolean lake=result.size()==1||result.size()>1&&Planet.point(3,7,key)>.20;
            var s=new Site(key,c.x,c.z,dx,dz,reach,215+21*Planet.point(5,7,key),lake,true);
            for(var previous:result) {
                if(Math.hypot(c.x-previous.x,c.z-previous.z)<2300)continue next;
                for(int u=-320;u<reach+310;u+=160) {
                    int x=s.x(u,0),z=s.z(u,0);
                    if(Math.abs(previous.across(x,z))<1550 && previous.along(x,z)>-1700
                            && previous.along(x,z)<previous.length+1700)continue next;
                }
            }
            for(int u=-320;u<=reach+300;u+=160)for(int v=-610;v<=610;v+=305) {
                int x=s.x(u,v),z=s.z(u,v);
                if(earth.margin(x,z)<.017||zones.fjord(x,z)>.05||rift.weight(x,z)>0
                        ||Ravine.at(zones.routes(),x,z)!=null)continue next;
            }
            result.add(s);
        }
        return List.copyOf(result);
    }

    static Site at(List<Site> sites,int x,int z) {
        for(int i=0;i<sites.size();i++) {
            var s=sites.get(i);
            if(s.divided()) {
                double k=s.divide().scale();
                if(Math.abs(s.relativeX(x))>5400*k || Math.abs(z-s.z)>5400*k)continue;
                double u=s.along(x,z);
                // alpha.105 绝对方块取整误差不能跟着短谷缩小。小扇面按反投影的
                // 顺流 1.6、横向 2 格误差保留边缘，避免漏掉已投影的翼尖。旧山组不扩边。
                boolean narrow=k<.38 && s.valleyScale().passes();
                double pad=narrow?1.6:0;
                if(u> -3400*k-pad && u<4300*k+pad && Math.abs(s.across(x,z))<3150*k+(narrow?2:0))return s;
                continue;
            }
            if(Math.abs(x-s.x)>s.length+1200 || Math.abs(z-s.z)>s.length+1200)continue;
            double u=s.along(x,z);
            if(s.linked()) {
                if(u>=-1550 && u<1750 && Math.abs(s.across(x,z))<1300)return s;
            } else if(u>=-600&&u<s.length+320&&Math.abs(s.across(x,z))<1000)return s;
        }
        return null;
    }
}
