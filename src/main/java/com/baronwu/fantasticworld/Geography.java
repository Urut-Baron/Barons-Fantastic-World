package com.baronwu.fantasticworld;

import java.util.Properties;
import static com.baronwu.fantasticworld.AtlasSettings.number;

/**
 * alpha.49 新世界的海陆参数。AtlasSettings 将同一份选择传给预览和服务器。
 * 存档缺少 earthLayout 时使用原算法，避免升级后在旧区块边缘生成新大陆。
 */
record Geography(boolean earth, int pole, double continents, double size, double islands,
                 double islandSize, double chains, double chainSize,boolean sculpted,boolean reliefZones, boolean shapedHighlands,
                 boolean smoothMountains, boolean tallPeaks, boolean openValleys, boolean canyonValleys, boolean alpineRelief,
                 boolean detailedSlopes, boolean broadPlateaus,boolean plateauPeaks,boolean alpineChains,boolean alpineFlanks,boolean hangingValleys,boolean deepRavines,boolean archedCliffs,boolean curvedFoothills,boolean snowyRanges,boolean snowcapDetail,boolean alpineBands,boolean naturalFoothills,boolean mountainValleys) {
    Geography(boolean earth,int pole,double continents,double size,double islands,
              double islandSize,double chains,double chainSize) {
        this(earth,pole,continents,size,islands,islandSize,chains,chainSize,earth,earth,earth,earth,earth,earth,earth,earth,earth,earth,earth,earth,earth,earth,false,false,earth,earth,earth,earth,earth,earth);
    }
    // alpha.69: 默认极距减半，世界 128000×64000。海陆与气候按纬度比例同步收缩，旧存档沿用各自极距。
    static final Geography DEFAULT = new Geography(true,32000,1,1,1,1,1,1);
    static final Geography LEGACY = new Geography(false,16000,1,1,0,1,1,1);

    boolean alpine() { return alpineRelief && earth && smoothMountains && tallPeaks; }

    boolean broad() { return broadPlateaus && alpine() && shapedHighlands && reliefZones; }

    boolean peaks() { return broad() && plateauPeaks; }

    boolean chainsEnabled() { return peaks() && alpineChains; }

    boolean flanksEnabled() { return chainsEnabled() && detailedSlopes && alpineFlanks; }

    // 维护提示：这里读取地形大类开关。山谷内部采用哪一代布局还取决于 TerrainOptions.read 的存档参数。
    static Geography read(Properties p, boolean world, Geography defaults) {
        return new Geography(Boolean.parseBoolean(p.getProperty("earthLayout",world?"false":"true")),
                (int)number(p,"equatorToPoleBlocks",defaults.pole,1000,1000000),
                number(p,"continentWeight",1,.25,4), number(p,"continentSize",defaults.size,.25,8),
                number(p,"islandFrequency",defaults.islands,0,4), number(p,"islandSize",1,.25,4),
                number(p,"archipelagoWeight",1,0,4), number(p,"archipelagoSize",1,.25,4),
                Boolean.parseBoolean(p.getProperty("sculptedCoasts",world?"false":"true")),
                Boolean.parseBoolean(p.getProperty("reliefZones",world?"false":"true")),
                Boolean.parseBoolean(p.getProperty("shapedHighlands",world?"false":"true")),
                Boolean.parseBoolean(p.getProperty("smoothMountains",world?"false":"true")),
                Boolean.parseBoolean(p.getProperty("tallPeaks",world?"false":"true")),
                Boolean.parseBoolean(p.getProperty("openValleys",world?"false":"true")),
                Boolean.parseBoolean(p.getProperty("canyonValleys",world?"false":"true")),
                Boolean.parseBoolean(p.getProperty("alpineRelief",world?"false":"true")),
                Boolean.parseBoolean(p.getProperty("detailedSlopes",world?"false":"true")),
                Boolean.parseBoolean(p.getProperty("broadPlateaus",world?"false":"true")),
                Boolean.parseBoolean(p.getProperty("plateauPeaks",world?"false":"true")),
                Boolean.parseBoolean(p.getProperty("alpineChains",world?"false":"true")),
                Boolean.parseBoolean(p.getProperty("alpineFlanks",world?"false":"true")),
                Boolean.parseBoolean(p.getProperty("hangingValleys",world?"false":"true")),
                Boolean.parseBoolean(p.getProperty("deepRavines","false")),
                Boolean.parseBoolean(p.getProperty("archedCliffs","false")),
                Boolean.parseBoolean(p.getProperty("curvedFoothills",world?"false":"true")),
                Boolean.parseBoolean(p.getProperty("snowyRanges",world?"false":"true")),
                Boolean.parseBoolean(p.getProperty("snowcapDetail",world?"false":"true")),
                Boolean.parseBoolean(p.getProperty("alpineBands",world?"false":"true")),
                Boolean.parseBoolean(p.getProperty("naturalFoothills",world?"false":"true")),
                Boolean.parseBoolean(p.getProperty("mountainValleys",world?"false":"true")));
    }

    void write(Properties p) {
        p.setProperty("mountainValleys",Boolean.toString(mountainValleys));
        p.setProperty("naturalFoothills",Boolean.toString(naturalFoothills));
        p.setProperty("alpineBands",Boolean.toString(alpineBands));
        p.setProperty("snowcapDetail",Boolean.toString(snowcapDetail));
        p.setProperty("snowyRanges",Boolean.toString(snowyRanges));
        p.setProperty("curvedFoothills",Boolean.toString(curvedFoothills));
        p.setProperty("archedCliffs",Boolean.toString(archedCliffs));
        p.setProperty("deepRavines",Boolean.toString(deepRavines));
        p.setProperty("hangingValleys",Boolean.toString(hangingValleys));
        p.setProperty("alpineFlanks",Boolean.toString(alpineFlanks));
        p.setProperty("alpineChains",Boolean.toString(alpineChains));
        p.setProperty("plateauPeaks",Boolean.toString(plateauPeaks));
        p.setProperty("broadPlateaus",Boolean.toString(broadPlateaus));
        p.setProperty("detailedSlopes",Boolean.toString(detailedSlopes));
        p.setProperty("alpineRelief",Boolean.toString(alpineRelief));
        p.setProperty("canyonValleys",Boolean.toString(canyonValleys));
        p.setProperty("openValleys",Boolean.toString(openValleys));
        p.setProperty("tallPeaks",Boolean.toString(tallPeaks));
        p.setProperty("smoothMountains",Boolean.toString(smoothMountains));
        p.setProperty("shapedHighlands",Boolean.toString(shapedHighlands));
        p.setProperty("reliefZones",Boolean.toString(reliefZones));
        p.setProperty("sculptedCoasts",Boolean.toString(sculpted));
        p.setProperty("earthLayout",Boolean.toString(earth));
        p.setProperty("equatorToPoleBlocks",Integer.toString(pole));
        p.setProperty("continentWeight",Double.toString(continents));
        p.setProperty("continentSize",Double.toString(size));
        p.setProperty("islandFrequency",Double.toString(islands));
        p.setProperty("islandSize",Double.toString(islandSize));
        p.setProperty("archipelagoWeight",Double.toString(chains));
        p.setProperty("archipelagoSize",Double.toString(chainSize));
    }
}
