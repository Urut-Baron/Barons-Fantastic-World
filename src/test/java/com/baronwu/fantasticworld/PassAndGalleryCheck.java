package com.baronwu.fantasticworld;

import java.util.HashSet;
import java.util.Properties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import static com.baronwu.fantasticworld.HangingValleys.Site;

/**
 * alpha.105 比较同种子缺键存档和新建世界。以实地扇面验证补谷、预览、主瀑、分汊和结构避让。
 * 风蚀部分检查剖面的双向开口与横路；实际轨道、植被、流体另在独立世界读区块。
 */
public final class PassAndGalleryCheck {
    private static void check(boolean ok,String note) {if(!ok)throw new AssertionError(note);}
    private int groups,added,centers,covered,branches,shafts,exits;
    private double highest,lowest=Double.MAX_VALUE;

    static TerrainOptions prior() {
        var p=new Properties();
        TerrainOptions.DEFAULT.write(p);
        p.remove("alpinePasses");
        p.remove("aeolianGalleries");
        var old=TerrainOptions.read(p,true);
        check(!old.valley().passes() && old.valley().runoff() && !old.useGalleries() && old.useGardens(),"old save");
        check(TerrainOptions.read(p,false).equals(TerrainOptions.DEFAULT),"global migration");
        return old;
    }

    private void channel(Planet p,Site s) {
        var r=s.divide();
        double k=r.scale(),b=r.center(s,CascadeValley.FINAL,0);
        double lip=CascadeValley.lip(r,s,b);
        check(lip+10<CascadeValley.lip(r,s,b-94) && lip+10<CascadeValley.lip(r,s,b+94),"convex lip");
        // alpha.105 小谷口也保留至少四格岩槛，主帘和两翼不能再齐平。
        var flow=r.runoff();
        check(flow.bench(s,b)*k>=3.9999,"vanished bench");
        check(flow.lowerShare(s,b)>flow.lowerShare(s,b-64) && flow.lowerShare(s,b)>flow.lowerShare(s,b+64),"flat wings");
        var top=Meltwater.at(r,s,lip+.01,b);
        var base=Meltwater.at(r,s,lip+r.runoff().bench(s,b)+.01,b);
        int drop=top.fall()-base.level();
        check(drop>=83 && top.fall()>top.level() && base.fall()>base.level(),"small curtain "+drop);
        highest=Math.max(highest,drop);
        lowest=Math.min(lowest,drop);
        int prev=Integer.MAX_VALUE;
        for(int u=-475;u<=3120;u+=3) {
            double v=r.center(s,u,0);
            var water=Meltwater.at(r,s,u,v);
            check(water!=null && water.bank()<.52 && water.level()<=prev,"trunk "+s.seed()+" "+u);
            prev=water.level();
            if(u%15==2) {
                int x=s.x(u*k,v*k),z=s.z(u*k,v*k);
                var profile=CliffProfile.at(s,x,z);
                check(profile!=null && profile.waterBasin() && profile.floor()<profile.waterline(),"dry at "+x+","+z);
                if(u>100 && u<2600)check(GlobeTile.passShade(p,x,z,84)>.4,"map lost valley");
            }
        }
        for(int a:new int[]{2275,2875}) {
            int threads=0;
            boolean wet=false;
            for(int d=-115;d<=115;d++) {
                var w=Meltwater.at(r,s,a,r.center(s,a,0)+d);
                boolean now=w!=null && w.bank()<.77;
                if(now && !wet)threads++;
                wet=now;
            }
            if(threads>=2)branches++;
        }
        int x=s.x((lip+1)*k,b*k),z=s.z((lip+1)*k,b*k);
        check(WaterClearance.intersects(p,new BoundingBox(x-5,top.level()-8,z-5,x+5,top.level()+9,z+5)),"wet lodge");
        check(!WaterClearance.intersects(p,new BoundingBox(x-2,top.fall()+12,z-2,x+2,top.fall()+24,z+2)),"bridge");
        check(!WaterClearance.intersects(p,new BoundingBox(x-3,25,z-3,x+3,51,z+3)),"mine");
    }

    private void desert(Planet p) {
        var d=p.zones().aeolian().getFirst();
        for(int i=d.x()/64-7;i<=d.x()/64+7;i++)for(int j=d.z()/64-7;j<=d.z()/64+7;j++) {
            var a=AeolianMesa.site(d,i,j);
            if(a==null)continue;
            var c=AeolianMesa.section(d,p,a.x(),a.z());
            if(c==null || c.mine()==null || c.blend()!=1)continue;
            boolean east=Math.abs(a.sin())>Math.abs(a.cos());
            int reach=(int)(a.depth()*.78);
            for(int n=-reach;n<=reach;n++) {
                int x=a.x()+(east?n:0),z=a.z()+(east?0:n);
                var col=AeolianMesa.section(d,p,x,z);
                check(col!=null,"mine margin");
                for(int y=1;y<=3;y++)check(col.density((int)col.floor()+y,.45)<0,"blocked gallery "+x+","+z);
            }
            shafts++;
        }
        for(int v=-(int)d.radius()/2;v<d.radius()/2;v++) {
            double u=.16*d.radius()*Planet.point(1,3,d.seed()^10520)+34*Math.sin(v/128.);
            int x=d.x()+(int)Math.round(d.cos()*u-d.sin()*v);
            int z=d.z()+(int)Math.round(d.sin()*u+d.cos()*v);
            var c=AeolianMesa.sample(d,x,z);
            check(c.wall()==0 && c.table()==0,"blocked side passage");
            exits++;
        }
    }

    void sample(long seed,int pole) {
        var geo=new Geography(true,pole,1,1,1,1,1,1);
        var p=Planet.create(seed,geo,TerrainOptions.DEFAULT);
        var old=Planet.create(seed,geo,prior());
        groups+=p.valleys().size();
        added+=p.valleys().size()-old.valleys().size();
        var ids=new HashSet<Integer>();
        int i=0;
        for(var s:p.valleys()) {
            boolean fresh=i>=old.valleys().size();
            if(!fresh) {
                var orig=old.valleys().get(i);
                check(orig.x()==s.x() && orig.z()==s.z() && orig.dx()==s.dx() && orig.length()==s.length(),"moved group");
                check(CascadeValley.last(orig)==.098,"old falls");
            }
            int id=p.zones().continent(s.x(),s.z());
            if(fresh)check(id>0 && !ids.contains(id) && p.zones().aspect(s.x(),s.z())>.21,"duplicate or back");
            ids.add(id);
            int shift=s.relief().wrap();
            if(shift!=0)check(s.relativeX(s.x()+shift)==0 && Math.abs(s.along(s.x()+shift,s.z()))<.01,"longitude seam");
            channel(p,s);
            i++;
        }
        centers+=p.zones().centers().size();covered+=ids.size();
        System.out.printf("%d/%d old=%d new=%d covered=%d/%d%n",seed,pole,old.valleys().size(),p.valleys().size(),ids.size(),p.zones().centers().size());
        if(seed==0 && pole==16000)check(ids.size()==3 && old.valleys().size()==1,"two missing passes");
        if(seed==20261227 && pole==32000) {
            // 来自独立测试世界的神殿。预选在 Y64，实际贴地后移动到 Y157，旧判定漏过潭沿。
            var temple=new BoundingBox(11344,64,2832,11364,78,2852);
            check(!WaterClearance.intersects(p,temple),"fixed underground box");
            check(WaterClearance.intersects(p,temple,true),"moving pyramid on pool");
            check(WaterClearance.intersects(p,new BoundingBox(11344,157,2832,11364,171,2852)),"final pyramid");
            check(!WaterClearance.intersects(p,new BoundingBox(0,64,0,20,78,20),true),"unrelated land");
        }
        if(pole==32000)desert(p);
    }

    // alpha.105 来自扩展抽样的两个漏谷种子。核对陆岸的小山组、实地谷底和预览是否一致。
    private static void coast(long seed,int pole) {
        var p=Planet.create(seed,new Geography(true,pole,1,1,1,1,1,1),TerrainOptions.DEFAULT);
        var ids=new HashSet<Integer>();
        boolean small=false;
        for(var site:p.valleys()) {
            ids.add(p.zones().continent(site.x(),site.z()));
            var ridge=site.divide();
            double k=ridge.scale();
            if(k>.321)continue;
            small=true;
            double b=ridge.center(site,1400,0);
            int x=site.x(1400*k,b*k),z=site.z(1400*k,b*k);
            var cliff=CliffProfile.at(site,x,z);
            check(cliff!=null && cliff.waterBasin() && cliff.floor()<cliff.waterline(),"dry coast "+seed);
            check(GlobeTile.passShade(p,x,z,84)>.4,"missing coastal valley "+seed);
        }
        check(small && ids.size()==p.zones().centers().size(),"incomplete coast "+seed);
    }

    // alpha.105 对照新世界 487361 的水帘和紧邻它的干岩缝。岩脚抬高时不得截断下落水或堵住观景点。
    private static void plungePool() {
        var p=Planet.create(487361,Geography.DEFAULT,TerrainOptions.DEFAULT);
        var site=p.valleys().getFirst();
        var rock=CliffProfile.at(site,3171,891);
        var pool=CliffProfile.at(site,3187,886);
        check(rock.shore()>1 && rock.floor()>pool.waterline()+28,"flat rock between falls");
        check(pool.waterBasin() && pool.floor()<pool.waterline(),"filled plunge pool");
        var view=TerrainLocator.fallsView(site);
        var bank=CliffProfile.at(site,view.x(),view.z());
        check(bank.shore()>1 && Math.abs(bank.floor()-pool.waterline())<12,"wet viewpoint");
        float pitch=TerrainLocator.fallsPitch(site,view);
        check(pitch< -17 && pitch> -45,"missed upper curtain");
    }

    public static void main(String[] args) {
        plungePool();
        coast(-5259302054055421030L,16000);
        coast(6328070692593786835L,32000);
        // alpha.105 同一板块的凹处比凸缘积雪厚，陡壁不应无限堆高。
        int[] h=new int[9];
        for(int x=-32;x<=32;x++) {
            h[4]=-20;
            int hollow=SnowFold.layers(487361,x,11,h,4,3);
            h[4]=20;
            int crest=SnowFold.layers(487361,x,11,h,4,3);
            check(hollow>crest && hollow<=8 && crest>=1,"snow profile");
        }
        var test=new PassAndGalleryCheck();
        for(long seed:new long[]{0,1,2,20261227,-74,6900566537316211981L})
            for(int pole:new int[]{16000,32000})test.sample(seed,pole);
        System.out.printf("groups=%d extra=%d plateau=%d/%d falls=%.0f..%.0f splits=%d/%d mine=%d exit=%d%n",
                test.groups,test.added,test.covered,test.centers,test.lowest,test.highest,test.branches,2*test.groups,test.shafts,test.exits);
        check(test.covered==test.centers && test.added>=39 && test.branches>=test.groups*1.85 && test.shafts>24,"scarce features");
    }
}
