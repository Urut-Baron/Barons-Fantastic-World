package com.baronwu.fantasticworld;

import java.util.Properties;
import java.util.SplittableRandom;
import static com.baronwu.fantasticworld.HangingValleys.Site;

/**
 * alpha.100 单侧山系验收。台缘选址、三谷局部剖面和最后混合的分区都要检查。
 * 不把旧环山、峡湾、海岸或其他大陆计为新主脊上的断口。
 */
public final class AlpineFrontCheck {
    private static void check(boolean ok,String why) {
        if(!ok)throw new AssertionError(why);
    }

    private static void settings() {
        var p=new Properties();
        TerrainOptions.DEFAULT.write(p);
        check(TerrainOptions.read(p,true).equals(TerrainOptions.DEFAULT),"lost terrain settings");
        p.remove("alpineFront");
        check(TerrainOptions.read(p,true).equals(AlpineRimCheck.ring()),"changed old ring");
        check(TerrainOptions.read(p,false).valley().front(),"global missing front");
        p.remove("alpineRim");
        var prior=TerrainOptions.read(p,true);
        check(!prior.valley().rim() && !prior.valley().front() && prior.aeolianStructures(),"changed alpha.99");
        p.setProperty("alpineFront","true");
        check(TerrainOptions.read(p,true).equals(prior),"ignored parent setting");
    }

    // 八邻域洪泛。只问山组接入是否把原有的最大连续山带切碎，允许真实海岸分隔山带。
    private static double largest(boolean[] field,int w) {
        int[] queue=new int[field.length];
        int total=0,biggest=0;
        for(int i=0;i<field.length;i++)if(field[i]) {
            field[i]=false;
            int n=1;
            queue[0]=i;
            for(int j=0;j<n;j++) {
                int cell=queue[j];
                for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++) {
                    int x=cell%w+dx, z=cell/w+dz;
                    if(x<0 || x>=w || z<0 || z>=w || !field[z*w+x])continue;
                    field[z*w+x]=false;
                    queue[n++]=z*w+x;
                }
            }
            total+=n;
            biggest=Math.max(biggest,n);
        }
        check(total>100,"missing mountain range");
        return biggest/(double)total;
    }

    private static void connectivity(Planet p) {
        var z=p.zones();
        var center=z.centers().stream().max(java.util.Comparator.comparingInt(ReliefZones.Center::cells)).orElseThrow();
        int w=400,step=p.pole()/500;
        boolean[] before=new boolean[w*w],after=new boolean[w*w];
        for(int i=0;i<after.length;i++) {
            int x=center.x()+(i%w-w/2)*step,v=center.z()+(i/w-w/2)*step;
            before[i]=z.edge().zone(x,v,z.aspect(x,v),z.fjord(x,v),true,true).range()>.45;
            after[i]=z.zone(x,v).range()>.45;
        }
        double a=largest(before,w),b=largest(after,w);
        check(b>=a-.08,"fan disconnected from ridge "+a+" -> "+b);
    }

    private int back,rear,edge,peaks,groups,saddles,cold,wide,sections,open,banks,highSides;

    private void sample(Planet p) {
        var z=p.zones();
        for(int x=-2*p.pole();x<2*p.pole();x+=87)for(int v=-p.pole();v<p.pole();v+=87) {
            if(Math.abs(z.edge().crestOffset(x,v))>200 || z.fjord(x,v)>.04 || p.earth().cachedMargin(x,v)<.06)continue;
            var q=z.zone(x,v);
            if(z.aspect(x,v)<-.2) {
                back++;
                if(q.range()>.25)rear++;
            }
            // 谷口内用下方局部山脊曲线测量，不能拿直穿谷底的旧台缘来量鞍部。
            if(z.aspect(x,v)>.44 && HangingValleys.at(p.valleys(),x,v)==null) {
                edge++;
                if(q.range()>.58 && z.lift(x,v,0)>530)peaks++;
            }
        }
        for(var s:p.valleys()) {
            groups++;
            var r=s.divide();
            double k=r.scale();
            check(s.front() && z.aspect(s.x(),s.z())>.21,"rear mountain");
            for(int b=-2400;b<=2400;b+=8) {
                double a=r.rim().axis(s,r,b);
                int x=s.x(a*k,b*k),v=s.z(a*k,b*k);
                var c=CliffProfile.at(s,x,v);
                check(c!=null,"missing shoulder");
                double top=c.top(PeakHeight.balanced(86+z.lift(x,v,0),1));
                check(top>r.head()+170*r.rise(),"low divide "+b);
                saddles++;
                if(Math.abs(b)<=1900){
                    check(top>AlpineClimate.line(s,p.pole(),x,v),"grassy pass "+b);
                    cold++;
                }
            }
            crossSections(s);
        }
    }

    private void crossSections(Site s) {
        var r=s.divide();
        double k=r.scale();
        for(int a=225;a<1240;a+=17) {
            if(Math.abs(a-CascadeValley.upper(0))<120)continue;
            double mid=r.center(s,a,0);
            var water=CascadeValley.water(r,s,a,mid);
            double left=RiverPlain.meadow(s,r,a,mid-142);
            double right=RiverPlain.meadow(s,r,a,mid+142);
            sections++;
            if(Math.abs(left-right)>72)wide++;
            for(int side=-1;side<=1;side+=2) {
                double low=r.profile(s,a*k,(mid+66*side)*k).floor()-water.level();
                double shoulder=r.profile(s,a*k,(mid+347*side)*k).floor()-water.level();
                banks++;
                if(low>=0 && low<13)open++;
                if(shoulder>74)highSides++;
            }
        }
    }

    public static void main(String[] args) {
        settings();
        var test=new AlpineFrontCheck();
        var random=new SplittableRandom(961226);
        for(int i=0;i<8;i++) {
            var p=Planet.create(random.nextLong(),new Geography(true,i%2==0?32000:16000,1,1,1,1,1,1),TerrainOptions.DEFAULT);
            connectivity(p);
            test.sample(p);
        }
        System.out.printf("front groups=%d back=%d/%d high-front=%d/%d saddle=%d snowline=%d uneven=%d/%d bank=%d/%d wall=%d%n",
                test.groups,test.rear,test.back,test.peaks,test.edge,test.saddles,test.cold,test.wide,test.sections,test.open,test.banks,test.highSides);
        check(test.back>1000 && test.rear<.01*test.back,"ring closed again");
        check(test.edge>300 && test.peaks>.90*test.edge && test.groups>15,"weak mountain front");
        check(test.wide>.38*test.sections && test.open>.96*test.banks && test.highSides>.30*test.banks,"valley shape");
    }
}
