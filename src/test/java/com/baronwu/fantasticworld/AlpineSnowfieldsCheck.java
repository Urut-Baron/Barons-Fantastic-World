package com.baronwu.fantasticworld;

import java.util.Properties;
import static com.baronwu.fantasticworld.HangingValleys.Site;

/**
 * alpha.112 直接比较缺 alpineSnowfields 的 alpha.111 与新世界，沿用四个公开种子。
 * 测山肩、前景、地表坡度、林带与冰桥支撑。真实方块的净空与树干另在新世界检查。
 */
public final class AlpineSnowfieldsCheck {
    private int groups,peaks,oldFoot,newFoot,oldUpper,newUpper,front,slopes,arches,flows,water;
    private double before,after,lower,oldGrade,newGrade;
    private final int[] samples=new int[2],depth=new int[2];
    private final double[] trees=new double[2];

    private static void check(boolean ok,String message) {
        if(!ok)throw new AssertionError(message);
    }

    private static double height(Site s,double a,double b) {
        double k=s.divide().scale();
        var c=s.divide().profile(s,a*k,b*k);
        return Math.max(c.floor(),c.waterline());
    }

    // 按相同世界坐标取四格跨度的坡度。两版本都包含相同的陡壁和缓坡样区。
    private static double slope(Site s,int x,int z) {
        double dx=CliffProfile.at(s,x+2,z).floor()-CliffProfile.at(s,x-2,z).floor();
        double dz=CliffProfile.at(s,x,z+2).floor()-CliffProfile.at(s,x,z-2).floor();
        return Math.hypot(dx,dz)/4;
    }

    private void measure(Site s,Site old,int pole) {
        var r=s.divide();
        var m=s.relief().massif();
        double k=r.scale();
        check(s.x()==old.x() && s.z()==old.z() && k==old.divide().scale()
                && r.width()==old.divide().width() && r.rise()==old.divide().rise(),"range geometry");
        for(int i=0;i<8;i++) {
            var q=m.peak(i);
            check(q.equals(old.relief().massif().peak(i)),"moved summit");
            check(Math.abs(height(s,q.a(),q.b())-height(old,q.a(),q.b()))<.001,"summit height");
            peaks++;
            // 比较每个峰心外 100 到 240 格的环带。包含靠近雪鞍、相邻侧峰和冰河的方向。
            for(int j=0;j<24;j++)for(int d=100;d<=240;d+=35) {
                double a=q.a()+d*Math.cos(Math.TAU*j/24),b=q.b()+d*Math.sin(Math.TAU*j/24);
                before+=(height(old,a,b)-r.head())/r.rise();
                after+=(height(s,a,b)-r.head())/r.rise();
            }
        }
        for(int a=-1800;a<=0;a+=40)for(int b=-1850;b<=1850;b+=40) {
            double y=(height(old,a,b)-r.head())/r.rise(),h=(height(s,a,b)-r.head())/r.rise();
            if(y>155)oldFoot++;
            if(h>155)newFoot++;
            if(y>555)oldUpper++;
            if(h>555)newUpper++;
        }
        for(int a=-1160;a<826;a+=31)for(int b=-1830;b<1830;b+=34) {
            int x=s.x(a*k,b*k),z=s.z(a*k,b*k);
            var c=CliffProfile.at(s,x,z);
            var prev=CliffProfile.at(old,x,z);
            if(c==null || prev==null || c.waterBasin() || prev.waterBasin())continue;
            double h=(prev.floor()-r.head())/r.rise();
            if(a>0 && Math.abs(b)<1320 && h>88) {
                front++;
                lower+=(prev.floor()-c.floor())/r.rise();
            }
            if(a>=0 || h<104)continue;
            double grade=slope(s,x,z);
            newGrade+=grade;
            oldGrade+=slope(old,x,z);
            slopes++;
            double excess=c.floor()-AlpineClimate.line(s,pole,x,z);
            if(grade>.72 || excess<10 || excess>186 || c.floor()>r.head()+409*r.rise())continue;
            double u=s.along(x,z)/k,v=s.across(x,z)/k;
            double f=SnowShoulder.fold(s,u,v);
            if(Math.abs(f)<.32 || AlpineTraverse.opening(s,u*k,v*k))continue;
            int band=f>0?1:0;
            samples[band]++;
            trees[band]+=SnowShoulder.chance(s,u,v,excess,grade);
            depth[band]+=AlpineClimate.surface(s,x,(int)c.floor(),z,excess,grade,0,0,0,0,1).snow().depth();
        }
        check(old.relief().massif().landmarks(old).ice()==null,"legacy ice bridge");
        var ice=m.landmarks(s).ice();
        if(ice!=null) {
            arches++;
            for(int j=-20;j<=20;j++) {
                double t=j/20.,a=ice.bend(t),b=ice.b()+t*ice.span();
                var slice=ice.column(s,a,b);
                check(slice!=null && slice.snow()-slice.bottom()>=8,"thin ice "+j+" "+slice+" "+ice);
                double floor=height(s,a,b);
                if(Math.abs(j)==20)check(floor>=slice.bottom(),"missing support");
                if(Math.abs(j)<=2)check(slice.bottom()-floor>9,"low bridge");
            }
            var arch=m.landmarks(s).arch();
            if(arch!=null) {
                // alpha.113 不能只看顺谷间距。两个不同高度的桥从正面看仍可能摞在一起。
                check(Math.abs(arch.b()-ice.b())>arch.span()+ice.span()+30,"stacked arches");
                check(arch.span()<=153,"oversized arch");
                for(int end:new int[]{-1,1}) {
                    var foot=arch.column(s,arch.a(),arch.b()+end*arch.span());
                    check(foot!=null && height(s,arch.a(),arch.b()+end*arch.span())>=foot.bottom(),"unseated arch");
                }
                var crown=arch.column(s,arch.a()+13,arch.b());
                check(crown.top()-crown.bottom()>=16 && crown.bottom()-height(s,arch.a()+13,arch.b())>=17,"rock arch gap");
            }
        }
        for(int a=-675;a<=140;a+=5) {
            double b=r.center(s,a,0);
            var c=CascadeValley.water(r,s,a,b);
            var o=CascadeValley.water(old.divide(),old,a,b);
            if(o==null)continue;
            check(c!=null && c.level()==o.level() && c.depth()==o.depth(),"meltwater");
            if(a>=-145)check(c.frost()==o.frost(),"warm valley");
            water++;
        }
        // 主冰流从雪鞍到冰舌始终连续。两股支流在各自汇入主槽前必须出现独立冰芯。
        for(int a=-1120;a<=-580;a+=10) {
            double turn=PeakHeight.fade(a,-1088,-747);
            double b=m.traverse.axis(a)*(1-turn)+turn*r.center(s,a,0);
            check(AlpineGlacier.flow(s,r,a,b).ice()>.9,"disconnected trunk");
        }
        for(int side:new int[]{-1,1}) {
            double max=0;
            for(int v=162;v<=410;v+=7)
                max=Math.max(max,AlpineGlacier.flow(s,r,-1045,m.traverse.axis(-1045)+v*side).ice());
            check(max>.85,"tributary");
            flows++;
        }
        groups++;
    }

    public static void main(String[] args) {
        var p=new Properties();
        TerrainOptions.DEFAULT.write(p);
        check(TerrainOptions.read(p,true).valley().buttresses(),"new arch flag");
        p.remove("alpineButtresses");
        var last=TerrainOptions.read(p,true);
        check(last.valley().snowfields() && !last.valley().buttresses(),"alpha.112");
        check(TerrainOptions.read(p,false).valley().buttresses(),"new default arch");
        var site=Planet.create(487361,Geography.DEFAULT,last).valleys().get(3);
        var oldBridge=site.relief().massif().landmarks(site);
        check(oldBridge.ice().deck()==786 && oldBridge.ice().span()==75 && oldBridge.arch().span()==139,"alpha.112 bridge sites");
        p.remove("alpineSnowfields");
        var old=TerrainOptions.read(p,true);
        check(old.valley().expedition() && !old.valley().snowfields(),"legacy");
        check(TerrainOptions.read(p,false).valley().snowfields(),"new default");
        p.setProperty("alpineSnowfields","true");
        p.setProperty("alpineExpedition","false");
        check(!TerrainOptions.read(p,true).valley().snowfields(),"parent disabled");
        var test=new AlpineSnowfieldsCheck();
        for(long seed:new long[]{487361,0,20261230,12029}) {
            var prev=Planet.create(seed,Geography.DEFAULT,old);
            var now=Planet.create(seed,Geography.DEFAULT,TerrainOptions.DEFAULT);
            check(now.valleys().size()==prev.valleys().size(),"range count");
            for(int i=0;i<now.valleys().size();i++)test.measure(now.valleys().get(i),prev.valleys().get(i),now.pole());
        }
        test.report();
    }

    private void report() {
        System.out.printf("snowfields groups=%d peaks=%d foot=%d..%d upper=%d..%d shoulders=%.2f..%.2f foreground=%d drop=%.2f slope=%d %.3f..%.3f bridges=%d tributaries=%d beds=%d%n",
                groups,peaks,oldFoot,newFoot,oldUpper,newUpper,before/(120*peaks),after/(120*peaks),front,lower/front,
                slopes,oldGrade/slopes,newGrade/slopes,arches,flows,water);
        for(int j=0;j<2;j++)System.out.printf("ridge=%d samples=%d chance=%.5f depth=%.2f%n",j,samples[j],trees[j]/samples[j],(double)depth[j]/samples[j]);
        check(groups>=20 && arches>=5 && flows==2*groups && water>3000,"coverage");
        check(Math.abs(newFoot-oldFoot)<.04*oldFoot && newUpper>oldUpper && after>before && lower/front>12,"silhouette");
        check(Math.abs(oldGrade-newGrade)<.13*oldGrade,"pitch");
        check(samples[0]>500 && samples[1]>500 && trees[1]/samples[1]>3*trees[0]/samples[0],"forest");
        check((double)depth[0]/samples[0]>(double)depth[1]/samples[1],"drift");
    }
}
