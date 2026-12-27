package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.96 把三谷两翼接回大陆台缘。只在 AlpineDivide 选址时搜索两次落点，
 * 之后区域权重和区块高度共用局部曲线，无需在生成时查询相邻区块。
 */
record AlpineRim(double left,double right) {
    // 翼端位于扇形和区域山带同时生效的过渡区；此时谷心、侧谷和步道已在内侧。
    static final double END=2460;

    static AlpineRim plan(Site s,ValleyFan fan,PlateauEdge edge) {
        return new AlpineRim(link(s,fan,edge,-END),link(s,fan,edge,END));
    }

    // alpha.100 翼端从主脊到台缘的交接区必须能容纳岩肩。少量稀疏探点筛掉
    // 山组压在另一段高原上、或末端隔着整片草甸的方向，然后再用 link 细找鞍口。
    static boolean fits(Site s,ValleyFan fan,ReliefZones zones) {
        double k=fan.scale();
        for(int sign=-1;sign<=1;sign+=2) {
            double b=sign*END;
            boolean found=false;
            for(int a=-1980;a<=540;a+=210) {
                int x=s.x()+fan.project(a*k,b*k,s.dx(),-s.dz());
                int z=s.z()+fan.project(a*k,b*k,s.dz(),s.dx());
                if(Math.abs(zones.edge().crestOffset(x,z))<395 && zones.aspect(x,z)>.28) {
                    found=true;
                    break;
                }
            }
            if(!found)return false;
        }
        return true;
    }

    private static double link(Site s,ValleyFan fan,PlateauEdge edge,double b) {
        double best=Double.POSITIVE_INFINITY,at=0;
        // 选址时 Site 尚未绑定扇面，必须用新算出的投影。台缘多次折返时优先接近处。
        double k=fan.scale();
        for(int a=-2120;a<=640;a+=40) {
            int x=s.x()+fan.project(a*k,b*k,s.dx(),-s.dz());
            int z=s.z()+fan.project(a*k,b*k,s.dz(),s.dx());
            double cost=Math.abs(edge.crestOffset(x,z))+.12*Math.abs(a+1120);
            if(cost<best){best=cost;at=a;}
        }
        // alpha.105 小陆块有时只在平原方向找到最近台缘。让肩峰收回主脊，
        // 否则低地扇面的横向衰减会把鞍口压到雪线以下。
        return s.valleyScale().passes() && fan.scale()<.54?Math.min(at,-390):at;
    }

    double axis(Site s,AlpineDivide r,double b) {
        double side=Math.abs(b);
        double spine=r.spine(s,b);
        return spine+((b<0?left:right)-spine)*fade(side,1490,END);
    }

    double shoulder(Site s,AlpineDivide r,double a,double b) {
        double side=Math.abs(b);
        if(side<=1390 || a<=-2950 || a>=1500)return 0;
        // 内侧让出河槽及其外岸，翼端以宽缓鞍部承接两种坡向，不把高度相加。
        double span=(805+143*s.noise(a/495,b/370,9603))*r.width();
        double shape=1-fade(Math.abs(a-axis(s,r,b)),0,span);
        return shape*fade(side,1390,1830)*fade(a,-2950,-2350)*(1-fade(a,760,1500));
    }

    double join(Site s,AlpineDivide r,double a,double b,double height) {
        double cover=shoulder(s,r,a,b);
        if(cover<=0)return height;
        double ridge=419+64*s.noise(a/400,b/286,9604)+45*(AlpineMassif.rib(s,a,b)-.5);
        double target=r.head()+ridge*r.rise();
        return height+cover*Math.max(0,target-height);
    }
}
