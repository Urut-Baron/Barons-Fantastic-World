package com.baronwu.fantasticworld;

import java.util.Properties;

/**
 * alpha.65 独立几何检查。遍历多种子选址，沿谷轴检查岩顶、悬挑、湖岸和峡谷接缝。
 * 只覆盖旧式汇水网布局的支谷；alpha.68 新布局冰崖由 CliffDetailCheck 检验。
 * 不加载游戏，不替代 NeoForge 完整区块验证。
 */
public final class HangingValleyCheck {
    // alpha.69 前的历史默认极距。旧版选址回归钉住它，新默认由 CliffDetailCheck 覆盖。
    private static final Geography HISTORICAL=new Geography(true,64000,1,1,1,1,1,1);
    private static void check(boolean ok,String message) {if(!ok)throw new AssertionError(message);}
    public static void main(String[] args) {
        var flags=new Properties();
        Geography.DEFAULT.write(flags);
        check(Geography.read(flags,true,Geography.LEGACY).hangingValleys(),"new world");
        flags.remove("hangingValleys");
        var old=Geography.read(flags,true,Geography.DEFAULT);
        check(Planet.create(0,old,TerrainOptions.DEFAULT).valleys().isEmpty(),"old world");
        var normal=TerrainOptions.LEGACY;
        var off=new TerrainOptions(normal.plateau(),normal.grassland(),new TerrainOptions.Band(0,1),normal.ocean(),normal.rift(),normal.transition());
        check(Planet.create(0,Geography.DEFAULT,off).valleys().isEmpty(),"disabled mountains");
        // 校验升级时的旧版支谷选址与汇入点。
        var legacy=new Properties();
        HISTORICAL.write(legacy);
        legacy.remove("deepRavines");
        var before=Geography.read(legacy,true,HISTORICAL);
        int total=0, lakes=0, worlds=0;
        for(int n=0;n<32;n++) {
            long seed=n==1?667:n==2?1162177667426015554L:n;
            var p=Planet.create(seed,before,normal);
            if(!p.valleys().isEmpty())worlds++;
            for(var s:p.valleys()) {
                total++;
                if(s.lake())lakes++;
                check(p.zones().zone(s.x(),s.z()).range()>.35,"ridge");
                int tx=s.x(s.length(),0),tz=s.z(s.length(),0);
                check(p.zones().section(tx,tz).floor()>.87,"outlet");
                check(CliffProfile.at(s,s.x(s.length()+310,0),s.z(s.length()+310,0))==null,"end");
                int x=s.x(CliffProfile.front(s,0)-25,0),z=s.z(CliffProfile.front(s,0)-25,0);
                var c=CliffProfile.at(s,x,z);
                double top=c.top(1050);
                int y=(int)((top+c.floor())/2);
                check(c.density(x,y,z,top,.45)<0,"air under shelf");
                check(c.density(x,(int)top-10,z,top,.45)>0,"roof");
                check(c.density(x,(int)c.floor()-1,z,top,.45)>0,"floor");
                for(int u=0;u<s.length();u+=32) {
                    var center=CliffProfile.at(s,s.x(u,0),s.z(u,0));
                    check(center!=null && center.floor()>64 && center.top(1000)<=1000,"valley");
                }
                if(s.lake()) {
                    var basin=CliffProfile.at(s,s.x(202,0),s.z(202,0));
                    check(basin.floor()<basin.waterline()-40,"lake");
                    for(int i=0;i<96;i++) {
                        double angle=i*Math.PI/48;
                        double u=202+299*Math.cos(angle),v=208*Math.sin(angle);
                        var bank=CliffProfile.at(s,s.x(u,v),s.z(u,v));
                        check(bank.floor()>bank.waterline(),"bank "+seed);
                    }
                }
            }
        }
        check(worlds>20&&lakes>0&&total>lakes,"distribution");
        System.out.printf("hanging valleys worlds=%d/32 sites=%d lakes=%d ravines=%d%n",worlds,total,lakes,total-lakes);
    }
}