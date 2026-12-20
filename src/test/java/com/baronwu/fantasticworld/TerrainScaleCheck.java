package com.baronwu.fantasticworld;

import java.nio.file.Files;
import java.util.Properties;
import java.util.SplittableRandom;

/** alpha.77 由建世界选择写临时配置，重读后比较台面、峰高、山谷水岸及海陆基底。
 * 不访问用户配置或存档。 */
public final class TerrainScaleCheck {
    private static void check(boolean ok,String why) {
        if(!ok)throw new AssertionError(why);
    }
    private static TerrainOptions options(String key,double value) {
        var p=new Properties();
        TerrainOptions.DEFAULT.write(p);
        p.setProperty(key,Double.toString(value));
        return TerrainOptions.read(p,false);
    }
    private static void settings() throws Exception {
        var p=new Properties();
        p.setProperty("plateauSize","0.6");
        p.setProperty("plateauTransition","2.5");
        check(TerrainOptions.read(p,false).equals(TerrainOptions.DEFAULT),"old automatic global config");
        var old=TerrainOptions.read(p,true);
        check(!old.scaled() && old.plateauScale()==.6 && old.transition()==2.5,"old world changed");
        check(TerrainOptions.DEFAULT.plateau().size()==1 && TerrainOptions.DEFAULT.plateauScale()==.5,"neutral size");
        var custom=options("plateauSize",.6);
        check(custom.plateauScale()==.3,"explicit new value");
        p.clear();
        custom.write(p);
        for(String kind:new String[]{"grassland","ocean","rift","mountain","valley","island","archipelago","continent"}) {
            p.setProperty(kind+"Size","1.25");
            p.setProperty(kind+"Height","0.75");
        }
        p.setProperty("plateauHeight","1.2");
        var terrain=TerrainOptions.read(p,false);
        var geo=Geography.read(p,false,Geography.DEFAULT);
        var choice=new AtlasSettings.ClimateChoice(701,1.25,2,terrain,true,geo);
        var preview=AtlasSettings.DEFAULT.withChoice(choice);
        var dir=Files.createTempDirectory("bfw-scale-");
        var path=dir.resolve("test.properties");
        try {
            AtlasSettings.readOrCreate(path,preview,true);
            check(!Files.readString(path).contains("plateauTransition"),"obsolete setting");
            var saved=AtlasSettings.readOrCreate(path,AtlasSettings.DEFAULT,true);
            check(saved.terrain().equals(terrain) && saved.geography().equals(geo),"terrain not saved");
            check(saved.biomeSize()==2 && saved.coldWeight()==1.25 && saved.globeTravel(),"climate not saved");
            check(saved.terrain().plateauScale()==.3,"double migration");
        } finally {
            Files.deleteIfExists(path);
            Files.deleteIfExists(dir);
        }
    }

    private static void coverage() {
        var rng=new SplittableRandom(7701);
        var p=new Properties();
        p.setProperty("plateauSize",".6");
        p.setProperty("plateauTransition","1.5");
        long before=0,after=0,land=0;
        for(int n=0;n<12;n++) {
            long seed=rng.nextLong();
            var old=Planet.create(seed,Geography.DEFAULT,TerrainOptions.read(p,true));
            var now=Planet.create(seed,Geography.DEFAULT,TerrainOptions.DEFAULT);
            check(!now.valleys().isEmpty(),"no mountain valley");
            for(var c:old.zones().centers())before+=c.target();
            for(var c:now.zones().centers()){after+=c.target();land+=c.cells();}
        }
        double ratio=(double)after/before;
        System.out.printf("plateau target %d -> %d of %d cells, ratio %.4f%n",before,after,land,ratio);
        check(ratio>.84 && ratio<.87,"default area");
    }

    private static void valley() {
        var reference=Planet.create(0,Geography.DEFAULT,TerrainOptions.DEFAULT).valleys().getFirst();
        double previousWidth=Double.POSITIVE_INFINITY,previousHeight=0;
        for(double scale:new double[]{.5,1,1.5}) {
            var wide=Planet.create(0,Geography.DEFAULT,options("valleySize",scale)).valleys().getFirst();
            var tall=Planet.create(0,Geography.DEFAULT,options("valleyHeight",scale)).valleys().getFirst();
            check(wide.x()==reference.x() && tall.z()==reference.z(),"valley moved");
            double axis=MountainValley.axis(wide,-160);
            double flank=MountainValley.profile(wide,-160,axis-136).top(540);
            double rise=MountainValley.profile(tall,-160,axis-255).top(540);
            check(flank<previousWidth && rise>previousHeight,"valley axes");
            previousWidth=flank; previousHeight=rise;
            for(int u=440;u<870;u+=15) {
                double v=MountainValley.axis(wide,u);
                var a=MountainValley.profile(reference,u,v);
                var b=MountainValley.profile(wide,u,v);
                var c=MountainValley.profile(tall,u,v);
                check(a.floor()==b.floor() && b.floor()==c.floor() && a.waterline()==b.waterline(),"water moved");
            }
        }
    }

    public static void main(String[] args) throws Exception {
        settings();
        coverage();
        valley();
        var peak=options("mountainHeight",.5);
        var plateau=options("plateauHeight",.5);
        check(TerrainScale.surface(peak,586,1,1)==586 && TerrainScale.surface(peak,1086,1,1)==836,"peak");
        check(TerrainScale.surface(plateau,586,1,1)==351 && TerrainScale.surface(plateau,1086,1,1)==851,"table");
        for(double depth:new double[]{.5,1,1.5})for(double land:new double[]{.5,1,1.5}) {
            int prev=-65;
            for(int y=-64;y<=250;y++) {
                int sample=TerrainScale.sourceY(y,land,depth);
                check(sample>=prev && (y!=63 && y!= -64 || sample==y),"sea or bedrock moved");
                if(depth==1 && land==1)check(sample==y,"default changed");
                prev=sample;
            }
        }
        var rift=Planet.create(2,Geography.DEFAULT,TerrainOptions.DEFAULT).rift();
        var wider=Planet.create(2,Geography.DEFAULT,options("riftSize",1.5)).rift();
        check(rift.strength()>0 && wider.strength()>0 && wider.size()>rift.size(),"rift capped at neutral");
        var p=Planet.create(0,Geography.DEFAULT,TerrainOptions.DEFAULT);
        double[] delta=new double[3];
        var options=new TerrainOptions.Land[]{new TerrainOptions.Land(1.5,1,1),
                new TerrainOptions.Land(1,1.5,1),new TerrainOptions.Land(1,1,1.5)};
        for(int z=-28500;z<28500;z+=180)for(int x=-62000;x<62000;x+=200) {
            if(p.earth().margin(x,z)<.004)continue;
            for(int i=0;i<3;i++)delta[i]=Math.max(delta[i],p.earth().reliefScale(x,z,options[i])-1);
        }
        for(int i=0;i<3;i++)check(delta[i]>.35,"missing land scale "+i);
    }
}
