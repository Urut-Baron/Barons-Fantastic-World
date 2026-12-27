package com.baronwu.fantasticworld;

import java.util.Properties;

/**
 * alpha.102 保留旧世界断言，新数值剖面见 AeolianMesaCheck。
 * alpha.97 风蚀沙漠结构性地貌专项检查：拱门几何（洞口空气/岩帽/拱腿/沿窄轴贯通）、
 * 蘑菇石几何（颈实/帽实/帽檐悬空/头颈比）、层理凹槽（软岩掏硬岩留）、圆丘群与走廊保护、
 * 门控等价与选址不变。纯数学采样 AeolianCarveField/AeolianStructures，不启动服务器。
 */
public final class AeolianStructureCheck {
    private AeolianStructureCheck() {}
    private static void check(boolean ok,String why) {if(!ok)throw new AssertionError(why);}

    private static AtlasSettings settings(Geography geo,TerrainOptions opts,long seed) {
        return new AtlasSettings(1,geo,true,true,1,4,true,true,null,true,opts,null,false,false).layout(seed,opts);
    }

    /** 与 AeolianCarveField.carveV2 同源的地层软度公式，用于挑选软/硬岩带采样高度。 */
    private static double softBand(int x,int y,int z,long seed) {
        return Planet.noise(y/13.+.12*Planet.noise(x/31.,z/31.,seed^0xAE57L),0,seed^0xAE53L)*.5+.5;
    }

    /** 输出种子 0 首片沙漠的结构场地坐标，供隔离服 forceload 与逐块核对。 */
    private static void sites() {
        AtlasSettings saved=AtlasSettings.active;
        try {
            var geo=new Geography(true,32000,1,1,1,1,1,1);
            var on=settings(geo,AeolianMesaCheck.previous(),0);
            AtlasSettings.active=on;
            var zones=on.planet().zones();
            var d=zones.aeolian().getFirst();
            System.out.printf("desert (%d,%d) r%.0f%n",d.x(),d.z(),d.radius());
            for(var s:AeolianStructures.debugSites(d,zones)) {
                if(s.kind()==1)
                    System.out.printf("ARCH %d %d span%.1f spring%.1f crown%.1f ax%.2f az%.2f nx%.2f nz%.2f through%.1f h0%.1f%n",
                            s.cx(),s.cz(),s.span(),s.spring(),s.spring()+s.wall()+s.rise(),s.ax(),s.az(),s.nx(),s.nz(),s.through(),
                            70+zones.lift(s.cx(),s.cz(),0));
                else
                    System.out.printf("MUSH %d %d rn%.1f rc%.1f hn%.1f tc%.1f ground%.0f%n",
                            s.cx(),s.cz(),s.rn(),s.rc(),s.hn(),s.tc(),s.ground());
            }
        } finally {AtlasSettings.active=saved;}
    }

    public static void main(String[] args) {
        if(args.length>0 && args[0].equals("sites")){sites();return;}
        AtlasSettings saved=AtlasSettings.active;
        int archTotal=0,mushTotal=0,archVerified=0,mushVerified=0;
        try {
            var geo=new Geography(true,32000,1,1,1,1,1,1);
            for(long seed=0;seed<2;seed++) {
                var on=settings(geo,AeolianMesaCheck.previous(),seed);
                AtlasSettings.active=on;
                var zones=on.planet().zones();
                var d=zones.aeolian().getFirst();
                var sites=AeolianStructures.debugSites(d,zones);
                var arches=sites.stream().filter(s->s.kind()==1).toList();
                var mushes=sites.stream().filter(s->s.kind()==2).toList();
                archTotal+=arches.size();mushTotal+=mushes.size();
                System.out.printf("seed %d: 拱门候选%d 蘑菇石候选%d%n",seed,arches.size(),mushes.size());
                // 拱门几何：洞口空气、岩帽实体、沿窄轴全线贯通、硬岩带拱腿实体。
                for(var s:arches.subList(0,Math.min(6,arches.size()))) {
                    int yOpen=(int)Math.round(s.spring()+s.wall()*.5);
                    check(AeolianCarveField.sculpt(s.cx(),yOpen,s.cz(),.46)<0,"拱门洞口必须是空气");
                    int yCap=(int)Math.round(s.spring()+s.wall()+s.rise()+2);
                    check(AeolianCarveField.sculpt(s.cx(),yCap,s.cz(),.46)>0,"拱门上方必须有岩帽");
                    for(double t=-s.through();t<=s.through();t+=2) {
                        int x=(int)Math.round(s.cx()+s.nx()*t),z=(int)Math.round(s.cz()+s.nz()*t);
                        check(AeolianCarveField.sculpt(x,yOpen,z,.46)<0,"拱门必须沿窄轴贯通");
                    }
                    int lx=(int)Math.round(s.cx()+s.ax()*(s.span()/2+3)),lz=(int)Math.round(s.cz()+s.az()*(s.span()/2+3));
                    int yLeg=-1;
                    for(int y=(int)s.spring()+1;y<s.spring()+s.wall();y++)
                        if(softBand(lx,y,lz,d.seed())<.42){yLeg=y;break;}
                    if(yLeg>0)check(AeolianCarveField.sculpt(lx,yLeg,lz,.46)>0,"拱腿硬岩带必须实体");
                    archVerified++;
                }
                // 蘑菇石几何：头颈比、颈实、帽实、帽檐下方悬空、帽檐实体。
                for(var s:mushes.subList(0,Math.min(6,mushes.size()))) {
                    int g=(int)s.ground();
                    check(s.rc()/s.rn()>=2.5,"蘑菇头至少 2.5 倍颈宽");
                    check(AeolianCarveField.sculpt(s.cx(),g+(int)(s.hn()/2),s.cz(),.46)>0,"蘑菇颈必须实体");
                    check(AeolianCarveField.sculpt(s.cx(),g+(int)s.hn()+(int)s.tc()-1,s.cz(),.46)>0,"蘑菇帽必须实体");
                    int rx=s.cx()+(int)Math.round(s.rc()-1);
                    check(AeolianCarveField.sculpt(rx,g+(int)s.hn()-2,s.cz(),.46)<0,"蘑菇帽檐下方必须悬空");
                    check(AeolianCarveField.sculpt(rx,g+(int)s.hn()+1,s.cz(),.46)>0,"蘑菇帽檐必须实体");
                    mushVerified++;
                }
                // 层理凹槽：找崖面列（+x 6 格内地面降 ≥12），逐高度追到崖面后 1–2 格，
                // 软岩带掏空、硬岩带保留（凹槽只发育在近崖 2–4 格，岩体内部不动）。
                long softCut=0,hardKeep=0,interiorKeep=0;
                int reach=(int)(d.radius()*.9);
                outer:
                for(int z=d.z()-reach;z<=d.z()+reach;z+=24)for(int x=d.x()-reach;x<=d.x()+reach;x+=24) {
                    if(zones.dominant(x,z)!=d || d.weight(x,z)<.6 || d.corridor(x,z)<.4)continue;
                    double h0=70+zones.lift(x,z,0);
                    if(h0-(70+zones.lift(x+6,z,0))<12)continue;
                    if(AeolianStructures.activeAt(x-1,z,d,zones))continue;
                    for(int y=(int)h0-8;y>h0-40;y--) {
                        // 崖面位置：首个地面低于 y 的列；采样点取崖后 1 格。
                        int xf=x;
                        while(xf<x+10 && 70+zones.lift(xf,z,0)>=y)xf++;
                        int sx=xf-1;
                        if(AeolianStructures.activeAt(sx,z,d,zones))continue;
                        double soft=softBand(sx,y,z,d.seed());
                        double out=AeolianCarveField.sculpt(sx,y,z,.46);
                        if(soft>.85 && out<0)softCut++;
                        if(soft<.35 && out==.46)hardKeep++;
                        // 岩体内部（距崖 ≥12 格）软岩带也必须保留，证明凹槽不穿心。
                        if(!AeolianStructures.activeAt(x-12,z,d,zones)) {
                            double in=AeolianCarveField.sculpt(x-12,y,z,.46);
                            if(soft>.85 && in==.46)interiorKeep++;
                        }
                    }
                    if(softCut>=3 && hardKeep>=3 && interiorKeep>=3)break outer;
                }
                check(softCut>=3,"软岩带应形成连续凹槽："+softCut);
                check(hardKeep>=3,"硬岩带应保留成檐口："+hardKeep);
                check(interiorKeep>=3,"岩体内部软岩带不得被掏穿："+interiorKeep);
                System.out.printf("seed %d: 凹槽采样 软掏%d 硬留%d 内部保留%d%n",seed,softCut,hardKeep,interiorKeep);
                // 圆丘群：走廊外新增圆丘；走廊中央形态不变。先算关闭侧再算开启侧（crest 读 active）。
                var pOff=new Properties();
                AeolianMesaCheck.previous().write(pOff);
                pOff.setProperty("aeolianStructures","false");
                var off=settings(geo,TerrainOptions.read(pOff,false),seed);
                var dOff=off.planet().zones().aeolian().getFirst();
                check(dOff.x()==d.x() && dOff.z()==d.z(),"开关不得改变选址");
                AtlasSettings.active=off;
                double[] offCrest=new double[4096];
                int[] xs=new int[4096],zs=new int[4096];
                int n=0;
                for(int z=d.z()-reach;z<=d.z()+reach;z+=16)for(int x=d.x()-reach;x<=d.x()+reach;x+=16) {
                    if(n>=4096)break;
                    xs[n]=x;zs[n]=z;offCrest[n]=dOff.crest(x,z);n++;
                }
                AtlasSettings.active=on;
                long butte=0,corridorSame=0,corridorN=0;
                for(int i=0;i<n;i++) {
                    int x=xs[i],z=zs[i];
                    double cor=d.corridor(x,z);
                    if(cor<.08) {
                        corridorN++;
                        if(d.crest(x,z)==offCrest[i])corridorSame++;
                    } else if(cor>.5 && d.weight(x,z)>.5 && offCrest[i]<2 && d.crest(x,z)>3)butte++;
                }
                check(butte>0,"走廊外应生成圆丘群");
                check(corridorSame==corridorN,"走廊中央不得侵入圆丘");
                // 关闭结构层：蘑菇帽顶（高于旧地表）必须逐点透传，证明结构密度完全门控。
                AtlasSettings.active=off;
                for(var s:mushes.subList(0,Math.min(6,mushes.size()))) {
                    int g=(int)s.ground();
                    check(AeolianCarveField.sculpt(s.cx(),g+(int)s.hn()+(int)s.tc()-1,s.cz(),.46)==.46,
                            "关闭结构层蘑菇帽必须透传");
                }
                // 足迹外逐点等价。
                AtlasSettings.active=on;
                for(int k=0;k<16;k++) {
                    double ang=Math.TAU*k/16,ca=Math.cos(ang),sa=Math.sin(ang);
                    int ox=d.x()+(int)Math.round(1.12*d.radius()*1.35*ca*d.cos()-0.92*d.radius()*1.35*sa*d.sin());
                    int oz=d.z()+(int)Math.round(1.12*d.radius()*1.35*ca*d.sin()+0.92*d.radius()*1.35*sa*d.cos());
                    check(d.weight(ox,oz)==0,"等价采样点须在足迹外");
                    for(int y:new int[]{70,110,160}) {
                        double probe=.001*ox+.002*y+.003*oz;
                        check(AeolianCarveField.sculpt(ox,y,oz,probe)==probe,"足迹外密度必须逐点等价");
                    }
                }
                // 确定性：同种子场地重建一致。
                var again=AeolianStructures.debugSites(d,zones);
                check(again.size()==sites.size(),"场地数量必须可复现");
            }
            check(archTotal>=4,"两个世界拱门场地过少："+archTotal);
            check(mushTotal>=4,"两个世界蘑菇石场地过少："+mushTotal);
            check(archVerified>=4 && mushVerified>=4,"几何验证样本过少");
            System.out.printf("总计: 拱门%d（验证%d） 蘑菇石%d（验证%d）%n",archTotal,archVerified,mushTotal,mushVerified);
            System.out.println("AeolianStructureCheck 通过");
        } finally {
            AtlasSettings.active=saved;
        }
    }
}