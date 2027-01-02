package com.baronwu.fantasticworld;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.111 用本山组已完成的高度场安放岩桥、孤峰、浮岛。只在装饰和预览时取用。
 * 不读取邻区块，也不能在高度计算里回调 plan。每个景观按本列绝对坐标裁切。
 */
record AlpineLandmarks(Arch arch,Outlier pillar,Outlier island,IceBridge ice) {
    record Column(int bottom,int top,boolean meadow,boolean snow) {}
    record Arch(double a,double b,double span,int y,int rise) {
        Column column(Site s,double u,double v) {
            double t=(v-b)/span;
            if(Math.abs(t)>1.04 || Math.abs(u-a)>92)return null;
            double fork=s.noise(v/83,u/86,11141);
            double bend=11*fork+13*(1-t*t);
            // alpha.113 侧谷残存的岩槛，岩脚向坡内张开。侧边的侵蚀缺口与桥腹一起变化。
            if(s.valleyScale().buttresses()) {
                double fissure=s.noise(v/33,u/39,11312);
                double half=28+19*t*t+6*fork+6*fissure;
                double x=(u-a-bend)/half;
                if(Math.abs(x)>=1)return null;
                double mass=Math.sqrt(1-x*x),heel=Math.pow(t,4);
                int top=(int)Math.floor(y+rise*(1-t*t)+8*fork+5*fissure+8*mass+5*t);
                int depth=(int)Math.ceil((17+.12*span+54*heel+7*fissure)*mass);
                return new Column(top-Math.max(3,depth),top,false,true);
            }
            double half=21+8*t*t+4*s.noise(v/51,0,11142);
            double edge=Math.abs(u-a-bend)/half;
            if(edge>1)return null;
            // 中间拱腹薄、两侧增加拱脚，顶面侧向渐收，和坡面相交处埋入岩体。
            double mass=Math.sqrt(1-edge*edge);
            int top=(int)Math.floor(y+rise*(1-t*t)+4*fork+4*mass);
            int thickness=(int)Math.ceil((12+rise*.36+51*Math.pow(t,4))*mass);
            return new Column(top-Math.max(2,thickness),top,false,true);
        }
    }
    record Outlier(double a,double b,double radius,int y,int height,boolean floating) {
        Column column(Site s,double u,double v) {
            if(Math.abs(u-a)>radius*1.6 || Math.abs(v-b)>radius*1.6)return null;
            double x=(u-a)/radius,z=(v-b)/radius;
            double angle=Math.atan2(z,x);
            double edge=Math.hypot(.88*x+.15*z,1.08*z);
            double flutes=.09*Math.sin(5*angle+.25)+.08*Math.sin(3*angle-1.3)
                    +.12*s.noise(u/25,v/23,11143);
            edge*=1+flutes;
            if(edge>=1)return null;
            // 孤峰逐级剥落，浮岛下面收成石锥。中央缓顶可容纳树冠。
            double ribs=fade(edge,.44,1);
            int top=y-(int)Math.round(ribs*(floating?9:height*.52)+4*edge*edge);
            int bottom=floating?top-(int)Math.round(4+height*(1-Math.pow(edge,.76))):y-height-44;
            return new Column(bottom,top,edge<.65,false);
        }
    }

    private static double ground(Site s,double a,double b) {
        double k=s.divide().scale();
        var c=CliffProfile.at(s,s.x(k*a,k*b),s.z(k*a,k*b));
        if(c==null || c.blend()<.96)return -1;
        return Math.max(c.floor(),c.waterline());
    }

    // alpha.113 冰桥留在主槽，天然岩桥移到与登山路线相反的侧谷。
    // 先检查整片拱脚，再按峡谷实际宽度选最短可用跨径。不靠提高桥面追求净空。
    private static Arch sideBridge(Site s) {
        var r=s.divide();
        var trail=s.relief().massif().traverse;
        double k=r.scale(),best=Double.NEGATIVE_INFINITY;
        Arch choice=null;
        for(int i=0;i<12;i++) {
            double a=-621+22*i+9*Planet.point(i,0,s.seed()^11313);
            double b=r.center(s,a,-trail.side());
            double bed=ground(s,a+13,b);
            if(bed<0)continue;
            for(int span=91;span<=153;span+=10) {
                double gap=Math.min(Math.abs(b-trail.ridge(s,r,a)),Math.abs(b-AlpineShoulder.ridge(s,r,a)));
                if((gap-span)*k<28 || Math.abs(b-r.center(s,a,0))<span+249)continue;
                double left=Double.POSITIVE_INFINITY,right=left;
                for(int j=-1;j<=1;j++) {
                    left=Math.min(left,ground(s,a+j*16,b-span));
                    right=Math.min(right,ground(s,a+j*16,b+span));
                }
                int rise=(int)Math.round(16+.10*span*k);
                int top=(int)Math.min(Math.min(left,right)-17,bed+58);
                if(top<bed+38 || top>r.head()+r.rise()*463)continue;
                var arch=new Arch(a,b,span,top,rise);
                double clear=100;
                for(int j=-2;j<=2;j++) {
                    double v=b+j*span*.12;
                    clear=Math.min(clear,arch.column(s,a+13,v).bottom()-ground(s,a+13,v));
                }
                if(clear<18)continue;
                double score=15*Planet.point(i,span,s.seed()^11314)-.36*span-.075*Math.abs(left-right);
                if(score>best) {best=score;choice=arch;}
                break;
            }
        }
        return choice;
    }

    private static Arch bridge(Site s) {
        if(s.valleyScale().buttresses())return sideBridge(s);
        var r=s.divide();
        Arch found=null;
        double best=0;
        // 两侧山肩都要能承重，中间要容得下流水。不同山组沿主冰槽选择错开的岩槛。
        for(int i=0;i<11;i++) {
            double a=-620+33*i+13*Planet.point(i,1,s.seed()^11144);
            double b=r.center(s,a,0);
            double bottom=ground(s,a,b);
            if(bottom<0)continue;
            for(int span=105;span<=229;span+=17) {
                // 拱脚不能落在登山脊上，避让整座拱桥，防止拦腰切断拱脚。
                var path=s.relief().massif().traverse;
                if((Math.abs(path.ridge(s,r,a)-b)-span)*r.scale()<22)continue;
                double level=Math.min(ground(s,a,b-span),ground(s,a,b+span))-13;
                double clearance=level-bottom;
                if(clearance<46 || level>r.head()+r.rise()*463)continue;
                double score=clearance-.23*span+23*Planet.point(i,span,s.seed()^11145);
                if(score>best) {
                    best=score;
                    found=new Arch(a,b,span,(int)level,(int)Math.round(span*r.scale()*.17));
                }
            }
        }
        return found;
    }

    private static Outlier column(Site s,boolean floating) {
        var r=s.divide();
        int side=s.relief().massif().traverse.side()*(floating?1:-1);
        double a=(floating?422:857)+197*Planet.point(0,side,s.seed()^11146);
        double b=side*(floating?1550:1590)+92*Planet.point(1,side,s.seed()^11146);
        double radius=(floating?43:67)+11*Planet.point(2,side,s.seed()^11146);
        double center=ground(s,a,b);
        if(center<100)return null;
        double high=center;
        for(int i=0;i<16;i++) {
            double angle=Math.TAU*i/16;
            double h=ground(s,a+radius*1.1*Math.cos(angle),b+radius*1.1*Math.sin(angle));
            if(h<0)return null;
            high=Math.max(h,high);
        }
        // 浮岛与邻峰之间至少留出一座树的间隙，孤峰相对草坡突起百格左右。
        int height=(int)Math.round((floating?69:163)*r.rise());
        int y=(int)(floating?high+height+71:center+height);
        if(y>=1490 || !floating && high>y-37)return null;
        return new Outlier(a,b,radius,y,height,floating);
    }

    static AlpineLandmarks plan(Site s) {
        // 各自抽签。只有地形合适的山组才有岩桥，浮岛为约一成的偶遇。
        long key=s.seed()^11147;
        var rock=Planet.point(0,0,key)<.22?bridge(s):null;
        return new AlpineLandmarks(rock,
                Planet.point(1,0,key)<.13?column(s,false):null,
                Planet.point(2,0,key)>.75?column(s,true):null,
                s.valleyScale().snowfields()?IceBridge.plan(s,rock):null);
    }

    private static boolean write(WorldGenLevel world,BlockPos.MutableBlockPos pos,Site s,int x,int z,
                                 Column shape,int floor) {
        boolean changed=false;
        // 只填露天空气。树冠、矿物、洞穴和已有建筑不参与替换。
        int base=Math.max(shape.bottom,floor+1);
        for(int h=base;h<=shape.top;h++) {
            if(!world.isEmptyBlock(pos.set(x,h,z)))continue;
            int depth=shape.top-h;
            var stone=h>shape.top-8?Blocks.ANDESITE:Blocks.TUFF;
            var block=shape.meadow && depth<3?(depth==0?Blocks.GRASS_BLOCK:Blocks.DIRT)
                    :shape.snow && depth<3?Blocks.SNOW_BLOCK:stone;
            changed|=world.setBlock(pos,block.defaultBlockState(),2);
        }
        return changed;
    }

    private static boolean tree(WorldGenLevel world,BlockPos.MutableBlockPos pos,Site s,int x,int z,Outlier body) {
        double k=s.divide().scale();
        int cx=s.x(body.a*k,body.b*k),cz=s.z(body.a*k,body.b*k);
        int dx=Math.abs(cx-x),dz=Math.abs(cz-z);
        if(dx+dz>4)return false;
        // 同一树干按绝对坐标落地。枝叶切片允许跨区块，不调用邻区块的装饰器。
        boolean changed=false;
        int height=body.floating?11:15;
        for(int i=0;i<=height;i++) {
            boolean trunk=dx+dz==0 && i<height;
            double width=(height-i)*.33+((i&1)==0?0:1);
            if(!trunk && (i<4 || dx*dx+dz*dz>width*width))continue;
            if(!world.isEmptyBlock(pos.set(x,body.y+i,z)))continue;
            var block=trunk?Blocks.SPRUCE_LOG.defaultBlockState()
                    :Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT,true);
            changed|=world.setBlock(pos,block,2);
        }
        return changed;
    }

    // 风从一侧扫过雪肩。仅在上风侧确有连着的雪台、下方有落差时从边缘挑出二至四格。
    private static boolean cornice(WorldGenLevel world,BlockPos.MutableBlockPos pos,Site s,int pole,int x,int z,
                                   int[] heights,int index,int stride) {
        int y=heights[index];
        if(y<s.divide().head()+s.divide().rise()*251)return false;
        int step=s.dx()>0?1:-1;
        double wind=s.noise(x/49.,z/57.,11151);
        if(wind<-.24)return false;
        if(Math.abs(s.dz())>Math.abs(s.dx()))step=s.dz()>0?stride:-stride;
        int length=wind>.38?4:wind>.05?3:2;
        for(int d=1;d<=length;d++) {
            int h=heights[index-step*d];
            if(h<y+4 || Math.abs(h-heights[index-step*(d+1)])>1)continue;
            int u=x-(Math.abs(step)==1?step*d:0),v=z-step/stride*d;
            if(h<AlpineClimate.line(s,pole,u,v)+82)return false;
            boolean changed=false;
            for(int n=0;n<=length-d;n++) {
                if(world.isEmptyBlock(pos.set(x,h-n,z)))
                    changed|=world.setBlock(pos,Blocks.SNOW_BLOCK.defaultBlockState(),2);
            }
            return changed;
        }
        return false;
    }

    // alpha.111 补植会避开林窗，原版林冠却可能横过草脊。只修剪脚下到起跳高度的垂枝，
    // 保留整棵树、树干、模组树种和含水叶片。岩团占据的脊心仍然需要绕行。
    static boolean prune(WorldGenLevel world,Site s,int x0,int z0) {
        var r=s.divide();
        double k=r.scale(),a=s.along(x0+8,z0+8)/k;
        if(a< -850-24/k || a>1090+24/k)return false;
        var pos=new BlockPos.MutableBlockPos();
        boolean changed=false;
        for(int z=z0;z<z0+16;z++)for(int x=x0;x<x0+16;x++) {
            double u=s.along(x,z),v=s.across(x,z);
            if(!AlpineTraverse.opening(s,u,v))continue;
            int y=world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
            var soil=world.getBlockState(pos.set(x,y,z));
            if(!soil.is(Blocks.GRASS_BLOCK) && !soil.is(Blocks.MOSS_BLOCK) && !soil.is(Blocks.DIRT)
                    && !soil.is(Blocks.SNOW_BLOCK) && !soil.is(Blocks.SNOW))continue;
            for(int h=y+1;h<=y+3;h++) {
                var state=world.getBlockState(pos.set(x,h,z));
                if((state.is(Blocks.OAK_LEAVES) || state.is(Blocks.BIRCH_LEAVES) || state.is(Blocks.SPRUCE_LEAVES))
                        && !state.getValue(LeavesBlock.PERSISTENT) && state.getFluidState().isEmpty())
                    changed|=world.setBlock(pos,Blocks.AIR.defaultBlockState(),2);
            }
        }
        return changed;
    }

    boolean place(WorldGenLevel world,Site s,int pole,int x0,int z0,int[] heights,int stride) {
        var pos=new BlockPos.MutableBlockPos();
        double k=s.divide().scale(),u=s.along(x0+8,z0+8)/k;
        if(u< -1800-24/k || u>1260+24/k)return false;
        boolean changed=false;
        int pad=(stride-16)/2;
        for(int z=z0;z<z0+16;z++)for(int x=x0;x<x0+16;x++) {
            double a=s.along(x,z)/k,b=s.across(x,z)/k;
            if(a< -238 && a> -1740 && heights[(z-z0+pad)*stride+x-x0+pad]>s.divide().head()+251*s.divide().rise()
                    && (a< -1090 || Math.min(Math.abs(b-s.relief().massif().traverse.ridge(s,s.divide(),a)),
                    Math.abs(b-AlpineShoulder.ridge(s,s.divide(),a)))*k>18))
                changed|=cornice(world,pos,s,pole,x,z,heights,(z-z0+pad)*stride+x-x0+pad,stride);
            // alpha.112 只写本列地面上方的空气。蓝冰心、浮冰外壳和薄雪与安山岩拱分开。
            if(ice!=null) {
                var slice=ice.column(s,a,b);
                if(slice!=null) {
                    int y=world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
                    for(int h=Math.max(y,slice.bottom());h<=slice.top();h++) {
                        if(!world.isEmptyBlock(pos.set(x,h,z)))continue;
                        var block=h>=slice.snow()?Blocks.SNOW_BLOCK:
                                h<slice.bottom()+2 || h>=slice.snow()-1?Blocks.PACKED_ICE:Blocks.BLUE_ICE;
                        changed|=world.setBlock(pos,block.defaultBlockState(),2);
                    }
                }
            }
            Column c=arch==null?null:arch.column(s,a,b);
            if(c==null && pillar!=null)c=pillar.column(s,a,b);
            if(c==null && island!=null)c=island.column(s,a,b);
            if(c==null)continue;
            int floor=world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
            changed|=write(world,pos,s,x,z,c,floor);
            var body=b*s.relief().massif().traverse.side()>0?island:pillar;
            if(c.meadow && body!=null)changed|=tree(world,pos,s,x,z,body);
        }
        return changed;
    }
}
