package com.baronwu.fantasticworld;

import java.util.Properties;

/**
 * alpha.85 复查近岸雪峰、雪线、山腰与旧存档。使用归一化谷地坐标，不依赖某个出生点。
 * 这里只读地形函数。真正的群系、植物和 snowy 状态还要在区块装饰结束后复查。
 */
public final class AlpineBeltCheck {
    private static void check(boolean ok,String why) {
        if(!ok)throw new AssertionError(why);
    }

    public static void main(String[] args) {
        var props=new Properties();
        TerrainOptions.DEFAULT.write(props);
        check(TerrainOptions.read(props,true).valley().snowBelts(),"lost saved snow belts");
        props.remove("alpineSnowBelts");
        var old=TerrainOptions.read(props,true);
        check(old.valley().massifs() && !old.valley().snowBelts(),"old save moved");
        props.setProperty("alpineSnowBelts","false");
        check(TerrainOptions.read(props,false).equals(old),"rollback");
        props.setProperty("alpineSnowBelts","true");
        props.setProperty("alpineMassifs","false");
        check(!TerrainOptions.read(props,false).valley().snowBelts(),"missing parent");
        check(AlpineClimate.temperature(.35,140)<-.8 && AlpineClimate.temperature(-1.1,140)==-1.1
                && AlpineClimate.temperature(.35,-100)==.35,"temperature clamp");

        int sites=0,shoulders=0,cold=0,steep=0,white=0;
        for(int pole:new int[]{16000,32000,64000})for(int seed=0;seed<4;seed++) {
            var geo=new Geography(true,pole,1,1,1,1,1,1);
            var p=Planet.create(seed,geo,AlpineWatershedCheck.previous());
            var before=Planet.create(seed,geo,old);
            check(p.valleys().size()==before.valleys().size(),"layout");
            for(int n=0;n<p.valleys().size();n++) {
                var s=p.valleys().get(n);
                var o=before.valleys().get(n);
                var r=s.divide();
                double k=r.scale();
                sites++;
                for(int side:new int[]{-1,1}) {
                    var crest=AlpineSpur.plan(s,r,side);
                    double u=crest.a()*k,v=crest.b()*k;
                    int x=s.x(u,v),z=s.z(u,v);
                    var top=CliffProfile.at(s,x,z);
                    check(top.floor()>o.divide().profile(o,u,v).floor()+35,"missing forepeak");
                    check(top.floor()>AlpineClimate.line(s,pole,x,z)+90,"forepeak below snowline");
                    check(AlpineClimate.biomeFloor(p,x,z)<top.floor(),"warm peak");
                    check(AlpineClimate.biomeFloor(before,x,z)==Integer.MAX_VALUE,"legacy cold biome");
                    check(AlpineClimate.line(s,2*pole,x,z)>=AlpineClimate.line(s,pole,x,z),"latitude");
                    shoulders++;
                    // 沿谷侧斜面采样，不能只检查最高点。坡脚、岩肩和明暗两侧都需被覆盖。
                    for(int da=-196;da<=196;da+=14)for(int db=-200;db<=200;db+=10) {
                        double a=u+da*k,b=v+db*k;
                        int xx=s.x(a,b),zz=s.z(a,b);
                        var c=CliffProfile.at(s,xx,zz);
                        int y=(int)c.floor();
                        double excess=AlpineClimate.above(p,s,xx,y,zz);
                        if(excess<38)continue;
                        cold++;
                        check(AlpineClimate.biomeFloor(p,xx,zz)<=y,"cold slope uses warm biome");
                        double east=CliffProfile.at(s,xx+5,zz).floor()-CliffProfile.at(s,xx-5,zz).floor();
                        double south=CliffProfile.at(s,xx,zz+5).floor()-CliffProfile.at(s,xx,zz-5).floor();
                        double slope=Math.hypot(east,south)/10;
                        var cover=AlpineClimate.surface(s,xx,y,zz,excess,slope,0,0,0,0,0);
                        check(cover.depth()==0,"green belt on exposed face");
                        if(cover.snow().depth()>0)white++;
                        else if(slope>1)steep++;
                    }
                }
                for(int a=0;a<=3250;a+=25)for(int arm=-1;arm<=1;arm++) {
                    double u=k*a,v=r.axis(s,u,arm);
                    check(r.profile(s,u,v).floor()==o.divide().profile(o,u,v).floor(),"shifted bed");
                    double trail=r.trail(s,u,arm);
                    check(r.profile(s,u,trail).floor()==o.divide().profile(o,u,trail).floor(),"shifted trail");
                    if(a>=1600)check(AlpineClimate.biomeFloor(p,s.x(u,trail),s.z(u,trail))==Integer.MAX_VALUE,
                            "cold override beyond foothills");
                }
            }
        }
        System.out.printf("sites %d shoulders %d cold %d steep rock %d snow %d%n",sites,shoulders,cold,steep,white);
        check(sites>20 && cold>10000 && steep>.12*cold && white>.24*cold,"lost slope contrast");
    }
}
