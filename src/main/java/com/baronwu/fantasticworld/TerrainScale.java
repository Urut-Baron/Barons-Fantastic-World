package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.PeakHeight.fade;

/** 地表和地球仪复用的纵向变换。基底、台面与雪峰只缩放各自贡献的高差。 */
final class TerrainScale {
    private TerrainScale() {}
    // 与谷口平原和山口的基准高度相同，避免两侧独立调节时在混合边缘切出断层。
    static final int SEA=MountainSurface.SEA, FOOT=116, TABLE=586;
    static double lowland(Planet planet,int x,int z) {
        return lowland(planet.options(),planet.earth(),planet.seed(),planet.pole(),x,z);
    }

    static double lowland(TerrainOptions t,EarthLayout earth,long seed,int pole,int x,int z) {
        if(!t.land().adjusted() && t.grassland().height()==1)return 1;
        if(earth==null)return 1;
        double inland=fade(earth.cachedMargin(x,z),0,.019);
        if(inland==0)return 1;
        var land=t.land();
        double base=land.adjusted()?earth.reliefScale(x,z,land):1;
        double grass=t.grassland().height()==1 ? 1 : 1+(t.grassland().height()-1)*Planet.grass(seed,t,x,z)
                *(1-fade(Math.abs((double)z)/pole,.64,.74));
        return 1+inland*(base*grass-1);
    }

    static double surface(TerrainOptions t,double y,double table,double low) {
        if(y<=SEA || (low==1 && t.plateau().height()==1 && t.mountain().height()==1))return y;
        double foot=Math.min(y,FOOT);
        double plateau=Math.min(y-foot,(TABLE-FOOT)*table);
        double ridge=y-foot-plateau;
        double result=y+(foot-SEA)*(low-1)+plateau*(t.plateau().height()-1)+ridge*(t.mountain().height()-1);
        return cap(result);
    }

    static double cap(double result) {
        // 仅放大到超出原山顶上界时收束，避免顶到构建上限形成平顶。
        return result<=1320?result:1320+212*(1-Math.exp((1320-result)/212));
    }

    // 低地仍走原版密度。以海面为锚，反求变换前的高度，不拉伸整条矿洞。
    // 维护提示：这里从目标高度反查原始采样层，计算方向与把原地形拉伸到目标高度相反。
    static int sourceY(int y,double low,double depth) {
        if(y>SEA && low!=1) {
            double delta=y-SEA;
            return SEA+(int)Math.round(delta<=(FOOT-SEA)*low?delta/low:delta-(FOOT-SEA)*(low-1));
        }
        if(y<SEA && depth!=1 && y> -64) {
            double d=SEA-y;
            return SEA-(int)Math.round(d/(depth+(1-depth)*d/(SEA+64)));
        }
        return y;
    }

    static double ocean(Planet p,int x,int z) {
        double scale=p.options().ocean().height();
        if(scale==1 || p.earth()==null)return 1;
        return 1+(scale-1)*fade(-p.earth().cachedMargin(x,z),0,.024);
    }
}
