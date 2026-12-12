package com.baronwu.fantasticworld;

import java.util.function.DoubleSupplier;

final class SingleContinent {
    @FunctionalInterface interface CoastNoise { double sample(int x,int z); }

    static double land(int x,int z, CoastNoise coast, DoubleSupplier inland) {
        return land(x/14500.0,z/23500.0,coast,inland);
    }

    static double land(double dx,double dz,CoastNoise coast,DoubleSupplier inland) {
        double radius=Math.hypot(dx,dz);
        if (radius>1.65) return -.86;
        if (radius<.50) return interior(inland);
        // 同一方向只取一次岸距，海盆里的噪声再强也不能抬出第二块大陆。
        double ux=dx/radius, uz=dz/radius;
        double broad=coast.sample((int)Math.round(4800*ux),(int)Math.round(4800*uz));
        double fine=coast.sample(8103+(int)Math.round(13800*ux),-3251+(int)Math.round(13800*uz));
        double edge=1.03+.29*Math.clamp(broad,-1,1)+.085*Math.clamp(fine,-1,1);
        double distance=edge-radius;
        if(distance>=.15) return interior(inland);
        if(distance<=-.19) return -.86;
        // 海陆阈值在岸线上，两侧分别过渡到大陆架和内陆，内陆起伏不能把海岸割断。
        if(distance<0) return -.19-.67*smooth(-distance/.19);
        return -.19+(interior(inland)+.19)*smooth(distance/.15);
    }

    private static double interior(DoubleSupplier noise) {
        return .37+.48*Math.clamp(noise.getAsDouble(),-.95,1);
    }

    private static double smooth(double t) { return t*t*(3-2*t); }

    static double latitude(int z, int poleDistance, boolean fixedPoles) {
        double fraction = Math.abs((double) z) / poleDistance;
        return .88 * Math.cos(Math.PI * (fixedPoles ? Math.min(fraction, 1) : fraction));
    }

    static double temperature(int z,int y,int poleDistance,double regional,double coldWeight,boolean fixedPoles) {
        double local=.15*Math.clamp(regional,-1,1);
        double cooling=.0028*Math.max(0,y-110);
        double adjustment = -.55 * Math.log(coldWeight) / Math.log(2);
        if (fixedPoles && adjustment > 0) {
            // 仅在最后四分之一段纬度逐渐收回增温，让最低寒冷权重下的两极也能选到冰雪群系。
            double remaining = 1 - Math.abs((double) z) / poleDistance;
            adjustment *= smooth(Math.clamp(4 * remaining, 0, 1));
        }
        return Math.clamp(latitude(z,poleDistance,fixedPoles)+local-cooling+adjustment,-1.65,1.4);
    }

    private SingleContinent() {}
}
