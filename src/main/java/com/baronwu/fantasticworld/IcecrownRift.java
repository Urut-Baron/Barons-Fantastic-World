package com.baronwu.fantasticworld;

import java.util.SplittableRandom;

record IcecrownRift(int x, int z, double cos, double sin, double size, double strength) {
    static IcecrownRift place(long seed, double continentSize) {
        var random = new SplittableRandom(seed ^ 0x672D1EE89247B5A3L);
        double angle = random.nextDouble(2 * Math.PI);
        int x = (int)Math.round(random.nextDouble(-3000, 3000) * continentSize);
        int z = (int)Math.round(random.nextDouble(6600, 8300) * continentSize) * (random.nextBoolean() ? 1 : -1);
        // 锚点落在大陆内侧，最小大陆也要能容纳两侧谷肩。
        return new IcecrownRift(x, z, Math.cos(angle), Math.sin(angle), Math.min(1, continentSize),1);
    }

    double weight(int bx, int bz) {
        double dx = (bx - (double)x) / size, dz = (bz - (double)z) / size;
        if (Math.abs(dx) > 1450 || Math.abs(dz) > 1450) return 0;
        double u = (dx*cos + dz*sin)/1400, v = (dz*cos - dx*sin)/820;
        double q = u*u + v*v;
        if (strength == 1) return 1 - smooth(.52,1,q);
        return Math.min(1,strength)*(1-smooth(.52*Math.min(1.65,strength),1,q));
    }

    double height(int bx, int bz, double bend, double rock, double spurs) {
        double dx = (bx - (double)x) / size, dz = (bz - (double)z) / size;
        double along = dx*cos + dz*sin;
        double across = dz*cos - dx*sin - 95*bend - 12*rock;
        double outlet = smooth(-500, 900, along);
        // 用旧剖面的河床、岩台和陡崖，朝谷口一端逐渐展宽、降低两侧谷肩。
        double distance = Math.max(0, Math.abs(across) - 110*outlet*outlet) / (across > 0 ? 810 : 640);
        double rise = RiftProfile.height(distance) - 61;
        return 61 + rise*(across > 0 ? 1.38 : 1.95)*(1 - .86*outlet)
                + 2*rock + smooth(.08,.55,distance)*(24*spurs + 14*rock);
    }

    private static double smooth(double low, double high, double v) {
        double t = Math.clamp((v-low)/(high-low), 0, 1);
        return t*t*(3-2*t);
    }
}
