package com.baronwu.fantasticworld;

/** 仅用于高山浅表的矿脉露头。旧存档使用原先的椭球。 */
final class Outcrop {
    private Outcrop() {}

    enum Ore { IRON, COPPER, COAL }

    // 同一条矿带有疏密和粗细变化，跨区块连续，不再按固定网格分配矿簇。
    static Ore vein(long seed,int x,int y,int z) {
        double body=FaceNoise.field(seed^0x7db65L,x,y,z,6.4,4.2);
        if (body<=.56 || body+.38*FaceNoise.field(seed^0x56d42L,x,y,z,3.4,2.4)<=.94) return null;
        double type=FaceNoise.field(seed^0xb81aL,x,y,z,39,29);
        return type<-.34 ? Ore.COAL : type<-.02 ? Ore.COPPER : Ore.IRON;
    }

    static Ore sample(long seed,int x,int y,int z) {
        int a=Math.floorDiv(x,24), b=Math.floorDiv(z,24), h=Math.floorDiv(y,12);
        long key=seed ^ (h*0x6a09e667f3bcc909L);
        double dx=Math.floorMod(x,24)-11.5-7*Planet.point(a,b,key);
        if (Math.abs(dx)>4) return null;
        double dz=Math.floorMod(z,24)-11.5-7*Planet.point(a,b,key+1);
        if (Math.abs(dz)>4) return null;
        double dy=Math.floorMod(y,12)-5.5-2.5*Planet.point(a,b,key+2);
        if (Math.abs(dy)>3) return null;
        double angle=Math.PI*Planet.point(a,b,key+3);
        double u=dx*Math.cos(angle)+dz*Math.sin(angle);
        double v=dz*Math.cos(angle)-dx*Math.sin(angle);
        double w=dy-.55*u*Planet.point(a,b,key+4);
        if (u*u/15+v*v/3+w*w/2.3>1) return null;
        double type=Planet.point(a,b,key+5);
        return type<-.63 ? Ore.COAL : type<-.05 ? Ore.COPPER : Ore.IRON;
    }
}
