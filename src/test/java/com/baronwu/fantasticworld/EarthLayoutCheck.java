package com.baronwu.fantasticworld;

import java.util.Properties;
import java.util.SplittableRandom;

/**
 * alpha.49 直接调用游戏的海陆算法，检查球面面积、极地完整性、换日线和配置兼容。
 * 可传入任意长整型作为测试序列起点。失败时保留出错的实际世界种子。
 */
public final class EarthLayoutCheck {
    private static void require(boolean pass, long seed, String message) {
        if (!pass) throw new AssertionError("seed="+seed+" "+message);
    }
    private static double share(EarthLayout layout, int pole) {
        // 与校准点错开，按纬度余弦加权。
        double land=0, total=0;
        for(int j=0;j<128;j++) {
            double lat=(j+.5)/64-1;
            double weight=Math.cos(Math.PI/2*lat);
            for(int i=0;i<256;i++) {
                if(layout.margin((int)((i+.5)*pole/64-2*pole),(int)(lat*pole))>=0) land+=weight;
                total+=weight;
            }
        }
        return land/total;
    }
    public static void main(String[] args) {
        long start=args.length>0?Long.parseLong(args[0]):new SplittableRandom().nextLong();
        System.out.println("sequence="+start);
        var random=new SplittableRandom(start);
        double min=1,max=0;
        int north=0;
        for(int n=0;n<64;n++) {
            long seed=random.nextLong();
            Geography geo=Geography.DEFAULT;
            int d=geo.pole();
            Planet planet=Planet.create(seed,geo,TerrainOptions.DEFAULT);
            var earth=planet.earth();
            double value=share(earth,d);
            min=Math.min(min,value); max=Math.max(max,value);
            require(Math.abs(value-.30)<.02,seed,"area="+value);
            require(earth.margin(0,0)>0 && earth.margin(planet.rift().x(),planet.rift().z())>0,seed,"origin or rift offshore");
            var climate=planet.marine();
            double dry=1,moist=0;
            for(int i=0;i<256;i++) {
                int x=(i-128)*d/64;
                double sea=climate.influence(x,0);
                require(sea==climate.influence(x+4*d,0),seed,"marine seam");
                require(climate.temperature(x,480,0,.8)==.8,seed,"peak cooling");
                if(earth.margin(x,0)>0) {
                    dry=Math.min(dry,sea);
                    moist=Math.max(moist,sea);
                }
            }
            require(moist>dry,seed,"marine gradient");
            boolean fullNorth=true,fullSouth=true;
            // alpha.69: 极地采样步长随极距缩放，保持约最内 5% 纬度覆盖（64000 时即原 9 格）。
            int polarStep=Math.max(1,d/7111);
            for(int i=0;i<360;i++) {
                int x=random.nextInt(-2*d,2*d), z=random.nextInt(-d,d);
                require(earth.margin(x,z)==earth.margin(x+4*d,z),seed,"longitude");
                fullNorth &= earth.margin(x,-d+i*polarStep)>0;
                fullSouth &= earth.margin(x,d-i*polarStep)>0;
            }
            require(fullNorth || fullSouth,seed,"polar cap");
            if(fullNorth) north++;
        }
        System.out.println("64 seeds min="+min+" max="+max+" north="+north);
        for(double w:new double[]{.25, .5,1,2,4}) {
            var test=new EarthLayout(start,Geography.DEFAULT,w,1);
            // alpha.69: 按布局自身极距采样，避免默认极距变化后高纬度被当作界外。
            double actual=share(test,Geography.DEFAULT.pole());
            System.out.println("oceanWeight="+w+" land="+actual);
            require(Math.abs(actual-EarthLayout.landShare(w))<.02,start,"ocean weight");
        }
        var p=new Properties();
        require(!Geography.read(p,true,Geography.DEFAULT).earth(),start,"legacy world");
        var custom=new Geography(true,32000,2,1.5,0,.5,3,1.25);
        custom.write(p);
        require(custom.equals(Geography.read(p,true,Geography.DEFAULT)),start,"round-trip");
        var isolated=new EarthLayout(start,custom,1,1);
        var disabled=new EarthLayout(start,new Geography(true,32000,2,1.5,0,2,0,.25),1,1);
        for(int i=0;i<500;i++) {
            int x=random.nextInt(-64000,64000), z=random.nextInt(-32000,32000);
            require(isolated.margin(x,z)==disabled.margin(x,z),start,"island switch");
        }
    }
}
