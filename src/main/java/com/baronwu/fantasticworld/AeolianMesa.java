package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.PeakHeight.fade;
import static com.baronwu.fantasticworld.Planet.noise;
import static com.baronwu.fantasticworld.Planet.point;

/**
 * alpha.102 沿沙路展开宽台地、侧谷和风蚀残台。读单片沙漠的几何与种子。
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
        return Math.min(wall,tributary)+2.5*noise(x/12.,z/12.,s^0xAC05);
    }

    // 先堆坡脚，再在约十格水平距离内立起主崖，最后保留完整的硬岩台面。
    private static double profile(double edge) {
        return .13*fade(edge,-18,1)+.79*fade(edge,0,11)+.08*fade(edge,9,19);
    }

    record Shape(double floor,double edge,double wall,double table,Footprint rock) {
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
        double wall=d.relief()*(.33+.18*shelf+.035*noise(x/92.,z/92.,s^0xAC09))*profile(edge);
        Footprint rock=distance>9 ? footprint(d,x,z) : null;
        return new Shape(floor,edge,wall,rock==null ? 0 : rock.height,rock);
    }

    // 64 格一格场地。中心偏移最多 8 格，最大半径含轮廓扰动小于 24，不会跨格截断。
    static final int CELL=64;
    record Site(int x,int z,double cos,double sin,double radius,double depth,double height,boolean arch) {}
    record Footprint(double height,double radial,double opening,boolean arch) {}

    static Site site(AeolianDesert d,int i,int j) {
        long s=d.seed()^0xAC10;
        if(point(i,j,s)<-.58)return null; // 留两成自然空隙，破除等距柱阵
        int x=i*CELL+CELL/2+(int)(8*point(i,j,s^1));
        int z=j*CELL+CELL/2+(int)(8*point(i,j,s^2));
        double distance=Math.abs(offset(d,x,z));
        if(distance<26 || d.weight(x,z)<.93 || bank(d,x,z,distance)>-12)return null;
        // point 返回 [-1,1)，半径为 10–22 格。近路或近台缘者按可用空间收缩。
        double radius=Math.min(16+6*point(i,j,s^3),(distance-10)*.58);
        double angle=Math.PI*point(i,j,s^4);
        double ca=Math.cos(angle),sa=Math.sin(angle);
        double height=Math.clamp(d.relief()*.12,18,54)*(.95+.27*point(i,j,s^5));
        boolean arch=radius>=16 && height>20 && point(i,j,s^6)>.18;
        double depth=radius*(arch?.54:.82+.11*point(i,j,s^7));
        // 岩窗只能出现在两端都通向谷地的长台上。沿真实短轴正反检查，并为两侧洞口额外留六格。
        if(arch)for(int t=-(int)depth-6;t<=depth+6;t+=2) {
            int px=x-(int)Math.round(sa*t),pz=z+(int)Math.round(ca*t);
            double path=Math.abs(offset(d,px,pz));
            if(path<14 || bank(d,px,pz,path)>-17 || d.weight(px,pz)<.85) {
                arch=false;
                break;
            }
        }
        return new Site(x,z,ca,sa,radius,depth,height,arch);
    }

    private static Footprint footprint(AeolianDesert d,int x,int z) {
        int i=Math.floorDiv(x,CELL),j=Math.floorDiv(z,CELL);
        Site a=site(d,i,j);
        if(a==null)return null;
        int dx=x-a.x,dz=z-a.z;
        double u=(dx*a.cos+dz*a.sin)/a.radius;
        double v=(dz*a.cos-dx*a.sin)/a.depth;
        // 略方的风蚀顶边，低频变形保持厚岩板连续。岩窗随进深逐渐放宽。
        if(Math.abs(u)>1.1 || Math.abs(v)>1.1)return null;
        double radius=Math.sqrt(u*u+v*v-.40*u*u*v*v);
        radius+=.065*noise(x/10.,z/10.,d.seed()^0xAC20);
        if(radius>1)return null;
        double half=.34+.08*v*v;
        double opening=a.arch && Math.abs(u)<half
                ? .23+.39*Math.sqrt(1-u*u/(half*half)) : 0;
        // 边缘仅降低约两格，保持外缘岩帽厚度。
        double height=a.height-2*fade(radius,.78,1)+1.4*noise(x/17.,z/17.,d.seed()^0xAC21);
        return new Footprint(height,radius,opening,a.arch);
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
                   double table,double radial,double opening,boolean arch,int shift) {
        double density(int y,double base) {
            if(blend<=0)return base;
            double dy=y-floor;
            int recess=inset(bed(y,shift));
            double rock= switch(recess) {
                case 1 -> shallow;
                case 2 -> middle;
                case 3 -> deep;
                default -> top;
            };
            // 顶部留一层完整的岩板，足够厚的地层才允许向内退。
            if(top-dy<6)rock=top;
            boolean solid=dy<=rock;
            if(!solid && dy<=table && dy>opening) {
                // 下部坡脚略宽，腰部收束，肩部连续外扩。拱腿比独立岩颈更厚。
                double t=dy/table;
                double neck=arch?.84:.55;
                double radius=neck+.17*(1-fade(t,0,.35))+(1-neck)*fade(t,.48,.79);
                if(t<.74)radius-=recess*.018;
                solid=radial<=radius;
            }
            double target=solid ? MountainSurface.LIMIT : -MountainSurface.LIMIT;
            return blend==1 ? target : base+blend*(target-base);
        }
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
        double scale=shape.edge>0 ? wall/profile(shape.edge) : 0;
        var f=shape.rock;
        double table=shape.table*weight;
        return new Section(blend,floor,wall,scale*profile(shape.edge-1),scale*profile(shape.edge-2),
                scale*profile(shape.edge-3),table,f==null ? 0 : f.radial,f==null ? 0 : f.opening*table,
                f!=null && f.arch,shift(x,z,d.seed()));
    }
}
