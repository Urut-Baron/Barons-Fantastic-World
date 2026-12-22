package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.AlpineMassif.Peak;
import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.86 在每座峰周围预排相连的刃脊和肩峰。a 顺谷，b 横谷，使用缩放前的山组坐标。
 * 每列取岩脊的上包络，脊间留下向下展宽的雪沟。各观看方向使用同一份几何。
 */
final class AlpineFaces {
    private final Crown[] crowns;

    AlpineFaces(Site s,Peak[] peaks) {
        crowns=new Crown[peaks.length];
        for(int i=0;i<peaks.length;i++)crowns[i]=new Crown(peaks[i],ribs(s,i));
    }

    private static Rib[] ribs(Site s,int peak) {
        long seed=s.seed()^8600;
        int count=peak==0?9:6+(peak%3);
        Rib[] ribs=new Rib[count];
        double phase=Planet.point(peak,0,seed);
        for(int n=0;n<count;n++) {
            int j=n+peak*16;
            double angle=(n+phase+.22*Planet.point(j,1,seed))*Math.TAU/count;
            double tooth=124+56*Planet.point(j,2,seed);
            double toe=tooth+133+46*Planet.point(j,3,seed);
            ribs[n]=new Rib(Math.cos(angle),Math.sin(angle),1+.18*Planet.point(j,4,seed),
                    tooth,toe,41+20*Planet.point(j,5,seed),.37*Planet.point(j,6,seed));
        }
        return ribs;
    }

    // 一条刃脊依次经过峰尖、缺口、偏心小峰，再向坡脚分叉。坡脚比上端更宽。
    private record Rib(double dx,double dz,double grade,double tooth,double toe,double prominence,double fork) {
        double height(double u,double v,double top) {
            double t=dx*u+dz*v;
            if(t<=0)return 0;
            double across=dz*u-dx*v;
            double off=Math.abs(across);
            double spine=top-grade*t-1.82*off;
            double tower=top-grade*tooth+prominence-1.71*Math.abs(t-tooth)-1.70*off;
            double branch=Math.abs(across-fork*(t-tooth));
            double foot=top-grade*toe+61-1.27*Math.abs(t-toe)-1.5*branch;
            return Math.max(spine,Math.max(tower,foot));
        }
    }

    private record Crown(Peak peak,Rib[] ribs) {
        double relief(double a,double b,double dx,double dz,double width,double floor) {
            double u=a-peak.a(),v=(b-peak.b()-u*peak.lean())/width;
            double top=peak.height();
            if(top-.68*Math.max(Math.abs(u),Math.abs(v))<=floor)return floor;
            double d=Math.sqrt(u*u+v*v);
            if(top-.68*d<=floor)return floor;
            double warp=fade(d,0,105);
            u+=dx*warp;
            u*=u<0?1.21:.86;
            v+=dz*warp;
            double radius=Math.sqrt(u*u+v*v);
            double h=Math.max(floor,top-1.38*radius);
            for(var rib:ribs)h=Math.max(h,rib.height(u,v,top));
            // 限制肩峰的高度，主峰坐标仍可作为导航和远景视线的目标。
            return Math.max(floor,Math.min(h,top-.68*d));
        }
    }

    double height(Site s,AlpineDivide r,double a,double b,double delta,double base,double mix) {
        double fold=AlpineMassif.rib(s,a,b);
        double h=base+(fold-.51)*73+26*AlpineSpur.flute(s,a,b);
        if(delta>0) {
            double dx=21*s.noise(a/143,b/102,8603)+7*s.noise(a/46,b/61,8604);
            double dz=27*s.noise(a/107,b/167,8605)+8*s.noise(a/42,b/51,8606);
            for(var crown:crowns)h=crown.relief(a,b,dx,dz,r.width(),h);
        }
        return Math.max(0,base+mix*(h-base));
    }

    // 冰槽的切坡向侧脊之间伸入，避免在整个谷口留下一面整齐的陡壁。
    static double bank(Site s,double a,double b) {
        return 44*s.noise(a/102,b/164,8612)+19*s.noise(a/41,b/89,8613);
    }

    // 岩层沿斜向节理破碎。大型支脊由上面的几何决定，小尺度只影响山体表面。
    static double erosion(Site s,AlpineDivide r,double a,double b,double d,double y) {
        double edge=fade(a,-1930,-1400)*(1-fade(a,-535,-95))*(1-fade(Math.abs(b),1890,2680));
        if(edge==0 || r.rise()==0)return 0;
        double high=(y-r.head())/r.rise();
        double weight=edge*fade(high,82,244)*(1-fade(high,681,751))
                *fade(Math.abs(a-r.spine(s,b)),18/r.scale(),80)
                *Math.max(fade(d,56,143),1-fade(a,-995,-833));
        if(weight<=0)return 0;
        return r.rise()*weight*crags(s,a,b);
    }

    static double crags(Site s,double a,double b) {
        double x=a+.35*b,z=b-.35*a;
        double field=s.noise(x/58,z/102,8614)+.33*s.noise(a/25,b/37,8615);
        double cross=s.noise((x-.56*z)/24,(z+.56*x)/63,8616);
        double fine=s.noise(x/11,z/17,8617);
        // 斜切的短棱和裂隙打散完整的三角面，只在大坡上保留几格碎岩起伏。
        double seam=s.noise((x+.72*z)/7,(z-.72*x)/13,8618);
        double grit=s.noise((.8*x+.6*z)/4,(.8*z-.6*x)/6,8620);
        return 35*(.34-Math.abs(field))+21*(.33-Math.abs(cross))
                +10*(.33-Math.abs(fine+.22*field))+4*seam+2.8*grit;
    }
}
