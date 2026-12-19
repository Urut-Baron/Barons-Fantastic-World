package com.baronwu.fantasticworld;

import java.util.Properties;

/**
 * 地形权重与尺度。Band 同时带权重和大小；transition 拉长高原边缘到平原的坡面。
 * 由 AtlasSettings 读写，Planet/ReliefZones/PlateauEdge 消费，TerrainScreen 调节。
 */
record TerrainOptions(Band plateau, Band grassland, Band mountain, Band ocean, Band rift, double transition) {
    record Band(double weight, double size) {
        private static final Band NORMAL = new Band(1,1);
        static Band read(Properties p, String name) {
            return new Band(AtlasSettings.number(p,name+"Weight",1,name.equals("ocean")?.25:0,4),
                            AtlasSettings.number(p,name+"Size",1,.25,4));
        }
        void write(Properties p,String name) {
            p.setProperty(name+"Weight",Double.toString(weight));
            p.setProperty(name+"Size",Double.toString(size));
        }
    }

    // alpha.69: 默认高原面积缩到约 2/3（share 随 size^0.85），过渡坡面拉长 1.5 倍。
    static final TerrainOptions DEFAULT = new TerrainOptions(new Band(1,.6),Band.NORMAL,Band.NORMAL,Band.NORMAL,Band.NORMAL,1.5);
    // alpha.69 前的历史默认，供旧存档回退和场景检查钉住旧行为。
    static final TerrainOptions LEGACY = new TerrainOptions(Band.NORMAL,Band.NORMAL,Band.NORMAL,Band.NORMAL,Band.NORMAL,1);

    static TerrainOptions read(Properties p, boolean world) {
        // 旧存档缺少 plateauTransition 时保持 1×，避免已生成区块旁突然改坡。
        var table=Band.read(p,"plateau");
        if(!world && !p.containsKey("plateauSize"))table=new Band(table.weight(),DEFAULT.plateau().size());
        return new TerrainOptions(table,Band.read(p,"grassland"),Band.read(p,"mountain"),
                Band.read(p,"ocean"),Band.read(p,"rift"),
                AtlasSettings.number(p,"plateauTransition",world?1:1.5,.5,4));
    }

    void write(Properties p) {
        plateau.write(p,"plateau");
        grassland.write(p,"grassland");
        mountain.write(p,"mountain");
        ocean.write(p,"ocean");
        rift.write(p,"rift");
        p.setProperty("plateauTransition",Double.toString(transition));
    }
}