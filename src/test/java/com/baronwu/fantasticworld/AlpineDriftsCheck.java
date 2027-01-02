package com.baronwu.fantasticworld;

import java.util.Properties;
import static com.baronwu.fantasticworld.HangingValleys.Site;

/**
 * alpha.114 随 check 运行。固定黄绿临界输入和种子 487361 的低雪坡，
 * 将旧档开关、实际高程变化和材料厚度分别断言，避免只改颜色也能通过。
 */
public final class AlpineDriftsCheck {
    private static void check(boolean ok,String why) {
        if(!ok)throw new AssertionError(why);
    }

    private static int delta(int a,int b) {
        int max=0;
        for(int shift=0;shift<=16;shift+=8)
            max=Math.max(max,Math.abs((a>>shift&255)-(b>>shift&255)));
        return max;
    }

    private static void meadow() {
        int grass=0x9cb5b54d;
        // 同一草色的小幅波动不能在红、绿通道相等时使薄荷色整段消失。
        for(int r=95;r<=254;r++) {
            int a=(grass&0xff00ffff)|(r<<16);
            int left=ValleyWeather.tint(a,1),right=ValleyWeather.tint(a+65536,1);
            check(delta(left,right)<=4 && (left>>>24)==0x9c,"yellow edge "+r);
        }
        check(ValleyWeather.tint(0x953eac,1)==0x953eac,"non-grass");
        check(ValleyWeather.palette(grass,0,1,0,0)==grass,"outside");
        int prev=grass,low=0,high=0;
        for(int y=95;y<=1150;y++) {
            double w=ValleyWeather.meadow(0,0,y,600,1);
            int c=ValleyWeather.palette(grass,w,ValleyWeather.coolness(0,y,600,1),227,981);
            check(delta(prev,c)<=3,"vertical edge "+y);
            if(y==320)low=c;
            if(y==761)high=c;
            prev=c;
        }
        check((high&255)-(low&255)>43 && prev==grass,"missing altitude gradient");
        for(int x=-3100;x<=3300;x++) {
            int c=ValleyWeather.palette(grass,ValleyWeather.meadow(x,20,550,600,1),
                    ValleyWeather.coolness(x,550,600,1),x,221);
            check(delta(prev,c)<=3,"horizontal edge "+x);
            prev=c;
        }
        check(prev==grass,"outside downstream");
    }

    private static double height(Site s,int x,int z) {
        return CliffProfile.at(s,x,z).floor();
    }

    // 四格差分给出近似坡度。这里测预期雪包，不把它当作装饰后读出的方块数。
    private static int depth(Planet p,Site s,int x,int y,int z) {
        double e=AlpineClimate.above(p,s,x,y,z);
        if(e<0)return 0;
        double slope=Math.hypot(height(s,x+2,z)-height(s,x-2,z),height(s,x,z+2)-height(s,x,z-2))/4;
        var pack=AlpineClimate.surface(s,x,y,z,e,slope,0,0,0,0,1).snow();
        check(pack.depth()<=50 && pack.iceStart()<=pack.depth(),"unstable snow");
        return pack.iceStart();
    }

    public static void main(String[] args) {
        meadow();
        var keys=new Properties();
        TerrainOptions.DEFAULT.write(keys);
        check(TerrainOptions.read(keys,true).valley().drifts(),"default flag");
        keys.remove("alpineDrifts");
        var older=TerrainOptions.read(keys,true);
        check(!older.valley().drifts() && older.valley().buttresses(),"lost alpha.113");
        check(TerrainOptions.read(keys,false).valley().drifts(),"default new world");
        keys.setProperty("alpineDrifts","true");
        keys.setProperty("alpineButtresses","false");
        check(!TerrainOptions.read(keys,true).valley().drifts(),"parent disabled");
        var prev=Planet.create(487361,Geography.DEFAULT,older);
        var now=Planet.create(487361,Geography.DEFAULT,TerrainOptions.DEFAULT);
        var old=prev.valleys().get(3);
        var s=now.valleys().get(3);
        int changed=0,before=0,after=0,thin=0;
        double max=0;
        for(int z=5712;z<5840;z+=2)for(int x=61712;x<61840;x+=2) {
            double a=height(old,x,z),b=height(s,x,z);
            check(AlpineClimate.line(old,prev.pole(),x,z)==AlpineClimate.line(s,now.pole(),x,z),"snow line");
            if(b-a>=1)changed++;
            max=Math.max(max,Math.abs(b-a));
            if(depth(prev,old,x,(int)a,z)>=8)before++;
            int d=depth(now,s,x,(int)b,z);
            if(d>=8)after++;
            if(d>0 && d<=4)thin++;
        }
        System.out.printf("drifts raised=%d max=%.2f deep=%d..%d thin=%d%n",changed,max,before,after,thin);
        check(changed>150 && max<24,"relief");
        check(after>before+300 && thin>70,"depth balance");
        // 紧凑山组在峰顶四周原本几乎没有深雪。保留陡壁与主峰原点。
        int rock=0,deep=0;
        for(int z=6678;z<6774;z+=2)for(int x=60890;x<60986;x+=2) {
            int d=depth(now,s,x,(int)height(s,x,z),z);
            if(d==0)rock++;
            if(d>=8)deep++;
        }
        System.out.printf("summit deep=%d bare=%d%n",deep,rock);
        check(deep>100 && rock>100,"summit balance");
    }
}
