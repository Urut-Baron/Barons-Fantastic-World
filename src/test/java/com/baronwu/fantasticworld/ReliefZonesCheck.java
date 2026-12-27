package com.baronwu.fantasticworld;

import java.util.Properties;
import java.util.SplittableRandom;

/**
 * alpha.53 直接检查游戏的分区与抬升实现。测试对陆地重新做连通性统计，
 * 检查跨经线、极地、小岛、大陆高原数量和最大输入下的低地抬升。
 */
public final class ReliefZonesCheck {
    // alpha.69 前的历史默认极距。固定坐标的历史回归钉住它。
    private static final Geography HISTORICAL=RavineCheck.historical(64000);
    // 固定历史谷线与旧面积回归测试，alpha.61 的新布局另测。
    private static Geography previous() {
        var props=new Properties();
        HISTORICAL.write(props);
        props.remove("broadPlateaus");
        return Geography.read(props,true,HISTORICAL);
    }
    static void require(boolean condition,long seed,String reason) {
        if(!condition)throw new AssertionError(seed+" "+reason);
    }

    // alpha.57 从台面盆地至平原的同一条主谷，不依赖地表材质或装饰。
    private static void valleyRoute() {
        var zones=Planet.create(0,previous(),TerrainOptions.LEGACY).zones();
        int[][] route={{9524,-1649},{15544,-5479},{15665,-7580},{15728,-7917},
                {15837,-8300},{16340,-9197},{16332,-10375},{16539,-11792}};
        double previous=Double.POSITIVE_INFINITY;
        for(int[] pos:route) {
            var section=zones.section(pos[0],pos[1]);
            require(section.floor()>.99 && section.rise()<previous,0,"interrupted valley");
            previous=section.rise();
        }
        int throat=width(zones,15728,-7917), exit=width(zones,16332,-10375);
        require(throat>=20 && exit>3*throat,0,"valley taper");
    }

    private static int width(ReliefZones zones,int x,int z) {
        int width=1;
        for(int sign:new int[]{-1,1}) for(int d=1;d<1000;d++) {
            if(zones.section(x+sign*d,z).floor()<.95)break;
            width++;
        }
        return width;
    }

    public static void main(String[] args) {
        valleyRoute();
        for(long seed:new long[]{0,667,1162177667426015554L}) {
            require(FaceNoise.relief(seed,-32,630,55,.1,0)==0,seed,"flat plateau");
            require(FaceNoise.relief(seed,-32,320,55,5,1)==0,seed,"valley floor");
            for(int i=-96;i<96;i++) {
                double a=FaceNoise.field(seed,i-.00001,420,-i,18,21);
                double b=FaceNoise.field(seed,i+.00001,420,-i,18,21);
                require(Math.abs(a-b)<.00001,seed,"field discontinuity");
                double y=1280+i;
                if(y<1300) require(y+FaceNoise.relief(seed,i,y,-i,6,0)<1300,seed,"peak cap");
            }
        }
        int oreCount=0,paired=0,changed=0;
        for(int z=-48;z<48;z++) for(int x=-48;x<48;x++) for(int y=480;y<528;y++) {
            var ore=Outcrop.sample(0,x,y,z);
            if (ore==null) continue;
            oreCount++;
            if (ore==Outcrop.sample(0,x,y-1,z)) paired++;
            if (ore!=Outcrop.sample(667,x,y,z)) changed++;
        }
        require(oreCount>500 && oreCount<4400 && paired>oreCount/3 && changed>oreCount*.9,
                0,"outcrop extent, continuity and seed");
        long first=args.length>0?Long.parseLong(args[0]):539753L;
        var rng=new SplittableRandom(first);
        int continents=0,rifts=0,total=0,plateaus=0,low=0,coasts=0;
        double min=1,max=0;
        int valleys=0,basins=0;
        final int w=ReliefZones.W,h=w/2,d=HISTORICAL.pole();
        for(int n=0;n<64;n++) {
            long seed=n==0?0:n==1?667:rng.nextLong();
            var planet=Planet.create(seed,previous(),TerrainOptions.LEGACY);
            var zones=planet.zones();
            var rift=planet.rift();
            if(rift.strength()>0){
                require(zones.fjord(rift.x(),rift.z())>0,seed,"rift outside cold coast");
                rifts++;
            }
            boolean[] land=new boolean[w*h],center=new boolean[w*h],high=new boolean[w*h];
            for(var c:zones.centers()) {
                int i=(c.x()+2*d)*w/(4*d),j=(c.z()+d)*h/(2*d);
                require(!center[j*w+i] && planet.earth().margin(c.x(),c.z())>=0,seed,"invalid center");
                require(zones.zone(c.x(),c.z()).plateau()>.95,seed,"low center");
                require(zones.temperature(c.x(),340,c.z(),.35)<.0,seed,"warm plateau");
                require(zones.temperature(c.x(),120,c.z(),.35)==.35,seed,"lowland cooling");
                require(zones.temperature(c.x(),700,c.z(),-.7)==-.7,seed,"cold saturation");
                require(zones.humidity(c.x(),120,c.z(),.56,1)==.56,seed,"lowland humidity");
                center[j*w+i]=true;
            }
            for(int i=0;i<w*h;i++) {
                int x=(2*(i%w)+1-w)*2*d/w,z=(2*(i/w)+1-h)*d/h;
                if(planet.earth().margin(x,z)<0)continue;
                land[i]=true;
                var zone=zones.zone(x,z);
                high[i]=zone.plateau()>=.5;
                if(high[i]) {
                    double basin=zones.basin(x,z),valley=zones.valley(x,z);
                    require(basin>=0 && basin<=1 && valley>=0 && valley<=1,seed,"cut bounds");
                    if(basin>.5)basins++;
                    if(valley>.35)valleys++;
                }
                if(zone.fjord()>0){
                    require(Math.abs(z)>.45*d && Math.abs(z)<.88*d,seed,"fjord latitude");
                    coasts++;
                }
                if(zone.plateau()==0 && zone.range()==0 && zone.fjord()==0 && Math.abs(z)<.74*d) {
                    require(planet.lift(x,z,900)<=48,seed,"unbounded plain");
                    low++;
                }
                if(i%13==0) {
                    double value=planet.lift(x,z,900);
                    require(value>=0 && value<=900,seed,"lift");
                    require(Math.abs(planet.lift(x+4*d,z,900)-value)<1e-6,seed,"seam");
                }
            }
            // 逐格检查每个连通域里的实际中心数和台面占比。
            int[] queue=new int[w*h];
            for(int start=0;start<land.length;start++)if(land[start]) {
                int size=1,anchors=0,tops=0;double rows=0;
                land[start]=false;queue[0]=start;
                for(int k=0;k<size;k++) {
                    int pos=queue[k];rows+=pos/w+.5;
                    if(center[pos])anchors++;
                    if(high[pos])tops++;
                    int col=pos%w;
                    for(int next:new int[]{pos-w,pos+w,pos+(col==0?w-1:-1),pos+(col==w-1?1-w:1)})
                        if(next>=0 && next<w*h && land[next]){queue[size++]=next;land[next]=false;}
                }
                boolean mainland=size>=ReliefZones.MIN_CELLS && Math.abs(rows/size-h*.5)<=.76*h*.5;
                require(anchors==(mainland?1:0),seed,"centers="+anchors+" cells="+size);
                if(mainland) {
                    continents++;
                    double area=(double)tops/size;
                    min=Math.min(min,area);max=Math.max(max,area);total+=size;plateaus+=tops;
                }
            }
        }
        System.out.printf(java.util.Locale.ROOT,"zones sequence %d, %d continents, %d rifts, %d land cells, table %.3f%%, min %.3f%% max %.3f%%, low %d, cold coast %d%n",
                first,continents,rifts,total,100.*plateaus/total,100*min,100*max,low,coasts);
        require(min>.09 && max<.22 && coasts>0 && low>0,first,"area");
        var legacy=new Properties();
        legacy.setProperty("earthLayout","true");legacy.setProperty("sculptedCoasts","true");
        var geo=Geography.read(legacy,true,HISTORICAL);
        require(Planet.create(first,geo,TerrainOptions.LEGACY).zones()==null,first,"alpha.52 migration");
        System.out.println("basin cells="+basins+" valley cells="+valleys);
        require(basins>0 && valleys>0,first,"missing cuts");
        legacy.setProperty("reliefZones","true");
        var old=Planet.create(0,Geography.read(legacy,true,HISTORICAL),TerrainOptions.LEGACY);
        require(old.zones()!=null && old.zones().basin(9500,-1500)==0 &&
                old.zones().valley(9500,-1500)==0,0,"alpha.53 migration");
        require(old.zones().temperature(9500,350,-1500,.35)==.35,0,"legacy climate");
        legacy.setProperty("shapedHighlands","true");
        require(!Geography.read(legacy,true,HISTORICAL).smoothMountains(),first,"alpha.54 migration");
        require(Geography.read(legacy,false,HISTORICAL).smoothMountains(),first,"new world mountain default");
        legacy.setProperty("smoothMountains","false");
        require(!Geography.read(legacy,false,HISTORICAL).smoothMountains(),first,"explicit mountain opt-out");
        legacy.setProperty("smoothMountains","true");
        require(!Geography.read(legacy,true,HISTORICAL).tallPeaks(),first,"alpha.55 migration");
        require(Geography.read(legacy,false,HISTORICAL).tallPeaks(),first,"new world peaks");
        double previous = -65;
        for (int y=-64; y<=1600; y++) {
            double altitude=PeakHeight.shape(y);
            require(altitude>previous && altitude<1500,first,"peak range or flat cap");
            if(y<=520) require(altitude==y,first,"lowland height");
            previous=altitude;
        }
        require(PeakHeight.shape(950)>1400,first,"summit height");
        legacy.setProperty("tallPeaks","true");
        require(!Geography.read(legacy,true,HISTORICAL).openValleys(),first,"alpha.56 migration");
        require(Geography.read(legacy,false,HISTORICAL).openValleys(),first,"new world valleys");
        legacy.setProperty("openValleys","true");
        var prior=Geography.read(legacy,true,HISTORICAL);
        require(!prior.canyonValleys() && prior.openValleys(),first,"alpha.57 migration");
        var oldValley=Planet.create(0,prior,TerrainOptions.LEGACY).zones().section(10079,-2094);
        var gorge=Planet.create(0,previous(),TerrainOptions.LEGACY).zones().section(10079,-2094);
        require(oldValley.rise()-gorge.rise()>45,0,"head incision");
        require(RiftProfile.wall(0)==0 && RiftProfile.wall(1)==1,0,"rim continuity");
        for(int i=1;i<=100;i++)require(RiftProfile.wall(i*.01)>=RiftProfile.wall((i-1)*.01),0,"wall");
        legacy.setProperty("canyonValleys","true");
        require(!Geography.read(legacy,true,HISTORICAL).alpineRelief(),first,"alpha.58 migration");
        legacy.setProperty("alpineRelief","true");
        require(!Geography.read(legacy,true,HISTORICAL).detailedSlopes(),first,"alpha.59 migration");
        require(Geography.read(legacy,false,HISTORICAL).detailedSlopes(),first,"new slopes");
        for(double table:new double[]{0,.25,.5,.75,1}) {
            double last=-65;
            for(int y=-64;y<=1600;y++) {
                double next=PeakHeight.balanced(y,table);
                require(next>last && next<1300,first,"alpine height");
                if(y<=94) require(next==y,first,"plain");
                last=next;
            }
        }
        require(PeakHeight.balanced(400,1)==628,first,"plateau height");
        var saved=new Properties();
        Geography.DEFAULT.write(saved);
        require(Geography.read(saved,true,Geography.LEGACY).equals(Geography.DEFAULT),first,"world persistence");
        require(Geography.read(legacy,false,HISTORICAL).reliefZones(),first,"old global config");
        var t=TerrainOptions.DEFAULT;
        // alpha.81 选址随存档布局变化。分别只调整高原大小，不能同时切换到旧存档构造器。
        for(var layout:new TerrainOptions[]{t,TerrainOptions.LEGACY}) {
            var large=new TerrainOptions(new TerrainOptions.Band(1,2),layout.grassland(),layout.mountain(),
                    layout.ocean(),layout.rift(),layout.aeolian(),layout.aeolianBiome(),layout.aeolianClimate(),
                    // alpha.96 原样带回 3D 侵蚀开关，保持对照布局一致。
                    layout.aeolianErosion3d(),
                    // alpha.97 原样带回结构性地貌开关。
                    layout.aeolianStructures(),layout.aeolianMesas(),layout.aeolianGardens(),layout.aeolianGalleries(), // alpha.105 只改变高原大小。
                    layout.transition(),layout.valley(),layout.land(),layout.scaled());
            var normal=Planet.create(first,Geography.DEFAULT,layout).zones().centers();
            var wider=Planet.create(first,Geography.DEFAULT,large).zones().centers();
            require(!normal.isEmpty() && normal.size()==wider.size(),first,"resizing changes count");
            for(int i=0;i<normal.size();i++) {
                var a=normal.get(i);var b=wider.get(i);
                require(a.x()==b.x() && a.z()==b.z() && a.target()<b.target(),first,"plateau size");
            }
        }
        var none=new TerrainOptions.Band(0,1);
        var flat=new TerrainOptions(none,t.grassland(),none,t.ocean(),t.rift(),t.transition());
        var off=Planet.create(first,Geography.DEFAULT,flat);
        require(off.zones().centers().isEmpty(),first,"plateau off");
        require(off.lift(0,0,0)<30,first,"mountains off");
        require(off.zones().section(15728,-7917).weight()==0,first,"valley without plateau");
    }
}
