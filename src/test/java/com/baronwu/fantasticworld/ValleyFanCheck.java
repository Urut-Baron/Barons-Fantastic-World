package com.baronwu.fantasticworld;

import java.util.Properties;
import java.util.SplittableRandom;
import static com.baronwu.fantasticworld.HangingValleys.Site;

/**
 * alpha.83 在实际方块坐标测量弧脊、外展宽度、边界和河道。
 * 直接按旧的局部坐标画图会抵消扇形投影，因此每个测点先转回世界再检查。
 */
public final class ValleyFanCheck {
    private static void check(boolean ok,String why) {
        if(!ok)throw new AssertionError(why);
    }

    // 只消除朝向和整个山组的缩放，不消除扇面弯曲。
    private static double forward(Site s,double a,double b) {
        double k=s.divide().scale();
        return ((s.x(a*k,b*k)-s.x())*s.dx()+(s.z(a*k,b*k)-s.z())*s.dz())/k;
    }
    private static double span(Site s,double a) {
        double k=s.divide().scale(),v=1750*k;
        return Math.hypot(s.x(a*k,v)-s.x(a*k,-v),s.z(a*k,v)-s.z(a*k,-v))/k;
    }

    // 维护提示：在投影后的世界坐标里检查弧度和展宽，避免正反变换同时出错却通过往返测试。
    private static void shape(Planet p,Site s) {
        var r=s.divide();
        double k=r.scale();
        check(r.fan()!=null,"fan not assigned");
        double upper=span(s,-1050),middle=span(s,520),foot=span(s,2400);
        check(upper<middle && middle<foot && foot>upper*1.44,"parallel flanks");
        double summit=forward(s,r.spine(s,0),0);
        for(int side:new int[]{-1,1}) {
            double b=side*1850;
            check(summit-forward(s,r.spine(s,b),b)>430,"straight crest");
            check(2400-forward(s,2400,b)>1000,"straight foot");
        }
        // 弯曲后的角点和两翼不能越过选址时保留的半径，也不能被旧的方框截断。
        for(int a=-3390;a<4300;a+=63)for(int b=-3140;b<=3140;b+=71) {
            int x=s.x(a*k,b*k),z=s.z(a*k,b*k);
            check(Math.hypot(x-s.x(),z-s.z())<5310*k,"outside land reserve");
            check(HangingValleys.at(p.valleys(),x,z)==s,"wing lost");
            double u=s.along(x,z),v=s.across(x,z);
            check(Math.abs(u-a*k)<1.6 && Math.abs(v-b*k)<2,"projection drift");
            check(s.x(u,v)==x && s.z(u,v)==z,"round trip");
        }
        // alpha.103 对投影取整后的实地方块验水。干谷在汇口前不应凭空填水。
        for(int arm=-1;arm<=1;arm++)for(int a=-470;a<=3100;a+=13) {
            double v=r.axis(s,a*k,arm);
            int x=s.x(a*k,v),z=s.z(a*k,v);
            var c=CliffProfile.at(s,x,z);
            if(r.runoff()!=null && !r.runoff().wet(arm)) {
                if(a<1100)check(c!=null && !c.waterBasin(),"wet dry valley");
                continue;
            }
            check(c!=null && c.waterBasin() && c.floor()<c.waterline(),"dry channel");
        }
    }

    public static void main(String[] args) {
        var props=new Properties();
        TerrainOptions.DEFAULT.write(props);
        check(TerrainOptions.read(props,true).valley().fan(),"saved layout");
        props.remove("valleyFan");
        check(!TerrainOptions.read(props,true).valley().fan(),"old save moved");
        check(TerrainOptions.read(props,false).valley().fan(),"new world not enabled");
        props.setProperty("valleyFan","false");
        var old=TerrainOptions.read(props,false);
        check(old.valley().cascades() && !old.valley().fan(),"rollback");
        props.setProperty("valleyFan","true");
        props.setProperty("cascadeValleys","false");
        check(!TerrainOptions.read(props,false).valley().fan(),"inactive cascades");
        var rng=new SplittableRandom(8301);
        for(int pole:new int[]{16000,32000,64000}) {
            int count=0;
            for(int i=0;i<5;i++) {
                var p=Planet.create(rng.nextLong(),new Geography(true,pole,1,1,1,1,1,1),TerrainOptions.DEFAULT);
                for(var s:p.valleys()){shape(p,s);count++;}
            }
            check(count>0,"no mountain groups");
            System.out.println("valley fan pole "+pole+" groups "+count);
        }
    }
}
