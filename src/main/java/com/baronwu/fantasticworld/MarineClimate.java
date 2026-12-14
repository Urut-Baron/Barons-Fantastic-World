package com.baronwu.fantasticworld;

/**
 * alpha.51 用一张可跨换日线的距离图估算水汽能抵达的范围。
 * Planet 持有每个世界的只读结果，AtlasField 在原有湿度和气温之上叠加沿海影响。
 */
final class MarineClimate {
    // 水汽传播范围约为赤道至极点的 1/6。用 12 步扩散，避免逐列搜索海岸。
    private static final int W=256,H=W/2,RANGE=12;
    private final float[] water=new float[W*H];
    private final int pole;

    MarineClimate(EarthLayout layout,int pole) {
        this.pole=pole;
        float[] distance=new float[W*H];
        for(int i=0;i<distance.length;i++) {
            int x=(int)(((i%W+.5)/W-.5)*4*pole),z=(int)(((i/W+.5)/H-.5)*2*pole);
            distance[i]=layout.margin(x,z)<0?0:RANGE;
        }
        // 八邻域，斜向距离为 √2。固定上限避免跨海岛之间的循环依赖。
        for(int pass=0;pass<RANGE;pass++) {
            for(int i=0;i<distance.length;i++) {
                float d=distance[i];
                if(d>0) {
                    for(int dz=-1;dz<=1;dz++) for(int dx=-1;dx<=1;dx++) {
                        int j=i/W+dz;
                        if(j<0 || j>=H) continue;
                        d=Math.min(d,distance[j*W+Math.floorMod(i%W+dx,W)]+(dx*dz==0?1:1.414214f));
                    }
                }
                water[i]=d;
            }
            System.arraycopy(water,0,distance,0,water.length);
        }
        for(int i=0;i<water.length;i++) {
            float t=1-water[i]/RANGE;
            water[i]=t*t*(3-2*t);
        }
    }
    double influence(int x,int z) {
        double u=(double)x*W/(4*pole)+W*.5-.5;
        double v=Math.clamp((double)z*H/(2*pole)+H*.5-.5,0,H-1);
        int a=(int)Math.floor(u), b=(int)v;
        double tx=u-a,tz=v-b;
        int l=Math.floorMod(a,W),r=(l+1)%W,n=b*W,s=Math.min(H-1,b+1)*W;
        return ((1-tx)*water[n+l]+tx*water[n+r])*(1-tz)+((1-tx)*water[s+l]+tx*water[s+r])*tz;
    }

    double humidity(int x,int z,double base) {
        // 沿海湿润，内陆轻度干燥；保留原来的局部干湿差异与草原权重。
        return Math.clamp(base+.32*influence(x,z)-.105,-1.5,1.5);
    }

    double temperature(int x,int y,int z,double base) {
        // 只缓和低海拔温差，不把雪峰变成暖区。寒极保持原有冻结范围。
        double taper=Math.clamp(1-Math.max(0,y-96)/280.,0,1)
                * Math.clamp((.88-Math.abs((double)z)/pole)/.20,0,1);
        return base-.115*influence(x,z)*taper*base;
    }
}
