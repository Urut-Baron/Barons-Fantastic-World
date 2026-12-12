package com.baronwu.fantasticworld;

import java.util.Properties;

record TerrainOptions(Band plateau, Band grassland, Band mountain, Band ocean, Band rift) {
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

    static final TerrainOptions DEFAULT = new TerrainOptions(Band.NORMAL,Band.NORMAL,Band.NORMAL,Band.NORMAL,Band.NORMAL);

    static TerrainOptions read(Properties p) {
        return new TerrainOptions(Band.read(p,"plateau"),Band.read(p,"grassland"),Band.read(p,"mountain"),
                Band.read(p,"ocean"),Band.read(p,"rift"));
    }

    void write(Properties p) {
        plateau.write(p,"plateau");
        grassland.write(p,"grassland");
        mountain.write(p,"mountain");
        ocean.write(p,"ocean");
        rift.write(p,"rift");
    }
}
