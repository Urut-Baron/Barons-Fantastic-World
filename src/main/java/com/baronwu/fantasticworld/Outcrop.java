package com.baronwu.fantasticworld;

/** 仅用于高山浅表的矿脉露头。每个包围盒随机选取倾角和中心，椭球不越界。 */
final class Outcrop {
    private Outcrop() {}

    enum Ore { IRON, COPPER, COAL }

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
