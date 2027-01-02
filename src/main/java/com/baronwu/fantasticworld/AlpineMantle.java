package com.baronwu.fantasticworld;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/** 一次处理一列。积雪、冰槽与岩性取不同尺度，陡壁深度按相邻裸露面延伸。 */
record AlpineMantle(WorldGenLevel world, Planet planet, DensityFunction climate, NormalNoise drift,
                     NormalNoise folds, NormalNoise mass, NormalNoise veins, AlpineFlora flora) {
    private static final AlpineSoil MEADOW=new AlpineSoil(4,.5,new SnowDrift(0,0,0,false));

    boolean paint(BlockPos.MutableBlockPos pos, int x,int y,int z, int[] heights,int k,int side,
                  double slope,double hollow,double crown,boolean dust,boolean detailed,boolean planted) {
        int foot=Math.min(Math.min(heights[k-1],heights[k+1]),Math.min(heights[k-side],heights[k+side]));
        var zones=planet.zones();
        int face=Math.clamp(y-foot,0,zones!=null && zones.linked()?Math.max(64,y-90):64);
        boolean flank=zones!=null && zones.alpineFlanks() && crown==0 && y>=495
                && Math.abs((double)z)<.74*planet.pole() && zones.fjord(x,z)<.10
                && (y>=674 || zones.zone(x,z).range()>.008) && zones.section(x,z).weight()<.1;
        double plateau=zones==null ? 0 : zones.highland(x,y,z);
        flank &= plateau>.86;
        // alpha.75 旧路径仅保留已有土壤，裸石坡没有草皮。把低处的弧坡也接入沉积层。
        boolean deposits=zones!=null && zones.naturalFoothills() && crown==0 && y>=164 && y<795
                && zones.fjord(x,z)<.10 && Math.abs((double)z)<.74*planet.pole();
        if(deposits && !flank) {
            var site=HangingValleys.at(planet.valleys(),x,z);
            deposits=plateau>.12 || site!=null && FoothillFlora.coverage(site,site.along(x,z),site.across(x,z))>.04;
        }
        if (!flank && !AlpineSurface.natural(world.getBlockState(pos.set(x,y,z)))) return false;
        double steep=fade(slope,.22,1.45);
        // 取低地气温计算当地雪线。海拔已体现在雪线之上的高度差中。
        double warmth=climate.compute(new DensityFunction.SinglePointContext(x,110,z));
        double dx=22*drift.getValue(x+173,0,z-61);
        double dz=19*drift.getValue(x-157,0,z+281);
        double u=x+dx,v=z+dz;
        double wind=drift.getValue(u,0,v);
        double field=veins.getValue(.61*u,13,.61*v);
        double grain=folds.getValue(u,.08*y,v);
        double rockLine=405 + plateau*(249-146*steep) - 126*steep - 81*wind - 39*grain - 115*crown;
        double basin=Math.clamp(hollow/Math.sqrt(1+slope*slope),-1,1);
        double tongue=veins.getValue(.91*u+53,11,.91*v-97);
        double snowLine=638 + 195*warmth + 112*steep - 144*wind - 67*field - 28*grain
                - 106*tongue*steep
                - 62*basin - 145*crown;
        // 陡峭凸脊露出整片岩面，雪线不再逐格追随坡面的小台阶。
        double rib=.78*mass.getValue(u,0,v)+.74*field+.28*grain-.36*basin;
        double snow=y-snowLine-430*fade(slope,1.2,3.3)*fade(rib,.32,.74);
        // alpha.85 先按山组雪线处理峰体和近岸高肩。它们可能已离开原版的高原范围。
        if(zones!=null && zones.options().valley().snowBelts() && zones.snowy() && y>=210) {
            var site=HangingValleys.at(planet.valleys(),x,z);
            double excess=AlpineClimate.above(planet,site,x,y,z);
            if(site!=null && site.valleyScale().cirques() && excess< -AlpineClimate.FRINGE) {
                var r=site.divide();
                double a=site.along(x,z)/r.scale(),b=site.across(x,z)/r.scale();
                if(a> -745 && a<2510 && Math.abs(b)<1930) {
                    double distance=Math.abs(b-r.center(site,a,r.arm(site,a,b)));
                    var top=world.getBlockState(pos.set(x,y,z));
                    if(distance>81 && AlpineSurface.mountainMaterial(top) && !top.is(Blocks.BLUE_ICE)
                            && !top.is(Blocks.PACKED_ICE) && !top.is(Blocks.ICE)) {
                        var t=site.relief().massif().traverse;
                        double lateral=(b-t.ridge(site,r,a))*r.scale();
                        // alpha.111 两道分水脊共享草甸，岩肋仍按各自伸入的方向露出整块岩体。
                        double outer=site.valleyScale().expedition()?(b-AlpineShoulder.ridge(site,r,a))*r.scale():Double.MAX_VALUE;
                        if(AlpineTraverse.outcrop(site,a,lateral)>1.2 || AlpineShoulder.rocks(site,a,outer)>1.2)
                            return flank(pos,x,y,z,face,slope,dust,planted,ROCK,site);
                        double crest=1-fade(Math.min(Math.abs(lateral),Math.abs(outer)),51,193);
                        double limit=.89+.27*crest+.14*grain+.15*fade(-excess,22,125);
                        if(face<=2 && slope<limit && y>r.head()-198) {
                            var c=CliffProfile.at(site,x,z);
                            if(c!=null && !c.waterBasin() && c.blend()>.93 && Math.abs(y-c.floor())<8)
                                return flank(pos,x,y,z,face,slope,dust,planted,MEADOW,site);
                        }
                    }
                }
            }
            if(site!=null && site.crests() && y>site.divide().head()-173) {
                double a=site.along(x,z)/site.divide().scale();
                // alpha.109 谷脊缓坡留住草皮，其上走原来的融雪带。这里优先于通用高原
                // 裸岩线，防止气候已经转暖，后续表土处理又按绝对高度把它整片刷白。
                if(site.valleyScale().traverse() && a> -580 && a<1180 && excess< -AlpineClimate.FRINGE
                        && slope<.73 && face<=1 && !planted) {
                    double b=site.across(x,z)/site.divide().scale();
                    var t=site.relief().massif().traverse;
                    double offset=Math.abs(b-t.ridge(site,site.divide(),a));
                    if(offset<159+42*grain && offset+69<Math.abs(b-site.divide().center(site,a,0))
                            && slope<.51+.12*grain+.19*fade(-excess,35,140)) {
                        var top=world.getBlockState(pos.set(x,y,z));
                        if(AlpineSurface.mountainMaterial(top) && !top.is(Blocks.BLUE_ICE) && !top.is(Blocks.PACKED_ICE))
                            return thaw(pos,site,x,y,z,excess,dust,wind);
                    }
                }
                // alpha.101 步道靠近雪线时以间歇草皮与薄雪穿过碎石带。河道、冰舌与深雪不改。
                if(a> -524 && a<485 && excess> -197 && excess<51 && slope<.85 && face<=1
                        && !planted && site.divide().trailDistance(site,site.along(x,z),site.across(x,z))<4.8+1.7*grain) {
                    var profile=CliffProfile.at(site,x,z);
                    if(profile!=null && !profile.waterBasin() && profile.blend()>.95 && Math.abs(y-profile.floor())<9)
                        return thaw(pos,site,x,y,z,excess,dust,wind);
                }
                // 山脚岩裙避开河滩和谷底林地，低洼林窗保留土壤。雪线以下先露岩再入林。
                if(excess< -AlpineClimate.FRINGE && excess> -175 && a> -1880 && a<787) {
                    double b=site.across(x,z)/site.divide().scale();
                    double d=Math.abs(b-site.divide().center(site,a,site.divide().arm(site,a,b)));
                    double ledge=site.noise(a/124,b/82,10121)+.36*grain;
                    if(d>86 && Math.abs(b)<2010 && slope+.34*ledge>.21+.006*(-excess-22))
                        return flank(pos,x,y,z,face,slope,dust,planted,ROCK,site);
                }
            }
            if(excess>=-AlpineClimate.FRINGE) {
                double shade=(heights[k+6*side]-heights[k-6*side])/(12*Math.sqrt(1+slope*slope));
                shade*=Math.tanh(-z/3500.);
                var cold=AlpineClimate.surface(site,x,y,z,excess,slope,basin,shade,grain,wind,face);
                boolean changed=flank(pos,x,y,z,face,slope,dust,planted,cold,site.saddles()?site:null);
                // 浅坡上的浮雪补足整数高度之间的空隙。保留植物和双雪鞍行走空间。
                if(site.valleyScale().drifts() && excess>=0 && cold.snow().iceStart()>0 && face<=1
                        && slope<.76 && !AlpineTraverse.opening(site,site.along(x,z),site.across(x,z))
                        && world.getBlockState(pos.set(x,y,z)).is(Blocks.SNOW_BLOCK)) {
                    var above=world.getBlockState(pos.setY(y+1));
                    if(above.isAir() || above.is(Blocks.SNOW)) {
                        double fill=.054*cold.snow().iceStart()+.31*basin+.18*wind
                                +.38*site.noise(x/21.,z/22.,11424)-.47*slope;
                        int layers=1+(int)Math.round(6*fade(fill,-.23,1.34));
                        var dusting=Blocks.SNOW.defaultBlockState()
                                .setValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS,layers);
                        changed|=world.setBlock(pos,dusting,2);
                    }
                }
                // 雪线附近的缓坡保留草甸基底。白色侧面由 snowy 控制，白色顶面要有真实雪层。
                if(excess<0 && slope<.95 && face<=1 && world.getBlockState(pos.set(x,y,z)).is(Blocks.SNOW_BLOCK)) {
                    var above=world.getBlockState(pos.setY(y+1));
                    if(above.isAir() || above.is(Blocks.SNOW)) {
                        var grass=Blocks.GRASS_BLOCK.defaultBlockState()
                                .setValue(net.minecraft.world.level.block.SnowyDirtBlock.SNOWY,true);
                        changed|=world.setBlock(pos.setY(y),grass,2);
                        var dusting=Blocks.SNOW.defaultBlockState();
                        if(site.rim()) {
                            // alpha.96 过渡带保留草根，雪深随当地雪线、背风和小尺度雪垄变化。
                            // 避免把整圈坡面变成同厚的雪阶，最多六层，留出树根和草地交错的边缘。
                            double drift=excess+AlpineClimate.FRINGE+5*basin+4*shade+
                                    5*site.noise(x/17.,z/19.,9608);
                            int layers=1+(int)Math.round(5*fade(drift,0,AlpineClimate.FRINGE+3));
                            dusting=dusting.setValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS,layers);
                        }
                        changed|=world.setBlock(pos.setY(y+1),dusting,2);
                    }
                }
                return changed;
            }
        }
        // alpha.101 在谷壁按坡度切出连续露头，按实际山腰高度留住宽阔河滩和林台。
        if(zones!=null && zones.options().valley().crests() && y>=162 && (slope>.59 || face>=2)) {
            var local=HangingValleys.at(planet.valleys(),x,z);
            if(local!=null && local.crests()) {
                double a=local.along(x,z)/local.divide().scale(),b=local.across(x,z)/local.divide().scale();
                if(a> -350 && a<2840 && Math.abs(b)<1980) {
                    double d=Math.abs(b-local.divide().center(local,a,local.divide().arm(local,a,b)));
                    double relief=local.noise(a/142,b/165,10122);
                    if(d>105 && (slope>.79+.26*relief || face>=3))
                        return flank(pos,x,y,z,face,slope,dust,planted,ROCK,local);
                }
            }
        }
        // 谷肩在植被阶段前已备好土。这里不再用高原通用裸岩线覆盖树根或把草地换回石头。
        if(zones!=null && zones.options().valley().saddles() && y>=110 && slope<1.10 && face<=2) {
            var local=HangingValleys.at(planet.valleys(),x,z);
            if(local!=null && local.saddles() && world.getBlockState(pos.set(x,y,z)).is(net.minecraft.tags.BlockTags.DIRT)
                    && FoothillFlora.loam(local,local.along(x,z),local.across(x,z))>0)return false;
        }
        SnowDrift deposit=null;
        if (deposits || zones!=null && zones.plateauPeaks() && plateau>.65 && y>=440
                && Math.abs((double)z)<.74*planet.pole() && zones.fjord(x,z)<.10) {
            if (flank || deposits) {
                double shade=(heights[k+6*side]-heights[k-6*side])/(12*Math.sqrt(1+slope*slope));
                shade*=Math.tanh(-z/3500.);
                var soil=AlpineSoil.sample(y,slope,basin,shade,AlpineRidges.chute(planet.seed(),x,z),
                        zones.trail(x,z),warmth,wind,grain,rib,zones.snowy(),zones.snowcapDetail(),zones.alpineBands());
                if(y>(zones.options().valley().cascades()?756:842) && zones.options().valley().divides()) {
                    var site=HangingValleys.at(planet.valleys(),x,z);
                    if(site!=null && site.divided()) {
                        double exposure=site.divide().exposure(site,x,z);
                        // 只在陡而凸的岩肋削薄雪盖，仍由原岩层函数决定露出的石材。
                        double windward=exposure*fade(slope,.46,1.04)*fade(y,842,963);
                        // 维护提示：调整冰雪暴露比例时保留原岩层，优先改变表面覆盖条件，避免破坏雪下的侵蚀纹理。
                        if(site.cascading()) {
                            // 迎风斜棱失雪，冰留在背风汇雪沟内。山腹仍由原始岩层与覆雪确定。
                            var range=site.divide();
                            double a=site.along(x,z)/range.scale(),b=site.across(x,z)/range.scale();
                            double hollowIce=site.noise((b+.27*a)/55,a/216,8219);
                            double ice=.56*tongue+.25*basin+.21*shade-.26*exposure+.12*grain+.37*hollowIce;
                            double erosion=exposure*fade(slope,.41,1.03)*fade(y,756,921);
                            // alpha.84 顶端恢复连续雪冠，雪线以下仍沿原土层过渡。上部背风槽优先蓄雪，
                            // 迎风的陡肋局部露出 MountainBeds 原岩，避免整面山刷白或把峰尖剥光。
                            boolean summit=site.massifs() && a> -2060 && a<0 && Math.abs(b)<2160;
                            double cap=summit?fade((y-range.head())/Math.max(.01,range.rise()),588,712):0;
                            if(summit && (cap>.65 || y>923 && exposure<.29
                                    && slope<1.67+.44*basin && ice<.30)) {
                                int depth=Math.max(soil.snow().depth(),4+(int)Math.round(6*cap));
                                soil=new AlpineSoil(0,soil.temperature(),new SnowDrift(
                                        Math.max(soil.snow().reserve(),depth),depth,depth,false));
                            } else if(erosion*(1-cap)>.39+.24*basin+.15*grain)
                                soil=new AlpineSoil(0,soil.temperature(),new SnowDrift(0,0,0,false));
                            else if(ice>.29 && y>816 && soil.snow().depth()>0) {
                                int depth=Math.max(6,soil.snow().depth());
                                soil=new AlpineSoil(0,soil.temperature(),new SnowDrift(soil.snow().reserve(),
                                        depth,ice>.33?0:2,ice>.43));
                            }
                        } else if(windward>.57+.24*basin+.16*grain)
                            soil=new AlpineSoil(0,soil.temperature(),new SnowDrift(0,0,0,false));
                    }
                }
                if(zones.naturalFoothills())soil=soil.weathered(y,slope,basin,grain,face);
                // alpha.101 离开三谷山组后，沿原有台缘通道继续留土雪带，带外只在林窗留草皮。
                if(flank && zones.options().valley().crests() && y>=576 && y<950
                        && zones.zone(x,z).range()>.095 && HangingValleys.at(planet.valleys(),x,z)==null) {
                    double route=zones.trail(x,z);
                    if(route>.78 && !planted && slope<.80 && face<=1 && y>=637 && y<810)
                        return thaw(pos,null,x,y,z,y-746,dust,wind);
                    if(soil.snow().depth()==0 && route<.55 && slope+.26*grain>.40-.28*fade(y,617,761))
                        return flank(pos,x,y,z,face,slope,dust,planted,ROCK,null);
                }
                if(soil.snow().depth()>0 && ValleyWeather.warm(planet,x,y,z))
                    soil=new AlpineSoil(slope<1?3:0,Math.max(.2,soil.temperature()),new SnowDrift(0,0,0,false));
                if (flora!=null && soil.depth()>0 && soil.snow().depth()==0)
                    flora.candidate(x,y,z,soil.temperature(),slope,soil.depth(),heights,k,side);
                return flank(pos,x,y,z,face,slope,dust,planted,soil,null);
            }
            boolean meadow=y<770 && world.getBiome(pos.set(x,y,z)).is(PlateauBiome.KEY);
            if (meadow && slope<.48 && world.getBlockState(pos).is(Blocks.GRASS_BLOCK)) return false;
            if (zones.alpineChains() && detailed && plateau>.86 && y>=680) {
                // 北半球朝北的坡更阴凉，南半球相反；用十二格剖面消除单格台阶。
                double shade=(heights[k+6*side]-heights[k-6*side])/(12*Math.sqrt(1+slope*slope));
                shade*=Math.tanh(-z/3500.);
                deposit=SnowDrift.sample(y,slope,basin,shade,AlpineRidges.chute(planet.seed(),x,z),
                        warmth,wind,grain,rib);
                snow=deposit.reserve();
            } else if (meadow) {
                snow=-1;
            } else {
                // 贴近山顶时，凸脊上的风蚀逐渐消失。下缘顺背风沟延伸，岩脊伸进雪冠。
                double gully=fade(.74*tongue+.38*basin-.43*rib,-.04,.57);
                double spur=fade(rib,.05,.68)*fade(slope,.34,1.65);
                double line=923+44*warmth-58*wind-29*field-13*grain
                        -114*gully+126*spur*(1-fade(y,945,1080));
                double capSnow=y-Math.clamp(line,782,1070);
                snow+=fade(plateau,.65,.86)*(capSnow-snow);
            }
        }
        if ((snow>0 || deposit!=null) && ValleyWeather.warm(planet,x,y,z)) {
            deposit=null;
            snow=-1;
        }
        if (!detailed && snow<=0 && y<rockLine) return false;

        // 冰层在阴坡凹槽内成片出现，雪盖越厚，谷壁露出冰层所需的侵蚀越强。
        // 内陆高山保留积雪。新高原世界只在峡湾和极地开放冰舌。
        boolean glacier=zones==null || zones.edge()==null || zones.fjord(x,z)>.1
                || Math.abs((double)z)>=.74*planet.pole();
        double channel=glacier ? drift.getValue(u*.78+243,41,v*.83+17)
                +.48*veins.getValue(u*.67,76,v*.67)+.3*basin+.16*steep : Double.NEGATIVE_INFINITY;
        if (detailed)
            return exposed(pos,x,y,z,face,slope,basin,rockLine,snow,channel,dust,planted,deposit);
        double ice=fade(channel,.10,.56)*fade(snow,14,85);
        int frost=snow<=0 ? 0 : 3+(int)(12*fade(snow,0,310)+4*Math.max(0,basin));
        int cover=frost==0 ? 0 : frost+(int)Math.ceil(face*(.5+.5*fade(snow,0,120)));
        int cap=(int)Math.round(cover*(1-ice));
        int depth=Math.max(cover+2,Math.max(face+3,7+(int)(4*grain)));
        boolean changed=false;
        for(int d=0;d<depth;d++) {
            int h=y-d;
            var old=world.getBlockState(pos.set(x,h,z));
            if (!AlpineSurface.natural(old)) break;
            Block next;
            if (d<cap) next=Blocks.SNOW_BLOCK;
            else if (d<cover) next=channel>.92 && h<y-1 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE;
            else {
                // 岩层倾角随区域变化，远处保留大的岩性分区，近处露出次级夹层。
                double seam=h*.39+.23*u-.17*v+41*wind+12*field;
                double province=mass.getValue(u,.65*h,v);
                double strata=veins.getValue(u*.89,seam,v*.89);
                double layer=province+.56*strata+.22*folds.getValue(u,.19*h,v);
                next=layer>.62 ? Blocks.BLACKSTONE : layer>.21 ? Blocks.DEEPSLATE
                        : layer>-.13 ? Blocks.ANDESITE : layer>-.51 ? Blocks.STONE
                        : province<-.47 ? Blocks.GRANITE : Blocks.DIORITE;
            }
            // 矿簇只在露岩的表面和背后两格延续。白名单已排除已有矿物与地物。
            if (cover==0 && h>=350 && slope>.48 && d<=face+2) {
                next=withOre(next,Outcrop.sample(planet.seed(),x,h,z));
            }
            if(!old.is(next)) changed |= world.setBlock(pos,next.defaultBlockState(),2);
        }
        if (dust && (cap==0 || slope>1))
            changed |= world.setBlock(pos.set(x,y+1,z),Blocks.AIR.defaultBlockState(),2);
        return changed;
    }

    // 按真实露出的高度判断岩石和冰，土层在坡肩保留，接近直立时只剩零散土袋。
    private boolean exposed(BlockPos.MutableBlockPos pos,int x,int y,int z,int face,double slope,
                            double basin,double rockLine,double snow,double channel,boolean dust,boolean planted,SnowDrift deposit) {
        long seed=planet.seed();
        var beds=planet.zones()!=null && planet.zones().linked() && planet.zones().fjord(x,z)<.1
                ? MountainBeds.column(seed,x,z,planet.zones().naturalFoothills()) : null;
        boolean varied=beds!=null && variedRock(x,z);
        int soilDepth=snow>0 ? 0 : SlopeCover.soilDepth(seed,x,y,z,slope,rockLine);
        if (soilDepth<0) return false;
        if (planted) soilDepth=Math.max(1,soilDepth);
        int frost=snow<=0 ? 0 : 3+(int)(12*fade(snow,0,310)+4*Math.max(0,basin));
        if (deposit!=null) frost=deposit.depth();
        int depth=face+Math.max(6,frost+2);
        boolean changed=false, snowyTop=false;
        for (int d=0;d<depth;d++) {
            int h=y-d;
            var old=world.getBlockState(pos.set(x,h,z));
            if (!AlpineSurface.natural(old)) {
                if(beds!=null && d>0 && d<face && !old.isAir())continue;
                break;
            }
            if (d<soilDepth) continue;
            Block next;
            int inside=Math.max(0,d-face);
            if (deposit!=null && d<frost) {
                // 积雪从上往下计厚，悬崖下段保持岩壁，避免整面垂直涂白。
                next=d<deposit.iceStart() ? Blocks.SNOW_BLOCK :
                        deposit.blue() && d>=deposit.iceStart()+3 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE;
                if (d==0) snowyTop=next==Blocks.SNOW_BLOCK;
            } else if (deposit==null && inside<frost && (d<3 || d<snow)) {
                double ice=Double.isFinite(channel) ? channel+.59*FaceNoise.field(seed^0xf3a2L,x,h,z,18,27)
                        +.23*FaceNoise.field(seed^0x64e2L,x,h,z,7,11)+.026*inside : 0;
                if (ice>.38 && snow-d>14) next=ice>.94 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE;
                else next=Blocks.SNOW_BLOCK;
                if (d==0) snowyTop=next==Blocks.SNOW_BLOCK;
            } else {
                RockBody host=beds==null?RockBody.at(seed,x,h,z):beds.at(h);
                next=rock(host,x,h,z,varied && inside<=3,h>=350 && slope>.48 && inside<=2);
            }
            if (!old.is(next)) changed|=world.setBlock(pos,next.defaultBlockState(),2);
        }
        if (dust && soilDepth==0 && (!snowyTop || slope>1))
            changed|=world.setBlock(pos.set(x,y+1,z),Blocks.AIR.defaultBlockState(),2);
        return changed;
    }

    private static final AlpineSoil ROCK=new AlpineSoil(0,-1,new SnowDrift(0,0,0,false));

    private boolean thaw(BlockPos.MutableBlockPos pos,HangingValleys.Site site,int x,int y,int z,
                         double excess,boolean dust,double wind) {
        var old=world.getBlockState(pos.set(x,y,z));
        if(!AlpineSurface.mountainMaterial(old) || old.is(Blocks.PACKED_ICE) || old.is(Blocks.BLUE_ICE))return false;
        var above=world.getBlockState(pos.setY(y+1));
        if(!above.isAir() && !dust)return false;
        double patch=site==null?Planet.noise(x/14.,z/15.,planet.seed()^10123)
                :site.noise(x/14.,z/15.,10123)+.28*site.noise(x/4.,z/5.,10124);
        double frost=patch+.31*wind+excess/143.;
        boolean snowy=frost>-.47;
        var ground=patch<-.56?Blocks.ANDESITE.defaultBlockState():Blocks.GRASS_BLOCK.defaultBlockState()
                .setValue(net.minecraft.world.level.block.SnowyDirtBlock.SNOWY,snowy);
        boolean changed=world.setBlock(pos.setY(y),ground,2);
        if(snowy || dust) {
            var state=snowy?Blocks.SNOW.defaultBlockState().setValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS,
                    1+(int)(3*fade(frost,-.47,.73))):Blocks.AIR.defaultBlockState();
            changed|=world.setBlock(pos.setY(y+1),state,2);
        }
        return changed;
    }

    private boolean flank(BlockPos.MutableBlockPos pos,int x,int y,int z,int face,double slope,
                          boolean dust,boolean planted,AlpineSoil soil,HangingValleys.Site folded) {
        var beds=folded==null?MountainBeds.column(planet.seed(),x,z,planet.zones().naturalFoothills()):
                MountainBeds.folded(folded,folded.along(x,z)/folded.divide().scale(),folded.across(x,z)/folded.divide().scale());
        boolean bands=folded!=null?folded.crests():planet.options().valley().crests()
                && y>510 && planet.zones().zone(x,z).range()>.09;
        boolean valley=bands && folded!=null && folded.along(x,z)>0 && y<folded.divide().head()+92;
        boolean expedition=bands && folded!=null && folded.valleyScale().expedition();
        boolean varied=!bands && (folded!=null?folded.shoulders():variedRock(x,z));
        var snow=soil.snow();
        int cover=snow.depth();
        int dirt=soil.depth();
        // alpha.109 浅色原岩不能把高位暗带冲淡。只换表面两格天然岩石，保留原矿物和地层。
        boolean debris=false;
        if(folded!=null && folded.valleyScale().traverse() && cover==0 && dirt==0
                && y>folded.divide().head()+195*folded.divide().rise()) {
            double k=folded.divide().scale();
            debris=folded.relief().massif().traverse.debris(folded,folded.along(x,z)/k,folded.across(x,z)/k);
        }
        if (planted && (cover>0 || dirt==0)) {
            // 仅去掉生成在旧表面上的原版草本。保留模组地物、灌木和它们的承重方块。
            var plant=world.getBlockState(pos.set(x,y+1,z));
            if (plant.is(Blocks.SHORT_GRASS) || plant.is(Blocks.FERN) || plant.is(Blocks.TALL_GRASS)
                    || plant.is(net.minecraft.tags.BlockTags.SMALL_FLOWERS)
                    && net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(plant.getBlock()).getNamespace().equals("minecraft")) {
                if (plant.is(Blocks.TALL_GRASS) && world.getBlockState(pos.set(x,y+2,z)).is(Blocks.TALL_GRASS))
                    world.setBlock(pos,Blocks.AIR.defaultBlockState(),2);
                world.setBlock(pos.set(x,y+1,z),Blocks.AIR.defaultBlockState(),2);
            } else return false;
        }
        boolean changed=false;
        int depth=face+Math.max(36,cover+dirt+8);
        for (int d=0;d<depth;d++) {
            int h=y-d;
            var old=world.getBlockState(pos.set(x,h,z));
            if (!AlpineSurface.mountainMaterial(old)) {
                if(planet.zones().linked() && d>0 && d<face && !old.isAir())continue;
                break;
            }
            Block next;
            if (d<cover) {
                next=d<snow.iceStart() ? Blocks.SNOW_BLOCK :
                        snow.blue() && d>=snow.iceStart()+3 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE;
            } else if (d<cover+dirt) {
                next=d==0 ? Blocks.GRASS_BLOCK : Blocks.DIRT;
            } else {
                RockBody host=expedition?beds.alpine(h):bands?(planet.options().valley().cirques()?beds.formation(h):beds.strata(h,valley))
                        :folded==null?beds.at(h):beds.outcrop(h);
                if(debris && d<2)host=beds.seam()>.36?RockBody.TUFF:RockBody.DEEPSLATE;
                next=rock(host,x,h,z,varied && d<=face+3,slope>.48 && d<=face+2);
            }
            if (!old.is(next) || next==Blocks.GRASS_BLOCK && dust)
                changed|=world.setBlock(pos,next.defaultBlockState(),2);
        }
        if (dust && (cover==0 || snow.iceStart()==0 || slope>1))
            changed|=world.setBlock(pos.set(x,y+1,z),Blocks.AIR.defaultBlockState(),2);
        return changed;
    }

    // 雪线以下的露岩仍需落在山组内部，避免把平原、远处高原和峡湾一并换色。
    private boolean variedRock(int x,int z) {
        if(!planet.options().valley().shoulders())return false;
        var site=HangingValleys.at(planet.valleys(),x,z);
        if(site==null || !site.shoulders())return false;
        double k=site.divide().scale(),u=site.along(x,z);
        return u> -2110*k && u<3150*k && Math.abs(site.across(x,z))<2080*k;
    }

    // 先用原来母岩判矿，保留矿脉位置和普通／深板岩矿的变种。只改裸岩面及邻近三格。
    private Block rock(RockBody host,int x,int y,int z,boolean varied,boolean mineral) {
        Block base=block(host);
        if(mineral) {
            Block ore=vein(base,planet.seed(),x,y,z);
            if(ore!=base)return ore;
        }
        return varied?block(RockBody.exposed(planet.seed(),x,y,z,host)):base;
    }

    static Block block(RockBody rock) {
        return switch (rock) {
            case STONE -> Blocks.STONE;
            case ANDESITE -> Blocks.ANDESITE;
            case DEEPSLATE -> Blocks.DEEPSLATE;
            case GRANITE -> Blocks.GRANITE;
            case DIORITE -> Blocks.DIORITE;
            case BLACKSTONE -> Blocks.BLACKSTONE;
            case TUFF -> Blocks.TUFF;
            case CALCITE -> Blocks.CALCITE;
        };
    }

    private Block vein(Block rock,long seed,int x,int y,int z) {
        var ore=Outcrop.vein(seed,x,y,z);
        Block vanilla=withOre(rock,ore);
        if(ore==null || planet.zones()==null || !planet.zones().options().valley().cascades())return vanilla;
        var site=HangingValleys.at(planet.valleys(),x,z);
        return site!=null && site.cascading()
                ? AlpineFeatures.metal(seed,x,y,z,rock==Blocks.DEEPSLATE || rock==Blocks.BLACKSTONE,vanilla)
                : vanilla;
    }

    private static Block withOre(Block rock,Outcrop.Ore ore) {
        if (ore==null) return rock;
        boolean dark=rock==Blocks.DEEPSLATE || rock==Blocks.BLACKSTONE;
        return switch (ore) {
            case IRON -> dark ? Blocks.DEEPSLATE_IRON_ORE : Blocks.IRON_ORE;
            case COPPER -> dark ? Blocks.DEEPSLATE_COPPER_ORE : Blocks.COPPER_ORE;
            case COAL -> dark ? Blocks.DEEPSLATE_COAL_ORE : Blocks.COAL_ORE;
        };
    }
}
