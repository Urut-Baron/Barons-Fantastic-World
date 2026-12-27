package com.baronwu.fantasticworld;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.70 由 ReliefZones 一次选定台面、主脊、岩拱与平原，CliffProfile 按列求解。
 * alpha.71 复用选址与山脊，只有旧布局再调用 column 构造石拱。
 * u 沿出山方向，v 横切山谷。保留台面纵深和两侧余量，不让过渡倍率淘汰冰崖。
 */
final class StoneArch {
    private StoneArch() {}
    private record Choice(Site site,double score) {}

    static List<Site> plan(ReliefZones zones,EarthLayout earth,int pole,long seed,IcecrownRift rift,boolean curved) {
        var choices=new ArrayList<Choice>();
        var edge=zones.edge();
        int step=Math.clamp(pole/64,145,760);
        for(int i=0;i<ReliefZones.N;i++) {
            int x=(int)Math.round(((i%256+.5)/64-2)*pole),z=(int)Math.round(((i/256+.5)/64-1)*pole);
            if(Math.abs(x)>2*pole-2200 || Math.abs(z)>.68*pole)continue;
            double d=edge.inside(x,z);
            if(d< -450 || d>1750 || earth.margin(x,z)<.048)continue;
            double normal=Math.atan2(edge.inside(x,z-step)-edge.inside(x,z+step),
                    edge.inside(x-step,z)-edge.inside(x+step,z));
            long key=seed^((long)x<<32)^Integer.toUnsignedLong(z);
            for(int turn=-2;turn<=2;turn++) {
                double angle=normal+.38*turn;
                var site=new Site(key,x,z,Math.cos(angle),Math.sin(angle),1380,207+19*Planet.point(5,7,key),
                        Planet.point(3,7,key)>.36,!zones.mountainValleys(),!curved,curved,zones.apronTransition(),zones.mountainValleys(),
                        zones.options().valley(),zones.options().plateau().height(),null);
                // 台面必须有实际纵深。前方只要求地势向外降低，不再用坡长决定能否放置断崖。
                double back=edge.inside(site.x(-950,0),site.z(-950,0));
                double plain=edge.inside(site.x(1330,0),site.z(1330,0));
                if(back<0 || plain>Math.min(-150,d-550))continue;
                double score=.59*zones.aspect(x,z)+.38*fade(back,0,2200)+.34*fade(-plain,0,2300)
                        -.00023*Math.abs(d-410)-.06*Math.abs(turn)+.19*Planet.point(x,z,seed);
                choices.add(new Choice(site,score));
            }
        }
        choices.sort(Comparator.comparingDouble(Choice::score).reversed());
        if(zones.mountainValleys() && zones.options().valley().divides())
            return divides(choices,zones,earth,pole,rift);
        var selected=new ArrayList<Site>();
        next:for(var choice:choices) {
            var s=choice.site;
            for(var other:selected)if(Math.hypot(other.x()-s.x(),other.z()-s.z())<4400)continue next;
            // 检查岩脊两侧和落地端，不加载远处区块。避开峡湾、海岸和独立的冰冠地形。
            for(int u=-1200;u<=1500;u+=225)for(int v=-900;v<=1200;v+=210) {
                int x=s.x(u,v),z=s.z(u,v);
                if(earth.margin(x,z)<.019 || zones.fjord(x,z)>.055 || rift.weight(x,z)>0)continue next;
            }
            selected.add(s.bindTable(zones));
        }
        return List.copyOf(selected);
    }

    // alpha.81 先给整片弧形山系找连续陆地。小大陆缩小整片地貌，不裁断外侧谷道。
    // 维护提示：类名沿用早期石拱方案。这里为整组高原、分水岭和出山谷地选址，缩小时要保留三者的相对位置。
    private static List<Site> divides(List<Choice> choices,ReliefZones zones,EarthLayout earth,int pole,IcecrownRift rift) {
        var result=new ArrayList<Site>();
        // 只在建图时做稀疏陆地检查。先安置完整山系，再检查尚有空间的小型大陆。
        // alpha.100 先排能接住两翼的山组，再给狭小大陆补位。候选点只在建图时计算。
        boolean oneSide=zones.options().valley().front();
        for(int pass=oneSide?0:1;pass<=1;pass++)for(double k:new double[]{1,.84,.68,.54}) {
            next:for(var c:choices) {
                Site s=c.site();
                // alpha.100 区域山带与局部山组共用坡向。只改台缘权重会让背面重新长出孤峰。
                if(zones.aspect(s.x(),s.z())<(oneSide?.22:-.24))continue;
                if(Math.abs(s.x())+5310*k>=2*pole || Math.abs(s.z())+5310*k>=pole)continue;
                // 远离相邻地形的衔接边缘，确保按列取到的山组唯一。
                for(var other:result)
                    if(Math.hypot(other.x()-s.x(),other.z()-s.z())<5350*(k+other.divide().scale()))continue next;
                if(zones.edge().inside(s.x(-2170*k,0),s.z(-2170*k,0))< -120)continue;
                if(zones.edge().inside(s.x(3490*k,0),s.z(3490*k,0))> -470)continue;
                // alpha.83 在实际扇面上检查陆地，避免两翼伸进海里，又不要求扇形外的空角是陆地。
                // 维护提示：候选点还没绑定地形表，必须用候选尺度直接投影两翼再检查海岸，否则展开后谷口可能落海。
                var fan=ValleyFan.plan(s,k);
                if(oneSide) {
                    // 在实际扇面上检查中鞍和两翼，允许山尾逐渐降低，不让核心翻越台面中心。
                    for(int v=-2400;v<=2400;v+=600) {
                        double u=AlpineDivide.arc(v);
                        int x=s.x()+fan.project(u*k,v*k,s.dx(),-s.dz());
                        int z=s.z()+fan.project(u*k,v*k,s.dz(),s.dx());
                        if(zones.aspect(x,z)<(v==0?.19:.045))continue next;
                        // 扇翼可在局部台缘内外摆动。也检查展开后的山肩，防止小陆块的山尾折回背面。
                        for(int a=-2200;a<=0;a+=550) {
                            x=s.x()+fan.project(a*k,v*k,s.dx(),-s.dz());
                            z=s.z()+fan.project(a*k,v*k,s.dz(),s.dx());
                            if(zones.aspect(x,z)<-.04)continue next;
                        }
                    }
                }
                if(pass==0 && !AlpineRim.fits(s,fan,zones))continue;
                for(int u=-2900;u<=3950;u+=360)for(int v=-2630;v<=2630;v+=375) {
                    int x=fan==null?s.x(u*k,v*k):s.x()+fan.project(u*k,v*k,s.dx(),-s.dz());
                    int z=fan==null?s.z(u*k,v*k):s.z()+fan.project(u*k,v*k,s.dz(),s.dx());
                    if(earth.margin(x,z)<.009 || zones.fjord(x,z)>.12 || rift.weight(x,z)>0)continue next;
                }
                result.add(new Site(s.seed(),s.x(),s.z(),s.dx(),s.dz(),4300*k,s.bed(),s.lake(),
                        false,false,true,s.transition(),true,s.valleyScale(),s.tableHeight(),null).bindTable(zones));
            }
        }
        if(zones.options().valley().passes())fillGaps(choices,result,zones,earth,pole,rift);
        return List.copyOf(result);
    }

    // alpha.105 只补整座高原都没有谷口的大陆。原有山组优先，外围扇角可临海，
    // 但湖、山脊、三条谷道和汇水潭须在陆上。第二轮收窄检查范围时同时缩短全组。
    private static void fillGaps(List<Choice> choices,List<Site> result,ReliefZones zones,
                                 EarthLayout earth,int pole,IcecrownRift rift) {
        var occupied=new boolean[zones.centers().size()+1];
        occupied[0]=true;
        for(var s:result)occupied[zones.continent(s.x(),s.z())]=true;
        assign(choices,result,zones,earth,pole,rift,occupied,Pass.NORMAL);
        // 狭长海岬的出口有时须沿岸折转。只为前一轮未找到山口的大陆分配候选和排序。
        for(var pass:List.of(Pass.COMPACT,Pass.SHORE,Pass.INLET)) {
            boolean missing=false;
            for(boolean present:occupied)if(!present){missing=true;break;}
            if(!missing)return;
            var narrow=coastalSites(zones,earth,pole,occupied,pass);
            assign(narrow,result,zones,earth,pole,rift,occupied,pass);
        }
    }

    // alpha.105 先保留宽谷。海岸仍有空缺时才细分候选格，把短谷沿狭长陆岸转向。
    // 冷岸最小比例为 1:5，主河和岩台仍需在方块网格上保留可辨的宽度。
    private enum Pass {
        NORMAL(.84,.68,.54,.45,.38), COMPACT(.54,.45,.38,.32,.28,.24),
        SHORE(.54,.45,.38,.32,.28,.24), INLET(.32,.28,.24,.22,.20);
        final double[] scales;
        Pass(double... scales){this.scales=scales;}
    }

    private static List<Choice> coastalSites(ReliefZones zones,EarthLayout earth,int pole,boolean[] occupied,Pass pass) {
        // 小陆块的整格候选可能正好落在海湾内，或在旧的 2200 格经线排除带中。
        // 只细查漏掉的大陆，在原网格每格选四个位置。优先迎山面、背后有台面的位置。
        var narrow=new ArrayList<Choice>();
        boolean inlet=pass==Pass.INLET,shore=inlet || pass==Pass.SHORE;
        int turns=inlet?20:shore?11:4;
        int limit=inlet?3:1,denom=inlet?512:256;
        int step=Math.clamp(pole/96,80,500);
        for(int i=0;i<ReliefZones.N;i++) {
            int cx=(int)Math.round(((i%256+.5)/64-2)*pole),cz=(int)Math.round(((i/256+.5)/64-1)*pole);
            if(occupied[zones.continent(cx,cz)])continue;
            for(int ix=-limit;ix<=limit;ix+=2)for(int iz=-limit;iz<=limit;iz+=2) {
                int x=cx+ix*pole/denom,z=cz+iz*pole/denom;
                // 高纬陆桥可延伸到冰盖过渡带，极区内部仍排除。不跨海峡借用别的大陆。
                if(Math.abs(z)>(inlet?.78:.734)*pole || zones.aspect(x,z)<.22 || occupied[zones.continent(x,z)])continue;
                double edge=zones.edge().inside(x,z);
                if(edge< -850 || edge>1800 || earth.margin(x,z)<(inlet?.014:.024))continue;
                double normal=Math.atan2(zones.edge().inside(x,z-step)-zones.edge().inside(x,z+step),
                        zones.edge().inside(x-step,z)-zones.edge().inside(x+step,z));
                long key=zones.seed()^((long)x<<32)^Integer.toUnsignedLong(z);
                for(int t=-turns;t<=turns;t++) {
                    double angle=normal+(inlet?Math.PI/20:shore?.275:.34)*t;
                    var s=new Site(key,x,z,Math.cos(angle),Math.sin(angle),1380,207,false,false,
                            false,true,zones.apronTransition(),true,zones.options().valley(),zones.options().plateau().height(),null);
                    double score=zones.aspect(x,z)-.00032*Math.abs(edge-420)-.08*Math.abs(t);
                    if(inlet)score+=3*earth.margin(x,z)-zones.fjord(x,z);
                    narrow.add(new Choice(s,score));
                }
            }
        }
        narrow.sort(Comparator.comparingDouble(Choice::score).reversed());
        return narrow;
    }

    private static void assign(List<Choice> choices,List<Site> result,ReliefZones zones,EarthLayout earth,
                               int pole,IcecrownRift rift,boolean[] occupied,Pass pass) {
        boolean compact=pass!=Pass.NORMAL,inlet=pass==Pass.INLET,shore=inlet || pass==Pass.SHORE;
        for(double k:pass.scales) {
            next:for(var c:choices) {
                var s=c.site();
                int id=zones.continent(s.x(),s.z());
                if(occupied[id] || zones.aspect(s.x(),s.z())<.22)continue;
                // alpha.105 换日线两侧在同一洪泛区域内。用最短经向距离排重，
                // 限制小地图不能让山组覆盖自己的另一侧。
                if(5310*k>=2*pole || Math.abs(s.z())+5310*k>=pole)continue;
                for(var other:result)
                    if(Math.hypot(Math.IEEEremainder(other.x()-s.x(),4.*pole),other.z()-s.z())
                            <5350*(k+other.divide().scale()))continue next;
                double back=zones.edge().inside(s.x(-2170*k,0),s.z(-2170*k,0));
                double plain=zones.edge().inside(s.x(3490*k,0),s.z(3490*k,0));
                if(back<(shore?-620:compact?-380:-120) || plain> -180)continue;
                if(inlet && (plain>=back || zones.fjord(s.x(),s.z())>.65))continue;
                var fan=ValleyFan.plan(s,k);
                // 扇形低地在汇流后收窄。180 格步长比最窄的一段湖岸保护带小。
                for(int u=-3060;u<=3420;u+=180) {
                    int radius=u< -2160?900:u<0?2160:u<1800?1620:u<2340?1080:540;
                    // 地峡只检查湖、主脊、三条谷心和出口，岸外的翼尖按本地海陆遮罩处理。
                    if(shore)radius=Math.min(radius,u< -2160?540:u<1800?1260:540);
                    else if(compact)radius=Math.min(radius,u< -2160?720:u<1800?1440:900);
                    for(int v=-radius;v<=radius;v+=180) {
                        int x=s.x()+fan.project(u*k,v*k,s.dx(),-s.dz());
                        int z=s.z()+fan.project(u*k,v*k,s.dz(),s.dx());
                        double aspect=shore?(v==0?.02:-.19):(v==0?.06:-.06);
                        if(u>=(shore?-900:compact?-1080:-1800) && u<=0 && zones.aspect(x,z)<aspect)continue next;
                        // 峡湾权重表示沿岸起伏，并非水深。短谷允许扇翼接入峡湾山肩，
                        // 但保留陆地余量、冰冠与峡湾陡壁。主脊中心的约束比翼端更严。
                        boolean ridge=Math.abs(v)<=180 && u>=-1080 && u<=0;
                        double maxFjord=inlet?(ridge?.70:.98):.12;
                        if(earth.margin(x,z)<(shore?.003:.009) || zones.fjord(x,z)>maxFjord || rift.weight(x,z)>0)continue next;
                    }
                }
                result.add(new Site(s.seed(),s.x(),s.z(),s.dx(),s.dz(),4300*k,s.bed(),s.lake(),
                        false,false,true,s.transition(),true,s.valleyScale(),s.tableHeight(),null).bindTable(zones));
                occupied[id]=true;
            }
        }
    }

    static ReliefZones.Zone zone(Site s,int x,int z,ReliefZones.Zone old,double size,boolean snowy) {
        double u=s.along(x,z), v=s.across(x,z);
        if(s.divided())return s.divide().zone(s,u,v,old);
        if(s.relief()!=null)return ValleyRelief.massif(s,u,v,old,size);
        double area=fade(u,-1540,-1090)*(1-fade(u,1360,1740))*(1-fade(Math.abs(v),770,1290));
        double rim=94*s.noise(u/332,v/268,904);
        double table=1-fade(u+rim,-75,824);
        double plateau=old.plateau()+area*(table-old.plateau());
        double axis=-273+121*s.noise(0,v/374,905)+63*s.noise(0,v/142,906);
        double width=Math.clamp(665*Math.pow(size,.26),460,795);
        // 高原一侧把雪坡横向展开五分之一，崖唇方向保留原本的坡宽和晶体锚点。
        if(snowy)width*=1+.21*fade(axis-u,0,255);
        double peak=1-fade(Math.abs(u-axis),53,width);
        double pass=.79+.21*fade(s.noise(u/271,v/179,907),-.76,.11);
        double range=peak*pass*fade(v,-1160,-535)*(1-fade(v,180,498));
        // 山脊只生在这一组高原的完整台面上，背侧和右肩均留草甸。
        return new ReliefZones.Zone(plateau,range*fade(plateau,.72,.98),old.fjord());
    }

    static final int START=-480, END=1280, BEND=330;
    static double axis(Site s,double u) {
        double t=Math.clamp((u-START)/(END-START),0,1);
        return 529+(384+41*Planet.point(3,17,s.seed()))*Math.sin(Math.PI*t)-302*t;
    }

    // 让出几格树冠半径。林缘随岩脊起伏，末端在平原内自然收窄。
    static boolean clearing(Site s,double u,double v) {
        if(u<START-55 || u>END+64)return false;
        double distance=Math.abs(v-axis(s,u));
        if(distance>15)return false;
        double width=10+3*s.noise(u/56,v/51,920)+1.5*s.noise(u/11,v/9,921);
        return distance<width*fade(u,START-55,START)*(1-fade(u,END,END+64));
    }

    // 沿山脊下降的高差只由纵向进度决定。横坡和岩牙在步行带之外逐渐显现。
    record Column(double weight,double surface,double ground,double ceiling) {
        double top(double original) {return original+weight*(surface-original);}
        double carve(int y,double solid) {
            if(weight<1 || ceiling<=ground || y<=ground || y>=ceiling)return solid;
            return Math.min(solid,-MountainSurface.LIMIT*Math.min(1,Math.min(y-ground,ceiling-y)/4));
        }
    }

    static Column column(Site s,double u,double v) {
        if(u< -785 || u>1630 || v< -170 || v>1280)return null;
        double track=axis(s,u);
        double offset=Math.abs(v-track);
        double end=fade(u,740,1320);
        double envelope=fade(u,-785,START)*(1-fade(u,END,1630))
                *fade(v,Math.max(-170,track-437-160*end),track-281)
                *(1-fade(v,track+269,Math.min(1280,track+490)));
        if(envelope<=0)return null;
        double stone=s.noise(u/99,v/71,910), grain=s.noise(u/24,v/31,911);
        double ground=106+6*s.noise(u/170,v/205,912)+1.3*grain;
        double grade=587-481*fade(u,START,END)+6*s.noise(u/183,0,913);
        // 下方是开阔的缓坡。靠高原处抬升拱脚的基岩，不在衔接处割出槽沟。
        double base=ground+(1-fade(u,-302,133))*(477+14*stone);
        double side=offset+fade(offset,13,94)*(26*stone+10*grain);
        // 支撑岩向外散成山脚，拱口两翼只留下局部岩牙。
        double foot=fade(Math.abs(u-BEND+36*stone+19*grain),93,247);
        double skirt=foot*fade(side,26,96)*(1-fade(side,117,247));
        base+=skirt*(46+19*stone+11*grain+12*s.noise(u/14,v/17,916));
        double rim=fade(side,11,138+39*s.noise(u/156,4,914));
        double relief=fade(offset,7,57)*(19*stone+7*grain+2*s.noise(u/9,v/8,917));
        double surface=grade+(base-grade)*rim*rim+relief;
        surface+=fade(u,1120,END)*(ground-surface);
        // 洞沿 v 穿过整条岩脊。偏移拱顶和两脚，让洞口两边的轮廓错开。
        double a=(u-BEND-23*s.noise(1,v/130,915)-6*grain)/(152+14*stone);
        double ceiling=ground;
        if(Math.abs(a)<1 && envelope==1) {
            ceiling+=Math.sqrt(1-a*a)*(167+11*stone+4*grain);
            // 入口处直接露天，避免在边缘只剩一层浮石。中轴始终有厚实的拱背。
            if(surface<ceiling+14)surface=ground;
        }
        return new Column(envelope,Math.max(ground,surface),ground,ceiling);
    }
}
