package com.baronwu.fantasticworld;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import static net.minecraft.commands.Commands.literal;

/**
 * alpha.103 按当前世界的山组、河道和风蚀布局定位。只查地貌剖面和已加载区块。
 * 命令主动跳转才申请区块票，实际落点由 AtlasTeleport 再查。
 */
final class TerrainLocator {
    private TerrainLocator() {}
    record Target(String name,int x,int z,int y,String detail,int lookX,int lookZ) {
        float yaw(){return (float)Math.toDegrees(Math.atan2(x-lookX,lookZ-z));}
    }

    static void register(RegisterCommandsEvent event) {
        var go=literal("go");
        for(String name:new String[]{"valley","ice","slope","grove","arch","ridge","saddle","plateau","left","right","falls","upper","merge","lake","plain","ravine","outlet","front","peak","crystal","desert","ascent","ascent2","snowfield","tarn","valleylake"})
            go.then(literal(name).executes(c->run(c.getSource(),name)));
        event.getDispatcher().register(literal("bfw")
                .then(literal("locate").executes(c->run(c.getSource(),"")))
                .then(go));
    }

    static boolean active(ServerLevel level) {
        var source=level.getChunkSource();
        if(!(source.getGenerator() instanceof NoiseBasedChunkGenerator noise)
                || !noise.stable(NoiseGeneratorSettings.OVERWORLD))return false;
        boolean[] found={false};
        source.randomState().router().finalDensity().mapAll(f->{
            if(f instanceof ColumnLift lift && lift.carve() && lift.mountainDepth().isPresent())found[0]=true;
            return f;
        });
        return found[0];
    }

    private static void say(CommandSourceStack source,String message) {
        source.sendSuccess(()->Component.literal(message),false);
    }

    private static int run(CommandSourceStack source,String name) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var level=source.getLevel();
        var settings=AtlasSettings.active;
        var planet=settings.planet();
        if(level.dimension()!=Level.OVERWORLD) {
            source.sendFailure(Component.literal("请回主世界查询。"));return 0;
        }
        if(planet==null||planet.zones()==null||!settings.geography().flanksEnabled()) {
            source.sendFailure(Component.literal("该存档没有启用 BFW 高原山系，请检查存档的 serverconfig 配置。"));return 0;
        }
        if(!active(level)) {
            source.sendFailure(Component.literal("当前主世界未使用 BFW 山地密度函数。请检查世界类型及覆盖主世界噪声设置的模组或数据包。"));return 0;
        }
        boolean valleys=planet.zones().mountainValleys();
        if(valleys && name.equals("ice")) {
            source.sendFailure(Component.literal("当前世界使用山谷布局，请用 /bfw go valley 前往山谷。"));
            return 0;
        }
        if(name.isEmpty() && valleys)
            say(source,"BFW · 当前世界　山谷共 "+planet.valleys().size()+" 组，以下为最近一组。");
        else if(name.isEmpty() && planet.zones().curved())
            say(source,"BFW · 当前世界　弧坡和冰崖共 "+planet.valleys().size()+" 组，以下为最近一组。");
        else if(name.isEmpty() && planet.zones().linked())
            say(source,"BFW · 当前世界　高原、冰崖和石拱共 "+planet.valleys().size()+" 组，以下为最近一组。");
        else if(name.isEmpty())say(source,"BFW · 当前世界　冰崖候选 "+planet.valleys().size()+"　高原裂谷 "
                +planet.zones().routes().size()+(planet.zones().asymmetric()?"":"　沿用旧版布局，未启用新裂谷"));
        var pos=source.getPosition();
        var wrap=AtlasWrap.read(level.getServer().getWorldData(),level.dimension());
        if(name.isEmpty() && !planet.zones().aeolian().isEmpty()) {
            var list=planet.zones().aeolian();
            var nearest=list.getFirst();
            double best=Double.MAX_VALUE;
            for(var a:list) {
                double dist=Math.hypot(a.x()-pos.x,a.z()-pos.z);
                if(dist<best){best=dist;nearest=a;}
            }
            say(source,"BFW · 风蚀沙漠 "+list.size()+" 处，最近中心 X "+nearest.x()+" Z "+nearest.z()
                    +"，半径约 "+Math.round(nearest.radius())+" 格。");
        }
        Target upper=null,merge=null,left=null,right=null,falls=null,lake=null,ridge=null,saddle=null,plain=null,crystal=null;
        Target ice=null,valley=null,foot=null,shoulder=null,table=null,front=null,peak=null;
        Target ascent=null,ascent2=null,snowfield=null,tarn=null,valleyLake=null;
        float fallsPitch=-13f;
        double nearest=Double.MAX_VALUE;
        for(var site:planet.valleys()) {
            // 维护提示：定位点必须经过山组投影。移动瀑布口时同步核对 CascadeValley 的落差位置，避免传送到旧河段。
            if(site.divided()) {
                var r=site.divide();
                double k=r.scale();
                var entry=route(site,"valley",0,50,395,"主谷谷头，沿融水向下走");
                double distance=Math.hypot(entry.x-pos.x,entry.z-pos.z);
                if(distance>=nearest || !inside(level,wrap,entry.x,entry.z))continue;
                nearest=distance;
                valley=entry;
                // alpha.109 用同一山组的前山入口和高鞍观景位。附近另有旧山组时不能沿用上一次的点。
                // alpha.110 两个湖都从下游干岸看向雪峰，保留 lake 的高原旧落点。
                tarn=valleyLake=null;
                if(site.valleyScale().cirques()) {
                    var group=site.relief().massif();
                    tarn=shore(site,group.tarn,"tarn","雪线下的山腰小湖");
                    valleyLake=shore(site,group.lowLake,"valleylake","从大湖下游望向雪山");
                }
                ascent=ascent2=null;
                if(site.valleyScale().expedition()) {
                    // alpha.111 外脊以独立的路口和雪鞍为终点。
                    double a=AlpineShoulder.START;
                    ascent2=target(site,"ascent2",k*a,k*AlpineShoulder.ridge(site,r,a),k*(a-109),
                            k*AlpineShoulder.ridge(site,r,a-109),"沿外侧林间脊背向上，抵达副峰间的雪鞍");
                }
                snowfield=null;
                if(site.valleyScale().traverse()) {
                    var t=site.relief().massif().traverse;
                    double start=AlpineTraverse.START,pass=AlpineTraverse.PASS;
                    ascent=target(site,"ascent",k*start,k*t.ridge(site,r,start),k*(start-125),k*t.ridge(site,r,start-125),
                            "沿前山草脊向上，经碎石缓坡进入高位雪鞍");
                    snowfield=target(site,"snowfield",k*pass,k*t.ridge(site,r,pass),-1300*k,k*t.axis(-1300),
                            "两峰之间的高位雪鞍，面向背坡弯曲岩带");
                }
                left=route(site,"left",-1,85,397,"面朝平原的左谷");
                right=route(site,"right",1,85,397,"面朝平原的右谷");
                shoulder=route(site,"slope",0,934,1277,"主谷中段，向下看湖口");
                foot=route(site,"grove",0,2890,2605,"低地林间回望山谷");
                plain=route(site,"plain",0,3340,2000,"从平原回望雪山和三条谷地");
                table=target(site,"plateau",-2810*k,465*k,-1280*k,0,"从湖畔望向弧形山脊");
                lake=target(site,"lake",-2530*k,-472*k,-2260*k,0,"高原湖与入湖支流");
                ridge=target(site,"ridge",r.spine(site,0)*k,0,r.spine(site,440)*k,440*k,"沿雪鞍向邻峰走");
                // alpha.84 同一个峰头给出正面和近景。按本山组坐标转向，不能把所有山都当成朝北。
                if(name.isEmpty() || name.equals("saddle"))saddle=snowPass(site);
                if(name.isEmpty() || name.equals("crystal"))crystal=crystalView(site);
                if(site.massifs() && (name.isEmpty() || name.equals("front")))front=lookout(site,false);
                if(site.massifs() && (name.isEmpty() || name.equals("peak")))peak=lookout(site,true);
                falls=target(site,"falls",1525*k,r.trail(site,1525*k,0),1360*k,
                        Meltwater.channel(r,site,1360)*k,"从下游望向瀑布");
                if(site.cascading()) {
                    int step=CascadeValley.upper(0),end=CascadeValley.FINAL;
                    upper=route(site,"upper",0,step+235,step,"从下游回望主谷上瀑");
                    // alpha.103 保留旧命令，按实际有水的支谷安排汇流视点。独流时改看河湾。
                    var flow=r.runoff();
                    if(flow==null)merge=route(site,"merge",-1,2160,1970,"从左岸望向汇流口");
                    else {
                        int arm=flow.wet(-1)?-1:flow.wet(1)?1:0;
                        int bend=arm<0?1650:2010;
                        merge=route(site,"merge",arm,bend+126,bend,arm==0?"从干谷尽头回望主河湾":"从岸边回望支流汇入口");
                        if(!flow.wet(-1))left=route(site,"left",-1,85,397,"左侧干谷与山路");
                        if(!flow.wet(1))right=route(site,"right",1,85,397,"右侧干谷与山路");
                    }
                    shoulder=route(site,"slope",0,step-150,step+20,"沿河下行到第一段跌水");
                    if(name.isEmpty() || name.equals("falls"))falls=flow==null?route(site,"falls",0,end+338,end,"从潭边回望汇流后的大瀑布"):
                            fallsView(site);
                    if(name.equals("falls"))fallsPitch=fallsPitch(site,falls);
                    plain=route(site,"plain",0,3310,end,"从平原回望汇流瀑布和雪山");
                }
                continue;
            }
            if(site.valley()) {
                // 直接按谷底距离选址，不能再依赖冰锥、浮空岩道和低温筛选。
                var mouth=valleyPoint(site,"valley",MountainValley.MOUTH,MountainValley.VIEW,"谷口干岸，回望山口");
                var slope=valleyPoint(site,"slope",MountainValley.VIEW,MountainValley.MOUTH,"沿山谷俯瞰平原");
                var grove=valleyPoint(site,"grove",MountainValley.POOL,MountainValley.POOL-85,"浅水旁的林间小径");
                var plateau=target(site,"plateau",-1060,0,-230,0,"从高原望向主峰");
                double distance=Math.hypot(mouth.x-pos.x,mouth.z-pos.z);
                if(distance>=nearest || !inside(level,wrap,mouth.x,mouth.z)
                        || !inside(level,wrap,slope.x,slope.z) || !inside(level,wrap,grove.x,grove.z)
                        || !inside(level,wrap,plateau.x,plateau.z))continue;
                valley=mouth;shoulder=slope;foot=grove;table=plateau;nearest=distance;
                continue;
            }
            double cold=-level.getChunkSource().randomState().sampler().temperature().compute(
                    new DensityFunction.SinglePointContext(site.x(),810,site.z()));
            var blades=FrostSpire.plan(site,cold);
            if(blades.isEmpty())continue;
            var arc=CliffTrail.plan(site);
            int x=site.x(arc.axis(arc.center()),arc.center()),z=site.z(arc.axis(arc.center()),arc.center());
            double distance=Math.hypot(x-pos.x,z-pos.z);
            if(distance>=nearest || !inside(level,wrap,x,z))continue;
            var shelf=arc.floating(site.along(x,z),site.across(x,z));
            if(shelf==null)continue;
            String detail=(site.lake()?"湖区":"干谷")+"浮空岩道，朝 X "+site.x()+" Z "+site.z()+" 看";
            var f=blades.getFirst();
            var chunk=level.getChunkSource().getChunkNow(f.lampX()>>4,f.lampZ()>>4);
            if(chunk!=null) {
                var cut=f.slice(CliffProfile.at(site,f.lampX(),f.lampZ()));
                if(cut!=null) {
                    var block=chunk.getBlockState(new BlockPos(f.lampX(),(int)Math.round(cut.mid()),f.lampZ()));
                    detail+=block.is(Blocks.BLUE_ICE)||block.is(Blocks.PACKED_ICE)?" · 已在区块核实冰体":" · 取样点未见冰，可能是旧区块或装饰冲突";
                }
            }
            if(site.curved()) {
                double u=MountainApron.VIEW, v=MountainApron.axis(site,u)-MountainApron.LOOK_IN;
                shoulder=target(site,"slope",u,v,MountainApron.LOOK_U,MountainApron.LOOK_V,"下坡途中俯瞰崖下林地");
                foot=target(site,"grove",MountainApron.GROVE_U,MountainApron.GROVE_V,0,0,"崖脚林间，面朝冰锥");
            } else if(site.arched()) {
                double side=StoneArch.axis(site,StoneArch.BEND);
                foot=target(site,"arch",StoneArch.BEND,side-232,StoneArch.BEND,side+231,"从平原穿过石拱");
                shoulder=target(site,"ridge",StoneArch.BEND,side,StoneArch.BEND+155,StoneArch.axis(site,StoneArch.BEND+155),"沿拱背下山");
            }
            if(site.linked())table=target(site,"plateau",-1060,0,-230,0,
                    planet.zones().snowy()?"从林间草甸望向雪峰":"从高原望向主峰");
            ice=new Target("ice",x,z,shelf.top()+1,detail,site.x(),site.z());
            nearest=distance;
        }
        Target head=null,exit=null;
        nearest=Double.MAX_VALUE;
        for(var r:planet.zones().routes()) {
            double u=r.length()*.21;
            int x=r.x(u,r.radius(u)+31),z=r.z(u,r.radius(u)+31);
            double distance=Math.hypot(x-pos.x,z-pos.z);
            double end=r.length()*.84;
            int ex=r.x(end,r.radius(end)*1.30+13),ez=r.z(end,r.radius(end)*1.30+13);
            if(distance>=nearest||!inside(level,wrap,x,z)||!inside(level,wrap,ex,ez))continue;
            head=new Target("ravine",x,z,0,"裂谷上游，向 X "+r.x(u,0)+" Z "+r.z(u,0)+" 看",r.x(u,0),r.z(u,0));
            exit=new Target("outlet",ex,ez,0,"同一条裂谷的下游",r.x(end,0),r.z(end,0));
            nearest=distance;
        }
        // alpha.91 风蚀沙漠观景点：站在足迹内侧的沙地走廊上，回望中央残丘群。走廊平坦，落点安全由 AtlasTeleport 判定。
        // alpha.93 多斑块：选离玩家最近的一片。
        Target desertView=null;
        if(name.isEmpty()||name.equals("desert")) {
            double bestDist=Double.MAX_VALUE;
            for(var aeolian:planet.zones().aeolian()) {
                double u=-aeolian.radius()*.5, v=aeolian.corridorPath(u);
                int dx=(int)Math.round(u*aeolian.cos()-v*aeolian.sin());
                int dz=(int)Math.round(u*aeolian.sin()+v*aeolian.cos());
                int x=aeolian.x()+dx, z=aeolian.z()+dz;
                double dist=Math.hypot(x-pos.x,z-pos.z);
                if(dist<bestDist && inside(level,wrap,x,z)) {
                    bestDist=dist;
                    desertView=new Target("desert",x,z,0,"风蚀沙漠走廊，回望残丘与丘顶红沙",aeolian.x(),aeolian.z());
                }
            }
        }
        int count=0;
        for(var t:new Target[]{valley,left,right,plain,upper,merge,falls,lake,ridge,saddle,ascent,ascent2,snowfield,tarn,valleyLake,front,peak,crystal,ice,foot,shoulder,table,head,exit,desertView}) {
            if(t==null||!name.isEmpty()&&!name.equals(t.name()))continue;
            if(!inside(level,wrap,t.x,t.z))continue;
            if(!name.isEmpty()){
                // alpha.72 高原离主峰约八百格，抬头 15 度让远山和近处林带同时入画。
                float pitch=switch(t.name()) {
                    case "tarn","valleylake" -> -6f;
                    case "plateau","lake","plain","upper","desert" -> -13f;
                    case "falls" -> fallsPitch;
                    case "front" -> -32f;
                    case "peak" -> -49f;
                    case "ridge","grove" -> ridge==null?20f:-5f;
                    case "saddle" -> 12f;
                    case "ascent","ascent2" -> -16f;
                    case "snowfield" -> 8f;
                    case "crystal" -> -37f;
                    case "valley" -> ridge==null?-17f:14f;
                    default -> 15f;
                };
                AtlasTeleport.request(source.getPlayerOrException(),
                        new AtlasProtocol.Jump(level.dimension().location(),t.x,t.z),t.yaw(),pitch);
            }
            say(source,"/bfw go "+t.name+"　预计 X "+t.x+(t.y>0?" Y "+t.y:"")+" Z "+t.z+" · "+t.detail);
            count++;
        }
        if(!valleys && ice==null && (name.isEmpty()||name.equals("ice")))
            say(source,"未找到可达冰崖。请检查悬谷开关、山地权重、气候和世界边界。");
        if(count==0)source.sendFailure(Component.literal("当前布局或边界内没有符合条件的目标。"));
        return count;
    }
    // alpha.87 原 ridge 仍沿高鞍走。新落点选真实雪鞍，朝横向较低的一侧俯瞰。
    static Target snowPass(HangingValleys.Site site) {
        if(!site.saddles())return null;
        var r=site.divide();
        var f=r.fan();
        var table=site.relief().massif().saddles(site);
        for(var pass:table.passes) {
            double p=pass.p(),q=pass.q(),u=f.along(p,q),v=f.across(p,q);
            if(table.cover(site,u/r.scale(),v/r.scale())<.90)continue;
            var c=r.profile(site,u,v);
            if(c==null || c.blend()<.95 || c.waterBasin())continue;
            double low=c.floor();
            Target best=null;
            for(int distance:new int[]{-112,112}) {
                double x=p-pass.sin()*distance,z=q+pass.cos()*distance;
                double a=f.along(x,z),b=f.across(x,z);
                var side=r.profile(site,a,b);
                if(side==null || side.floor()>=low)continue;
                low=side.floor();
                best=target(site,"saddle",u,v,a,b,"从两峰之间的积雪坡向谷底看");
            }
            if(best!=null)return best;
        }
        return null;
    }

    // alpha.84 仅在玩家查找观景点时采样。候选点先沿谷岸或鞍背错开，再比较到峰顶的遮挡；
    // 使用投影后的世界坐标连直线，不能沿扇形网格连线。安全站立仍由 AtlasTeleport 判定。
    static Target lookout(HangingValleys.Site s,boolean close) {
        var r=s.divide();
        var m=s.relief().massif().main();
        double k=r.scale();
        int tx=s.x(m.a()*k,m.b()*k),tz=s.z(m.a()*k,m.b()*k);
        double top=CliffProfile.at(s,tx,tz).floor();
        double best=Double.POSITIVE_INFINITY;
        Target choice=null;
        // alpha.85 新近峰可能遮挡远景。保留原岸道作为首选，再试对岸和近岸的开阔点。
        int candidates=close?(s.faces()?141:45):s.snowBelts()?52:13;
        for(int i=0;i<candidates;i++) {
            double a,b;
            if(close && i>=45) {
                // 新支脊可能遮挡原鞍位。围绕峰心按实际视距补查三圈，仍逐格检查整条视线。
                double angle=(i-45)*Math.TAU/32;
                double radius=(194-51*((i-45)/32))/k;
                a=m.a()+radius*Math.cos(angle);
                b=m.b()+radius*Math.sin(angle);
            } else if(close) {
                // 每排在两侧各取七个位置。先走鞍背，再退到背坡，最后才选偏向峰头的支棱。
                int j=i%15;
                b=m.b()+(j%2==0?1:-1)*((j+1)/2)*34;
                a=r.spine(s,b)+(i<15?0:i<30?-12:152);
            } else {
                a=50+i%13*38;
                double mid=r.center(s,a,0);
                b=switch(i/13) {
                    case 0 -> r.trail(s,a*k,0)/k;
                    case 1 -> mid-127;
                    case 2 -> mid+76;
                    default -> mid-76;
                };
            }
            int x=s.x(a*k,b*k),z=s.z(a*k,b*k);
            double length=Math.hypot(tx-x,tz-z);
            if(close && (length>247 || length<72))continue;
            double eye=CliffProfile.at(s,x,z).floor()+2;
            double blocked=obstruction(s,x,z,eye,tx,tz,top,length,close || s.snowBelts()?1:8,best);
            if(blocked<best) {
                choice=new Target(close?"peak":"front",x,z,0,close?"从雪脊近看主峰":"主谷岸边，回望雪山正面",tx,tz);
                best=blocked;
                if(best<1)break;
            }
        }
        return choice;
    }

    // 高度场不含后生成的冰刺。优先从两支之间看，让冰冠露在中间、斜刺留在侧面。
    static Target crystalView(HangingValleys.Site s) {
        if(!s.watersheds())return null;
        var tip=s.relief().massif().pinnacle(s);
        double best=Double.POSITIVE_INFINITY;
        Target choice=null;
        for(int distance:new int[]{148,105,193})for(int i=0;i<32;i++) {
            double angle=Math.atan2(s.dz(),s.dx())+(i%2==0?1:-1)*((i+1)/2)*Math.TAU/32;
            int x=tip.x()+(int)Math.round(distance*Math.cos(angle));
            int z=tip.z()+(int)Math.round(distance*Math.sin(angle));
            var ground=CliffProfile.at(s,x,z);
            if(ground==null || ground.waterBasin())continue;
            double length=Math.hypot(tip.x()-x,tip.z()-z);
            double eye=ground.floor()+2;
            double pitch=Math.toDegrees(Math.atan2(tip.y()-eye,length));
            double blocked=obstruction(s,x,z,eye,tip.x(),tip.z(),tip.y(),length,1,best);
            double overlap=0;
            for(var shard:tip.shards()) {
                double cosine=((x-tip.x())*shard.dx()+(z-tip.z())*shard.dz())
                        /(length*Math.hypot(shard.dx(),shard.dz()));
                overlap=Math.max(overlap,cosine-.81);
            }
            double score=blocked+.032*Math.abs(37-pitch)+12*overlap;
            if(score>=best)continue;
            best=score;
            choice=new Target("crystal",x,z,0,"向上看副峰冰冠和斜生冰刺",tip.x(),tip.z());
            if(best<.6)return choice;
        }
        return choice;
    }

    // 新山肩逐格验视线，旧版远景仍每八格取点。跳过脚下和峰尖的取整误差。
    private static double obstruction(HangingValleys.Site s,int x,int z,double eye,int tx,int tz,
                                      double top,double length,int step,double best) {
        double blocked=0;
        for(int j=3;j<length-10;j+=step) {
            double t=j/length;
            var c=CliffProfile.at(s,(int)Math.round(x+(tx-x)*t),(int)Math.round(z+(tz-z)*t));
            blocked=Math.max(blocked,c.floor()-(eye+t*(top-eye)));
            if(blocked>=best)break;
        }
        return blocked;
    }

    // alpha.105 以潭面和上唇的视角中点取景，避免百格主帘仍用矮瀑的 13 度仰角。
    static float fallsPitch(HangingValleys.Site s,Target t) {
        if(!s.valleyScale().passes())return -13f;
        double distance=Math.hypot(t.x-t.lookX,t.z-t.lookZ);
        double height=(s.divide().head()-91)*CascadeValley.last(s);
        return (float)(-.5*Math.toDegrees(Math.atan2(height,distance)));
    }

    // alpha.103 大弯会使沿河 145 格的点偏到瀑口侧后方。改在真实方块坐标中
    // 逆着水流看向瀑唇，优先选择面向潭水、能看见下段水帘的岸边。
    static Target fallsView(HangingValleys.Site s) {
        var r=s.divide();
        double k=r.scale(),end=CascadeValley.FINAL,b=r.center(s,end,0);
        double lip=CascadeValley.lip(r,s,b);
        int tx=s.x(lip*k,b*k),tz=s.z(lip*k,b*k);
        int level=CascadeValley.water(r,s,lip+42,r.center(s,lip+42,0)).level();
        Target best=null;
        double score=Double.POSITIVE_INFINITY;
        // alpha.105 高瀑后退取景，视线应落在外帘。若瞄准上唇下方的岩石，
        // 会把中间岩台算成挡住整面水帘的障碍，误选侧后的河岸。
        boolean tall=s.valleyScale().passes();
        double preferred=tall?Math.clamp((r.head()-91)*CascadeValley.last(s)*.9,92,140):80;
        double outer=tall?lip+r.runoff().bench(s,b)+1:lip;
        int fx=s.x(outer*k,b*k),fz=s.z(outer*k,b*k);
        // 距离以方块计，兼顾水帘全高和普通视距。只在 /bfw locate 或 go falls 时扫描。
        for(int distance:new int[]{82,72,92,60,105,52,116,130,142})for(int i=0;i<=24;i++) {
            double angle=Math.atan2(s.dz(),s.dx())+(i%2==0?1:-1)*((i+1)/2)*.088;
            int x=tx+(int)Math.round(distance*Math.cos(angle));
            int z=tz+(int)Math.round(distance*Math.sin(angle));
            var bank=CliffProfile.at(s,x,z);
            if(bank==null || bank.shore()<1.15 || bank.floor()<level-8 || bank.floor()>level+13)continue;
            double sight=tall?Math.hypot(x-fx,z-fz):distance;
            double cost=obstruction(s,x,z,bank.floor()+2,fx,fz,level+29,sight,2,score);
            // 从岸边面向水体，少选隔着大片森林或侧脊的落点。
            var near=CliffProfile.at(s,x-(int)Math.round(5*Math.cos(angle)),z-(int)Math.round(5*Math.sin(angle)));
            if(near==null || !near.waterBasin())cost+=3;
            cost+=.052*Math.abs(distance-preferred)+.04*i+.75*Math.max(0,level-2-bank.floor());
            if(cost>=score)continue;
            best=new Target("falls",x,z,0,"从近岸回望两级瀑布和深潭",tx,tz);
            score=cost;
            if(score<.55)return best;
        }
        return best!=null?best:route(s,"falls",0,end+195,end,"回望主河两级瀑布");
    }

    private static Target route(HangingValleys.Site s,String name,int arm,double a,double look,String text) {
        var r=s.divide();
        double u=a*r.scale(),to=look*r.scale();
        return target(s,name,u,r.trail(s,u,arm),to,r.axis(s,to,arm),text);
    }
    private static Target valleyPoint(HangingValleys.Site s,String name,double u,double look,String detail) {
        return target(s,name,u,MountainValley.track(s,u),look,MountainValley.axis(s,look),detail);
    }
    private static Target shore(HangingValleys.Site s,AlpineLake lake,String name,String detail) {
        double k=s.divide().scale(),a=lake.a()+1.19*lake.length();
        return target(s,name,k*a,k*lake.axis(a),k*lake.a(),k*lake.b(),detail);
    }

    private static Target target(HangingValleys.Site s,String name,double u,double v,double a,double b,String detail) {
        return new Target(name,s.x(u,v),s.z(u,v),0,detail,s.x(a,b),s.z(a,b));
    }
    private static boolean inside(ServerLevel level,AtlasWrap wrap,int x,int z) {
        return wrap.x().canonical(x)==x && wrap.z().canonical(z)==z
                && level.getWorldBorder().isWithinBounds(new BlockPos(x,100,z));
    }
}
