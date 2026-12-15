package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.PeakHeight.fade;

/** 以每格水平距离的高度差为单位。只读六格边界内已采集的地面，不重复访问区块。 */
final class SlopeCover {
    private SlopeCover() {}

    static double slope(int[] heights,int k,int side) {
        // 窄脊两侧都会下降，若仅相减就会把脊顶误判为平地。近圈保留小平台的影响。
        return .42*ring(heights,k,side,2)+.58*ring(heights,k,side,6);
    }

    private static double ring(int[] heights,int k,int side,int radius) {
        double total=0;
        for(int dz=-1;dz<=1;dz++) for(int dx=-1;dx<=1;dx++) {
            int length2=dx*dx+dz*dz;
            if (length2==0) continue;
            double delta=(double)heights[k+radius*(dz*side+dx)]-heights[k];
            total+=delta*delta/length2;
        }
        // 平面上八向单位向量投影平方和恰好等于坡度平方的四倍。
        return Math.sqrt(total)*.5/radius;
    }

    static int soilDepth(long seed,int x,int y,int z,double slope,double rockLine) {
        // 土层厚度和露岩的临界坡度分别采样，远离陡壁逐渐交还给群系。
        double stability=FaceNoise.field(seed^0x54c2L,x,y,z,26,34);
        double cliff=fade(slope-.52*stability,.65,2.6)*fade(y,110,215);
        double line=rockLine+cliff*(209+53*stability-rockLine);
        double soil=FaceNoise.field(seed^0x9873L,x,y,z,21,29)
                +.46*FaceNoise.field(seed^0x694bL,x,y,z,7,9);
        double reserve=(line-y)/110+.84*soil;
        if (reserve>0 && cliff<.32) return -1;
        return Math.clamp((int)Math.ceil(reserve*4),0,5);
    }
}
