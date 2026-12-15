package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.FaceNoise.field;

/** 一列只解算一次褶皱。用层位而非距表面的深度决定岩性，断崖两侧能对上同一层。 */
record MountainBeds(long seed,double offset,double thickness) {
    static MountainBeds column(long seed,int x,int z) {
        double tilt=104*field(seed^0x130aL,x,0,z,1070,1)
                   +30*field(seed^0x130bL,x,0,z,369,1)
                   +5*field(seed^0x130cL,x,0,z,97,1);
        double stretch=1+.085*field(seed^0x130dL,x,0,z,862,1);
        return new MountainBeds(seed,tilt+Planet.point(0,0,seed^0x130eL)*48,74*stretch);
    }

    RockBody at(int y) {
        // 相邻界面独立偏移，层厚约 40～115 格。以 Y800 为基准，挤压围绕山腰展开。
        double layer=(y-800+offset)/thickness;
        int i=(int)Math.floor(layer);
        if (layer<i+.22*Planet.point(i,0,seed^0x1ac7L)) i--;
        else if (layer>=i+1+.22*Planet.point(i+1,0,seed^0x1ac7L)) i++;
        double pick=Planet.point(i,1,seed^0x1ac8L);
        if ((i&1)==0) return pick<-.64 ? RockBody.GRANITE : pick<.83 ? RockBody.STONE : RockBody.DIORITE;
        return pick<-.88 ? RockBody.BLACKSTONE : pick<-.24 ? RockBody.DEEPSLATE : RockBody.ANDESITE;
    }
}
