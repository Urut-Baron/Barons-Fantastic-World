package com.baronwu.fantasticworld;

/**
 * alpha.106 对照 1.21.1 噪声格的 Y、X、Z 遍历顺序。覆盖负坐标、格边界和不同的采样尺寸。
 * 实际高度与完整列的核对另在 NeoForge 主世界进行。
 */
public final class HeightColumnCheck {
    public static void main(String[] args) {
        int checked = 0;
        // 原版水平与垂直噪声尺寸从 1 到 4 个四格单元。
        for (int width = 4; width <= 16; width += 4)
            for (int height = 4; height <= 16; height += 4)
                for (int x = -width; x <= width; x++)
                    for (int z = -width; z <= width; z++) {
                        var column = HeightColumn.at(width, height, x, z);
                        int slot = column.offset();
                        int index = 0;
                        for (int dy = height - 1; dy >= 0; dy--)
                            for (int dx = 0; dx < width; dx++)
                                for (int dz = 0; dz < width; dz++, index++) {
                                    boolean match = Math.floorDiv(x, width) * width + dx == x
                                            && Math.floorDiv(z, width) * width + dz == z;
                                    if (match != (slot == index)) throw new AssertionError(column);
                                    if (match) slot += column.stride();
                                }
                        if (index != column.length() || slot < index) throw new AssertionError(column);
                        checked++;
                    }
        System.out.println("height column layouts passed: " + checked);
    }
}
