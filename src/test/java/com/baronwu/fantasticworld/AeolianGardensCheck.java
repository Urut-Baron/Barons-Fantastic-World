package com.baronwu.fantasticworld;

import java.util.Properties;

/**
 * alpha.104 从真实世界开关建立成对样区。固定旧岩台的抬升与 3D 剖面指纹，
 * 由 Gradle check 检查新旧配置、岩帽宽度、树与仙人掌落点以及檐下苔藓。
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

    private static void landforms(long seed) {
        var next=Planet.create(seed,Geography.DEFAULT,TerrainOptions.DEFAULT);
        var old=Planet.create(seed,Geography.DEFAULT,oldLayout());
        var a=next.zones().aeolian().getFirst();
        var b=old.zones().aeolian().getFirst();
        check(a.x()==b.x() && a.z()==b.z() && a.gardens() && !b.gardens(),"desert moved");
        int wide=0,prior=0,edges=0,ledges=0;
        for(int z=a.z()-500;z<a.z()+500;z+=4)for(int x=a.x()-500;x<a.x()+500;x+=4) {
            if(a.weight(x,z)<.95)continue;
            var shape=AeolianMesa.sample(a,x,z);
            var before=AeolianMesa.sample(b,x,z);
            if(shape.table()>0)wide++;
            if(before.table()>0)prior++;
            // 阶地长在底崖和上壁之间。检查岩面外伸且中间高度带不是细窄的装饰线。
            if(shape.edge()>6 && shape.edge()<shape.bench()+4 && shape.table()==0) {
                edges++;
                if(shape.wall()>25 && shape.wall()<58)ledges++;
            }
        }
        System.out.printf("seed %d: cap columns %d -> %d, middle shelves %d/%d%n",seed,prior,wide,ledges,edges);
        check(wide>prior*1.12 && ledges>100 && ledges>=edges*.9,"missing broad caps or shelves");
    }

    private static void vegetation(long seed) {
        var world=Planet.create(seed,Geography.DEFAULT,TerrainOptions.DEFAULT);
        var d=world.zones().aeolian().getFirst();
        int caps=0,giants=0,shorts=0,trees=0,shade=0,open=0,low=0;
        for(int z=d.z()-300;z<d.z()+300;z+=2)for(int x=d.x()-300;x<d.x()+300;x+=2) {
            var c=AeolianMesa.section(d,world,x,z);
            if(c==null || c.blend()<1)continue;
            int floor=(int)Math.floor(c.floor()),top=(int)Math.floor(c.floor()+Math.max(c.top(),c.table()));
            boolean path=Math.abs(AeolianMesa.offset(d,x,z))<4;
            var p=AeolianGarden.sample(d,c,x,top,z,false,path);
            if(path)check(p.plant()==AeolianGarden.Plant.NONE && p.cover()==AeolianGarden.Cover.SAND,"blocked road");
            if(p.plant()==AeolianGarden.Plant.CANOPY)trees++;
            if(p.plant()==AeolianGarden.Plant.CACTUS)shorts++;
            if(c.table()>c.top() && top>floor+3) {
                caps++;
                if(p.plant()==AeolianGarden.Plant.SAGUARO)giants++;
                check(p.plant()!=AeolianGarden.Plant.CANOPY,"tree on cap");
            }
            if(!path && top==floor) {
                low++;
                if(p.cover()==AeolianGarden.Cover.MOSS)open++;
                var under=AeolianGarden.sample(d,c,x,floor,z,true,false);
                if(under.cover()==AeolianGarden.Cover.MOSS)shade++;
                check(under.plant()!=AeolianGarden.Plant.SAGUARO,"giant under roof");
            }
            if(p.plant()==AeolianGarden.Plant.CACTUS || p.plant()==AeolianGarden.Plant.SAGUARO)
                check(p.cover()==AeolianGarden.Cover.SAND || p.cover()==AeolianGarden.Cover.RED,"unsupported cactus");
        }
        check(caps>0 && giants>10 && shorts>100 && trees>100,"missing canopy or cacti");
        check(shade>open && open>low*.08 && open<low*.50,"lost shade gradient");
        System.out.printf("seed %d: giant sites %d/%d, other cacti %d, canopy %d, open/shaded moss %d/%d of %d%n",
                seed,giants,caps,shorts,trees,open,shade,low);
    }

    // 跨区块的巨柱也要留出侧枝。逐格检查同一片残台，不能只检查区块内的间距。
    private static void spacing() {
        var world=Planet.create(0,Geography.DEFAULT,TerrainOptions.DEFAULT);
        var d=world.zones().aeolian().getFirst();
        int size=192,count=0;
        var sites=new boolean[size*size];
        for(int j=0;j<size;j++)for(int i=0;i<size;i++) {
            int x=11536-size/2+i,z=-1744-size/2+j;
            var c=AeolianMesa.section(d,world,x,z);
            if(c==null || c.table()<=c.top())continue;
            int y=(int)Math.floor(c.floor()+c.table());
            if(AeolianGarden.sample(d,c,x,y,z,false,false).plant()!=AeolianGarden.Plant.SAGUARO)continue;
            for(int dz=-6;dz<=0;dz++)for(int dx=-6;dx<=6;dx++) {
                if(j+dz<0 || i+dx<0 || i+dx>=size || dx*dx+dz*dz>36)continue;
                check(!sites[(j+dz)*size+i+dx],"adjacent giants "+x+" "+z);
            }
            sites[j*size+i]=true;
            count++;
        }
        check(count>6,"missing giant sample");
    }

    public static void main(String[] args) {
        var saved=AtlasSettings.active;
        try {
            legacy();
            spacing();
            for(long seed:new long[]{0,1,2,6900566537316211981L}) {
                landforms(seed);
                vegetation(seed);
            }
        } finally {
            AtlasSettings.active=saved;
        }
    }
}
