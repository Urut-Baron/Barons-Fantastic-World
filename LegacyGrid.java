package com.baronwu.fantasticworld;
import java.io.*;
import java.util.Properties;

/** 在旧源码与当前源码上运行同一个探针，验证缺少新键时的山形与奇景。
 * 地理参数取默认值。只使用公开回归种子。输出按峰组和行列顺序逐字节对照。 */
public class LegacyGrid {
    public static void main(String[] args) throws Exception {
        int version=Integer.parseInt(args[0]);
        var keys=new Properties();
        TerrainOptions.DEFAULT.write(keys);
        keys.remove("alpineDrifts");
        if(version<=112)keys.remove("alpineButtresses");
        if(version==111)keys.remove("alpineSnowfields");
        var options=TerrainOptions.read(keys,true);
        int groups=0,columns=0;
        try(var out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(args[1])))){
            for(long seed:new long[]{487361,0,20261230,12029}) {
                var p=Planet.create(seed,Geography.DEFAULT,options);
                for(var s:p.valleys()) {
                    groups++;
                    var r=s.divide();
                    var landmarks=s.relief().massif().landmarks(s);
                    out.writeUTF(String.valueOf(landmarks.arch()));
                    out.writeUTF(String.valueOf(landmarks.pillar()));
                    out.writeUTF(String.valueOf(landmarks.island()));
                    if(version>=112)out.writeUTF(String.valueOf(landmarks.getClass().getDeclaredMethod("ice").invoke(landmarks)));
                    // 斜对角的间隔不同，覆盖上游、下游、两侧分水脊和旧雪槽。
                    for(int a=-1630;a<1240;a+=57)for(int b=-1790;b<1790;b+=71){
                        int x=s.x(a*r.scale(),b*r.scale()),z=s.z(a*r.scale(),b*r.scale());
                        var c=CliffProfile.at(s,x,z);
                        out.writeInt(x);out.writeInt(z);out.writeBoolean(c!=null);
                        if(c==null)continue;
                        columns++;out.writeDouble(c.floor());out.writeDouble(c.waterline());
                        double line=AlpineClimate.line(s,p.pole(),x,z);
                        out.writeDouble(line);
                        var snow=AlpineClimate.surface(s,x,(int)c.floor(),z,c.floor()-line,.4,0,0,0,0,1).snow();
                        out.writeInt(snow.depth());
                    }
                }
            }
        }
        System.out.printf("LEGACY alpha.%d groups=%d columns=%d%n",version,groups,columns);
        if(columns!=65025 || groups!=25)throw new AssertionError();
    }
}
