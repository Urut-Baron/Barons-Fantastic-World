package com.baronwu.fantasticworld;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * alpha.92 第三方群系覆盖权重检查：配置读写语义（新世界默认 4、旧存档缺键 0）与覆盖判定的确定性。
 * 纯文件 IO + 数学判定，不启动服务器；运行方式见 build.gradle 的 runBiomeOverrideCheck。
 */
public final class BiomeOverrideCheck {
    private BiomeOverrideCheck() {}
    private static void check(boolean ok,String why) {if(!ok)throw new AssertionError(why);}

    private static AtlasSettings read(Path dir,Properties p,boolean world) throws Exception {
        Path f=dir.resolve("test-"+world+"-"+System.nanoTime()+".properties");
        if(p!=null) try(var out=Files.newOutputStream(f)) {p.store(out,null);}
        return AtlasSettings.readOrCreate(f,AtlasSettings.DEFAULT,world);
    }

    public static void main(String[] args) throws Exception {
        Path dir=Files.createTempDirectory("bfw-biome-override");
        // 新建文件：全局默认 4；世界配置继承默认值。
        check(read(dir,null,false).biomeOverride()==4,"全局新建应默认覆盖权重 4");
        check(read(dir,null,true).biomeOverride()==4,"新世界继承默认 4");
        // 旧存档缺键：世界读取回退 0（保留第三方群系），全局读取仍 4。
        var old=new Properties();
        old.setProperty("biomeSize","1");
        check(read(dir,old,true).biomeOverride()==0,"旧存档缺键必须回退 0");
        check(read(dir,old,false).biomeOverride()==4,"全局缺键仍默认 4");
        // alpha.103 气候保留独立于原覆盖权重。缺键的旧世界和新建预览必须分开验证。
        check(read(dir,null,true).climateHabitats(),"新世界未继承气候规则");
        check(!read(dir,old,true).climateHabitats() && read(dir,old,false).climateHabitats(),"旧地图改变");
        old.setProperty("climateHabitats","false");
        check(!read(dir,old,false).climateHabitats(),"关闭无效");
        check(ClimateHabitat.matches(false,.6f,true,false,false),"草甸丢失");
        check(ClimateHabitat.matches(true,-.5f,true,false,false),"无标签雪地丢失");
        check(!ClimateHabitat.matches(false,.8f,false,false,false),"干旱群系进草甸");
        check(!ClimateHabitat.matches(false,.9f,true,false,true),"热带森林进高原");
        check(!ClimateHabitat.matches(true,.6f,true,false,false),"暖林进雪山");
        check(!ClimateHabitat.matches(false,.25f,true,true,false),"冻原侵入草甸");
        check(!ClimateHabitat.matches(true,Float.NaN,true,true,false),"异常温度");
        // 显式值与越界。
        var mid=new Properties();
        mid.setProperty("biomeOverrideWeight","2");
        check(read(dir,mid,true).biomeOverride()==2,"显式 2 生效");
        var bad=new Properties();
        bad.setProperty("biomeOverrideWeight","5");
        boolean threw=false;
        try{read(dir,bad,true);}catch(IllegalStateException e){threw=true;}
        check(threw,"越界值必须报错");

        // 覆盖判定：0 全保留、4 全覆盖、中间值确定性成片。
        var geo=new Geography(true,32000,1,1,1,1,1,1);
        var planet=Planet.create(0,geo,TerrainOptions.DEFAULT);
        var saved=AtlasSettings.active;
        try {
            var p0=new Properties();
            p0.setProperty("biomeOverrideWeight","0");
            AtlasSettings.active=read(dir,p0,true);
            for(int x=-2000;x<=2000;x+=137)
                check(!PlateauBiome.overrideThirdParty(planet,x,x/3),"权重 0 不得覆盖第三方群系");
            var p4=new Properties();
            p4.setProperty("biomeOverrideWeight","4");
            AtlasSettings.active=read(dir,p4,true);
            for(int x=-2000;x<=2000;x+=137)
                check(PlateauBiome.overrideThirdParty(planet,x,x/3),"权重 4 必须全覆盖");
            var p2=new Properties();
            p2.setProperty("biomeOverrideWeight","2");
            AtlasSettings.active=read(dir,p2,true);
            int yes=0,no=0;
            for(int x=-4000;x<=4000;x+=97)for(int z=-4000;z<=4000;z+=97) {
                boolean a=PlateauBiome.overrideThirdParty(planet,x,z);
                boolean b=PlateauBiome.overrideThirdParty(planet,x,z);
                check(a==b,"同位置判定必须确定");
                if(a)yes++;else no++;
            }
            check(yes>0 && no>0,"中间权重应成片混合两种结果");
            double share=(double)yes/(yes+no);
            check(share>.25 && share<.75,"权重 2 的覆盖率应接近一半："+share);
            System.out.printf("权重 2 覆盖率 %.3f（yes=%d no=%d）%n",share,yes,no);
        } finally {
            AtlasSettings.active=saved;
        }
        System.out.println("BiomeOverrideCheck 通过");
    }
}