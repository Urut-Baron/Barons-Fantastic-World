package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.FaceNoise.field;

/** 各类岩石沿自己的三维岩体延伸，按当前位置的强度竞争，无预设的包边顺序。 */
enum RockBody {
    STONE, ANDESITE, DEEPSLATE, GRANITE, DIORITE, BLACKSTONE;

    static RockBody at(long seed,int x,int y,int z) {
        double u=x+11*field(seed^0xe431L,x,y,z,33,49);
        double v=z+13*field(seed^0x91b3L,x,y,z,37,45);
        double h=y+17*field(seed^0x861cL,x,y,z,48,64)
                +4*field(seed^0x775aL,x,y,z,12,17);
        // 主岩体的倾向与薄夹层不同，避免所有接触面沿同一条褶皱排列。
        double best=.19+field(seed^0x6b51L,u,h,v,49,31);
        RockBody rock=STONE;
        double andesite=.14+field(seed^0x5913L,v,h+.24*u,u,32,17)
                +.33*field(seed^0xf788L,x,y,z,9,6);
        if (andesite>best) { best=andesite; rock=ANDESITE; }
        double slate=.04+field(seed^0x3c23L,u,h-.21*v,v,56,28)
                +.31*field(seed^0xab24L,u,h,v,17,9);
        if (slate>best) { best=slate; rock=DEEPSLATE; }
        double granite=field(seed^0x1376L,v,h-.13*u,-u,29,41);
        if (granite>best) { best=granite; rock=GRANITE; }
        double diorite=field(seed^0x6259L,u,h+.2*v,v,24,13)
                +.26*field(seed^0x12c7L,x,y,z,8,5)-.1;
        if (diorite>best) { best=diorite; rock=DIORITE; }
        double basalt=field(seed^0x663bL,u,h,v,32,48)
                +.27*field(seed^0x9906L,v,h,u,12,16)-.14;
        return basalt>best ? BLACKSTONE : rock;
    }
}
