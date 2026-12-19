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
        check(Geography.read(props,true,Geography.LEGACY).snowcapDetail(),"detail save");
        // alpha.74 已保存的世界、缺键的旧世界和全局配置分开检查。
        check(Geography.read(props,true,Geography.LEGACY).alpineBands(),"bands save");
        props.setProperty("alpineBands","false");
        check(!Geography.read(props,false,Geography.DEFAULT).alpineBands(),"bands off");
        props.remove("alpineBands");
        var alpha73=Geography.read(props,true,Geography.DEFAULT);
        check(alpha73.snowcapDetail() && !alpha73.alpineBands(),"alpha.73");
        check(Geography.read(props,false,Geography.DEFAULT).alpineBands(),"bands default");
        props.remove("snowcapDetail");
        var previous=Geography.read(props,true,Geography.DEFAULT);
        check(previous.snowyRanges() && !previous.snowcapDetail(),"alpha.72");
        check(Geography.read(props,false,Geography.DEFAULT).snowcapDetail(),"new global defaults");
        props.remove("snowyRanges");
        var legacy=Geography.read(props,true,Geography.DEFAULT);
        check(!legacy.snowyRanges() && legacy.curvedFoothills(),"alpha.71");
        check(Geography.read(props,false,Geography.DEFAULT).snowyRanges(),"global");
        var random=new SplittableRandom(2506192);
        for(int pole:new int[]{16000,32000,64000}) {
            var geo=new Geography(true,pole,1,1,1,1,1,1);
            double old=0,now=0;
            int groups=0,open=0,groves=0,shoulders=0;
            for(int i=0;i<8;i++) {
                var p=Planet.create(random.nextLong(),geo,TerrainOptions.DEFAULT);
                check(p.zones().snowy() && p.zones().snowcapDetail() && p.zones().alpineBands() && p.zones().routes().isEmpty(),"new layout");
                for(var s:p.valleys()) {
                    groups++;
                    // alpha.73 不能改动林线以下的山形。高处收窄峰肩，左右不能产生新的断层。
                    double min=100,max=0;
                    for(int v=-560;v<160;v+=4) {
                        int x=s.x(-420,v),z=s.z(-420,v);
                        double cut=AlpineRidges.summitCut(p.seed(),x,z,1220,.95);
                        check(cut>=0 && cut<=78,"summit cut");
                        check(Math.abs(cut-AlpineRidges.summitCut(p.seed(),x+1,z,1220,.95))<4,"step");
                        check(AlpineRidges.summitCut(p.seed(),x,z,920,.95)==0,"lower slope");
                        double revised=AlpineRidges.summitCut(p.seed(),x,z,1220,.95,true);
                        check(revised>=cut && revised<=78,"bounded shoulder");
                        check(Math.abs(revised-AlpineRidges.summitCut(p.seed(),x+1,z,1220,.95,true))<4,"cross step");
                        check(Math.abs(revised-AlpineRidges.summitCut(p.seed(),x,z+1,1220,.95,true))<4,"along step");
                        check(AlpineRidges.summitCut(p.seed(),x,z,920,.95,true)==0,"unchanged base");
                        min=Math.min(min,cut);
                        max=Math.max(max,cut);
                        double grove=ConiferBelt.grove(p.seed(),s.x(-1110,v),s.z(-1110,v));
                        if(grove<.08)open++;
                        if(grove>.85)groves++;
                    }
                    if(max-min>20)shoulders++;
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
            System.out.printf("shoulders %d/%d, dense %d, clear %d%n",shoulders,groups,groves,open);
            check(shoulders>.92*groups && open>18*groups && groves>18*groups,"peak and forest variation");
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
        check(SnowDrift.snowfield(1180,1.6,0,-.5,0,0,0,0,.26,false).depth()>0,"old summit");
        check(SnowDrift.snowfield(1180,1.6,0,-.5,0,0,0,0,.26,true).depth()==0,"windward rock");
        check(SnowDrift.snowfield(1180,1.6,0,.5,.91,0,0,0,.26,true).depth()>0,"sheltered summit");
        check(SnowDrift.snowfield(686,.7,0,.5,.53,.76,0,0,0,true).depth()>0,"low snow tongue");
        check(SnowDrift.snowfield(640,.7,0,.5,.98,.76,0,0,0,true).depth()==0,"meadow below snow");
        check(SnowDrift.snowfield(1060,2,0,-.4,0,.3,0,-.6,.5,true,true).depth()==0,"bare rib");
        check(SnowDrift.snowfield(1060,2,0,-.4,.9,.3,0,-.6,.5,true,true).depth()>0,"snow channel");
        check(SnowDrift.snowfield(704,.7,0,0,0,0,0,.7,0,true).depth()==0,"old snow edge");
        check(SnowDrift.snowfield(704,.7,0,0,0,0,0,.7,0,true,true).depth()>0,"sheltered edge");
        check(SnowDrift.snowfield(656,.7,0,.6,.7,0,0,.7,0,true,true).depth()==0,"meadow protected");
        check(ConiferBelt.densityFactor(1,true)>ConiferBelt.densityFactor(1,false),"denser stand");
        check(ConiferBelt.densityFactor(0,true)<.1*ConiferBelt.densityFactor(1,true),"sparse edge");
        check(ConiferBelt.suitability(590,-.53,.4,.2)>.9,"cold meadow");
        check(ConiferBelt.suitability(843,-.56,.7,.1)==0,"above tree line");
        check(ConiferBelt.suitability(590,-.56,.7,1.6)==0,"cliff");
        check(ConiferBelt.suitability(114,.54,.88,.25)==0,"rainforest");
        check(ConiferBelt.opening(-1060,0)==1 && ConiferBelt.opening(-920,0)==0,"outlook");
    }
}
