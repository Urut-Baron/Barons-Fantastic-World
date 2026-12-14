package com.baronwu.fantasticworld;

/**
 * alpha.56 仅调整新世界的高山部分。山面和地球仪远景共用这条高度曲线。
 * 输入为叠加地基与坡面细节后的海拔，输出为世界 Y 坐标。
 */
final class PeakHeight {
    // 让台面与低地保持原高。原本约 950 格的主峰升至 1425，极端峰顶平缓趋近 1500。
    static final int START = 520, CREST = 950, RISE = 475;
    static final int LIMIT = 1500;

    static double shape(double height) {
        if (height <= START) return height;
        if (height < CREST) {
            double t = (height - START) / (CREST - START);
            return height + RISE * t*t*(3-2*t);
        }
        // 两段在主峰处的导数均为 1，避免用硬截断产生平顶。
        double room = LIMIT - (CREST + RISE);
        double excess = height - CREST;
        return CREST + RISE + room * excess / (room + excess);
    }

    // alpha.59 抬高台面，并在主脊范围内逐渐消掉台面和山地的抬升差。
    // 台面只加偏移量，避免把原来的微小起伏也放大。河谷和低地从原高度逐渐接入。
    static double balanced(double height, double plateau) {
        if (height <= 94) return height;
        double table = 228 * plateau * fade(height,94,296);
        double rise = table + (322-table)*fade(height,420,990);
        double y = height+rise;
        // 从 1190 向 1300 平滑收束，接点斜率为 1。保留建造空间和自然尖顶。
        return y <= 1190 ? y : 1300 - 110*Math.exp((1190-y)/110);
    }

    static double fade(double value,double start,double end) {
        double t=Math.clamp((value-start)/(end-start),0,1);
        return t*t*(3-2*t);
    }

    private PeakHeight() {}
}
