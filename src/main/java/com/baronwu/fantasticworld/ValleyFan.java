package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.83 高原外缘的扇形坐标。StoneArch 选址和 HangingValleys.Site 的双向投影共用。
 * u、v 沿出山方向和横穿谷地，p、q 是旋转到山组朝向后的实际距离，均以方块计。
 */
record ValleyFan(double scale, double growth, double left, double right) {
    static ValleyFan plan(HangingValleys.Site s,double k) {
        if(!s.cascading() || !s.valleyScale().fan())return null;
        // 高原侧保留原宽度的约八成，山前展开到约一倍半。两翼弯曲程度随大陆位置变化。
        return new ValleyFan(k,.71+.04*Planet.point(1,0,s.seed()^8301),
                1+.08*Planet.point(2,0,s.seed()^8301),1+.08*Planet.point(3,0,s.seed()^8301));
    }

    // 维护提示：草图中的分区只表示先后顺序。调山前扩散幅度改这里，调山脉环抱高原的弧度改 bow，河流汇合另由 AlpineDivide.center 控制。
    private double width(double u) {
        // 从高原湖畔到落地潭连续展开，两端导数为零，保证湖岸和低地不继续被拉长。
        return .78+growth*fade(u/scale,-2400,2850);
    }

    private double bow(double q) {
        // 近轴近似半径 2200 的圆弧。外侧逐渐放缓，避免山脚倒卷回高原。
        double distance=Math.abs(q)/scale;
        return Math.abs(q)*distance/(4400+.36*distance)*(q<0?left:right);
    }

    // 先展开横向，再让两翼向高原回弯。反算时先解出顺流距离，宽度始终为正，不会折叠。
    // 维护提示：检查俯视轮廓时要按世界坐标采样。按等距的局部网格直接绘图会抵消展开效果，误把谷地画成长方形。
    int project(double u,double v,double forward,double side) {
        double q=acrossDistance(u,v);
        return (int)Math.round(alongDistance(u,q)*forward+q*side);
    }

    // 鞍口需要连续距离，不能先把两条轴取整成方块再算雪枕高度。
    double acrossDistance(double u,double v) {return v*width(u);}
    double alongDistance(double u,double q) {return u-bow(q);}

    double along(double p,double q) {return p+bow(q);}
    double across(double p,double q) {return q/width(along(p,q));}
}
