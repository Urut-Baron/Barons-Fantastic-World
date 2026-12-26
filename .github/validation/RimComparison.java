package com.baronwu.fantasticworld;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.io.*;
import javax.imageio.ImageIO;
import static com.baronwu.fantasticworld.HangingValleys.Site;

public class RimComparison {
    static final int WIDTH=1824, HEIGHT=1760, W=828, H=482, BORDER=66, SPAN=WIDTH-2*BORDER;
    static final BufferedImage canvas=new BufferedImage(WIDTH,HEIGHT,BufferedImage.TYPE_INT_RGB);
    static final Graphics2D g=canvas.createGraphics();
    static final int ink=0x183831, muted=0x526861, aqua=0x117870, rust=0xaf502c;
    static Font baseFont(){
        try {
            File path=new File("comparison.ttc");
            if(path.isFile())return Font.createFonts(path)[0];
        } catch(Exception ignored){}
        return new Font("SansSerif",0,18);
    }
    static final Font base=baseFont();
    static final boolean cn=base.canDisplay('脊');
    static String t(String c,String e){return cn?c:e;}
    static void label(String s,int x,int y,int size,int color,boolean bold){
        g.setFont(base.deriveFont(bold?Font.BOLD:Font.PLAIN,(float)size));g.setColor(new Color(color));g.drawString(s,x,y);
    }
    static double clip(double n){return Math.max(0,Math.min(1,n));}
    static int blend(int a,int b,double f) {
        f=clip(f); int c=0;
        for(int s=0;s<24;s+=8)c|=((int)(((a>>s)&255)*(1-f)+((b>>s)&255)*f+.5))<<s;
        return c;
    }
    static int light(int c,double f){
        int d=0;for(int s=0;s<24;s+=8)d|=Math.min(255,(int)(((c>>s)&255)*f))<<s;return d;
    }
    static void panel(BufferedImage b,int x,int y) {
        var clip=g.getClip();g.clip(new RoundRectangle2D.Double(x,y,b.getWidth(),b.getHeight(),18,18));
        g.drawImage(b,x,y,null);g.setClip(clip);
    }

    // 同一片高原的山地权重，不把地形权重当成实际方块高度。
    static void map(Planet p,int x0,int z0,int at) {
        var img=new BufferedImage(W,H,BufferedImage.TYPE_INT_RGB);
        double[][] h=new double[H+2][W+2];int step=34;
        for(int j=0;j<H+2;j++)for(int i=0;i<W+2;i++){
            int x=x0+(i-W/2-1)*step,z=z0+(j-H/2-1)*step;
            var m=p.zones().zone(x,z);
            double land=p.earth().cachedMargin(x,z),range=m.range();
            double v=.42*m.plateau()+range;
            int color=blend(0x344f43,0xb5b579,m.plateau());
            color=blend(color,0x958364,range*2.2);
            color=blend(color,0xe4d0ad,(range-.25)*2.1);
            color=blend(color,0xfffefa,(range-.58)*2.5);
            if(land<0){color=blend(0x153744,0x407686,1+land*7);v=0;}
            h[j][i]=v;
            if(j>=1 && j<=H && i>=1 && i<=W)img.setRGB(i-1,j-1,color);
        }
        for(int j=1;j<=H;j++)for(int i=1;i<=W;i++){
            double a=h[j][i+1]-h[j][i-1],b=h[j+1][i]-h[j-1][i];
            double sun=(1+2.3*a+1.6*b)/Math.sqrt(1+6*(a*a+b*b));
            img.setRGB(i-1,j-1,light(img.getRGB(i-1,j-1),Math.max(.48,Math.min(1.30,sun))));
        }
        panel(img,at,244);
        g.setColor(new Color(0xBB122b28,true));g.fillRoundRect(at+16,244+H-52,185,37,10,10);
        g.setColor(Color.WHITE);g.fillRect(at+29,244+H-35,100,3);
        label("3400",at+141,244+H-27,18,0xffffff,true);
    }

    // 正投影高度场，所有阴影、颜色只依赖两个版本实际计算的谷地剖面。
    static void ridge(Site s,int x0) {
        int H2=400,n=849;
        var img=new BufferedImage(W,H2,BufferedImage.TYPE_INT_RGB);
        var r=s.divide(); double k=r.scale();
        double[][] h=new double[n+2][W+2];
        for(int j=0;j<n+2;j++)for(int i=0;i<W+2;i++){
            double a=(j-1)*5.0-2220,b=(i-1-W/2)*5;
            var profile=r.profile(s,a*k,b*k);
            h[j][i]=profile==null?0:(profile.floor()-r.head())/r.rise();
        }
        for(int y=0;y<H2;y++)for(int x=0;x<W;x++)img.setRGB(x,y,blend(0xb9d2db,0xf3eee4,y/220.));
        for(int i=1;i<=W;i++){
            int last=H2;
            for(int j=n;j>=1;j--){
                double z=h[j][i];
                int top=(int)Math.round(190+.28*j-.25*z);
                if(top>=last)continue;
                double dx=(h[j][i+1]-h[j][i-1])/10,dy=(h[j+1][i]-h[j-1][i])/10;
                double sun=(.74+.72*dx-.34*dy)/Math.sqrt(1+dx*dx+dy*dy);
                int rgb=blend(0x315044,0x849068,(z+60)/234);
                rgb=blend(rgb,0x9f917c,(z-140)/200);
                rgb=blend(rgb,0x9fa6ab,(z-340)/130);
                rgb=blend(rgb,0xf7fcfe,(z-460)/70);
                rgb=light(rgb,.52+.65*Math.max(-.27,sun));
                rgb=blend(rgb,0xdae6ea,.40*(1-j/(double)n));
                for(int y=Math.max(top,0);y<last;y++)img.setRGB(i-1,y,rgb);
                last=top;
                if(last<=0)break;
            }
        }
        panel(img,x0,810);
    }
    static void chart(Site old,Site fresh) {
        int x0=BORDER+78,y0=1365,w=SPAN-82,h=216;
        double[][] ys=new double[2][65];
        double lo=1e9,hi=-1e9;
        for(int q=0;q<=1;q++){
            var s=q==1?fresh:old;var r=s.divide();
            for(int i=0;i<=64;i++){
                double a=320+i,b=r.center(s,a,0);
                var water=CascadeValley.water(r,s,a,b);
                double v=water.level()+(8-water.liquid())/9.;
                ys[q][i]=v;
                lo=Math.min(lo,v);hi=Math.max(hi,v);
            }
        }
        System.out.println("PROFILE range "+lo+" to "+hi+" | head "+fresh.divide().head());
        int bottom=(int)Math.floor(lo),top=(int)Math.ceil(hi);
        g.setStroke(new BasicStroke(1.4f));
        for(int i=bottom;i<=top;i+=Math.max(1,(top-bottom+4)/5)){
            int y=y0+h-(i-bottom)*h/(top-bottom);
            g.setColor(new Color(0xcacfc5));g.drawLine(x0,y,x0+w,y);
            label("Y "+i,BORDER,y+7,19,muted,false);
        }
        for(int i=0;i<=64;i+=8)label(""+i,x0+w*i/64-10,y0+h+33,19,muted,false);
        for(int q=0;q<=1;q++){
            var path=new Path2D.Double();
            g.setColor(new Color(q==1?aqua:rust));
            for(int i=0;i<=64;i++){
                double x=x0+w*i/64.,y=y0+h-(ys[q][i]-bottom)*h/(top-bottom);
                if(i==0)path.moveTo(x,y);
                else {
                    if(q==0){
                        double mid=x-w/128.;path.lineTo(mid,y0+h-(ys[q][i-1]-bottom)*h/(top-bottom));path.lineTo(mid,y);
                    }
                    path.lineTo(x,y);
                }
                if(q==1)g.fill(new Ellipse2D.Double(x-3.8,y-3.8,7.6,7.6));
            }
            g.setStroke(new BasicStroke(q==1?3.8f:3.0f,1,1));g.draw(path);
        }
    }

    public static void main(String[] args) throws Exception {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0xf8f7f1));g.fillRect(0,0,WIDTH,HEIGHT);
        long seed=new SplittableRandom(961226).nextLong();
        var geo=new Geography(true,32000,1,1,1,1,1,1);
        var before=Planet.create(seed,geo,AlpineRimCheck.previous());
        var after=Planet.create(seed,geo,TerrainOptions.DEFAULT);
        var center=after.zones().centers().stream().max(Comparator.comparingInt(ReliefZones.Center::cells)).orElseThrow();
        var site=after.valleys().getFirst();var old=before.valleys().getFirst();
        System.out.println("PROFILE seed "+seed+" highland "+center+" site "+site.x()+","+site.z());
        label("BARON'S FANTASTIC WORLD     /     TERRAIN STUDY     096",BORDER,53,21,aqua,true);
        label(t("高原边缘的雪山与出山河流","Highland ridges and the downhill river"),BORDER,121,52,ink,true);
        label(t("同一种子  /  同一尺度  /  地形函数采样","Same seed and scale   /   terrain function samples"),BORDER,165,25,muted,false);
        label(t("旧版地形","Legacy terrain")+"    ·    alpha.95",BORDER,223,28,muted,true);
        label(t("新世界默认","New world")+"    ·    alpha.96",WIDTH-BORDER-W,223,28,aqua,true);
        map(before,center.x(),center.z(),BORDER);map(after,center.x(),center.z(),WIDTH-BORDER-W);
        label(t("01   高原俯视图     颜色越接近白色，山带权重越高。黄绿色为高原内部，深蓝为海域。","01   Highlands      Pale ridges indicate stronger mountain weights. Olive marks the plateau, blue the sea."),BORDER,769,24,ink,false);
        ridge(old,BORDER);ridge(site,WIDTH-BORDER-W);
        label(t("02   从谷地回望     同一山组的局部高度场，按相对高差着色。未模拟植被、积雪和光影。","02   Looking uphill      The same massif, coloured by relative elevation. No vegetation or snow cover is simulated."),BORDER,1254,24,ink,false);
        label(t("03   河心连续 65 点的水位","03   Water level at 65 consecutive channel samples"),BORDER,1323,30,ink,true);
        label(t("旧版整格水面","Legacy levels"),1170,1322,23,rust,true);
        label(t("新版八档水量","Eight fluid levels"),1450,1322,23,aqua,true);
        chart(old,site);
        label(t("横轴为顺流方向的局部采样序号。纵轴为单格水面高度，未经过客户端相邻水面插值。","Downstream sample index  /  Y is the single-block water surface before client interpolation."),BORDER,1664,22,muted,false);
        label("SEED    "+seed+"        POLE    32000        MAP    "+center.x()+", "+center.z()+"        VALLEY    "+site.x()+", "+site.z(),BORDER,1720,20,aqua,true);
        ImageIO.write(canvas,"png",new File("BFW-alpha96-comparison.png"));
        var small=new BufferedImage(1180,1139,BufferedImage.TYPE_INT_RGB);
        var q=small.createGraphics();
        q.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        q.drawImage(canvas,0,0,1180,1139,null);q.dispose();
        var out=new ByteArrayOutputStream();
        ImageIO.write(small,"jpg",out);
        String preview=Base64.getEncoder().encodeToString(out.toByteArray());
        for(int i=0;i<preview.length();i+=2048)System.out.println("GRAPH "+preview.substring(i,Math.min(i+2048,preview.length())));
    }
}
