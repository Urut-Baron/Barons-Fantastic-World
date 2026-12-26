package com.baronwu.fantasticworld;

import java.util.*;
import java.nio.file.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.*;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(BaronsFantasticWorld.ID)
@PrefixGameTestTemplate(false)
public class Probe {
    private static void check(boolean ok,String reason) {
        if(!ok)throw new AssertionError(reason);
    }

    @GameTest(template="probe",timeoutTicks=500)
    public static void verify(GameTestHelper helper) throws Exception {
        ServerLevel level=helper.getLevel();
        var gen=level.getChunkSource().getGenerator();
        var planet=AtlasSettings.active.planet();
        check(gen instanceof NoiseBasedChunkGenerator && planet!=null && !planet.valleys().isEmpty(),"no valleys or wrong generator");
        int allTrunks=0,nearSnow=0,groundSnow=0;
        var layers=new TreeSet<Integer>();
        for(int index=0;index<Math.min(3,planet.valleys().size());index++) {
            var s=planet.valleys().get(index);var r=s.divide();
            double k=r.scale(),best=-1e10;
            int cx=0,cz=0;
            // 先按地形选择低坡度雪线带，不依据此处是否已长树来筛选区块。
            for(int a=-880;a<290;a+=16)for(int b=-1710;b<1710;b+=16) {
                double d=Math.abs(r.center(s,a,r.arm(s,a,b))-b);
                if(d<90 || d>457)continue;
                int x=s.x(a*k,b*k),z=s.z(a*k,b*k);
                var profile=r.profile(s,a*k,b*k);
                if(profile==null || profile.waterBasin())continue;
                double target=AlpineClimate.line(s,planet.pole(),x,z);
                if(Math.abs(profile.floor()-target)>32)continue;
                double score=0;
                for(int i=-24;i<=24;i+=12)for(int j=-24;j<=24;j+=12){
                    int px=x+i,pz=z+j;
                    var local=CliffProfile.at(s,px,pz);
                    if(local==null || local.waterBasin())continue;
                    double excess=local.floor()-AlpineClimate.line(s,planet.pole(),px,pz);
                    double diff=Math.abs(local.floor()-profile.floor());
                    double patch=s.noise(px/48.,pz/57.,8930);
                    score+=1.-Math.min(1,Math.abs(excess+4)/46.)+.56*patch-.8*Math.min(1.,diff/10.);
                }
                if(score>best){best=score;cx=x;cz=z;}
            }
            if(best< -100)continue;
            int trees=0,near=0,snow=0,grasses=0;
            var p=new BlockPos.MutableBlockPos();
            for(int x=cx-32;x<cx+32;x++)for(int z=cz-32;z<cz+32;z++) {
                int y=level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
                boolean trunk=false,thin=false;
                for(int dy=1;dy>=-20;dy--) {
                    var block=level.getBlockState(p.set(x,y+dy,z));
                    if(block.is(Blocks.SNOW)) {
                        layers.add(block.getValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS));
                        thin=true;
                    }
                    if(block.is(Blocks.SPRUCE_LOG))trunk=true;
                    if(block.is(Blocks.GRASS_BLOCK))grasses++;
                    if(block.is(Blocks.SNOW_BLOCK)){thin=true;break;}
                    if(!block.isAir() && !block.is(Blocks.SNOW) && !block.is(Blocks.SPRUCE_LOG)
                       && !block.is(Blocks.SPRUCE_LEAVES) && block.isSolid())break;
                }
                if(thin)snow++;
                if(trunk) {
                    trees++;
                    boolean snowByTree=false;
                    for(var dir:Direction.Plane.HORIZONTAL){
                        int tx=x+dir.getStepX()*2,tz=z+dir.getStepZ()*2;
                        int ty=level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,tx,tz)-1;
                        for(int i=1;i>=-1;i--) {
                            var ground=level.getBlockState(p.set(tx,ty+i,tz));
                            if(ground.is(Blocks.SNOW) || ground.is(Blocks.SNOW_BLOCK))snowByTree=true;
                        }
                    }
                    if(snowByTree)near++;
                }
            }
            System.out.printf("PROBE snowline region=%d center=%d,%d grass=%d snowy=%d spruceColumns=%d besideSnow=%d layers=%s%n",index,cx,cz,grasses,snow,trees,near,layers);
            allTrunks+=trees;nearSnow+=near;groundSnow+=snow;
        }
        System.out.printf("PROBE snowline total trunks=%d nearSnow=%d snow=%d layers=%s%n",allTrunks,nearSnow,groundSnow,layers);
        if(allTrunks==0 || nearSnow==0 || groundSnow==0 || layers.size()<2)helper.fail("missing snowline vegetation or cover");
        else helper.succeed();
    }
}
