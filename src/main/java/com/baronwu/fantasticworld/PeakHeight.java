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

    private PeakHeight() {}
}
