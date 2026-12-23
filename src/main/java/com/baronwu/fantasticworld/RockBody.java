package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.FaceNoise.field;

/** 各类岩石沿自己的三维岩体延伸，按当前位置的强度竞争，无预设的包边顺序。 */
enum RockBody {
    STONE, ANDESITE, DEEPSLATE, GRANITE, DIORITE, BLACKSTONE, TUFF, CALCITE;

    // alpha.88 只在山体露头使用。原有岩层偏向保留母岩，但各岩体有独立倾角和尺度，
    // 不按同一个数值依次划色。小尺度扰动只影响接触带，不对每块石头单独抽签。
    static RockBody exposed(long seed,int x,int y,int z,RockBody host) {
        double u=x+6*field(seed^0x8810L,x,y,z,19,32);
        double v=z+7*field(seed^0x8811L,x,y,z,23,26);
        double h=y+9*field(seed^0x8812L,x,y,z,29,27);
        double chip=field(seed^0x8813L,x,y,z,4.7,6.4);
        double joint=field(seed^0x8814L,u,h,v,9,13)+.32*chip;
        double best=.20+field(seed^0x8815L,u,h,v,36,26)+(host==STONE?.20:0);
        RockBody rock=STONE;
        double andesite=.18+field(seed^0x8816L,v,h+.24*u,-u,29,20)+.27*joint+(host==ANDESITE?.20:0);
        if(andesite>best){best=andesite;rock=ANDESITE;}
        double slate=.02+field(seed^0x8817L,u,h-.31*v,v,31,23)-.31*joint+(host==DEEPSLATE?.24:0);
        if(slate>best){best=slate;rock=DEEPSLATE;}
        double tuff=.07+field(seed^0x8818L,v,h-.33*u,u,20,15)+.20*chip;
        if(tuff>best){best=tuff;rock=TUFF;}
        double granite=field(seed^0x8819L,v,h+.28*v,u,21,35)-.14+(host==GRANITE?.24:0);
        if(granite>best){best=granite;rock=GRANITE;}
        double diorite=field(seed^0x881aL,u,h+.21*v,-v,24,13)-.12-.24*chip+(host==DIORITE?.24:0);
        if(diorite>best){best=diorite;rock=DIORITE;}
        double dark=field(seed^0x881bL,u,h,v,17,28)-.24+.27*joint+(host==BLACKSTONE?.26:0);
        if(dark>best){best=dark;rock=BLACKSTONE;}
        double calcite=field(seed^0x881cL,u,h-.38*u+.29*v,v,16,8)-.22-.31*joint;
        return calcite>best?CALCITE:rock;
    }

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
