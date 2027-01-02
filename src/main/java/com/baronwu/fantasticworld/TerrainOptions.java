package com.baronwu.fantasticworld;

import java.util.Properties;

import static com.baronwu.fantasticworld.AtlasSettings.number;

/** 平面布局、相对起伏和旧存档的坡长分开保存。所有缩放都属于当前世界。 */
record TerrainOptions(Band plateau, Band grassland, Band mountain, Band ocean, Band rift,
                      Band aeolian, String aeolianBiome, boolean aeolianClimate, boolean aeolianErosion3d,
                      boolean aeolianStructures, boolean aeolianMesas, boolean aeolianGardens, boolean aeolianGalleries,
                      double transition, Valley valley, Land land, boolean scaled) {
    record Band(double weight, double size, double height) {
        Band(double weight,double size) { this(weight,size,1); }
        private static final Band NORMAL = new Band(1,1);
        static Band read(Properties p, String name) {
            return new Band(number(p,name+"Weight",1,name.equals("ocean")?.25:0,4),
                    number(p,name+"Size",1,.25,4),vertical(p,name));
        }
        void write(Properties p,String name) {
            p.setProperty(name+"Weight",Double.toString(weight));
            p.setProperty(name+"Size",Double.toString(size));
            p.setProperty(name+"Height",Double.toString(height));
        }
    }

    record Valley(double width,double height,boolean plateauFloor,boolean spurs,boolean ranges,boolean divides,boolean cascades,
                  boolean fan,boolean massifs,boolean snowBelts,boolean faces,boolean saddles,boolean shoulders,boolean watersheds,boolean rim,boolean front,boolean crests,boolean runoff,boolean passes,boolean traverse,boolean cirques,boolean expedition,boolean snowfields,boolean buttresses,boolean drifts) {
        static final Valley NORMAL=new Valley(1,1,true,true,true,true,true,true,true,true,true,true,true,true,true,true,true,true,true,true,true,true,true,true,true);
    }
    record Land(double continent,double island,double chain) {
        static final Land NORMAL=new Land(1,1,1);
        boolean adjusted() {return continent!=1 || island!=1 || chain!=1;}
    }
    private static double vertical(Properties p,String name) {
        return number(p,name+"Height",1,.5,1.5);
    }

    static final TerrainOptions DEFAULT = new TerrainOptions(Band.NORMAL,Band.NORMAL,Band.NORMAL,
            Band.NORMAL,Band.NORMAL,new Band(1,1),"aeolian",true,true,true,true,true,true,1.5,Valley.NORMAL,Land.NORMAL,true);
    static final TerrainOptions LEGACY = new TerrainOptions(Band.NORMAL,Band.NORMAL,Band.NORMAL,Band.NORMAL,Band.NORMAL,1);
    TerrainOptions(Band plateau,Band grassland,Band mountain,Band ocean,Band rift,double transition) {
        // alpha.91 风蚀沙漠是独立地貌：旧式构造（LEGACY 与旧检查）默认关闭，避免改动既有对照基准。
        this(plateau,grassland,mountain,ocean,rift,new Band(0,1),"aeolian",false,false,false,false,false,false,transition,
                new Valley(1,1,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false,false),Land.NORMAL,false);
    }

    // alpha.77 的 1× 对应旧内部尺度 0.50。存档用版本标记，避免每次加载重复缩小。
    double plateauScale() { return plateau.size()*(scaled?.50:1); }

    static TerrainOptions read(Properties p, boolean world) {
        boolean versioned="1".equals(p.getProperty("terrainScaleVersion"));
        boolean legacy=world && !versioned;
        var table=Band.read(p,"plateau");
        // alpha.69–76 自动写出的全局默认值，已建世界绝不迁移。
        if(!world && !versioned && table.size()==.6)
            table=new Band(table.weight(),1,table.height());
        // 维护提示：以下开关按地形版本逐层启用。旧世界缺键时保持原布局，不能直接套用新世界默认值，否则新区块可能断层。
        boolean floor=!legacy && Boolean.parseBoolean(p.getProperty("plateauValleys",world?"false":"true"));
        // alpha.80 已有世界只有明确写入 valleyRanges 才能更换两岸轮廓。
        boolean spurs=floor && Boolean.parseBoolean(p.getProperty("valleySpurs",world?"false":"true"));
        boolean ranges=spurs && Boolean.parseBoolean(p.getProperty("valleyRanges",world?"false":"true"));
        boolean divides=ranges && Boolean.parseBoolean(p.getProperty("alpineDivides",world?"false":"true"));
        boolean cascades=divides && Boolean.parseBoolean(p.getProperty("cascadeValleys",world?"false":"true"));
        // alpha.83 旧存档按原平面坐标继续生成，避免已探区块外河道错位。
        boolean fan=cascades && Boolean.parseBoolean(p.getProperty("valleyFan",world?"false":"true"));
        // alpha.84 峰群、坡面和湖冰共用开关。缺键的 alpha.83 世界继续使用原弧脊。
        boolean massifs=fan && Boolean.parseBoolean(p.getProperty("alpineMassifs",world?"false":"true"));
        // alpha.85 谷头山肩和雪线共用版本标记。缺键的存档保留原高度、群系及地表。
        boolean belts=massifs && Boolean.parseBoolean(p.getProperty("alpineSnowBelts",world?"false":"true"));
        // alpha.86 多面刃脊改变区块高度。已有存档缺键时不改原峰形和积雪。
        boolean faces=belts && Boolean.parseBoolean(p.getProperty("alpineFaces",world?"false":"true"));
        // alpha.87 雪鞍、冰槽侧坡与谷地沉积一起切换，不在旧世界的已探索边缘拼接新地形。
        boolean saddles=faces && Boolean.parseBoolean(p.getProperty("alpineSaddles",world?"false":"true"));
        // alpha.88 只给新地图启用谷侧支脊和露岩。缺少此键的旧地图沿用原来的谷坡与石材。
        boolean shoulders=saddles && Boolean.parseBoolean(p.getProperty("valleyShoulders",world?"false":"true"));
        // alpha.89 地表、温度、河岸和水面必须共用同一版剖面。旧世界缺键不迁移。
        boolean watersheds=shoulders && Boolean.parseBoolean(p.getProperty("alpineWatersheds",world?"false":"true"));
        // alpha.96 环形山系、雪坡与河面共用版本键。老存档保持原鞍口和水位，避免跨区块截断河流。
        boolean rim=watersheds && Boolean.parseBoolean(p.getProperty("alpineRim",world?"false":"true"));
        // alpha.100 front 只连迎山侧。缺键时 alpha.96 保存环山，风蚀分支 alpha.98 仍用原来的单侧山脊。
        // rim 继续管理八档河水和雪坡，不能为打开背面而一并关掉。
        boolean front=rim && Boolean.parseBoolean(p.getProperty("alpineFront",world?"false":"true"));
        // alpha.101 新峰肩和出山纵坡共用一个版本开关，旧存档不接到另一种河床高度。
        boolean crests=front && Boolean.parseBoolean(p.getProperty("alpineCrests",world?"false":"true"));
        // alpha.103 水道数量、水位与瀑布岩槛同步切换，不能让旧区块的支流突然断掉。
        boolean runoff=crests && Boolean.parseBoolean(p.getProperty("valleyRunoff",world?"false":"true"));
        // alpha.91 风蚀沙漠独立于山谷开关链。旧存档缺 aeolianWeight 时权重为 0，不追溯生成沙漠。
        Band aeolian=new Band(number(p,"aeolianWeight",world?0:1,0,4),
                number(p,"aeolianSize",1,.25,4),vertical(p,"aeolian"));
        // alpha.93 多斑块气候分布。旧存档缺键沿用 alpha.91 单斑块选址，不中途更换算法。
        boolean aeolianClimate=Boolean.parseBoolean(p.getProperty("aeolianClimate",world?"false":"true"));
        // alpha.96 真 3D 差异侵蚀。旧存档缺键保留装饰层风化，不追溯改变已生成区块的形态。
        boolean aeolianErosion3d=Boolean.parseBoolean(p.getProperty("aeolianErosion3d",world?"false":"true"));
        // alpha.97 结构性地貌层（大跨度拱门/蘑菇石/圆丘 + 连续层理凹槽）。旧存档缺键沿用 alpha.96 噪声侵蚀，
        // 不中途更换已生成区块的算法；依赖 aeolianErosion3d，单独开启无效。
        boolean aeolianStructures=Boolean.parseBoolean(p.getProperty("aeolianStructures",world?"false":"true"));
        // alpha.102 新世界的台地、拱洞和表层必须一起切换，旧存档缺键时保留 alpha.101。
        boolean mesas=Boolean.parseBoolean(p.getProperty("aeolianMesas",world?"false":"true"));
        // alpha.104 旧世界保留原岩帽和植被。新版崖脚林地依赖新版的宽岩檐和崖腰阶地。
        boolean gardens=Boolean.parseBoolean(p.getProperty("aeolianGardens",world?"false":"true"));
        // alpha.105 新谷口和矿廊独立保存。旧地图不能在边界拼上半座雪山或残台。
        boolean passes=runoff && Boolean.parseBoolean(p.getProperty("alpinePasses",world?"false":"true"));
        // alpha.109 迎谷山脊、峰间雪鞍与局地雪线共用开关。旧世界缺键时整套保留，避免拼接新坡。
        boolean traverse=passes && Boolean.parseBoolean(p.getProperty("alpineTraverse",world?"false":"true"));
        boolean cirques=traverse && Boolean.parseBoolean(p.getProperty("alpineCirques",world?"false":"true"));
        // alpha.111 旧世界保留原有高度、群系与峰间鞍面。缺水修复不需要更换高度场。
        boolean expedition=cirques && Boolean.parseBoolean(p.getProperty("alpineExpedition",world?"false":"true"));
        // alpha.112 雪肩、林带和冰桥共同切换。旧世界不能只加载半条新冰河。
        boolean snowfields=expedition && Boolean.parseBoolean(p.getProperty("alpineSnowfields",world?"false":"true"));
        // alpha.113 旧世界保留原桥位与山面，避免跨区块出现半截岩桥。
        boolean buttresses=snowfields && Boolean.parseBoolean(p.getProperty("alpineButtresses",world?"false":"true"));
        // alpha.114 保留已有世界的旧谷壁、积雪、冰舌和林线。缺键仅在新世界打开。
        boolean drifts=buttresses && Boolean.parseBoolean(p.getProperty("alpineDrifts",world?"false":"true"));
        boolean galleries=gardens && Boolean.parseBoolean(p.getProperty("aeolianGalleries",world?"false":"true"));
        return new TerrainOptions(table,Band.read(p,"grassland"),Band.read(p,"mountain"),
                Band.read(p,"ocean"),Band.read(p,"rift"),aeolian,biomeChoice(p),aeolianClimate,aeolianErosion3d,aeolianStructures,mesas,gardens,galleries,
                legacy?number(p,"plateauTransition",1,.5,4):DEFAULT.transition(),
                new Valley(number(p,"valleySize",1,.5,1.5),vertical(p,"valley"),floor,spurs,ranges,
                        divides,cascades,fan,massifs,belts,faces,saddles,shoulders,watersheds,rim,front,crests,runoff,passes,traverse,cirques,expedition,snowfields,buttresses,drifts),
                new Land(vertical(p,"continent"),vertical(p,"island"),vertical(p,"archipelago")),!legacy);
    }

    boolean useGalleries() { return useGardens() && aeolianGalleries; }
    boolean useGardens() { return useMesas() && aeolianGardens; }
    boolean useMesas() { return aeolianErosion3d && aeolianStructures && aeolianMesas; }

    // alpha.91 群系可配置：aeolian 用模组自带陶瓦层理群系，badlands/desert 交还原版群系及其地表规则。
    static String biomeChoice(Properties p) {
        String b=p.getProperty("aeolianBiome","aeolian").trim();
        if(!b.equals("aeolian") && !b.equals("badlands") && !b.equals("desert"))
            throw new IllegalArgumentException("aeolianBiome must be aeolian/badlands/desert: "+b);
        return b;
    }

    void write(Properties p) {
        plateau.write(p,"plateau");
        grassland.write(p,"grassland");
        mountain.write(p,"mountain");
        ocean.write(p,"ocean");
        rift.write(p,"rift");
        aeolian.write(p,"aeolian");
        p.setProperty("aeolianBiome",aeolianBiome);
        p.setProperty("aeolianClimate",Boolean.toString(aeolianClimate));
        p.setProperty("aeolianErosion3d",Boolean.toString(aeolianErosion3d));
        p.setProperty("aeolianStructures",Boolean.toString(aeolianStructures));
        p.setProperty("aeolianMesas",Boolean.toString(aeolianMesas));
        p.setProperty("alpinePasses",Boolean.toString(valley.passes()));
        p.setProperty("alpineTraverse",Boolean.toString(valley.traverse()));
        p.setProperty("alpineCirques",Boolean.toString(valley.cirques()));
        p.setProperty("alpineExpedition",Boolean.toString(valley.expedition()));
        p.setProperty("alpineSnowfields",Boolean.toString(valley.snowfields()));
        p.setProperty("alpineButtresses",Boolean.toString(valley.buttresses()));
        p.setProperty("alpineDrifts",Boolean.toString(valley.drifts()));
        p.setProperty("aeolianGalleries",Boolean.toString(aeolianGalleries));
        p.setProperty("aeolianGardens",Boolean.toString(aeolianGardens));
        if(!scaled) {
            p.setProperty("plateauTransition",Double.toString(transition));
            return;
        }
        p.setProperty("terrainScaleVersion","1");
        p.setProperty("plateauValleys",Boolean.toString(valley.plateauFloor()));
        p.setProperty("valleySpurs",Boolean.toString(valley.spurs()));
        p.setProperty("valleyRanges",Boolean.toString(valley.ranges()));
        p.setProperty("alpineSaddles",Boolean.toString(valley.saddles()));
        p.setProperty("valleyShoulders",Boolean.toString(valley.shoulders()));
        p.setProperty("alpineWatersheds",Boolean.toString(valley.watersheds()));
        p.setProperty("alpineRim",Boolean.toString(valley.rim()));
        p.setProperty("alpineFront",Boolean.toString(valley.front()));
        p.setProperty("alpineCrests",Boolean.toString(valley.crests()));
        p.setProperty("valleyRunoff",Boolean.toString(valley.runoff()));
        p.setProperty("alpineFaces",Boolean.toString(valley.faces()));
        p.setProperty("alpineSnowBelts",Boolean.toString(valley.snowBelts()));
        p.setProperty("alpineMassifs",Boolean.toString(valley.massifs()));
        p.setProperty("valleyFan",Boolean.toString(valley.fan()));
        p.setProperty("cascadeValleys",Boolean.toString(valley.cascades()));
        p.setProperty("alpineDivides",Boolean.toString(valley.divides()));
        p.setProperty("valleySize",Double.toString(valley.width()));
        p.setProperty("valleyHeight",Double.toString(valley.height()));
        p.setProperty("continentHeight",Double.toString(land.continent()));
        p.setProperty("islandHeight",Double.toString(land.island()));
        p.setProperty("archipelagoHeight",Double.toString(land.chain()));
    }
}
