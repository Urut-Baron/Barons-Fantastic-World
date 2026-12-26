package com.baronwu.fantasticworld;

import java.util.Properties;
import static com.baronwu.fantasticworld.HangingValleys.Site;

/** alpha.86 从不同方向横切山腰。比较同一世界、同一座山的真实高度，不依赖雪岩着色。 */
public final class AlpineFacesCheck {
    private static void check(boolean ok,String why) {
        if(!ok)throw new AssertionError(why);
    }

    private static double height(Site s,double a,double b) {
        var r=s.divide();
        return r.profile(s,a*r.scale(),b*r.scale()).floor();
    }

    // 每两度采一列。只统计左右各 18 度内都下降至少 18 格的脊，忽略单侧起伏和细小碎岩。
    // 距离和落差均按山组缩放前的单位计算。跨过 0 度也要连续检查。
    private static int ridges(Site s,int radius) {
        var m=s.relief().massif().main();
        var h=new double[180];
        for(int i=0;i<h.length;i++) {
            double angle=i*Math.TAU/h.length;
            h[i]=height(s,m.a()+radius*Math.cos(angle),m.b()+radius*Math.sin(angle))/s.divide().rise();
            check(Double.isFinite(h[i]),"non-finite face");
        }
        int count=0;
        for(int i=0;i<h.length;i++) {
            double left=h[i],right=h[i];
            boolean crest=true;
            for(int j=1;j<=9;j++) {
                double l=h[(i+h.length-j)%h.length],r=h[(i+j)%h.length];
                if(l>=h[i] || r>h[i]){crest=false;break;}
                left=Math.min(left,l);
                right=Math.min(right,r);
            }
            if(crest && h[i]-Math.max(left,right)>=18)count++;
        }
        return count;
    }

    public static void main(String[] args) {
        var props=new Properties();
        TerrainOptions.DEFAULT.write(props);
        check(TerrainOptions.read(props,true).valley().faces(),"lost saved faces");
        props.remove("alpineFaces");
        var old=TerrainOptions.read(props,true);
        check(old.valley().snowBelts() && !old.valley().faces(),"changed old world");
        check(TerrainOptions.read(props,false).valley().faces(),"missing new default");
        props.setProperty("alpineFaces","false");
        check(TerrainOptions.read(props,false).equals(old),"rollback");
        props.setProperty("alpineFaces","true");
        props.setProperty("alpineSnowBelts","false");
        check(!TerrainOptions.read(props,false).valley().faces(),"missing parent");

        int sites=0,improved=0,before=0,after=0;
        for(int pole:new int[]{16000,32000,64000})for(int seed=0;seed<4;seed++) {
            var geo=new Geography(true,pole,1,1,1,1,1,1);
            var prior=Planet.create(seed,geo,old).valleys();
            // 这里隔离山面算法，要用相同的旧选址比较。alpha.100 的台缘选址另由 AlpineFrontCheck 校验。
            var current=Planet.create(seed,geo,AlpineRimCheck.ring()).valleys();
            check(prior.size()==current.size(),"moved groups");
            for(int i=0;i<current.size();i++) {
                var s=current.get(i);
                var o=prior.get(i);
                var m=s.relief().massif().main();
                check(m.equals(o.relief().massif().main()),"moved peak");
                double a=s.divide().spine(s,m.b());
                check(height(s,a,m.b())==height(o,a,m.b()),"moved saddle");
                int prev=0,now=0;
                for(int radius:new int[]{68,118,174}) {
                    prev+=ridges(o,radius);
                    now+=ridges(s,radius);
                }
                if(now>prev)improved++;
                sites++;
                before+=prev;
                after+=now;
            }
        }
        System.out.printf("alpine faces %d groups, %d improved, prominent ridges %d -> %d%n",
                sites,improved,before,after);
        check(sites>20 && improved>=.8*sites && after>1.5*before,"smooth shoulders");
    }
}
