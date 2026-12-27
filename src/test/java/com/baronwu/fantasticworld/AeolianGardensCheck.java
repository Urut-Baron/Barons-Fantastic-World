package com.baronwu.fantasticworld;

import java.util.Properties;

/**
 * alpha.104 从真实世界开关建立成对样区。固定旧岩台的抬升与 3D 剖面指纹，
 * 让配置缺键、显式回退和新版默认值的测试独立于客户端。
 */
public final class AeolianGardensCheck {
    private static void check(boolean ok,String message) {if(!ok)throw new AssertionError(message);}

    static TerrainOptions oldLayout() {
        var p=new Properties();
        TerrainOptions.DEFAULT.write(p);
        check(TerrainOptions.read(p,true).equals(TerrainOptions.DEFAULT),"settings roundtrip");
        p.remove("aeolianGardens");
        check(TerrainOptions.read(p,false).useGardens(),"new world");
        var old=TerrainOptions.read(p,true);
        check(old.useMesas() && !old.useGardens() && !TerrainOptions.LEGACY.useGardens(),"old world");
        p.setProperty("aeolianGardens","false");
        check(TerrainOptions.read(p,false).equals(old),"explicit rollback");
        for(String key:new String[]{"aeolianMesas","aeolianErosion3d","aeolianStructures"}) {
            TerrainOptions.DEFAULT.write(p);
            p.setProperty(key,"false");
            check(!TerrainOptions.read(p,true).useGardens(),key);
        }
        return old;
    }

    private static void legacy() {
        var v=AtlasSettings.active=AtlasSettings.DEFAULT.layout(0,oldLayout());
        var d=v.planet().zones().aeolian().getFirst();
        long hash=1;
        // alpha.103 的中心沙路、石拱、崖壁和残台。小数末位不受不同 CPU 三角函数的舍入影响。
        for(int z=d.z()-380;z<d.z()+280;z+=9)for(int x=d.x()-450;x<d.x()+280;x+=11) {
            hash=31*hash+Math.round(d.lift(x,z)*1e6);
            for(int y=78;y<360;y+=9)hash=31*hash+Math.round(AeolianCarveField.sculpt(x,y,z,.4)*1e6);
        }
        check(hash==-111804304927107548L,"alpha.103 layout changed "+hash);
    }
    public static void main(String[] args) {
        var saved=AtlasSettings.active;
        try {
            legacy();
        } finally {
            AtlasSettings.active=saved;
        }
    }
}
