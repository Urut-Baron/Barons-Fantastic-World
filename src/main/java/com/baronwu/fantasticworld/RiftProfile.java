package com.baronwu.fantasticworld;

/** 冰冠裂谷的横截面。距离是从世界种子采样出来的无量纲值。 */
public final class RiftProfile {
    private RiftProfile() {}

    /** 返回基础地面高度，单位是方块。峰脊和碎石起伏在此基础上叠加。 */
    public static double height(double distance) {
        double height = 61;
        height += rise(distance, 0.000, 0.078, 19);  // 河床到岸边
        height += rise(distance, 0.090, 0.210, 24);  // 缓坡
        height += rise(distance, 0.215, 0.275, 68);  // 下段岩壁
        height += rise(distance, 0.290, 0.370, 20);  // 岩台
        height += rise(distance, 0.370, 0.470, 115); // 上段陡崖
        height += rise(distance, 0.500, 0.690, 35);  // 通往峰脊
        return height;
    }

    // 沿用冰冠裂谷的下段岩壁、岩台和上段陡崖。用相对落差衔接每一处真实谷肩。
    static double wall(double position) {
        return (height(.69*Math.clamp(position,0,1))-61)/281;
    }

    private static double rise(double distance, double start, double end, double blocks) {
        if (distance <= start) return 0;
        if (distance >= end) return blocks;
        double progress = (distance - start) / (end - start);
        return progress * blocks;
    }
}
