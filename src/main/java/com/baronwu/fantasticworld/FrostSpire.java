package com.baronwu.fantasticworld;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.material.Fluids;

import static com.baronwu.fantasticworld.PeakHeight.fade;
import static com.baronwu.fantasticworld.HangingValleys.Site;

/** 单根冰晶。每个纵切位置只有一个截面，弯曲的是整条中心线。 */
record FrostSpire(long key, int tier, double u0, double v0, double height, double length,
                  double radius, double drift, double bend, double rise, double fall,
                  boolean melt, int lampX, int lampZ, int tipX, int tipZ) {
    record Slice(int bottom,int top,double mid,double side,double half) {}

    // 维护提示：仅维护旧版冰刺形状。新山系的冰雪覆盖由 AlpineMantle 处理，不能通过启用旧冰崖来补冰。
    static List<FrostSpire> plan(Site site,double cold) {
        if(site.valley())return List.of();
        if(site.linked())return crystals(site,cold);
        var list=new ArrayList<FrostSpire>();
        for(int layer=0;layer<3;layer++) {
            if(cold<=(layer==2?-.31:.20))continue;
            int count=layer==1?4:3;
            for(int i=0;i<count;i++) {
                long seed=site.seed()^(0x3745L+71*layer+109*i);
                boolean melt=layer==0 && i==1;
                double v=switch(layer) {
                    case 2 -> (i-1)*173+26*rand(seed,0);
                    case 1 -> (i%2==0?1:-1)*((i<2?79:223)+16*rand(seed,0));
                    default -> (i-1)*169+21*rand(seed,0);
                };
                double lip=CliffProfile.lip(site,v);
                double u=CliffProfile.front(site,v)-165;
                // 初版同一轴向位置的主晶半径为 39*(.91+.15*噪声)*(1-t)。
                double radius=2*39*(.91+.15*Planet.point(i,10,site.seed()));
                double length=295+68*Planet.point(i,2,site.seed());
                double h=switch(layer) {
                    case 2 -> lip-104;
                    case 1 -> Math.min(lip-144,site.bed()+335+34*rand(seed,1));
                    default -> site.bed()+(melt?181:216+18*rand(seed,1));
                };
                double rise=switch(layer) {
                    case 2 -> 250+37*rand(seed,3);
                    case 1 -> 92+44*rand(seed,3);
                    default -> 49+18*rand(seed,3);
                };
                double drift=22*rand(seed,4);
                if(melt) {
                    // 让唯一的融水尖端落在桥前方，干谷对准裂缝内的谷床。
                    double end=142+15*rand(seed,2);
                    length=Math.clamp(end-u,227,363);
                    u=end-length;
                    drift=(site.lake()?14*rand(seed,4):CliffProfile.channel(site,end))-v;
                }
                double tip=site.bed()+(melt?(site.lake()?103:-18):155+12*rand(seed,5));
                double fall=layer==0?h+rise-tip:layer==1?30+25*rand(seed,6):0;
                double bend=13*rand(seed,9);
                double t=.61+.095*rand(seed,8);
                double hookU=u+t*length, hookV=v+t*drift+4*bend*t*(1-t);
                list.add(new FrostSpire(seed,layer,u,v,h,length,radius,drift,bend,rise,fall,melt,
                        site.x(hookU,hookV),site.z(hookU,hookV),site.x(u+length,v+drift),site.z(u+length,v+drift)));
            }
        }
        return list;
    }

    // 新布局保留初版的斜生菱晶。四个根位只在冷处多出一对短侧晶，没有弯钩或融水。
    private static List<FrostSpire> crystals(Site site,double cold) {
        var list=new ArrayList<FrostSpire>();
        for(int i=0;i<4;i++) {
            double sign=i%2==0?1:-1;
            double v=sign*((i<2?82:205)+21*Planet.point(i,1,site.seed()));
            double u=CliffProfile.front(site,v)-165;
            double h=i<2?CliffProfile.lip(site,v)-154+34*Planet.point(i,3,site.seed())
                    :site.bed()+243+39*Planet.point(i,3,site.seed());
            for(int j=0;j<((i==0||i==3)&&cold>.16?2:1);j++) {
                long key=site.seed()^(0x5276L+71*i+113*j);
                double length=(297+43*rand(key,2))*(j==0?1:.81);
                double r=(j==0?42:25)*(.96+.12*rand(key,3));
                double drift=sign*((j==0?8:-46)+15*rand(key,4));
                double rise=(j==0?96:182)+44*rand(key,5);
                length=Math.max(length,(CliffProfile.front(site,v+.79*drift)+28-u)/.79);
                double a=u+.79*length,b=v+.79*drift;
                list.add(new FrostSpire(key,i<2?2:1,u,v,h,length,r,drift,0,rise,0,false,
                        site.x(a,b),site.z(a,b),site.x(u+length,v+drift),site.z(u+length,v+drift)));
            }
        }
        return List.copyOf(list);
    }

    private static double rand(long key,int k) {return Planet.point(k,39,key);}
    double elevation(double t) {return height+rise*t-fall*t*t*t;}
    double center(double t) {return v0+drift*t+4*bend*t*(1-t);}

    Slice slice(CliffProfile c) {
        double t=(c.u()-u0)/length;
        if(t<0||t>1+.7/length)return null;
        t=Math.min(1,t);
        double across=c.v()-center(t);
        double r=Math.max(1.22,radius*(1-t)*fade(t,0,.18));
        if(Math.abs(across)>r)return null;
        double side=Math.abs(across)/r;
        if(c.site().linked()) {
            double mid=elevation(t);
            double half=Math.max(1.4,1.33*(r-.83*Math.abs(across)));
            return new Slice((int)Math.ceil(mid-half),(int)Math.floor(mid+half),mid,side,half);
        }
        double seam=c.site().noise(c.u()/22,c.v()/19,key^0x73)*fade(r,2,14);
        double mid=elevation(t)+.14*across+1.7*seam;
        double half=r*Math.min(.98-.59*side,1.55*(1-side))*(.95+.05*seam);
        // 陡弯的末端覆盖本方块内跨过的高度，避免斜向尖端断成浮空碎块。
        half=Math.max(half,1+Math.abs(rise-3*fall*t*t)/length);
        int bottom=(int)Math.ceil(mid-half),top=(int)Math.floor(mid+half);
        return new Slice(bottom,top,mid,side,half);
    }

    boolean place(WorldGenLevel world,BlockPos.MutableBlockPos p,CliffProfile c,int x,int z) {
        Slice cut=slice(c);
        if(cut==null)return false;
        boolean changed=false;
        for(int y=cut.bottom;y<=cut.top;y++) {
            if(!world.isEmptyBlock(p.set(x,y,z)))continue;
            double vein=FaceNoise.field(key,x,y,z,10,19);
            double core=cut.side+.72*Math.abs(y-cut.mid)/cut.half;
            var ice=core<.58+.30*vein ? Blocks.BLUE_ICE:Blocks.PACKED_ICE;
            changed|=world.setBlock(p,ice.defaultBlockState(),2);
        }
        return changed;
    }

    // 所有相交冰晶先生成，再处理露天积雪、尖端融水和吊灯。
    boolean finish(WorldGenLevel world,BlockPos.MutableBlockPos p,CliffProfile c,int x,int z) {
        Slice cut=slice(c);
        if(cut==null)return false;
        boolean changed=false;
        if(cut.half>3 && world.isEmptyBlock(p.set(x,cut.top+1,z)) && ice(world,p,x,cut.top,z)) {
            double dust=c.site().noise(x/14.,z/14.,key^0x755)+.23*c.groove();
            int depth=Math.clamp((int)Math.floor(1.45+tier*.43+1.42*dust),0,3);
            for(int d=0;d<depth && ice(world,p,x,cut.top-d,z);d++)
                changed|=world.setBlock(p,Blocks.SNOW_BLOCK.defaultBlockState(),2);
        }
        if(melt && x==tipX && z==tipZ && ice(world,p,x,cut.bottom,z))
            changed|=drip(world,p,c,x,cut.bottom-1,z);
        if(!melt && x==lampX && z==lampZ && ice(world,p,x,cut.bottom,z))
            changed|=lantern(world,p,x,cut.bottom-1,z);
        return changed;
    }

    private static boolean ice(WorldGenLevel world,BlockPos.MutableBlockPos p,int x,int y,int z) {
        var b=world.getBlockState(p.set(x,y,z));
        return b.is(Blocks.BLUE_ICE)||b.is(Blocks.PACKED_ICE);
    }

    private boolean lantern(WorldGenLevel world,BlockPos.MutableBlockPos p,int x,int y,int z) {
        int n=5+(int)(5*(1+rand(key,17)));
        for(int i=0;i<=n+2;i++)if(!world.isEmptyBlock(p.set(x,y-i,z)))return false;
        for(int i=0;i<n;i++)world.setBlock(p.set(x,y-i,z),Blocks.CHAIN.defaultBlockState(),2);
        var light=Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true);
        return world.setBlock(p.set(x,y-n,z),light,2);
    }

    private static boolean drip(WorldGenLevel world,BlockPos.MutableBlockPos p,CliffProfile c,int x,int y,int z) {
        int stop=y;
        // 邻区的树冠可能先到。先核实整列有落点，再仅清理水柱穿过的天然枝叶和藤蔓。
        while(stop>c.floor()-4) {
            var b=world.getBlockState(p.set(x,stop,z));
            if(!b.isAir() && !b.is(Blocks.VINE) && !b.is(Blocks.MOSS_CARPET)
                    && !b.is(Blocks.CAVE_VINES) && !b.is(Blocks.CAVE_VINES_PLANT)
                    && !(b.getBlock() instanceof BushBlock)
                    && !(b.getBlock() instanceof LeavesBlock && !b.getValue(LeavesBlock.PERSISTENT)))break;
            stop--;
        }
        if(stop>=y-1 || stop<=c.floor()-4)return false;
        var bed=world.getBlockState(p);
        if(!bed.is(Blocks.WATER)&&!AlpineSurface.mountainMaterial(bed)&&!bed.is(Blocks.MOSS_BLOCK)
                && !bed.is(Blocks.CLAY) && !bed.is(Blocks.MUD) && !bed.is(Blocks.SAND)
                && !bed.is(Blocks.RED_SAND) && !bed.is(Blocks.PODZOL))return false;
        var flow=Fluids.FLOWING_WATER.getFlowing(8,true).createLegacyBlock();
        for(int h=stop+1;h<y;h++)world.setBlock(p.set(x,h,z),flow,2);
        world.setBlock(p.set(x,y,z),Blocks.WATER.defaultBlockState(),2);
        world.scheduleTick(p.set(x,stop+1,z),Fluids.WATER,5);
        return true;
    }
}
