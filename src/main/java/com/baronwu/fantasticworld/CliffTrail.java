package com.baronwu.fantasticworld;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import static com.baronwu.fantasticworld.PeakHeight.fade;
import static com.baronwu.fantasticworld.HangingValleys.Site;

/** 每面崖只有一段脱开的弧形路。贴壁部分按岩层残留，均不从冰晶中开路。 */
record CliffTrail(Site site,double center,double reach,double distance,double altitude,double tilt) {
    record Shelf(int top,int depth,double rim) {}

    // 维护提示：浮空路段属于旧冰崖方案。新版山谷的步行路线由 AlpineDivide.trail 描述。
    static CliffTrail plan(Site s) {
        return new CliffTrail(s,64*Planet.point(2,1,s.seed()),89+21*Planet.point(2,2,s.seed()),
                271+12*Planet.point(2,3,s.seed()),s.bed()+279+38*Planet.point(2,4,s.seed()),
                .17*Planet.point(2,5,s.seed()));
    }

    double axis(double v) {
        double t=(v-center)/reach;
        return distance+(site.escarpment()?22.5*(1+Math.cos(Math.PI*t)):45*(1-t*t))+5*site.noise(v/49,4,781);
    }

    Shelf floating(double u,double v) {
        if(site.valley())return null;
        double t=(v-center)/reach;
        if(Math.abs(t)>=1)return null;
        double offset=u-axis(v);
        if(Math.abs(offset)>19)return null;
        double grain=site.noise(u/8,v/10,791);
        double breadth=3.5+(8+3.7*site.noise(v/34,2,790)+1.35*grain)*Math.sqrt(1-t*t);
        double edge=Math.abs(offset)/breadth;
        if(edge>=1)return null;
        double crown=altitude+tilt*(v-center)+6*site.noise(v/68,6,792);
        int top=(int)Math.floor(crown+fade(edge,.43,1)*(1.4*grain-1.5));
        int depth=(int)(3+Math.sqrt(1-edge)*(10+4*grain+4*site.noise(u/27,v/25,793)));
        return new Shelf(top,depth,edge);
    }

    Shelf attached(CliffProfile c,int layer) {
        if(site.valley())return null;
        double v=c.v(),wall=c.wall();
        if(wall> -8||wall< -149*c.overhang()||Math.abs(v)>316||c.weight()<.52)return null;
        // 分层但不等距。沿岩层断续生长，两端外缘逐渐缩回岩壁。
        double patch=site.noise(v/62,layer,795)+.47*site.noise(v/23,layer,796);
        double width=fade(patch,-.43,.19)*(1-fade(Math.abs(v),239,316));
        if(width<=0)return null;
        double grain=site.noise(c.u()/8,v/8,797+layer);
        double rim=-112+width*(67+16*site.noise(v/41,layer,801)+6*grain);
        if(wall>=rim)return null;
        double edge=1-fade(rim-wall,0,19);
        double band=switch(layer) {
            case 0 -> 170+.13*v;
            case 1 -> 269-.19*v;
            default -> 409+.095*v;
        };
        double y=site.bed()+band+19*site.noise(v/118,layer,802)+5*site.noise(v/29,layer,803)
                +3*c.groove()+edge*(2.5*grain-4);
        if(y<c.floor()+16||y>c.lip()-61)return null;
        int depth=(int)(3+(1-edge)*(15+6*grain+4*c.groove()));
        return new Shelf((int)Math.floor(y),depth,edge);
    }

    boolean place(WorldGenLevel world,BlockPos.MutableBlockPos p,CliffProfile c,int x,int z) {
        Shelf arc=floating(c.u(),c.v());
        if(arc!=null)return paint(world,p,arc,x,z);
        if(c.wall()>=-8||c.wall()< -149)return false;
        boolean changed=false;
        for(int layer=0;layer<3;layer++) {
            var shelf=attached(c,layer);
            if(shelf!=null)changed|=paint(world,p,shelf,x,z);
        }
        return changed;
    }

    private boolean paint(WorldGenLevel world,BlockPos.MutableBlockPos p,Shelf shelf,int x,int z) {
        int y=shelf.top;
        // 水、冰、锁链、原有岩体优先。遇到它们就收掉这一列，不覆盖也不开凿。
        if(!world.isEmptyBlock(p.set(x,y,z)))return false;
        for(int i=1;i<=4;i++)if(!world.isEmptyBlock(p.set(x,y+i,z)))return false;
        int depth=shelf.depth;
        for(int d=1;d<=depth;d++) {
            var b=world.getBlockState(p.set(x,y-d,z));
            if(b.isAir())continue;
            if(!AlpineSurface.natural(b))return false;
            depth=d;
            break;
        }
        double damp=site.noise(x/17.,z/17.,821)+.36*site.noise(x/5.,z/5.,822)-.54*shelf.rim;
        boolean soil=damp>-.28;
        boolean changed=false;
        for(int d=depth-1;d>=0;d--) {
            double fault=FaceNoise.field(site.seed()^0xd10,x,y-d,z,12,9);
            var rock=fault>.37?Blocks.TUFF:fault<-.34?Blocks.STONE:
                    d>depth*.74?Blocks.DEEPSLATE:Blocks.ANDESITE;
            if(soil && d<3)rock=d>0?Blocks.DIRT:damp>.36?Blocks.MOSS_BLOCK:
                    damp<-.12?Blocks.COARSE_DIRT:Blocks.GRASS_BLOCK;
            changed|=world.setBlock(p.set(x,y-d,z),rock.defaultBlockState(),2);
        }
        double pick=Planet.point(x,z,site.seed()^y);
        if(soil && damp>-.12 && pick>.52-.35*damp) {
            var plant=pick>.951&&damp>.15?Blocks.FLOWERING_AZALEA:
                    pick>.83?Blocks.FERN:damp>.36?Blocks.MOSS_CARPET:Blocks.SHORT_GRASS;
            if(plant.defaultBlockState().canSurvive(world,p.set(x,y+1,z)))
                changed|=world.setBlock(p,plant.defaultBlockState(),2);
        }
        return changed;
    }
}
