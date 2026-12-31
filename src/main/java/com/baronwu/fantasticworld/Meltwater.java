package com.baronwu.fantasticworld;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.LiquidBlock;
import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;
import static com.baronwu.fantasticworld.AlpineDivide.*;

/**
 * alpha.81 融水剖面。按分水岭坐标定河床、湖岸与跌水，两次装饰都只写本区块。
 * 冰舌上游以雪为主，冰面渐露，下游转成开放水面。融化是沿程景观变化。
 */
record Meltwater(double bank,int level,double depth,double frost,int fall,int liquid,AlpineLake lake,boolean spill) {
    Meltwater(double bank,int level,double depth,double frost,int fall,int liquid,AlpineLake lake) {
        this(bank,level,depth,frost,fall,liquid,lake,false);
    }
    // alpha.110 原有河流的构造与行为不变，只有新增湖盆携带独立岸形。
    Meltwater(double bank,int level,double depth,double frost,int fall,int liquid) {
        this(bank,level,depth,frost,fall,liquid,null);
    }

    // 河床和水位由同一剖面决定。水线外先筑出岸唇，再融入山坡，防止水悬在空中。
    // 维护提示：河心、岸坡和原地表在这里衔接。检查悬河时对比同一横截面的原地面、修正河床和水位。
    double bed(double ground) {
        double shore=level-depth+(depth+4)*fade(bank,.38,1.12);
        return shore+(ground-shore)*fade(bank,1.12,1.72);
    }

    // 湖盆和冰面共用半径。将面积而非两个半径各自翻倍，给入湖支流留出坡长。
    static double lakeScale(Site s) {return s.watersheds()?Math.sqrt(2):1;}

    double bed(Site s,double a,double ground) {
        if(lake!=null)return lake.bed(bank,depth,ground);
        if(spill) {
            // alpha.111 在台阶跌落之前先垒侧岸，水和岩槛一同落下。
            double bed=level-depth+(depth+4)*fade(bank,.31,1.12);
            return bed+(ground-bed)*fade(bank,1.16,2);
        }
        if(!s.watersheds() || a<=-180)return bed(ground);
        // 右支汇合处的木桥保留两格净空。缓抬桥头，避免桥面与新低岸之间差两格。
        double ramp=fade(a,1710,1820)*(1-fade(a,2140,2230));
        double shore=level-depth+(depth+1.35+1.28*ramp)*fade(bank,.15,1.13);
        double soft=shore+(ground-shore)*fade(bank,1.13,1.97);
        if(a>=0)return soft;
        double old=bed(ground);
        return old+(soft-old)*fade(a,-180,0);
    }

    static double inlet(Site s,double a,int side) {
        return side*(210+306*fade(a,-2450,-1290))+59*s.noise(a/228,side,8171)+21*s.noise(a/79,side,8172);
    }
    static double channel(AlpineDivide r,Site s,double a) {
        return r.center(s,a,0)-29+17*Math.sin(a/105+r.phase())+12*s.noise(a/129,1,8173);
    }
    static int drop(AlpineDivide r) {
        return (int)Math.round(Math.clamp((r.head()-91)*.089,22,61));
    }

    private static double source(AlpineDivide r,double a) {
        return a< -1090 ? r.table()-15+404*r.rise()*fade(a,-2230,-1220)
                : r.head()-12+427*r.rise()*fade(-a,0,909);
    }

    // 冰槽比河道宽。先把两翼缓缓压向冰面，避免细河床在雪坡上切出百格深的竖井。
    static double trough(AlpineDivide r,Site s,double a,double b,double height) {
        if(a< -2440 || a>0 || Math.abs(b)>900)return height;
        double weight,offset;
        if(a< -1090) {
            weight=fade(a,-2440,-2240)*(1-fade(a,-1430,-1280));
            offset=b-inlet(s,a,b<0?-1:1);
        } else {
            weight=fade(a,-894,-750);
            offset=b-channel(r,s,a);
        }
        // 不让两侧的雪槽切穿供玩家沿脊横越的鞍部。
        weight*=fade(Math.abs(a-r.spine(s,b)),38,173);
        double rim=source(r,a)+12;
        return height-Math.max(0,height-rim)*weight*(1-fade(Math.abs(offset),17,252));
    }

    // alpha.84 与冰板共用湖岸形状。入湖溪流也有很小的 bank，不能只用 bank 区分河与湖。
    private static double lakeDistance(Site s,double a,double b) {
        return Math.hypot((a-LAKE)/292,(b-47*Math.sin(a/139))/399)/lakeScale(s)
                +.12*s.noise(a/154,b/162,8174)+.043*s.noise(a/42,b/44,8175);
    }

    enum Sheet { OPEN, CLEAR, BLUE, SEAM, SNOW }

    // 只在高原湖最上面一两层成冰，冰下保留水。两族斜交的浅色裂纹不凿开水面。
    Sheet sheet(Site s,double a,double b) {
        if(lake!=null)return lake.fringe(s,a,b,bank)?Sheet.CLEAR:Sheet.OPEN;
        if(!s.massifs() || a> (s.watersheds()?-2060:-2230) || level<460 || bank>=.95 || fall!=0)return Sheet.OPEN;
        double shore=lakeDistance(s,a,b);
        if(shore>=.96)return Sheet.OPEN;
        double patch=s.noise(a/87,b/115,8410);
        // 将高原垂直压低时冰盖先从岸边退去，低海拔的暖湖沿用原水面。
        if(shore>fade(level,460,546)+.11*patch)return Sheet.OPEN;
        double drift=s.noise(a/35,b/53,8411);
        if(shore+.16*patch+.09*drift>.81)return Sheet.SNOW;
        double u=a+7*drift+14*patch;
        double x=s.noise((u+.47*b)/94,b/181,8412);
        double z=s.noise((b-.36*u)/123,u/162,8413);
        if(Math.abs(x)<.032 || Math.abs(z)<.022 && patch<.27)return Sheet.SEAM;
        return patch+.29*drift<-.29 ? Sheet.BLUE : Sheet.CLEAR;
    }

    // 维护提示：高原侧汇入湖泊，出山侧流向平原。两侧共用局部坐标，不能按世界坐标的正负判断上下游。
    static Meltwater at(AlpineDivide r,Site s,double a,double b) {
        if(s.cascading() && a>=-1090)return CascadeValley.water(r,s,a,b);
        if(a< -3210 || a>3390 || Math.abs(b)>990)return null;
        // 高原一侧，两个源头各自从雪槽向湖岸下降，入湖前水位与湖面齐平。
        double bank,line,depth,ice;
        int fall=0;
        if(a< -1090) {
            double shore=lakeDistance(s,a,b);
            double side=inlet(s,a,b<0?-1:1);
            double width=21+6*s.noise(a/142,b/80,8176);
            if(s.watersheds())width*=1+.63*fade(a,-1900,-1510);
            double stream=Math.hypot((b-side)/width,
                    Math.max(0,Math.max(a+1434,-2570-a))/62);
            bank=Math.min(shore,stream);
            if(bank>=2)return null;
            double start=s.watersheds()?-2090:-2230;
            double climb=fade(a,start,-1335);
            line=s.watersheds()?r.table()-15+404*r.rise()*fade(a,start,-1220):source(r,a);
            depth=5+17*(1-fade(shore,.36,1.08));
            ice=fade(climb,.30,.93);
        } else {
            // 主谷上端的冰舌过渡到碎石河床，跌水前的小湖与跌水后冲刷出的深潭分开定高。
            double d=b-channel(r,s,a);
            if(Math.abs(d)>188)return null;
            double broad=s.noise(a/139,b/117,8177);
            double width=14+6*broad+8*fade(a,0,2500);
            double end=Math.max(0,Math.max(-741-a,a-3120));
            double stream=Math.hypot(d/width,end/83);
            double reservoir=Math.hypot((a-1215)/149,d/64)+.069*broad;
            double pool=Math.hypot((a-1419)/79,d/42);
            double low=Math.hypot((a-2980)/165,d/53)+.12*broad;
            bank=Math.min(stream,Math.min(low,a<FALL?reservoir:pool));
            if(bank>=2)return null;
            // 湖口先收成窄槽，再沿两侧岩肋张开。只有水帘正下方一次落到潭底。
            // 让潭岸在下游逐渐展开，避免整片湖岸一起被切成平直的竖墙。
            double neck=fade(a,FALL-34,FALL)*(1-fade(a,FALL+3,FALL+69));
            if(neck>0) {
                double out=Math.max(0,a-FALL);
                double rubble=s.noise(a/15,b/13,8179);
                double throat=11.65+.48*broad+out*(.15+.067*rubble);
                bank+=neck*(Math.abs(d)/throat-bank);
                if(bank>1.12 && out>0)
                    bank=1.12+(bank-1.12)/(1+neck*fade(out,0,36)*(3.7+1.4*rubble));
            }
            double lip=r.grade(FALL,0)-12;
            if(a<FALL) {
                double slope=a<0 ? source(r,a) : r.grade(a,0)-12;
                line=slope+(lip-slope)*fade(a,900,1110);
            } else {
                // 消能潭比湖面低约四十格，待谷底下降到相同高度再接回河道。
                line=Math.min(lip-drop(r),r.grade(a,0)-12);
                if((a-FALL)*r.scale()<1.65 && bank<.81)fall=(int)Math.floor(lip);
            }
            depth=5+7*(1-fade(Math.min(low,Math.min(reservoir,pool)),.35,1));
            ice=fade(-a,170,714);
        }
        return new Meltwater(bank,(int)Math.floor(Math.min(1300,line)),depth,ice,fall,0);
    }

    // 维护提示：这里实际写入水方块。若预览有河而实景缺水，检查 CliffGarden 的两次调用和水帘高度。
    static boolean place(WorldGenLevel world,Site s,int x0,int z0,boolean finish) {
        AlpineDivide r=s.divide();
        // alpha.83 高原端横向收紧，斜向穿过区块的水道需多留一圈余量。
        int pad=r.fan()==null?13:32;
        if(Math.abs(s.across(x0+8,z0+8))>(s.cascading()?1610:990)*r.scale()+pad)return false;
        var pos=new BlockPos.MutableBlockPos();
        boolean changed=false;
        for(int z=z0;z<z0+16;z++)for(int x=x0;x<x0+16;x++) {
            double a=s.along(x,z)/r.scale(),b=s.across(x,z)/r.scale();
            var w=at(r,s,a,b);
            // alpha.103 植被生成完再定位露岩。只换已有实心岩石，不能在悬崖空气里垒石柱。
            if(finish && r.runoff()!=null && a>2420 && a<2700 && w!=null && w.bank>.69)
                changed|=CascadeRock.paint(world,s,r,pos,x,z,a,b,w);
            if(w==null || w.bank>1.12)continue;
            // 两道外侧小径全程在岸上。主径在右支汇口处只跨一次溪，给水面留两格净空。
            if(finish && s.cascading() && a>1720 && a<2200 && w.bank<=1.12
                    && Math.abs(b*r.scale()-r.trail(s,a*r.scale(),0))<2.15) {
                if(world.isEmptyBlock(pos.set(x,w.level+3,z)))
                    changed|=world.setBlock(pos,Blocks.SPRUCE_PLANKS.defaultBlockState(),2);
            }
            int y=(int)Math.floor(w.bed(s,a,w.level));
            // alpha.82 密度恰好过零和表面砾石规则可使实底低一两格。只跟随浅凹槽，
            // 深洞和别的模组已经铺好的水体都不填石。
            if(w.lake!=null || w.spill) {
                // alpha.111 原深洞保护会把水草和已有水源判为悬空，从而漏掉上方整列。
                // 同一湖盆只在设计湖床下方三格内找实底，保留水草、矿石和已有的含水结构。
                int bed=y;
                while(y>bed-3 && !world.getBlockState(pos.set(x,y,z)).isSolid())y--;
                if(world.isEmptyBlock(pos.set(x,y,z)))
                    changed|=world.setBlock(pos,Blocks.CLAY.defaultBlockState(),2);
            } else if(s.cascading() && world.isEmptyBlock(pos.set(x,y,z))) {
                int bottom=y-3;
                while(y>bottom && world.isEmptyBlock(pos.set(x,y-1,z)))y--;
            }
            double patch=s.noise(a/19,b/12,8178);
            // alpha.105 冰舌内部沿斜交的压裂带露出冰块，冰缘仍由原冻结阈值控制。
            double seam=s.valleyScale().passes() && w.frost>.36
                    ? s.noise((a+.58*b)/11,b/6,10512)+.43*s.noise(a/3,b/4,10513):0;
            var ground=world.getBlockState(pos.set(x,y,z));
            // alpha.103 原版浅熔岩湖可能在装饰时挖穿有水的河床。只凝固将与水直接
            // 相接的原版熔岩表面一层，不越过岩层搜索，也不改变深洞和其他模组的流体。
            if(r.runoff()!=null && a>=0 && w.bank<.97 && (ground.isAir() || ground.is(Blocks.LAVA))) {
                int contact=ground.isAir()?y-1:y;
                var surface=world.getBlockState(pos.set(x,contact,z));
                if(surface.is(Blocks.LAVA) && contact<w.level && world.isEmptyBlock(pos.set(x,contact+1,z))) {
                    var crust=surface.getFluidState().isSource()?Blocks.OBSIDIAN:Blocks.COBBLESTONE;
                    changed|=world.setBlock(pos.set(x,contact,z),crust.defaultBlockState(),2);
                    y=contact;
                    ground=world.getBlockState(pos);
                }
            }
            if(!finish && AlpineSurface.mountainMaterial(ground)) {
                var rock=w.frost>.45?Blocks.PACKED_ICE:patch>.31?Blocks.ANDESITE:patch<-.4?Blocks.CLAY:Blocks.GRAVEL;
                changed|=world.setBlock(pos,rock.defaultBlockState(),2);
            }
            // 遇到其他模组挖出的深通道时不填悬空水源，保留原本的河床、结构和矿石。
            // 薄至一格的实心河床也能承水，不能越过它向下搜到洞里。
            boolean supported=w.lake!=null || w.spill || s.cascading() && ground.isSolid() || world.getBlockState(pos.set(x,y-1,z)).isSolid();
            if(!supported) {
                if(!s.cascading() || w.fall==0)continue;
                // 瀑口由上游供水。潭下有洞时只放下降水柱，绝不凭空铺一层水源封洞。
            }
            var sheet=w.sheet(s,a,b);
            for(int h=y;h<=Math.max(w.level,w.fall);h++) {
                var state=world.getBlockState(pos.set(x,h,z));
                // 植被后只复原本湖顶层。水草、含水结构、矿石与模组作物不能当成水来替换。
                if(sheet!=Sheet.OPEN && (h==w.level || h==w.level-1 && sheet==Sheet.SNOW)
                        && (state.isAir() || state.is(Blocks.WATER) || state.is(Blocks.ICE) || state.is(Blocks.SNOW))) {
                    var ice=switch(sheet) {
                        case BLUE -> Blocks.BLUE_ICE;
                        case SEAM -> Blocks.PACKED_ICE;
                        case SNOW -> h==w.level ? Blocks.SNOW_BLOCK : Blocks.PACKED_ICE;
                        default -> Blocks.ICE;
                    };
                    if(!state.is(ice))changed|=world.setBlock(pos,ice.defaultBlockState(),2);
                    continue;
                }
                if(s.massifs() && state.getBlock() instanceof BushBlock && AlpineFeatures.foreign(state))continue;
                // 保留湖冰，只有溢流口接近瀑布的短水舌需要开放。
                boolean outlet=finish && state.is(Blocks.ICE) && (s.cascading()
                        ? CascadeValley.spillway(a,w) : a>=FALL-7 && a<FALL && Math.abs(b-channel(r,s,a))<10);
                if(finish && s.watersheds() && (a>=0 || w.lake!=null || w.spill) && h<=w.level && w.bank<.97 && state.is(Blocks.ICE))outlet=true;
                // 冷群系可在植被阶段用细雪回填冰槽，只在已规划的冰舌内部复原冰面。
                boolean glacial=finish && s.cascading() && h<=w.level && w.frost>.36 && w.bank<.83
                        && (state.is(Blocks.POWDER_SNOW) || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.ICE));
                // 仅在湖内复原未满的原版水，含水植物原样保留。
                boolean pool=(w.lake!=null || w.spill && h<=w.level) && state.is(Blocks.WATER) && !state.getFluidState().isSource();
                if(!pool && !outlet && !glacial && !state.isAir() && !(state.getBlock() instanceof BushBlock)
                        && !state.is(Blocks.SNOW) && !state.is(Blocks.MOSS_CARPET))continue;
                double frost=w.frost+.17*patch+.1*w.bank;
                var block=!supported || h>w.level ? Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,8)
                        :frost>.8 && h==w.level && seam<.38 ? Blocks.SNOW_BLOCK.defaultBlockState()
                        :frost>.36 ? (patch+.52*seam>.18?Blocks.BLUE_ICE:Blocks.PACKED_ICE).defaultBlockState()
                        :Blocks.WATER.defaultBlockState();
                // alpha.96 深层仍为水源，冰舌和瀑帘不覆盖。未承托的下降水不能改成横向流。
                if(w.liquid>0 && h==w.level && block.is(Blocks.WATER) && supported)
                    block=block.setValue(LiquidBlock.LEVEL,w.liquid);
                changed|=world.setBlock(pos,block,2);
            }
            if(finish && supported && s.valleyScale().passes() && w.frost>.46 && w.bank<.86 && w.fall==0) {
                // 冰脊仅在原冰面之上长一至三格。由绝对坐标定形，不随装饰次数增高。
                var base=world.getBlockState(pos.set(x,w.level,z));
                if(!(base.is(Blocks.SNOW_BLOCK) || base.is(Blocks.BLUE_ICE) || base.is(Blocks.PACKED_ICE)))continue;
                int ridge=(int)Math.round(3*fade(w.frost,.46,.85)*fade(seam+.41*patch,.12,1.09));
                for(int n=1;n<=ridge;n++) {
                    var old=world.getBlockState(pos.set(x,w.level+n,z));
                    if(!old.isAir() && !old.is(Blocks.SNOW))break;
                    var cap=n==ridge && patch<-.08?Blocks.SNOW_BLOCK:seam>.72?Blocks.BLUE_ICE:Blocks.PACKED_ICE;
                    changed|=world.setBlock(pos,cap.defaultBlockState(),2);
                }
            }
        }
        return changed;
    }
}
