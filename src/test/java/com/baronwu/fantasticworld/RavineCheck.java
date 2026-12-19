package com.baronwu.fantasticworld;

import java.util.Properties;
import java.util.SplittableRandom;

/** 新布局的相对位置、开口、横断面和两岸连通性。不依赖预选的坐标或世界。 */
public final class RavineCheck {
    private static void require(boolean condition,String why) {
        if(!condition)throw new AssertionError(why);
    }

    // 原版的裂谷与弯钩冰刺只在 alpha.68/69 世界继续生成。
    static Geography historical(int pole) {
        var props=new Properties();
        new Geography(true,pole,1,1,1,1,1,1).write(props);
        props.remove("archedCliffs");
        props.remove("curvedFoothills");
        props.setProperty("deepRavines","true");
        return Geography.read(props,true,Geography.LEGACY);
    }

    private static int width(Ravine.Route r,double progress) {
        double u=r.length()*progress;
        int width=0;
        for(int v=-330;v<=330;v++) {
            var c=r.sample(r.x(u,v),r.z(u,v));
            if(c!=null && c.cut()>.5)width++;
        }
        return width;
    }

    private static boolean passage(Ravine.Route r,int sign) {
        for(int u=135;u<r.length()*.57;u+=4) {
            double radius=r.radius(u);
            var c=Ravine.Gallery.at(r.seed(),u,radius*sign,radius,u/r.length(),1);
            if(c==null||c.portal()>3)continue;
            int end=0;
            for(int v=-9;v<112;v++) {
                double side=sign*(radius+v);
                var g=Ravine.Gallery.at(r.seed(),u,side,radius,u/r.length(),1);
                int x=r.x(u,side),z=r.z(u,side);
                if(g.density(x,(int)g.level(),z,580,.45)>=0)break;
                end=v;
            }
            if(end>50)return true;
        }
        return false;
    }

    public static void main(String[] args) {
        var properties=new Properties();
        Geography.DEFAULT.write(properties);
        properties.remove("deepRavines");
        require(!Geography.read(properties,true,Geography.DEFAULT).deepRavines(),"old save");
        require(Geography.read(properties,false,Geography.DEFAULT).curvedFoothills(),"existing global config");
        var random=new SplittableRandom(19887);
        // alpha.69: 历史极距钉住旧地形默认；32000 用新默认（高原 0.6×、过渡 1.5×）检验。
        for(int pole:new int[]{16000,64000,32000}) {
            var options=pole==32000?TerrainOptions.DEFAULT:TerrainOptions.LEGACY;
            int sites=0,routes=0,profiles=0,portals=0;
            for(int i=0;i<32;i++) {
                long seed=random.nextLong();
                var p=Planet.create(seed,historical(pole),options);
                var z=p.zones();
                require(!z.routes().isEmpty(),"missing ravine "+seed);
                require(p.valleys().stream().anyMatch(s->!s.lake()),"missing dry cliff "+seed);
                for(var s:p.valleys()) {
                    sites++;
                    require(z.zone(s.x(),s.z()).range()>.45,"ice outside ridge");
                    require(z.zone(s.x(s.length(),0),s.z(s.length(),0)).plateau()<.3,"ice faces upland "+s);
                }
                for(var r:z.routes()) {
                    routes++;
                    int a=width(r,.09),b=width(r,.44),c=width(r,.82);
                    require(b>a && c>b && c>3*a,"not widening "+r+" "+a+"/"+b+"/"+c);
                    if(z.zone(r.x(),r.z()).plateau()>.83 &&
                            z.zone(r.x(r.length(),0),r.z(r.length(),0)).plateau()<.22)profiles++;
                    for(int sign:new int[]{-1,1})if(passage(r,sign))portals++;
                }
            }
            System.out.printf("pole %d, 32 worlds, %d cliffs, %d routes, %d plateau exits, %d banks with tunnels%n",
                    pole,sites,routes,profiles,portals);
            require(profiles>=routes*.98 && portals>=routes*1.85,"valley continuity");
        }
    }
}
