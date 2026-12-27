package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.PeakHeight.fade;
import static com.baronwu.fantasticworld.Planet.noise;
import static com.baronwu.fantasticworld.Planet.point;

/**
 * alpha.104 沿沙路展开宽台地、侧谷和风蚀残台。读单片沙漠的几何与种子。
 * 地图抬升和密度都使用同一个剖面。岩檐、岩颈和拱洞在列内求交，不读邻区块。
 */
final class AeolianMesa {
    private AeolianMesa() {}

    // 路中线和 /bfw go desert 共用。近处沙路宽约 8 格，两侧另留可供绕行的路肩。
    static double offset(AeolianDesert d,int x,int z) {
        return d.across(x,z)-d.corridorPath(d.along(x,z));
    }

    // 到主谷和支谷两条边线取较小值。两个尺度分别弯曲整段台缘和局部岬角。
    private static double bank(AeolianDesert d,int x,int z,double distance) {
        long s=d.seed();
        double width=Math.clamp(d.radius()*.12,60,125);
        double meander=.28*noise(x/89.,z/89.,s^0xAC01)+.085*noise(x/24.,z/24.,s^0xAC02);
        double wall=distance-width*(1+meander);
        // 支谷间留出整片平顶，向源头收窄，避免每座台地都被等宽沟壑切碎。
        double tributary=Math.abs(noise(x/135.,z/135.,s^0xAC03))*155
                -26-29*noise(x/201.,z/201.,s^0xAC04);
        // alpha.105 每片沙漠都有一条横穿主路的曲折出口。崖脚从通道外侧抬升，
        // 选址也要避开此线，不让外伸的岩帽把这条沙路夹死。
        if(d.galleries())wall=Math.min(wall,Math.abs(exit(d,x,z))-37);
        return Math.min(wall,tributary)+2.5*noise(x/12.,z/12.,s^0xAC05);
    }

    static double exit(AeolianDesert d,int x,int z) {
        double v=d.across(x,z);
        return d.along(x,z)-.16*d.radius()*point(1,3,d.seed()^10520)-34*Math.sin(v/128.);
    }

    // 先堆坡脚，再在约十格水平距离内立起主崖，最后保留完整的硬岩台面。
    private static double profile(double edge,double bench) {
        if(bench==0)return .13*fade(edge,-18,1)+.79*fade(edge,0,11)+.08*fade(edge,9,19);
        // alpha.104 下崖先升至四成高度，随后缓出一层可长树的阶地。上崖后退量沿壁变化，
        // 让阶地自然收尖，在岩岬处仍能看到从谷底直达高处的整面岩壁。
        double inner=edge-bench;
        return .09*fade(edge,-17,0)+.32*fade(edge,-2,6)
                +.52*fade(inner,5,13)+.07*fade(inner,11,19);
    }

    record Shape(double floor,double edge,double wall,double bench,double table,Footprint rock) {
        double height() {return floor+Math.max(wall,table);}
    }

    static Shape sample(AeolianDesert d,int x,int z) {
        long s=d.seed();
        double distance=Math.abs(offset(d,x,z));
        double edge=bank(d,x,z,distance);
        // 谷底长波坡度允许逐格步行，岩壁下风侧堆积几格缓坡。顶高分为前后两级。
        double floor=3+2.2*noise(x/43.,z/43.,s^0xAC06)
                +fade(distance,8,42)*(4+4*noise(x/23.,z/23.,s^0xAC07));
        double shelf=fade(noise(x/171.,z/171.,s^0xAC08),-.13,.12);
        double variation=noise(x/92.,z/92.,s^0xAC09);
        // 近处残台、崖腰和高台三层轮廓可同时入画。默认尺度最上层约 80–120 格，
        // 保留大块平顶给疏林，在 1–26 格的后退带内交替露出岩壁和树丛。
        double bench=d.gardens()?Math.clamp(13+15*noise(x/76.,z/76.,s^0xAC24),1,26):0;
        // 小斑块里不能把同宽阶地压在过矮的崖上。保留额外起伏，避免支沟摊成平地。
        double compact=1-fade(d.radius(),640,1050);
        double relief=d.gardens()?(.205+.080*shelf+.026*variation)*(1+.24*compact):.33+.18*shelf+.035*variation;
        // alpha.105 加高上层但不抬走底层阶地。谷底沙堆避开两条路，步行带不叠短波。
        if(d.galleries()) {
            double clear=Math.min(distance,Math.abs(exit(d,x,z)));
            floor+=fade(clear,7,21)*(1.2*noise(x/18.,z/17.,s^10521)+.36*noise(x/9.,z/10.,s^10522));
            relief*=1+.31*fade(edge-bench,5,18);
        }
        double wall=d.relief()*relief*profile(edge,bench);
        Footprint rock=distance>9 ? footprint(d,x,z) : null;
        return new Shape(floor,edge,wall,bench,rock==null ? 0 : rock.height,rock);
    }

    // 每 64 格一个候选。位置偏移 16 格，岩帽可跨单元，实际检索包含最近的相邻单元。
    // alpha.104 最大长轴半径 36 格，连同轮廓扰动和偏移不会触及第二个相邻单元。
    static final int CELL=64;
    record Site(int x,int z,double cos,double sin,double radius,double depth,double height,boolean arch,boolean mine) {}
    record Footprint(double height,double radial,double opening,boolean arch,Site mine) {}

    // 按地貌实例隔离相邻场地，避免旧版按格号缓存时可能在不同斑块间串用。
    private static final class Sites {
        AeolianDesert owner;
        final Site[] values=new Site[64];
        final long[] keys=new long[64];
        final boolean[] used=new boolean[64];
    }
    private static final ThreadLocal<Sites> SITES=ThreadLocal.withInitial(Sites::new);

    static Site site(AeolianDesert d,int i,int j) {
        var cache=SITES.get();
        if(cache.owner!=d) {
            cache.owner=d;
            java.util.Arrays.fill(cache.used,false);
        }
        int slot=(i&7)+8*(j&7);
        long key=((long)i<<32)|Integer.toUnsignedLong(j);
        if(!cache.used[slot] || cache.keys[slot]!=key) {
            cache.values[slot]=build(d,i,j);
            cache.keys[slot]=key;
            cache.used[slot]=true;
        }
        return cache.values[slot];
    }

    private static int center(int i,int j,long seed) {
        return i*CELL+CELL/2+(int)(16*point(i,j,seed));
    }

    private static Site build(AeolianDesert d,int i,int j) {
        long s=d.seed()^0xAC10;
        // 新版留下约 5% 空场，地貌和间距仍会淘汰不合适的位置。
        double empty=d.galleries()?-.90:-.58;
        if(point(i,j,s)<empty)return null;
        int x=center(i,j,s^1);
        int z=center(j,i,s^2);
        double distance=Math.abs(offset(d,x,z));
        if(distance<26 || d.weight(x,z)<.93 || bank(d,x,z,distance)>(d.galleries()?-7:-12))return null;
        if(d.galleries() && Math.abs(exit(d,x,z))<30)return null;
        // point 返回 [-1,1)，半径 13–28 格。按最近邻距离收缩，岩窗与相邻岩颈间留通道。
        double broad=point(i,j,s^3);
        // 加宽岩帽并保留少数小残台，邻岩争夺的狭窄区域仍自动收缩。沙路旁预留路肩。
        double radius=d.gardens()?Math.min(28+8*broad,(distance-10)*.69)
                :Math.min(20.5+7.5*broad,(distance-10)*.57);
        if(d.galleries())radius=Math.min(36,Math.min(33+7*broad,.75*(Math.min(distance,Math.abs(exit(d,x,z)))-8)));
        for(int u=i-1;u<=i+1;u++)for(int v=j-1;v<=j+1;v++) {
            if((u==i && v==j) || point(u,v,s)<empty)continue;
            double gap=Math.hypot(x-center(u,v,s^1),z-center(v,u,s^2));
            radius=Math.min(radius,(d.gardens()?.469:.43)*(gap-3));
        }
        if(radius<12)return null;
        double angle=Math.PI*point(i,j,s^4);
        double ca=Math.cos(angle),sa=Math.sin(angle);
        // 小岩台随宽度降低，少量宽台保留较高岩颈，避免低地出现同高细柱。
        double height=Math.clamp(d.relief()*.099,18,52)*(.93+.27*point(i,j,s^5))
                *Math.min(1,radius/19);
        // 宽台的高度受整组地层控制，邻近台面常可平视。小岩塔仍有明显高低错落。
        if(d.gardens())height=Math.clamp(d.relief()*.086,17,46)
                *(.99+.19*point(i,j,s^5)+.23*noise(x/120.,z/120.,s^0xAC25))*Math.min(1,radius/21);
        if(d.galleries())height*=1.25+.48*fade(radius,15,31);
        boolean arch=radius>=17 && height>22 && point(i,j,s^6)>.18;
        double depth=radius*(arch?.54:d.gardens()?.88+.12*point(i,j,s^7):.82+.11*point(i,j,s^7));
        // 岩窗只能出现在两端都通向谷地的长台上。沿真实短轴正反检查，并为两侧洞口额外留六格。
        if(arch)for(int t=-(int)depth-6;t<=depth+6;t+=2) {
            int px=x-(int)Math.round(sa*t),pz=z+(int)Math.round(ca*t);
            double path=Math.abs(offset(d,px,pz));
            if(path<14 || bank(d,px,pz,path)>-17 || d.weight(px,pz)<.85) {
                arch=false;
                break;
            }
        }
        // alpha.105 不能把主崖的坡脚当矿道地面。沿短向从岩心检查到两端露天，
        // 包括两侧支架；不通过的残台保持实心，不用装饰阶段清空建筑和矿脉。
        boolean mine=d.galleries() && !arch && radius>=18 && height>=30 && point(x,z,d.seed()^10523)>.16;
        if(mine) {
            boolean east=Math.abs(sa)>Math.abs(ca);
            int reach=(int)Math.ceil(Math.min(radius,depth/Math.max(Math.abs(sa),Math.abs(ca))))+3;
            scan:for(int t=-reach;t<=reach;t++)for(int side=-2;side<=2;side+=2) {
                int px=x+(east?t:side),pz=z+(east?side:t);
                if(bank(d,px,pz,Math.abs(offset(d,px,pz)))> -17 || d.weight(px,pz)<.95) {
                    mine=false;
                    break scan;
                }
            }
        }
        return new Site(x,z,ca,sa,radius,depth,height,arch,mine);
    }

    private static Footprint footprint(AeolianDesert d,int x,int z) {
        int i=Math.floorDiv(x,CELL),j=Math.floorDiv(z,CELL);
        int ni=i+(Math.floorMod(x,CELL)<CELL/2 ? -1 : 1);
        int nj=j+(Math.floorMod(z,CELL)<CELL/2 ? -1 : 1);
        var here=footprint(d,x,z,site(d,i,j));
        if(here!=null)return here;
        var side=footprint(d,x,z,site(d,ni,j));
        if(side!=null)return side;
        var end=footprint(d,x,z,site(d,i,nj));
        return end!=null ? end : footprint(d,x,z,site(d,ni,nj));
    }

    private static Footprint footprint(AeolianDesert d,int x,int z,Site a) {
        if(a==null)return null;
        int dx=x-a.x,dz=z-a.z;
        double u=(dx*a.cos+dz*a.sin)/a.radius;
        double v=(dz*a.cos-dx*a.sin)/a.depth;
        // 略方的风蚀顶边，低频变形保持厚岩板连续。岩窗随进深逐渐放宽。
        if(Math.abs(u)>1.1 || Math.abs(v)>1.1)return null;
        double radius=Math.sqrt(u*u+v*v-.40*u*u*v*v);
        // alpha.104 沿斜交节理削去一侧岩角。大尺度缺口让同组残台朝同一方向退蚀，
        // 再用 5 格左右的小尺度扰动打散台缘。仅削外圈，不进入承重岩颈或岩窗两脚。
        if(d.gardens() && !a.arch) {
            double wind=noise(x/18.,z/16.,d.seed()^0xAC20);
            double notch=.25*wind+.067*noise(x/5.,z/5.,d.seed()^0xAC26);
            double facet=Math.max(u+.41*v,-v-.52*u);
            radius+=Math.max(0,facet+.08-radius)*fade(radius,.51,.86);
            radius+=Math.clamp(notch,-.092,.26)*fade(radius,.52,.90);
        } else radius+=.065*noise(x/10.,z/10.,d.seed()^0xAC20);
        if(radius>1)return null;
        double half=.38+.07*v*v;
        double opening=a.arch && Math.abs(u)<half
                ? .19+.40*Math.sqrt(1-u*u/(half*half)) : 0;
        // 边缘仅降低约两格，保持外缘岩帽厚度。
        double height=a.height-2*fade(radius,.78,1)+1.4*noise(x/17.,z/17.,d.seed()^0xAC21);
        if(d.gardens()) {
            // 上部的阶梯是同一块硬岩向外剥落，降低的边缘不能削穿天然石拱。
            double wear=radius+.16*noise(x/11.,z/11.,d.seed()^0xAC27);
            height-=Math.min(2.5,.10*a.height)*fade(wear,.58,.93);
        }
        // alpha.105 在足够厚的残台底部保留五格宽的双向矿廊。开口先进入密度，
        // 后面的装饰只往空气里放支架，不能凿掉矿石、模组生态或结构方块。
        Site mine=null;
        if(a.mine && Math.abs(AeolianMine.cross(a,dx,dz))<=2) {
            mine=a;
            opening=5.5/height;
        }
        return new Footprint(height,radius,opening,a.arch,mine);
    }

    // 岩色与退蚀共用沉积面。缓倾约两格，层组长 53 格，深浅软层宽度不同。
    static int shift(int x,int z,long seed) {
        return (int)Math.round(2.4*noise(x/93.,z/93.,seed^0xAC22)+noise(x/34.,z/34.,seed^0xAC23));
    }

    static int bed(int y,int shift) {return Math.floorMod(y+shift,53);}

    private static int inset(int layer) {
        // 软层从下缘逐步内退，顶缘迅速回到硬层。两条薄夹层只浅蚀。
        return switch(layer) {
            case 5,6,7,23,24,39,40,41 -> 1;
            case 8,9,10,25,26,42,43,44,45 -> 2;
            case 11,12,13,46,47 -> 3;
            default -> 0;
        };
    }

    // 预先求出三种内退量对应的崖高，不再为每列取 64 次邻域抬升。
    record Section(double blend,double floor,double top,double shallow,double middle,double deep,
                   double table,double radial,double opening,boolean arch,int shift,boolean gardens,Site mine) {
        private double reach(int recess) {
            return switch(recess) {
                case 1 -> shallow;
                case 2 -> middle;
                case 3 -> deep;
                default -> top;
            };
        }

        double density(int y,double base) {
            double dy=y-floor;
            if(blend==1 && dy>Math.max(top,table))return -MountainSurface.LIMIT;
            int recess=inset(bed(y,shift));
            boolean solid=dy<=reach(recess);
            // alpha.102 陡崖相邻列高差可超过六格。强留列顶会产生悬浮竖条，
            // 故让薄于三格的檐尖随下方软层退去。整块平顶、坡脚与厚檐不受影响。
            if(solid && top-dy<2 && dy>deep) {
                solid=dy-1<=reach(inset(bed(y-1,shift)))
                        && (top-dy>=1 || dy-2<=reach(inset(bed(y-2,shift))));
            }
            if(!solid && dy<=table && dy>opening) {
                // 下部坡脚略宽，腰部收束，肩部连续外扩。拱腿比独立岩颈更厚。
                double t=dy/table;
                double neck=arch?.84:.59;
                double radius=neck+.24*(1-fade(t,0,.42))+(1-neck)*fade(t,.39,.82);
                if(gardens && !arch) {
                    // 岩颈在中上部保持内收，再在顶部约两成厚度内伸出檐口。底脚保留承重锥。
                    radius=.51+.38*(1-fade(t,.02,.40))+.49*fade(t,.48,.84);
                }
                // 新版石拱下缘沿高度连续外扩。逐层内缩会在拱腹留下单独一格的薄片，
                // 故水平软层仅在两侧主崖内退，独立残台由上面的连续腰线控制。
                if(!gardens && t<.74)radius-=recess*.018;
                solid=radial<=radius;
            }
            double target=solid ? MountainSurface.LIMIT : -MountainSurface.LIMIT;
            return blend==1 ? target : base+blend*(target-base);
        }
    }

    private static double inward(AeolianDesert d,int x,int z) {
        return bank(d,x,z,Math.abs(offset(d,x,z)))-Math.clamp(13+15*noise(x/76.,z/76.,d.seed()^0xAC24),1,26);
    }

    static Section section(AeolianDesert d,Planet planet,int x,int z) {
        double weight=d.weight(x,z)*Math.min(1,d.strength());
        // 只在内陆核心接管地面以上的实体，边缘和海岸交还原来的低地密度。
        double blend=fade(weight,.18,.78)*fade(planet.earth().cachedMargin(x,z),.02,.06);
        if(blend<=0)return null;
        var shape=sample(d,x,z);
        double rise=planet.zones().lift(x,z,0);
        double base=70+rise-weight*shape.height();
        double floor=TerrainScale.surface(planet.options(),base+shape.floor*weight,0,
                TerrainScale.lowland(planet,x,z));
        double wall=shape.wall*weight;
        double scale=shape.wall>0 ? wall/profile(shape.edge,shape.bench) : 0;
        // alpha.105 只在有向内加厚的相邻岩壁上退蚀软层。孤立尖角没有横向支撑，
        // 再切去腰部会留下整段悬空的硬岩（种子 0，11521/-1863）。只读几何，不递归求密度。
        double recess=1;
        if(d.galleries() && wall>0 && shape.edge<shape.bench+22) {
            double best=Math.max(Math.max(inward(d,x-1,z),inward(d,x+1,z)),
                    Math.max(inward(d,x,z-1),inward(d,x,z+1)));
            recess=fade(best-(shape.edge-shape.bench),.55,3.3);
        }
        var f=shape.rock;
        double table=shape.table*weight;
        return new Section(blend,floor,wall,scale*profile(shape.edge-recess,shape.bench),scale*profile(shape.edge-2*recess,shape.bench),
                scale*profile(shape.edge-3*recess,shape.bench),table,f==null ? 0 : f.radial,f==null ? 0 : f.opening*table,
                f!=null && f.arch,shift(x,z,d.seed()),d.gardens(),f==null?null:f.mine);
    }
}
