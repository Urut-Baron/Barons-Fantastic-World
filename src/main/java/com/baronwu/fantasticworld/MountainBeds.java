package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.FaceNoise.field;

/** 一列只解算一次褶皱。用层位而非距表面的深度决定岩性，断崖两侧能对上同一层。 */
record MountainBeds(long seed,double offset,double thickness,double seam) {
    // alpha.75 在主层间保留向两侧尖灭的薄夹层。厚度在一列内共用，不逐方块重算噪声。
    static MountainBeds column(long seed,int x,int z,boolean detailed) {
        var base=column(seed,x,z);
        if(!detailed)return base;
        double fracture=field(seed^0x7511L,x,0,z,43,1)+.35*field(seed^0x7512L,x,0,z,11,1);
        return new MountainBeds(seed,base.offset,base.thickness,fracture);
    }

    // 软层向内退让，硬层保留突出的棱。只在山腰以上侵蚀，不改变山顶轮廓。
    // 维护提示：侵蚀用于打破整齐的层面。检查岩层连续性应比较相邻列，避免逐方块随机造成碎斑。
    double erosion(double y) {
        double layer=(y-800+offset+4*seam)/thickness;
        double band=layer-Math.floor(layer);
        double trough=Math.min(Math.abs(band-.27),Math.abs(band-.76));
        return (1-PeakHeight.fade(trough,.018,.16))*(4+2.4*seam);
    }

    static MountainBeds column(long seed,int x,int z) {
        double tilt=104*field(seed^0x130aL,x,0,z,1070,1)
                   +30*field(seed^0x130bL,x,0,z,369,1)
                   +5*field(seed^0x130cL,x,0,z,97,1);
        double stretch=1+.085*field(seed^0x130dL,x,0,z,862,1);
        return new MountainBeds(seed,tilt+Planet.point(0,0,seed^0x130eL)*48,74*stretch,Double.NaN);
    }

    RockBody at(int y) {
        // 相邻界面独立偏移，层厚约 40～115 格。以 Y800 为基准，挤压围绕山腰展开。
        double layer=(y-800+offset)/thickness;
        int i=(int)Math.floor(layer);
        if (layer<i+.22*Planet.point(i,0,seed^0x1ac7L)) i--;
        else if (layer>=i+1+.22*Planet.point(i+1,0,seed^0x1ac7L)) i++;
        if(!Double.isNaN(seam)) {
            double band=layer-i+.052*seam;
            if(Math.abs(band-.27)<.031+.038*seam)return (i&1)==0?RockBody.ANDESITE:RockBody.STONE;
            if(Math.abs(band-.76)<.021-.032*seam)return (i&1)==0?RockBody.DEEPSLATE:RockBody.DIORITE;
        }
        double pick=Planet.point(i,1,seed^0x1ac8L);
        if ((i&1)==0) return pick<-.64 ? RockBody.GRANITE : pick<.83 ? RockBody.STONE : RockBody.DIORITE;
        return pick<-.88 ? RockBody.BLACKSTONE : pick<-.24 ? RockBody.DEEPSLATE : RockBody.ANDESITE;
    }
}
