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

/** 只查当前存档的方案与已加载区块。主动跳转才申请区块票。 */
final class TerrainLocator {
    private TerrainLocator() {}
    record Target(String name,int x,int z,int y,String detail,int lookX,int lookZ) {
        float yaw(){return (float)Math.toDegrees(Math.atan2(x-lookX,lookZ-z));}
    }

    static void register(RegisterCommandsEvent event) {
        var go=literal("go");
        for(String name:new String[]{"valley","ice","slope","grove","arch","ridge","plateau","ravine","outlet"})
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
            source.sendFailure(Component.literal("当前世界使用山谷布局，请用 /bfw go valley 前往谷口。"));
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
        Target ice=null,valley=null,foot=null,shoulder=null,table=null;
        double nearest=Double.MAX_VALUE;
        for(var site:planet.valleys()) {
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
        int count=0;
        for(var t:new Target[]{valley,ice,foot,shoulder,table,head,exit}) {
            if(t==null||!name.isEmpty()&&!name.equals(t.name()))continue;
            if(!name.isEmpty()){
                // alpha.72 高原离主峰约八百格，抬头 15 度让远山和近处林带同时入画。
                float pitch=planet.zones().snowy() && t.name().equals("plateau") ? -15f : t.name().equals("valley") ? -17f : 20f;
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
    private static Target valleyPoint(HangingValleys.Site s,String name,double u,double look,String detail) {
        return target(s,name,u,MountainValley.track(s,u),look,MountainValley.axis(s,look),detail);
    }
    private static Target target(HangingValleys.Site s,String name,double u,double v,double a,double b,String detail) {
        return new Target(name,s.x(u,v),s.z(u,v),0,detail,s.x(a,b),s.z(a,b));
    }
    private static boolean inside(ServerLevel level,AtlasWrap wrap,int x,int z) {
        return wrap.x().canonical(x)==x && wrap.z().canonical(z)==z
                && level.getWorldBorder().isWithinBounds(new BlockPos(x,100,z));
    }
}
