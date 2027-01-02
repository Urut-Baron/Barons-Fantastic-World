package com.baronwu.fantasticworld;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.File;
import java.util.Arrays;
import java.util.Properties;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;
import static com.baronwu.fantasticworld.HangingValleys.Site;

/**
 * alpha.111 用实际高度、坡度、冰川和湖岸判定做同机位透视预览，供版本回归检查。
 * alpha.112 每两格一个顶点，两代均按 alpha.111 层理着色。林木是选址估计，冰桥按实体剖面投影。
 * alpha.113 三代机位固定，第四山组同屏投影岩拱和冰桥，避免漏看叠桥。
 * alpha.114 保留上版配色，新增雪坡近景和主冰流汇合处。新草甸按地形计算混色，群系底色近似。
 * 不运行植被装饰，不读取玩家世界。光照和岩石色按材质近似。
 */
public final class AlpinePreview {
    private static final int N=1941,STEP=2;
    private final int[] height=new int[N*N],color=new int[N*N];
    private final byte[] grove=new byte[N*N];
    private final Site s;
    private final AlpineDivide r;
    private final double k;
    private static final int[] ROCK={0x888b8e,0x919190,0x515360,0x956352,0xbbbcb9,0x434448,0x777976,0xd6d3d3};

    private static int shade(int c,double l) {
        return (int)Math.min(255,(c>>16)*l)<<16 | (int)Math.min(255,(c>>8&255)*(.13+.87*l))<<8
                | (int)Math.min(255,(c&255)*(.23+.77*l));
    }
    private static int mix(int c,int d,double t) {
        t=Math.clamp(t,0,1);
        return (int)((c>>16)*(1-t)+(d>>16)*t)<<16 | (int)((c>>8&255)*(1-t)+(d>>8&255)*t)<<8
                | (int)((c&255)*(1-t)+(d&255)*t);
    }

    AlpinePreview(int version,int group) {
        boolean legacy=version==111;
        var props=new Properties();
        TerrainOptions.DEFAULT.write(props);
        if(version<=113)props.remove("alpineDrifts");
        if(version<=112)props.remove("alpineButtresses");
        if(legacy)props.remove("alpineSnowfields");
        var p=Planet.create(487361,Geography.DEFAULT,TerrainOptions.read(props,true));
        s=p.valleys().get(group);
        r=s.divide();
        k=r.scale();
        System.out.printf("VIEW SCALE k=%.3f head=%.1f rise=%.3f%n",k,r.head(),r.rise());
        IntStream.range(0,N).parallel().forEach(j->{
            for(int i=0;i<N;i++) {
                int x=s.x()+STEP*(i-N/2),z=s.z()+STEP*(j-N/2),n=i+j*N;
                var c=CliffProfile.at(s,x,z);
                if(c==null)continue;
                height[n]=(int)Math.ceil(c.floor())-1;
                if(c.waterBasin() && c.waterline()>height[n]) {
                    height[n]=(int)c.waterline();
                    double a=s.along(x,z)/k,b=s.across(x,z)/k;
                    var w=Meltwater.at(r,s,a,b);
                    color[n]=w==null?0x558d9e:w.lake()!=null?w.lake().color(w.lake().distance(a,b)):
                            w.frost()>.36?0x96c9dd:0x468291;
                }
            }
        });
        IntStream.range(3,N-3).parallel().forEach(j->{
            for(int i=3;i<N-3;i++) {
                int n=i+j*N,y=height[n],x=s.x()+STEP*(i-N/2),z=s.z()+STEP*(j-N/2);
                if(y==0)continue;
                double dx=(height[n+1]-height[n-1])*.25,dz=(height[n+N]-height[n-N])*.25;
                double slope=0;
                for(int d:new int[]{1,3}) {
                    double total=0;
                    for(int u=-1;u<=1;u++)for(int v=-1;v<=1;v++)if(u!=0 || v!=0) {
                        double dy=height[n+(u+v*N)*d]-y;
                        total+=dy*dy/(u*u+v*v);
                    }
                    slope+=(d==1?.42:.58)*Math.sqrt(total)/(4*d);
                }
                double a=s.along(x,z)/k,b=s.across(x,z)/k;
                int base=color[n];
                boolean liquid=base!=0;
                if(!liquid) {
                    double line=AlpineClimate.line(s,p.pole(),x,z);
                    double hollow=Math.clamp(((height[n-3]+height[n+3]+height[n-3*N]+height[n+3*N])*.25-y)/6.,-1,1)/Math.sqrt(1+slope*slope);
                    double aspect=(height[n+3*N]-height[n-3*N])/(12*Math.sqrt(1+slope*slope))*Math.tanh(-z/3500.);
                    int face=(int)Math.max(Math.abs(dx),Math.abs(dz));
                    var beds=MountainBeds.folded(s,a,b);
                    base=ROCK[beds.alpine(y).ordinal()];
                    if(y>=line-22) {
                        var pack=AlpineClimate.surface(s,x,y,z,y-line,slope,hollow,aspect,.4*s.noise(a/77,b/59,632),0,face).snow();
                        if(pack.depth()>0)base=pack.iceStart()==0?0x8ec9dd:0xf3f6fa;
                        else if(s.relief().massif().traverse.debris(s,a,b))base=0x424956;
                        // 两格网格覆盖四列，估计可长树的位置。实际树冠、积雪碰撞与地物冲突由游戏验收。
                        if(!legacy && pack.iceStart()>0 && y<=r.head()+409*r.rise()
                                && !AlpineTraverse.opening(s,a*k,b*k) && !r.clearing(s,a*k,b*k)
                                && !(a> -530 && a<485 && r.trailDistance(s,a*k,b*k)<8)) {
                            double chance=SnowShoulder.chance(s,a,b,y-line,slope);
                            if(.5+.5*Planet.point(x,z,s.seed()^8931)<chance*STEP*STEP)
                                grove[n]=(byte)(9+4*Planet.point(x,z,s.seed()^11230));
                        }
                    } else {
                        double lateral=(b-s.relief().massif().traverse.ridge(s,r,a))*k;
                        double outer=(b-AlpineShoulder.ridge(s,r,a))*k;
                        double crest=1-PeakHeight.fade(Math.min(Math.abs(lateral),Math.abs(outer)),51,193);
                        if(AlpineTraverse.outcrop(s,a,lateral)<=1.2 && AlpineShoulder.rocks(s,a,outer)<=1.2
                                && slope<.89+.27*crest+.15*PeakHeight.fade(line-y,22,125)) {
                            base=version<=113?0xafe2bf:ValleyWeather.palette(0x86b65d,
                                    ValleyWeather.meadow(a,b,y,r.head(),r.rise()),
                                    ValleyWeather.coolness(a,y,r.head(),r.rise()),x,z);
                        }
                    }
                }
                double sun=Math.max(0,(.77+.48*dx+.42*dz)/Math.sqrt(1+dx*dx+dz*dz));
                double ambient=0;
                for(int d=2;d<231;d+=1+d/6) {
                    int xx=i-(int)(.75*d),zz=j-(int)(.66*d);
                    if(xx<0 || zz<0)break;
                    if(height[xx+zz*N]>y+2.25*d){sun*=.1;break;}
                }
                for(int d=2;d<=27 && i>d && j>d && i+d<N && j+d<N;d*=2) {
                    double dy=(height[n+d]+height[n-d]+height[n+N*d]+height[n-N*d])*.25-y;
                    ambient+=.048*Math.clamp(dy/(d*2),0,1);
                }
                color[n]=shade(base,(liquid?.92:.47+.64*sun)-ambient);
            }
        });
    }

    private static final int W=1280,H=650;
    private double camX,camZ,camY,cs,sn,up,tilt,focal;
    private int[] pixels;
    private final double[] depth=new double[W*H];
    private record V(double x,double y,double d) {}

    private V vertex(int i,int j) {
        double x=s.x()+STEP*(i-N/2)-camX,z=s.z()+STEP*(j-N/2)-camZ,y=height[i+j*N]-camY;
        return project(x,y,z);
    }

    private V project(double x,double y,double z) {
        double along=cs*x+sn*z,t=-sn*x+cs*z;
        double d=along*up+y*tilt;
        return new V(W*.5+focal*t/d,H*.5-focal*(y*up-along*tilt)/d,d);
    }

    private void triangle(V a,V b,V c,int rgb) {
        if(a.d<2 || b.d<2 || c.d<2 || rgb==0)return;
        int xmin=(int)Math.max(0,Math.ceil(Math.min(a.x,Math.min(b.x,c.x))));
        int xmax=(int)Math.min(W-1,Math.max(a.x,Math.max(b.x,c.x)));
        int ymin=(int)Math.max(0,Math.ceil(Math.min(a.y,Math.min(b.y,c.y))));
        int ymax=(int)Math.min(H-1,Math.max(a.y,Math.max(b.y,c.y)));
        if(xmin>xmax || ymin>ymax)return;
        double ax=b.x-a.x,ay=b.y-a.y,bx=c.x-a.x,by=c.y-a.y;
        double det=ax*by-ay*bx;
        if(Math.abs(det)<1e-9)return;
        int col=mix(rgb,0xc3d6e9,1-Math.exp(-a.d/5300));
        for(int j=ymin;j<=ymax;j++)for(int i=xmin;i<=xmax;i++) {
            double s=((i-a.x)*by-(j-a.y)*bx)/det,t=(ax*(j-a.y)-ay*(i-a.x))/det;
            if(s<0 || t<0 || s+t>1)continue;
            int n=i+W*j;
            double z=a.d+s*(b.d-a.d)+t*(c.d-a.d);
            if(z<depth[n]){depth[n]=z;pixels[n]=col;}
        }
    }

    // 冰桥上下面分开绘制，不能把最高列以下的空气画成蓝色实心墙。
    private V bridgePoint(IceBridge ice,int i,int j,int layer) {
        double t=i/120.,v=ice.b()+ice.span()*t;
        double u=ice.bend(t)+j/30.*ice.radius()*(.81+.41*t*t);
        var c=ice.column(s,u,v);
        // 逼近风蚀后的真实边界，末端顶、底共用一条轮廓。
        while(c==null && Math.abs(u-ice.bend(t))>.1) {
            u=ice.bend(t)+(u-ice.bend(t))*.97;
            c=ice.column(s,u,v);
        }
        int h=layer==0?c.top()+1:layer==1?c.snow():c.bottom();
        return project(s.x(u*k,v*k)-camX,h-camY,s.z(u*k,v*k)-camZ);
    }

    // alpha.113 把天然岩拱和冰桥放在同一深度缓冲。沿跨度细分，再从实际列的顶、底封边。
    private V rockPoint(AlpineLandmarks.Arch arch,int i,int j,boolean top) {
        double v=arch.b()+arch.span()*i/160.;
        double mid=arch.a()+13*(1-Math.pow(i/160.,2))+11*s.noise(v/83,arch.a()/86,11141);
        double u=mid+j*2;
        var c=arch.column(s,u,v);
        while(c==null && Math.abs(u-mid)>.15) {
            u=mid+.93*(u-mid);
            c=arch.column(s,u,v);
        }
        if(c==null)return null;
        return project(s.x(u*k,v*k)-camX,(top?c.top()+1:c.bottom())-camY,s.z(u*k,v*k)-camZ);
    }

    private void rock() {
        var arch=s.relief().massif().landmarks(s).arch();
        if(arch==null)return;
        for(int i=-160;i<160;i++) {
            V[] prev=null;
            for(int j=-46;j<=46;j++) {
                var next=new V[]{rockPoint(arch,i,j,true),rockPoint(arch,i+1,j,true),
                        rockPoint(arch,i,j,false),rockPoint(arch,i+1,j,false)};
                if(Arrays.asList(next).contains(null)){prev=null;continue;}
                if(prev!=null)for(int side:new int[]{0,2}) {
                    int paint=side==0?0xe7ebf1:shade(0x535561,1+.13*s.noise(i/13.,j/9.,11311));
                    triangle(prev[side],prev[side+1],next[side],paint);
                    triangle(prev[side+1],next[side],next[side+1],paint);
                }
                if(Math.abs(j)==46) {
                    triangle(next[0],next[1],next[2],0x797981);
                    triangle(next[1],next[2],next[3],0x797981);
                }
                prev=next;
            }
        }
    }

    private void bridge() {
        var ice=s.relief().massif().landmarks(s).ice();
        if(ice==null)return;
        for(int i=-120;i<120;i++) {
            for(int layer:new int[]{0,2}) {
                V a=bridgePoint(ice,i,-36,layer),b=bridgePoint(ice,i+1,-36,layer);
                for(int j=-35;j<=36;j++) {
                    V c=bridgePoint(ice,i,j,layer),d=bridgePoint(ice,i+1,j,layer);
                    int col=layer==0?0xe4f1fa:0x447c9f;
                    triangle(a,b,c,col);triangle(b,c,d,col);a=c;b=d;
                }
            }
            for(int j:new int[]{-36,36})for(int l=0;l<2;l++) {
                V a=bridgePoint(ice,i,j,l),b=bridgePoint(ice,i+1,j,l);
                V c=bridgePoint(ice,i,j,l+1),d=bridgePoint(ice,i+1,j,l+1);
                int col=l==0?0xe8f2ff:shade(0x79bcdf,1+.15*s.noise(i/8.,j,11231));
                triangle(a,b,c,col);triangle(b,c,d,col);
            }
        }
    }

    private void forest(int i,int j,int n) {
        double x=s.x()+STEP*(i-N/2)-camX,z=s.z()+STEP*(j-N/2)-camZ;
        double y=height[n]-camY,h=grove[n];
        double w=h*.24;
        int col=shade(0x203e3f,.94+s.noise(i/7.,j/8.,11232)*.36);
        for(int l=0;l<3;l++) {
            double half=w*(1-.22*l),low=y+h*(.14+l*.19);
            V top=project(x,y+(.71+.145*l)*h,z);
            V left=project(x-sn*half,low,z+cs*half),right=project(x+sn*half,low,z-cs*half);
            V center=project(x-cs*half,low-.5,z-sn*half);
            triangle(left,center,top,col);triangle(right,center,top,shade(col,1.41));
        }
    }

    private void render(String name,double a,double b,double y,double u,double v,double pitch,double fov) throws Exception {
        camX=s.x(a*k,b*k);camZ=s.z(a*k,b*k);camY=y;
        double yaw=Math.atan2(s.z(u*k,v*k)-camZ,s.x(u*k,v*k)-camX);
        sn=Math.sin(yaw);cs=Math.cos(yaw);
        up=Math.cos(Math.toRadians(pitch));tilt=Math.sin(Math.toRadians(pitch));
        focal=W*.5/Math.tan(Math.toRadians(fov*.5));
        var img=new BufferedImage(W,H,BufferedImage.TYPE_INT_RGB);
        pixels=((DataBufferInt)img.getRaster().getDataBuffer()).getData();
        Arrays.fill(depth,Double.POSITIVE_INFINITY);
        for(int j=0;j<H;j++)Arrays.fill(pixels,j*W,(j+1)*W,mix(0x527fb7,0xdee8ef,.09+1.45*j/H));
        V[] row=new V[N];
        for(int i=4;i<N-4;i++)row[i]=vertex(i,4);
        for(int j=5;j<N-4;j++) {
            V prev=row[4];row[4]=vertex(4,j);
            for(int i=5;i<N-4;i++) {
                int n=i+N*j;
                V vtx=vertex(i,j);
                triangle(prev,row[i],vtx,color[n-N]);
                triangle(prev,row[i-1],vtx,color[n-1]);
                prev=row[i];row[i]=vtx;
            }
        }
        // alpha.112 投影还原世界高度。350 格以上包含主峰山肩，555 格以上单看高处。
        // 在树冠和悬空冰桥之前计数，避免把前景地物误记成远峰可见面积。
        int shoulder=0,upper=0;
        for(int n=0;n<depth.length;n++)if(Double.isFinite(depth[n])) {
            double relative=camY+depth[n]*(tilt+(H*.5-n/W)*up/focal)-r.head();
            if(relative>350)shoulder++;
            if(relative>555)upper++;
        }
        rock();
        bridge();
        if(name.startsWith("forest") || name.startsWith("grove") || name.startsWith("shoulder"))
            for(int j=3;j<N-3;j++)for(int i=3;i<N-3;i++)
                if(grove[i+j*N]>0)forest(i,j,i+j*N);
        System.out.printf("%s x=%.0f y=%.1f z=%.0f pitch=%.1f fov=%.1f pixels350=%d pixels555=%d%n",
                name,camX,camY,camZ,pitch,fov,shoulder,upper);
        ImageIO.write(img,"jpg",new File(name+".jpg"));
    }

    public static void main(String[] args)throws Exception {
        int version=switch(args.length==0?"current":args[0]) {
            case "legacy" -> 111;
            case "snowfields" -> 112;
            case "buttresses" -> 113;
            case "current" -> 114;
            default -> throw new IllegalArgumentException("expected legacy, snowfields, buttresses or current");
        };
        var view=new AlpinePreview(version,0);
        var t=view.s.relief().massif().traverse;
        view.render(version==111?"before":version==112?"front-112":"after",1000,-178,813,-814,18,7.6,84);
        // 固定世界机位，高度取两版都露天的位置；不按新版峰高缩放视角或自动拉近。
        String suffix="-"+version;
        view.render("valley"+suffix,570,57,541,-958,-30,18,88);
        view.render("grass"+suffix,820,-361.4,614,-945,-80,11,87);
        view.render("flank"+suffix,-450,-402.7,993,-1010,118,18,110);
        view.render("far"+suffix,1780,-66,993,-945,0,1,87);
        if(version>=113) {
            view.render("forest",378,1320,957,-190,1680,-26,66);
            view.render("forest-west",74,-1290,858,-300,-1600,-18,75);
            view.render("forest-high",115,1680,1092,-270,1620,-42,72);
            view.render("forest-bowl",-125,1250,949,-167,1690,-28,59);
            view.render("forest-ridge",53,1440,887,-242,1710,-25,63);
            view.render("forest-slope",-115,1800,862,-255,1510,-26,67);
            view.render("forest-side",-221,1380,904,-92,1680,-27,57);
            view.render("forest-east",90,1360,872,-365,1650,-21,70);
            var bridge=view.s.relief().massif().landmarks(view.s).ice();
            if(bridge!=null) {
                view.render("bridge",bridge.a()+150,bridge.b()+16,bridge.deck()-6,bridge.a(),bridge.b(),-1,74);
                view.render("arch",bridge.a()+91,bridge.b(),bridge.deck()-22,bridge.a(),bridge.b(),7,90);
                view.render("flow",bridge.a()+397,bridge.b()-90,1260,-875,t.middle(),-34,82);
                view.render("junction",-348,51,1159,-839,-215,-24,77);
                view.render("ice",-352,-220,1030,-851,-163,-18,85);
                view.render("ice-high",-542,-144,1390,-814,-138,-55,88);
            }
            double y=view.r.head()+view.r.rise()*(t.level()+182);
            view.render("summit",-856,t.axis(-856)+t.side()*138,y,-1172,t.axis(-1172),-24,108);
            view.render("snowfield",-1010,t.axis(-1010)-t.side()*27,y-93,-1200,t.axis(-1200),-12,107);
            view.render("spine",254,1225,995,-897,-271,2,83);
            view.render("east",-34,-1450,1281,-904,72,-5,86);
            view.render("approach",691,180,913,-845,-68,5,76);
            view.render("north",-1414,-1018,1402,-970,129,-13,89);
            view.render("peaks",468,-681,1010,-818,174,1,87);
            view.render("lakes",1136,502,1030,-490,478,-18,70);
        }
        // 第四组旧版同时有两种桥。站在主槽下游复核轮廓，再去侧谷查看岩脚。
        var fourth=new AlpinePreview(version,3);
        fourth.render("canyon"+suffix,-118,-115,785,-710,-128,14,93);
        fourth.render("upstream"+suffix,-166,-136,740,-790,-128,21,99);
        if(version>=113) {
            // 487361 实机样区，用固定的世界机位从林带上方向雪槽看。
            int eyeX=61796,eyeZ=5771;
            var site=fourth.s;
            double k=fourth.k;
            fourth.render("grove"+suffix,site.along(eyeX,eyeZ)/k,site.across(eyeX,eyeZ)/k,714,
                    site.along(eyeX-115,eyeZ-2)/k,site.across(eyeX-115,eyeZ-2)/k,-34,101);
            fourth.render("shoulder"+suffix,-118,1928,806,-293,1540,-26,73);
            fourth.render("cascade"+suffix,-367,-36,1146,-1013,-114,-26,81);
            fourth.render("source"+suffix,-744,-46,1467,-1066,-41,-50,83);
            var arch=fourth.s.relief().massif().landmarks(fourth.s).arch();
            if(arch!=null) {
                double a=arch.a()+147/fourth.k;
                double b=fourth.r.center(fourth.s,a,-fourth.s.relief().massif().traverse.side());
                fourth.render("side-arch",a,b,arch.y()-4,arch.a()+13,arch.b(),1,78);
            }
        }
    }
}
