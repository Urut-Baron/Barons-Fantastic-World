package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.PeakHeight.fade;

/** 采样位置是世界坐标。只在每列定高后扰动一次，仍然只有一个地表零点。 */
final class FaceNoise {
    private FaceNoise() {}

    // 斜放三维格网，各轴互相垂直。纵向尺度单独控制，陡壁不会把平面噪声拉成长条。
    static double field(long seed,double x,double y,double z,double width,double height) {
        x/=width;
        y/=height;
        z/=width;
        double a=(2*x+2*y-z)/3, b=(2*z+2*x-y)/3, c=(2*y+2*z-x)/3;
        int i=(int)Math.floor(a), j=(int)Math.floor(b), k=(int)Math.floor(c);
        double u=fade(a-i,0,1), v=fade(b-j,0,1), w=fade(c-k,0,1);
        long stride=0x94d049bb133111ebL;
        long key=seed+stride*k;
        return (1-w)*plane(key,i,j,u,v)+w*plane(key+stride,i,j,u,v);
    }

    private static double plane(long key,int i,int j,double u,double v) {
        return (1-v)*((1-u)*Planet.point(i,j,key)+u*Planet.point(i+1,j,key))
                +v*((1-u)*Planet.point(i,j+1,key)+u*Planet.point(i+1,j+1,key));
    }

    static double relief(long seed,int x,double y,int z,double slope,double floor) {
        double strength=fade(slope,.14,.98)*fade(y,106,175)*(1-fade(y,1190,1295))*(1-floor);
        if (strength<=0) return 0;
        double u=x+9*field(seed^0x6ba4L,x,y,z,30,79);
        double v=z+8*field(seed^0x7d81L,x,y,z,26,63);
        double h=y+11*field(seed^0x9845L,x,y,z,16,53);
        // 不同高度的沟槽会错开，陡壁再补几格起伏，平缓台面、主谷底和峰尖不抬升。
        double groove=field(seed^0xc7d2L,u,h,v,13,40);
        double edge=field(seed^0xf46bL,v,h,-u,5.4,18);
        double chips=field(seed^0xf3ebL,x,y,z,2.7,7.6);
        // 陡壁上相同的垂直位移几乎看不出水平变化。按坡度补偿，收窄的支脊沿坡面分叉。
        double steep=fade(slope,.85,4.5);
        double rib=.29-Math.abs(field(seed^0x947aL,u,h,v,6.6,31));
        double rough=5*groove+2.6*edge+1.24*chips;
        return strength*(rough+steep*(4*groove+4*edge+2.2*chips+9*rib));
    }
}
