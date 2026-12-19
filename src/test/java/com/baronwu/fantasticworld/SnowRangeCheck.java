package com.baronwu.fantasticworld;

import java.util.Properties;
import java.util.SplittableRandom;

/**
 * alpha.72 对照同一山带在不同世界尺度下的短距离起伏。按相同坡度与气候样本比较新旧雪田，
 * 检查林线、背风积雪及观景点。实际方块覆盖度另在 NeoForge 世界中核实。
 */
public final class SnowRangeCheck {
    private static void check(boolean ok,String why) {
        if(!ok)throw new AssertionError(why);
    }

    public static void main(String[] args) {
        var props=new Properties();
        Geography.DEFAULT.write(props);
        check(Geography.read(props,true,Geography.LEGACY).snowyRanges(),"save");
        props.remove("snowyRanges");
        var legacy=Geography.read(props,true,Geography.DEFAULT);
        check(!legacy.snowyRanges() && legacy.curvedFoothills(),"alpha.71");
        check(Geography.read(props,false,Geography.DEFAULT).snowyRanges(),"global");
        var random=new SplittableRandom(2506192);
        for(int pole:new int[]{16000,32000,64000}) {
            var geo=new Geography(true,pole,1,1,1,1,1,1);
            double old=0,now=0;
            int groups=0;
            for(int i=0;i<8;i++) {
                var p=Planet.create(random.nextLong(),geo,TerrainOptions.DEFAULT);
                check(p.zones().snowy() && p.zones().routes().isEmpty(),"new layout");
                for(var s:p.valleys()) {
                    groups++;
                    for(int v=-800;v<200;v+=12) {
                        int x=s.x(-280,v),z=s.z(-280,v);
                        old+=Math.abs(AlpineRidges.relief(p.earth(),pole,x,z,.8,.5)-
                                AlpineRidges.relief(p.earth(),pole,x+24,z,.8,.5));
                        now+=Math.abs(AlpineRidges.snowRange(p.seed(),pole,x,z,.8,.5)-
                                AlpineRidges.snowRange(p.seed(),pole,x+24,z,.8,.5));
                    }
                }
            }
            System.out.printf("pole %d groups %d ridge variation %.3f%n",pole,groups,now/old);
            check(groups>0 && now>old*.05 && now<old*.86,"no broad ridges");
        }
        int before=0,after=0,bare=0,patch=0,glade=0;
        for(int i=0;i<12000;i++) {
            int y=random.nextInt(800,1130);
            double slope=random.nextDouble(.15,3.4),shade=random.nextDouble(-1,1);
            double chute=random.nextDouble(),wind=random.nextDouble(-.7,.7),grain=random.nextDouble(-1,1);
            double rib=random.nextDouble(-.8,.8);
            if(SnowDrift.sample(y,slope,0,shade,chute,.28,wind,grain,rib).depth()>0)before++;
            var snow=SnowDrift.snowfield(y,slope,0,shade,chute,.28,wind,grain,rib);
            if(snow.depth()>0)after++;
            else if(slope>2.5)bare++;
            check(snow.depth()<=17 && snow.iceStart()<=snow.depth(),"snow depth");
            double stand=ConiferBelt.stand(42,i/100*7,i%100*7);
            if(stand>.65)patch++;
            if(stand<.15)glade++;
        }
        System.out.printf("snow %d -> %d, bare cliffs %d, forest %d, openings %d%n",before,after,bare,patch,glade);
        check(after>before+2400 && bare>240 && patch>1500 && glade>900,"snow and stand distribution");
        check(SnowDrift.snowfield(900,3.9,-.5,-.8,0,.2,0,0,.8).depth()==0,"exposed spur");
        check(SnowDrift.snowfield(816,1,.4,.7,.86,.3,0,0,.1).depth()>0,"snow tongue");
        check(ConiferBelt.suitability(590,-.53,.4,.2)>.9,"cold meadow");
        check(ConiferBelt.suitability(843,-.56,.7,.1)==0,"above tree line");
        check(ConiferBelt.suitability(590,-.56,.7,1.6)==0,"cliff");
        check(ConiferBelt.suitability(114,.54,.88,.25)==0,"rainforest");
        check(ConiferBelt.opening(-1060,0)==1 && ConiferBelt.opening(-920,0)==0,"outlook");
    }
}
