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
 * 每两格一个顶点，不运行植被装饰，不读取玩家世界。光照和岩石色按材质近似。
 */
public final class AlpinePreview {
    private static final int N=1941,STEP=2;
    private final int[] height=new int[N*N],color=new int[N*N];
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

    AlpinePreview(boolean legacy) {
        var props=new Properties();
        TerrainOptions.DEFAULT.write(props);
        if(legacy)props.remove("alpineExpedition");
        var p=Planet.create(487361,Geography.DEFAULT,TerrainOptions.read(props,true));
        s=p.valleys().get(0);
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
                    base=ROCK[(legacy?beds.formation(y):beds.alpine(y)).ordinal()];
                    if(y>=line-22) {
                        var pack=AlpineClimate.surface(s,x,y,z,y-line,slope,hollow,aspect,.4*s.noise(a/77,b/59,632),0,face).snow();
                        if(pack.depth()>0)base=pack.iceStart()==0?0x8ec9dd:0xf3f6fa;
                        else if(s.relief().massif().traverse.debris(s,a,b))base=0x424956;
                    } else {
                        double lateral=(b-s.relief().massif().traverse.ridge(s,r,a))*k;
                        double outer=legacy?Double.MAX_VALUE:(b-AlpineShoulder.ridge(s,r,a))*k;
                        double crest=1-PeakHeight.fade(Math.min(Math.abs(lateral),Math.abs(outer)),51,193);
                        if(AlpineTraverse.outcrop(s,a,lateral)<=1.2 && AlpineShoulder.rocks(s,a,outer)<=1.2
                                && slope<.89+.27*crest+.15*PeakHeight.fade(line-y,22,125))base=0xafe2bf;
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
        ImageIO.write(img,"jpg",new File(name+".jpg"));
    }

    public static void main(String[] args)throws Exception {
        boolean legacy=args.length>0 && args[0].equals("legacy");
        var view=new AlpinePreview(legacy);
        var t=view.s.relief().massif().traverse;
        view.render(legacy?"before":"after",1000,-178,813,-814,18,7.6,84);
        if(!legacy) {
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
    }
}
