package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.80 由 ValleyRelief 按山脉缩放和权重规划。两岸从同一片台地延伸，褶皱决定峰列和鞍部。
 * MountainSurface 和地图按列采样，u 顺谷下行，v 横穿谷地。谷宽和谷肩高度使用当前世界设置。
 */
record ValleyRanges(double spacing,double scale,double height,double amplitude,double lean)
        implements ValleyRelief.Flank {
    // 维护提示：旧版排山的起伏在这里规划。修改级联山谷的小山高度应查 CascadeValley.hills。
    static ValleyRanges plan(Site s,TerrainOptions.Band mountain) {
        // 在约 1400 格的出山段留出三到四道脊。压缩尺度变化，避免极端倍率把山列合并成一座山。
        double size=Math.pow(mountain.size(),.22);
        double step=(377+24*Planet.point(1,1,s.seed()^8001L))*Math.clamp(size,.86,1.16);
        // 每岸距中线约 550 格，倾斜后两岸脊顶沿谷错开约半个周期。
        double slope=Planet.point(1,2,s.seed()^8002L);
        return new ValleyRanges(step,size,mountain.height(),Math.min(1,mountain.weight()),
                Math.copySign(.14+.14*Math.abs(slope),slope));
    }

    @Override public double top(Site s,double u,double v) {
        if(u<=-740 || u>=1700 || Math.abs(v)>=1280 || amplitude==0)return 0;
        double d=v-ValleyRelief.axis(s,u),side=Math.abs(d);
        // 保住高原谷头、出山坡、干岸和两侧水塘。褶皱只延伸到草甸边缘。
        double width=s.valleyScale().width();
        // 干岸一侧更宽，分别让出水道测试边界以外约十格。
        double bank=Math.min(ValleyRelief.flat(s,u,v),d<0?158:115);
        if(side<=bank)return 0;
        // 先弯曲整条山列，再用比一个脊距短的扰动错开近处的山肋。
        double drift=s.noise(u/467,v/363,8003);
        double turn=s.noise(u/280,v/302,8004);
        double cross=v+78*drift+28*s.noise(u/208,v/145,8005);
        double run=u+lean*v+79*s.noise(u/513,cross/208,8006)+55*drift+27*turn;
        // 两翼沿同一组褶皱走向升降。岩脊比鞍部窄，侧向侵蚀把脊线断成可辨认的峰顶。
        double wave=(run-78)/spacing;
        double phase=2*Math.abs(wave-Math.rint(wave));
        double ridge=1-fade(phase,-.14,.98);
        double rib=s.noise((cross-.21*run)/222,run/333,8007);
        double cut=Math.abs(s.noise((cross+.44*run)/125,run/259,8008));
        double grain=s.noise(run/68,cross/72,8009);
        // 从主脊内侧开始下降。初始脊高约为当地台面加 505 格，给原有的高峰留出天际线。
        double progress=1-fade(u+56*drift,-460,1960);
        double rise=progress*(s.relief().lip()-TerrainScale.FOOT+505*height);
        // 鞍部侵蚀的深度随整片山系的剩余高度一起收小，山口外也保留连续的山根。
        double fold=(176+42*progress+50*rib)*(ridge-1);
        double detail=78*rib-70*cut+30*grain+41*drift;
        double mountain=rise+height*Math.min(1,rise/506)*(fold+detail);
        // 两岸山脚随支脊前伸、随支谷后退。山腰不降回低地，远端的山根才淡入平原。
        double apron=side-bank-Math.max(0,59-52*ridge+48*drift+31*rib);
        // 沿用谷口两翼约五百格的坡长，向低地逐渐收窄，让山脚绕着草甸展开。
        double reach=(d>0?476:519)*(.68+.32*width)*(.76+.24*scale)
                -132*fade(u,325,1460)+58*turn;
        double wall=fade(apron,0,reach);
        // 侵蚀集中在坡腰，谷底与脊顶不受影响。
        if(wall>0 && wall<1)
            wall+=wall*(1-wall)*(.65*(s.valleyScale().height()-1)
                    +.13*grain+.11*turn-.17*ValleyRelief.gully(s,u,d));
        double bed=s.relief().floor(s,u);
        // 冲积扇以外实际平原可能低至海面。山脚在这里向海面以下收束，避免沿河留下台阶。
        bed+=(TerrainScale.SEA-8-bed)*fade(u,909,1210);
        double base=TerrainScale.cap(TerrainScale.FOOT+amplitude*mountain);
        double top=bed+Math.max(0,base-bed)*wall;
        // 在选址边界内淡出，朝谷底的最后 65 格消除山脚与岸边的高差。
        double edge=fade(u,-740,-155)*(1-fade(u,1320,1700))
                *(1-fade(Math.abs(v),722+97*turn,1280));
        return top*edge*fade(apron,0,65);
    }
}
