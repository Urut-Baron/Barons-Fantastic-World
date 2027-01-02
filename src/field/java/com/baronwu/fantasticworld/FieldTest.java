package com.baronwu.fantasticworld;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.*;
import net.neoforged.neoforge.gametest.*;
import java.util.*;
import java.util.stream.*;
import java.io.*;
import static com.baronwu.fantasticworld.HangingValleys.Site;

@GameTestHolder("barons_fantastic_world")
@PrefixGameTestTemplate(false)
/** 仅供隔离 GameTest。487361 第四组，读取生成完成的区块，默认同时检查步行路线与水体。
 * 快速检查只测固定地形性能和实体冰桥，不将测试类或模板打入发行包。 */
public class FieldTest {
    ServerLevel w;
    Site s;
    double k;
    int errors;
    Set<Long> chunks=new HashSet<>();
    record Cell(int x,int z) {
        Cell add(int i,int j){return new Cell(x+i,z+j);}
        BlockPos pos(int y){return new BlockPos(x,y,z);}
    }
    Cell point(double a,double b){return new Cell(s.x(a*k,b*k),s.z(a*k,b*k));}
    BlockState at(Cell c,int y){return w.getBlockState(c.pos(y));}
    void load(Cell c) {
        long key=net.minecraft.world.level.ChunkPos.asLong(c.x>>4,c.z>>4);
        if(chunks.add(key))w.getChunk(c.x>>4,c.z>>4);
    }
    void verify(boolean b,String note) {
        if(!b){if(errors<12)System.out.println("FIELD FAIL "+note);errors++;}
    }
    @GameTest(template="empty",timeoutTicks=500)
    public static void alpine(GameTestHelper helper) throws Exception {
        new FieldTest().run(helper.getLevel());
        helper.succeed();
    }
    void run(ServerLevel world)throws Exception {
        w=world;
        var planet=AtlasSettings.active.planet();
        System.out.println("FIELD START "+w.getSeed()+" "+w.getChunkSource().getGenerator()+" "+planet.options().valley());
        if(w.getSeed()!=487361L||!planet.options().valley().drifts()||!(w.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator))throw new AssertionError();
        s=planet.valleys().get(3); k=s.divide().scale();
        var g=w.getChunkSource().getGenerator();
        var state=w.getChunkSource().randomState();
        long start=System.nanoTime();
        var stats=IntStream.range(0,4096).parallel().map(i->g.getBaseHeight(s.x()+12*((i&63)-32),s.z()+12*((i>>6)-32),Heightmap.Types.OCEAN_FLOOR_WG,w,state)).summaryStatistics();
        double seconds=(System.nanoTime()-start)*1e-9;
        System.out.println("FIELD time="+seconds+" "+stats);
        verify(seconds<60,"slow");
        bridge();rock();
        long t0=System.nanoTime();
        int[] map=IntStream.range(0,4096).parallel().map(i->g.getBaseHeight(-1024+12*((i&63)-32),1387+12*((i>>6)-32),Heightmap.Types.OCEAN_FLOOR_WG,w,state)).toArray();
        double baseline=(System.nanoTime()-t0)*1e-9;
        System.out.println("FIELD reference "+baseline+" "+Arrays.stream(map).summaryStatistics());
        verify(baseline<60,"slow reference");
        try(var out=new PrintWriter("baseline.tsv")){
            for(int i=0;i<64;i++) {
                StringBuilder line=new StringBuilder();
                for(int x=0;x<64;x++)line.append(map[i*64+x]).append(' ');
                System.out.println("GRID "+line);
                out.println(line);
            }
            var section=IntStream.range(-1536,-1024).parallel().map(x->g.getBaseHeight(x,1387,Heightmap.Types.OCEAN_FLOOR_WG,w,state)).toArray();
            System.out.println("SECTION "+Arrays.toString(section));
            out.println(Arrays.toString(section));
        }
        if(!Boolean.getBoolean("bridgeOnly")){forest();crown();if(!Boolean.getBoolean("patchOnly")){route(false);route(true);lakes();}}
        System.out.println("FIELD done errors="+errors);
        if(errors>0)throw new AssertionError("errors "+errors);
    }
    void rock() {
        chunks.clear();
        var stone=s.relief().massif().landmarks(s).arch();
        verify(stone!=null,"side arch disappeared");
        if(stone==null)return;
        var seen=new LinkedHashSet<Cell>();
        int anchor=0, gaps=0, n=0, center=0, space=0;
        for(int i=-320;i<=320;i++) {
            double t=i/320., b=stone.b()+t*stone.span();
            var c=point(stone.a()+13*(1-t*t),b);
            if(!seen.add(c))continue;
            load(c);
            var col=stone.column(s,s.along(c.x,c.z)/k,s.across(c.x,c.z)/k);
            if(col==null){gaps++;continue;}
            int filled=0;
            for(int y=col.bottom();y<=col.top();y++)if(at(c,y).isSolid())filled++;
            if(filled!=col.top()-col.bottom()+1)gaps++;
            int air=0;
            for(int h=col.bottom()-1;h>col.bottom()-130 && at(c,h).isAir();h--)air++;
            if(air==0 && Math.abs(t)>.75)anchor|=t>0?2:1;
            if(Math.abs(t)<.012){center=filled;space=air;}
            n++;
        }
        System.out.println("FIELD stone "+point(stone.a()+13,stone.b())+" "+stone+" checked="+n+" holes="+gaps+" anchor="+anchor+" solid="+center+" air="+space);
        verify(gaps==0&&anchor==3&&center>16&&space>9,"stone");
    }
    void bridge()throws Exception {
        chunks.clear();
        var m=s.relief().massif();
        var ice=m.landmarks(s).ice();
        int covered=0,anchor=0,clear=0,columns=0,chain=0;
        var origin=point(ice.bend(0),ice.b());
        var seen=new LinkedHashSet<Cell>();
        try(var out=new PrintWriter("bridge.tsv")) {
            for(int j=-140;j<=140;j++) {
                double t=j/120.;
                var c=point(ice.bend(t),ice.b()+ice.span()*t);
                if(!seen.add(c))continue;
                load(c);
                double a=s.along(c.x,c.z)/k,b=s.across(c.x,c.z)/k;
                var col=ice.column(s,a,b);
                int y=ice.deck()-65,n=0,hard=0,air=0;
                StringBuilder str=new StringBuilder();
                for(int h=y;h<ice.deck()+36;h++) {
                    var q=at(c,h); char ch=q.isAir()?'.':q.is(Blocks.BLUE_ICE)?'B':q.is(Blocks.PACKED_ICE)?'I':q.is(Blocks.SNOW_BLOCK)||q.is(Blocks.SNOW)?'S':q.is(Blocks.WATER)?'W':'R';
                    str.append(ch);
                    if(col!=null && h>=col.bottom() && h<=col.top()) {
                        if(ch!='.')n++;
                        if(ch=='B'||ch=='I')hard++;
                    }
                }
                out.println(c.x+"\t"+c.z+"\t"+y+"\t"+str);
                if(col==null)continue;
                columns++;
                for(int h=col.bottom()-1;h>y && at(c,h).isAir();h--)air++;
                verify(n==col.top()-col.bottom()+1,"broken bridge "+c+" filled="+n+" "+col);
                if(n>0)chain++;
                if(air==0 && Math.abs(t)>.7)anchor|=t>0?2:1;
                if(Math.abs(t)<.1) {
                    verify(air>=5 && hard>=5,"bridge gap or core "+c+" "+air+" "+hard);
                    clear++;covered+=hard;
                }
                if(c.equals(origin))System.out.println("FIELD bridge center "+c+" "+col+" air="+air+" ice="+hard+" "+str);
            }
        }
        System.out.println("FIELD bridge "+ice+" chunks="+chunks.size()+" filled="+chain+"/"+columns+" anchors="+anchor+" central="+clear+" ice="+covered);
        verify(anchor==3 && clear>3,"anchors or span");
    }
    void forest()throws Exception {
        chunks.clear();
        int total=0,snow=0,wood=0,thick=0;int[] dust=new int[9];
        int[] counts=new int[3],trees=new int[3];
        try(var out=new PrintWriter("snow.tsv")) {
            for(int z=5712;z<5840;z++)for(int x=61712;x<61840;x++) {
                var c=new Cell(x,z);load(c);
                int h=w.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
                boolean log=at(c,h).is(BlockTags.LOGS);
                int trunk=0;
                if(log){wood++;while(at(c,h).is(BlockTags.LOGS)&&trunk<40){h--;trunk++;}}
                int n=at(c,h).is(Blocks.SNOW)?at(c,h).getValue(SnowLayerBlock.LAYERS):0;dust[n]++;if(n>0)h--;
                int depth=0;
                while(depth<54&&at(c,h-depth).is(Blocks.SNOW_BLOCK))depth++;
                if(depth>0)snow++;if(depth>=8)thick++;
                double fold=SnowShoulder.fold(s,s.along(x,z)/k,s.across(x,z)/k);
                int band=fold>.3?2:fold<-.3?0:1;
                counts[band]++;if(log)trees[band]++;
                out.println(x+"\t"+z+"\t"+h+"\t"+depth+"\t"+trunk);
                total++;
            }
        }
        System.out.println("FIELD forest chunks="+chunks.size()+" total="+total+" snow="+snow+" thick="+thick+" logs="+wood+" byBand="+Arrays.toString(trees)+"/"+Arrays.toString(counts));
        System.out.println("FIELD floating "+Arrays.toString(dust));
        verify(snow>500&&wood>20 && thick>900 && trees[2]>trees[0] && trees[0]>0,"forest");
    }
    void crown()throws Exception {
        int deep=0,white=0,ice=0,max=0,depth=0;
        var q=s.relief().massif().peak(0);
        var m=point(q.a(),q.b());
        try(var out=new PrintWriter("cap.tsv")){
            for(int z=m.z-48;z<m.z+48;z++)for(int x=m.x-48;x<m.x+48;x++) {
                var c=new Cell(x,z);load(c);
                int h=w.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
                if(at(c,h).is(Blocks.SNOW))h--;
                int d=0;
                while(d<64 && at(c,h-d).is(Blocks.SNOW_BLOCK))d++;
                if(d>0)white++;if(d>=8)deep++;
                if(at(c,h-d).is(Blocks.BLUE_ICE)||at(c,h-d).is(Blocks.PACKED_ICE))ice++;
                max=Math.max(max,d); depth+=d;
                out.println(x+" "+z+" "+h+" "+d);
            }
        }
        verify(deep>500 && white<9000,"crown");
        System.out.println("FIELD summit "+m+" white="+white+" deep="+deep+" ice="+ice+" depth="+depth+" max="+max);
    }
    int foot(Cell c) {
        load(c);
        int y=w.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,c.x,c.z)-1;
        if(at(c,y).is(Blocks.SNOW))y--;
        var floor=at(c,y);
        if(!floor.isSolid()||floor.is(BlockTags.LOGS)||!floor.getFluidState().isEmpty()||!floor.isCollisionShapeFullBlock(w,c.pos(y)))return -10000;
        int h=(y+1)*8;
        for(int j=1;j<=3;j++) {
            var q=at(c,y+j);
            if(j==1 && q.is(Blocks.SNOW)){h+=q.getValue(SnowLayerBlock.LAYERS)-1;continue;}
            if(!q.getCollisionShape(w,c.pos(y+j)).isEmpty()||!q.getFluidState().isEmpty())return -10000;
        }
        return h;
    }
    void route(boolean outer)throws Exception {
        chunks.clear();
        var r=s.divide();var t=s.relief().massif().traverse;
        var region=new LinkedHashMap<Cell,Integer>(); Cell first=null,last=null;
        for(int a=outer?902:960;a>=(outer?-907:-975);a--) {
            last=point(a,outer?AlpineShoulder.ridge(s,r,a):t.ridge(s,r,a));
            if(first==null)first=last;
            for(int i=-10;i<=10;i++)for(int j=-10;j<=10;j++)region.putIfAbsent(last.add(i,j),0);
        }
        region.replaceAll((c,v)->foot(c));
        var q=new ArrayDeque<Cell>();var link=new HashMap<Cell,Cell>();
        q.add(first);link.put(first,null);
        while(!q.isEmpty()) {
            var c=q.remove();
            if(c.equals(last))break;
            for(int j=0;j<4;j++){
                var next=c.add(j==0?1:j==1?-1:0,j==2?1:j==3?-1:0);
                if(link.containsKey(next)||Math.abs(region.get(c)-region.getOrDefault(next,-20000))>8)continue;
                link.put(next,c);q.add(next);
            }
        }
        System.out.println("FIELD route outer="+outer+" cells="+region.size()+" chunks="+chunks.size()+" reached="+link.size()+" "+first+" h="+region.get(first)/8.+" "+last+" h="+region.get(last)/8.);
        verify(link.containsKey(last),"route "+outer);
        if(!link.containsKey(last))return;
        int steps=-1,grass=0,snow=0;
        try(var out=new PrintWriter("route-"+outer+".tsv")) {
            for(Cell c=last;c!=null;c=link.get(c)) {
                int y=region.get(c);
                if(at(c,y/8-1).is(Blocks.GRASS_BLOCK))grass++;
                if(at(c,y/8-1).is(Blocks.SNOW_BLOCK))snow++;
                steps++;out.println(c.x+"\t"+y/8.+"\t"+c.z);
            }
        }
        System.out.println("FIELD steps="+steps+" grass="+grass+" snow="+snow);
    }
    void lakes() {
        var m=s.relief().massif();
        for(var lake:List.of(m.tarn,m.lowLake)){
            chunks.clear();int count=0,banks=0,bad=0,colors=0;
            for(int d=0;d<12;d++)for(int j=0;j<=146;j++) {
                double a=lake.a()+lake.length()*Math.cos(d*Math.PI/6)*j/100.;
                double b=lake.axis(a)+lake.width()*Math.sin(d*Math.PI/6)*j/100.;
                var c=point(a,b);load(c);
                a=s.along(c.x,c.z)/k;b=s.across(c.x,c.z)/k;
                var water=Meltwater.at(s.divide(),s,a,b);
                if(water==null||water.lake()!=lake)continue;
                if(water.bank()<.9) {
                    int y=water.level();
                    if(PlateauBiome.LAKES.stream().noneMatch(key->w.getBiome(c.pos(y)).is(key)))colors++;
                    for(int h=(int)Math.floor(water.bed(s,a,y))+1;h<=y;h++){
                        var block=at(c,h);count++;
                        if(block.isAir()||block.is(Blocks.WATER)&&!block.getFluidState().isSource())bad++;
                    }
                } else if(water.bank()>1.11&&water.bank()<1.2) {
                    banks++;
                    if(!at(c,water.level()).isSolid())bad++;
                }
            }
            System.out.println("FIELD lake="+lake.high()+" "+point(lake.a(),lake.b())+" level="+lake.level()+" chunks="+chunks.size()+" samples="+count+" banks="+banks+" bad="+bad+" color="+colors);
            verify(bad==0&&banks>0&&count>0,"lake");
        }
        int wet=0,fail=0,prev=-1;
        for(int a=HangingFalls.START;a<=HangingFalls.END;a++){
            double b=HangingFalls.axis(s,a);var c=point(a,b);load(c);
            var wtr=Meltwater.at(s.divide(),s,s.along(c.x,c.z)/k,s.across(c.x,c.z)/k);
            if(wtr==null){fail++;continue;}
            if(wtr.level()!=prev){prev=wtr.level();System.out.println("FIELD falls "+prev);}
            for(int h=wtr.level();h<=Math.max(wtr.level(),wtr.fall());h++){
                wet++;if(at(c,h).getFluidState().isEmpty())fail++;
            }
        }
        System.out.println("FIELD falls total="+wet+" missing="+fail);verify(fail==0,"falls");
    }
}
