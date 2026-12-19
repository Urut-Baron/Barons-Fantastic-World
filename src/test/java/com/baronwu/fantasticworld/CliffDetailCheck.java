package com.baronwu.fantasticworld;

import java.util.ArrayDeque;
import static com.baronwu.fantasticworld.HangingValleys.Site;

/** 在方块格上检查单段浮空岩道、冰刺直径、尖端与附着点。 */
public final class CliffDetailCheck {
    private static void check(boolean ok,String message) {
        if(!ok)throw new AssertionError(message);
    }

    private static int spires(Site site) {
        int melt=0;
        var spires=FrostSpire.plan(site,.61);
        check(spires.equals(FrostSpire.plan(site,.61)),"unstable plan");
        check(spires.size()==10,"one blade per root");
        int[] index={0,0,0};
        for(var f:spires) {
            int i=index[f.tier()]++;
            double oldR=39*(.91+.15*Planet.point(i,10,site.seed()));
            check(Math.abs(f.radius()-oldR*2)<1e-6,"diameter");
            check(f.length()>=227&&f.length()<=363,"length");
            if(f.tier()==0)check(f.elevation(1)<f.elevation(.55),"low curve");
            var hook=CliffProfile.at(site,f.lampX(),f.lampZ());
            check(f.slice(hook)!=null,"chain misses root");
            if(!f.melt())continue;
            check(f.tier()==0,"wrong melt tier");
            var tip=CliffProfile.at(site,f.tipX(),f.tipZ());
            var cut=f.slice(tip);
            check(cut!=null&&cut.bottom()>tip.floor(),"tip in rock "+site+" "+tip);
            check(tip.bridge()==0,"drip over bridge");
            if(site.lake())check(tip.floor()<tip.waterline()&&cut.bottom()>tip.waterline(),"dry lake");
            melt++;
        }
        check(melt==1,"melt count");
        return spires.size();
    }

    private static int floating(Site site) {
        var route=CliffTrail.plan(site);
        int x0=site.x(route.distance(),route.center()),z0=site.z(route.distance(),route.center());
        final int width=282;
        int[] tops=new int[width*width];
        int count=0,start=0;
        for(int a=1;a<width-1;a++)for(int b=1;b<width-1;b++){
            int x=x0+a-width/2,z=z0+b-width/2;
            var shelf=route.floating(site.along(x,z),site.across(x,z));
            if(shelf==null)continue;
            start=b*width+a;
            tops[start]=shelf.top();
            count++;
            if((count&31)==0)
                check(CliffProfile.at(site,x,z).top(990)<shelf.top()-shelf.depth(),"grounded arc");
        }
        int total=count;
        check(total>800,"too small");
        var queue=new ArrayDeque<Integer>();
        queue.add(start);
        tops[start]=-tops[start];
        int[] dirs={-1,1,width,-width};
        while(!queue.isEmpty()){
            int k=queue.remove();
            count--;
            for(int d:dirs) {
                int next=k+d;
                if(tops[next]>0&&Math.abs(tops[next]+tops[k])<=3) {
                    queue.add(next);
                    tops[next]=-tops[next];
                }
            }
        }
        check(count==0,"detached fragments "+count+" "+site);
        return total;
    }

    public static void main(String[] args) {
        int total=0,blades=0,points=0;
        for(int i=0;i<32;i++) {
            long seed=i==1?667:i==2?1162177667426015554L:i;
            var sites=Planet.create(seed,Geography.DEFAULT,TerrainOptions.DEFAULT).valleys();
            for(var site:sites) {
                total++;
                blades+=spires(site);
                points+=floating(site);
            }
        }
        check(total>0,"no sites");
        System.out.printf("sites=%d blades=%d connected shelf columns=%d%n",total,blades,points);
    }
}
