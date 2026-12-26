package com.baronwu.fantasticworld;

import java.util.Properties;

/**
 * alpha.102 从 TerrainOptions 还原旧世界，并核对新世界的岩窗、谷底和外部透传。
 * 由 Gradle check 调用。这里只验证密度，方块、植被与含水层另用隔离服检验。
 */
public final class AeolianMesaCheck {
    private static void check(boolean ok,String why) {if(!ok)throw new AssertionError(why);}

    static TerrainOptions previous() {
        var p=new Properties();
        TerrainOptions.DEFAULT.write(p);
        check(TerrainOptions.read(p,true).equals(TerrainOptions.DEFAULT),"new world round trip");
        p.remove("aeolianMesas");
        check(TerrainOptions.read(p,false).useMesas(),"global default");
        return TerrainOptions.read(p,true);
    }

    private static void legacy() {
        var t=previous();
        check(!t.useMesas() && t.aeolianStructures(),"existing world");
        var p=new Properties();
        for(String key:new String[]{"aeolianErosion3d","aeolianStructures","aeolianMesas"}) {
            TerrainOptions.DEFAULT.write(p);
            p.setProperty(key,"false");
            check(!TerrainOptions.read(p,true).useMesas(),key);
        }
        var world=AtlasSettings.active=AtlasSettings.DEFAULT.layout(0,t);
        var d=world.planet().zones().aeolian().getFirst();
        // cf98617、种子 0 的基准。舍入至百万分之一，避开不同平台三角函数的末位误差。
        long hash=1;
        for(int j=-600;j<600;j+=23)for(int i=-600;i<600;i+=19) {
            int x=d.x()+i,z=d.z()+j;
            hash=31*hash+Math.round(d.lift(x,z)*1e6);
            for(int y=66;y<320;y+=7)hash=31*hash+Math.round(AeolianCarveField.sculpt(x,y,z,.4)*1e6);
        }
        check(hash==4330540915039628151L,"legacy terrain changed: "+hash);
    }

    private static void passage(AeolianMesa.Site a,AeolianDesert d,Planet planet) {
        // 从两侧露天处进出。用实心输入查洞内净高，用空气输入查岩帽、拱脚。
        int reach=(int)Math.ceil(a.depth())+4;
        int last=0;
        for(int t=-reach;t<=reach;t++) {
            int x=a.x()-(int)Math.round(t*a.sin()),z=a.z()+(int)Math.round(t*a.cos());
            var col=AeolianMesa.section(d,planet,x,z);
            int y=(int)Math.floor(col.floor());
            check(last==0 || Math.abs(last-y)<=1,"arch step "+x+" "+z);
            last=y;
            check(AeolianCarveField.sculpt(x,y,z,-.45)>0,"missing floor");
            for(int k=1;k<=3;k++)
                check(AeolianCarveField.sculpt(x,y+k,z,.45)<0,"blocked arch "+x+" "+z);
            if(Math.abs(t)==reach)
                check(col.table()==0 && col.top()<1,"closed end "+x+" "+z);
        }
        var c=AeolianMesa.section(d,planet,a.x(),a.z());
        for(int k=1;k<=5;k++)check(AeolianCarveField.sculpt(a.x(),(int)(c.floor()+c.table())-k,a.z(),-.45)>0,
                "thin roof");
        for(int dir:new int[]{-1,1}) {
            int x=a.x()+(int)Math.round(dir*.60*a.radius()*a.cos());
            int z=a.z()+(int)Math.round(dir*.60*a.radius()*a.sin());
            var foot=AeolianMesa.section(d,planet,x,z);
            for(int k=0;k<foot.table()-1;k++)
                check(AeolianCarveField.sculpt(x,(int)foot.floor()+k,z,-.45)>0,"broken leg");
        }
    }

    // 固定复现首轮出现悬浮块的北崖、南崖及跨格岩窗。截断边界算有外部支撑，
    // 从底面和侧面六邻接洪泛，只允许与这些支撑连通的岩体。
    private static void support(int cx,int cz) {
        int side=64,plane=side*side,levels=300; // Y80–379，包括这三处的完整地表
        boolean[] rock=new boolean[plane*levels];
        int[] queue=new int[rock.length];
        int size=0;
        for(int z=0;z<side;z++)for(int x=0;x<side;x++) {
            boolean border=x==0 || z==0 || x==side-1 || z==side-1;
            for(int k=0;k<levels;k++) {
                if(AeolianCarveField.sculpt(cx+x-side/2,80+k,cz+z-side/2,-.45)<=0)continue;
                int pos=k*plane+z*side+x;
                if(border || k==0)queue[size++]=pos;
                else rock[pos]=true;
            }
        }
        int[] offsets={1,-1,side,-side,plane,-plane};
        for(int head=0;head<size;head++)for(int delta:offsets) {
            int next=queue[head]+delta;
            if(next<0 || next>=rock.length || !rock[next])continue;
            rock[next]=false;
            queue[size++]=next;
        }
        for(int i=0;i<rock.length;i++)if(rock[i])
            throw new AssertionError("floating rock at "+(cx+i%side-side/2)+" "+(80+i/plane)+" "+(cz+i/side%side-side/2));
    }

    private static void sample(long seed) {
        var settings=AtlasSettings.active=AtlasSettings.DEFAULT.layout(seed,TerrainOptions.DEFAULT);
        if(seed==0) {
            support(11545,-1833);
            support(11550,-1545);
            support(11540,-1764);
        }
        var planet=settings.planet();
        var zones=planet.zones();
        var d=zones.aeolian().getFirst();
        int r=(int)d.radius(),cell=AeolianMesa.CELL,arches=0,necks=0;
        for(int i=Math.floorDiv(d.x()-r,cell);i<=Math.floorDiv(d.x()+r,cell);i++)
            for(int j=Math.floorDiv(d.z()-r,cell);j<=Math.floorDiv(d.z()+r,cell);j++) {
                var a=AeolianMesa.site(d,i,j);
                if(a==null)continue;
                var c=AeolianMesa.section(d,planet,a.x(),a.z());
                if(c==null || c.blend()!=1)continue;
                if(a.arch()) {
                    passage(a,d,planet);
                    arches++;
                } else {
                    // 从台心向长轴外走，检查连续支撑与帽檐下的真空气。
                    int solid=0,overhang=0;
                    for(int k=0;k<=a.radius();k++) {
                        int x=a.x()+(int)Math.round(k*a.cos()),z=a.z()+(int)Math.round(k*a.sin());
                        var q=AeolianMesa.section(d,planet,x,z);
                        if(q==null || q.table()==0 || q.blend()!=1)continue;
                        if(q.density((int)(q.floor()+q.table()*.42),.45)>0)solid++;
                        else if(q.density((int)(q.floor()+q.table())-2,-.45)>0)overhang++;
                    }
                    if(solid>=5 && overhang>=2)necks++;
                }
            }
        check(arches>0 && necks>5,"missing landmarks");
        int last=0,road=0;
        for(int u=-r/2;u<=r/2;u++) {
            double v=d.corridorPath(u);
            int x=d.x()+(int)Math.round(u*d.cos()-v*d.sin());
            int z=d.z()+(int)Math.round(u*d.sin()+v*d.cos());
            var c=AeolianMesa.section(d,planet,x,z);
            check(c!=null && c.table()==0 && c.top()==0,"road encroachment");
            int y=(int)c.floor();
            check(last==0 || Math.abs(y-last)<=1,"road step");
            check(AeolianCarveField.sculpt(x,65,z,-.1)==-.1,"underground");
            last=y;
            road++;
        }
        int outside=d.x()+2*r;
        if(zones.dominant(outside,d.z())==null)
            check(AeolianCarveField.sculpt(outside,110,d.z(),.23)==.23,"outside");
        System.out.printf("seed %d: %d arch crossings, %d thick necks, %d road samples%n",seed,arches,necks,road);
    }

    public static void main(String[] args) {
        var saved=AtlasSettings.active;
        try {
            legacy();
            for(long seed:new long[]{0,1,2,6900566537316211981L})sample(seed);
        } finally {AtlasSettings.active=saved;}
    }
}
