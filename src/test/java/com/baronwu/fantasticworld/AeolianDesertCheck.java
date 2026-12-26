package com.baronwu.fantasticworld;

import java.util.Properties;

/**
 * alpha.91 风蚀沙漠专项检查；alpha.93 适配多斑块选址。
 * 配置门控、气候选址、斑块间距、形态统计与关闭等价。纯数学，不启动服务器。
 */
public final class AeolianDesertCheck {
    private AeolianDesertCheck() {}
    private static void check(boolean ok,String why) {if(!ok)throw new AssertionError(why);}

    /** 旧存档语义：缺 aeolianWeight 不迁移；新世界默认开；显式 false 与非法群系值都要正确处理。 */
    static TerrainOptions previous() {
        var p=new Properties();
        TerrainOptions.DEFAULT.write(p);
        var fresh=TerrainOptions.read(p,true);
        check(fresh.aeolian().weight()==1,"新世界应默认启用风蚀沙漠");
        check(fresh.aeolianBiome().equals("aeolian"),"默认群系应为 aeolian");
        check(fresh.aeolianClimate(),"新世界应默认多斑块气候分布");
        check(fresh.aeolianErosion3d(),"新世界应默认启用真 3D 差异侵蚀");
        p.remove("aeolianErosion3d");
        check(!TerrainOptions.read(p,true).aeolianErosion3d(),"旧存档缺 aeolianErosion3d 必须关闭");
        check(TerrainOptions.read(p,false).aeolianErosion3d(),"全局缺键仍默认开 3D 侵蚀");
        p.setProperty("aeolianErosion3d","true");
        // alpha.97 结构性地貌门控：新世界默认开，旧存档缺键关，全局缺键开。
        check(fresh.aeolianStructures(),"新世界应默认启用结构性地貌");
        p.remove("aeolianStructures");
        check(!TerrainOptions.read(p,true).aeolianStructures(),"旧存档缺 aeolianStructures 必须关闭");
        check(TerrainOptions.read(p,false).aeolianStructures(),"全局缺键仍默认开结构性地貌");
        p.setProperty("aeolianStructures","true");
        p.remove("aeolianWeight");
        var old=TerrainOptions.read(p,true);
        check(old.aeolian().weight()==0,"旧存档缺键必须保持关闭");
        p.setProperty("aeolianWeight","1");
        p.remove("aeolianClimate");
        check(!TerrainOptions.read(p,true).aeolianClimate(),"旧存档缺 aeolianClimate 必须沿用单斑块");
        check(TerrainOptions.read(p,false).aeolianClimate(),"全局缺键仍默认多斑块");
        p.setProperty("aeolianClimate","true");
        p.remove("aeolianWeight");
        check(TerrainOptions.read(p,false).aeolian().weight()==1,"全局缺键仍默认开");
        p.setProperty("aeolianWeight","0");
        check(TerrainOptions.read(p,true).aeolian().weight()==0,"显式 0 关闭");
        p.setProperty("aeolianWeight","1");
        p.setProperty("aeolianBiome","badlands");
        check(TerrainOptions.read(p,true).aeolianBiome().equals("badlands"),"群系可配置为原版恶地");
        p.setProperty("aeolianBiome","forest");
        boolean threw=false;
        try{TerrainOptions.read(p,true);}catch(IllegalArgumentException e){threw=true;}
        check(threw,"非法群系值必须报错");
        check(TerrainOptions.LEGACY.aeolian().weight()==0,"LEGACY 必须关闭沙漠");
        check(!TerrainOptions.LEGACY.aeolianClimate(),"LEGACY 必须沿用单斑块");
        check(!TerrainOptions.LEGACY.aeolianErosion3d(),"LEGACY 必须关闭 3D 侵蚀");
        check(!TerrainOptions.LEGACY.aeolianStructures(),"LEGACY 必须关闭结构性地貌");
        p.setProperty("aeolianBiome","aeolian");
        return TerrainOptions.read(p,true);
    }

    public static void main(String[] args) {
        previous();
        int worlds=0,totalDeserts=0;
        long allCols=0,allFlat=0,corridorCols=0,corridorFlat=0;
        double maxLift=0,minFloor=Double.MAX_VALUE;
        for(int pole:new int[]{16000,32000}) {
            var geo=new Geography(true,pole,1,1,1,1,1,1);
            for(long seed=0;seed<4;seed++) {
                worlds++;
                var planet=Planet.create(seed,geo,TerrainOptions.DEFAULT);
                var zones=planet.zones();
                var list=zones.aeolian();
                totalDeserts+=list.size();
                check(!list.isEmpty(),"每个测试世界应至少有一片沙漠");
                double base=pole/32.*Math.pow(TerrainOptions.DEFAULT.aeolian().size(),.5);
                for(var d:list) {
                    check(Math.abs(d.z())<AeolianDesert.HOT_LAT*pole,"沙漠中心须在热带纬度");
                    check(planet.earth().margin(d.x(),d.z())>=.06,"沙漠中心须在陆地内陆");
                    check(planet.marine().influence(d.x(),d.z())<.35,"沙漠中心须远离海洋水汽");
                    var q=zones.zone(d.x(),d.z());
                    check(q.plateau()<.05 && q.range()<.05,"沙漠不得压在高原或山脊上");
                    check(d.radius()>=base*.6*.99 && d.radius()<=Math.min(pole*.1,base*1.3)*1.01,
                            "半径应在斑块缩放范围内："+d.radius());
                }
                // 斑块间距：足迹不得重度重叠。
                for(int a=0;a<list.size();a++)for(int b=a+1;b<list.size();b++) {
                    var p1=list.get(a);var p2=list.get(b);
                    check(Math.hypot(p1.x()-p2.x(),p1.z()-p2.z())>=(p1.radius()+p2.radius())*.85-1,
                            "斑块间距不足");
                }
                // 关闭等价：权重 0 的世界无沙漠。
                var pOff=new Properties();
                TerrainOptions.DEFAULT.write(pOff);
                pOff.setProperty("aeolianWeight","0");
                var off=Planet.create(seed,geo,TerrainOptions.read(pOff,false)).zones();
                check(off.aeolian().isEmpty(),"权重 0 不得选址");
                // 旧存档兼容：单斑块算法至多一片。
                var pSingle=new Properties();
                TerrainOptions.DEFAULT.write(pSingle);
                pSingle.setProperty("aeolianClimate","false");
                var single=Planet.create(seed,geo,TerrainOptions.read(pSingle,false)).zones().aeolian();
                check(single.size()<=1,"单斑块算法至多一片");
                // 首片做完整形态与等价采样，其余斑块抽查中心。
                var d=list.getFirst();
                int step=Math.max(8,(int)(d.radius()/40));
                int reach=(int)Math.ceil(d.radius()*1.15);
                double localMax=0;
                long n=0;
                double[] reliefs=new double[4096];
                int ri=0;
                for(int z=d.z()-reach;z<=d.z()+reach;z+=step)for(int x=d.x()-reach;x<=d.x()+reach;x+=step) {
                    var dom=zones.dominant(x,z);
                    double on=zones.lift(x,z,60);
                    double b=off.lift(x,z,60);
                    if(dom==null) {
                        check(on==b,"足迹外抬升必须与关闭时逐点一致");
                        continue;
                    }
                    check(Math.abs(on-Math.clamp(Math.max(b+dom.lift(x,z),Math.min(b,40)),0,900))<1e-9,
                            "足迹内抬升应等于基底加主导沙漠贡献（含沟底钳制）");
                    double lift=dom.lift(x,z);
                    maxLift=Math.max(maxLift,lift);
                    minFloor=Math.min(minFloor,on);
                    localMax=Math.max(localMax,lift);
                    double crest=dom.crest(x,z),cor=dom.corridor(x,z);
                    allCols++;
                    double lo=lift,hi=lift;
                    for(int a=-1;a<=1;a++)for(int bb=-1;bb<=1;bb++) {
                        double v=dom.lift(x+a,z+bb);
                        lo=Math.min(lo,v);hi=Math.max(hi,v);
                    }
                    if(hi-lo<=1)allFlat++;
                    if(cor<.08) {
                        corridorCols++;
                        if(Math.abs(lift)<=15)corridorFlat++;
                    }
                    if(ri<reliefs.length)reliefs[ri++]=localRelief(dom,x,z,step);
                    n++;
                }
                check(n>500,"采样点过少");
                java.util.Arrays.sort(reliefs,0,ri);
                double median=reliefs[ri/2],p95=reliefs[(int)(ri*.95)];
                System.out.printf("seed %d pole %d: %d 片沙漠，首片中心(%d,%d) 半径%.0f 起伏%.0f 局部起伏中位%.1f p95%.1f%n",
                        seed,pole,list.size(),d.x(),d.z(),d.radius(),d.relief(),median,p95);
                check(median>=6,"局部起伏中位数过低，沟壑不发育："+median);
                check(p95>=25,"局部起伏 p95 过低，残丘不显著："+p95);
                // 边缘连续性：alpha.95 边界经噪声扰动（q±0.22），取 1.15/1.35 半径保证落在足迹外，
                // 两侧自身贡献都应为 0（无悬崖环、足迹外不改地形）。
                for(int k=0;k<16;k++) {
                    double ang=Math.TAU*k/16,ca=Math.cos(ang),sa=Math.sin(ang);
                    int ix=d.x()+(int)Math.round(1.12*d.radius()*1.15*ca*d.cos()-0.92*d.radius()*1.15*sa*d.sin());
                    int iz=d.z()+(int)Math.round(1.12*d.radius()*1.15*ca*d.sin()+0.92*d.radius()*1.15*sa*d.cos());
                    int ox=d.x()+(int)Math.round(1.12*d.radius()*1.35*ca*d.cos()-0.92*d.radius()*1.35*sa*d.sin());
                    int oz=d.z()+(int)Math.round(1.12*d.radius()*1.35*ca*d.sin()+0.92*d.radius()*1.35*sa*d.cos());
                    check(d.weight(ix,iz)==0 && d.weight(ox,oz)==0,"足迹外权重必须为 0");
                    check(Math.abs(d.lift(ix,iz)-d.lift(ox,oz))<=3,"足迹边缘不得出现悬崖环");
                }
                // 其余斑块中心等价与 API。
                for(var other:list) {
                    double on=zones.lift(other.x(),other.z(),60);
                    double b=off.lift(other.x(),other.z(),60);
                    check(Math.abs(on-Math.clamp(Math.max(b+other.lift(other.x(),other.z()),Math.min(b,40)),0,900))<1e-9,
                            "斑块中心抬升公式");
                    check(BfwLandform.surfaceAt(planet,other.x(),other.z())==BfwLandform.AEOLIAN_DESERT,
                            "surfaceAt 应识别沙漠");
                }
                // 确定性：同种子重建斑块一致。
                var again=Planet.create(seed,geo,TerrainOptions.DEFAULT).zones().aeolian();
                check(again.size()==list.size(),"斑块数量必须可复现");
                check(again.getFirst().x()==d.x() && again.getFirst().z()==d.z(),"首片选址必须可复现");
            }
        }
        System.out.printf("worlds=%d deserts=%d（平均 %.1f 片/世界）全列平顶率%.1f%% 走廊平坦率%.1f%% 最大贡献%.1f 最低抬升%.1f%n",
                worlds,totalDeserts,(double)totalDeserts/worlds,100.*allFlat/Math.max(1,allCols),
                100.*corridorFlat/Math.max(1,corridorCols),maxLift,minFloor);
        check(totalDeserts>=worlds*2,"多斑块选址平均每世界应至少 2 片");
        check(allCols>0 && allFlat*100>=allCols*30,"全列平顶率应接近参考图的 39%");
        check(corridorCols>0 && corridorFlat*100>=corridorCols*80,"走廊应基本平坦");
        check(maxLift<=460*1.5+8,"贡献超出起伏预算");
        check(minFloor>=0,"沟底抬升不得低于海平面");
        System.out.println("AeolianDesertCheck 通过");
    }

    /** step×step 窗口内的最大抬升差，近似参考图的局部起伏统计。 */
    private static double localRelief(AeolianDesert d,int x,int z,int step) {
        double lo=Double.MAX_VALUE,hi=-Double.MAX_VALUE;
        for(int a=-step/2;a<=step/2;a+=Math.max(1,step/4))for(int b=-step/2;b<=step/2;b+=Math.max(1,step/4)) {
            double v=d.lift(x+a,z+b);
            lo=Math.min(lo,v);hi=Math.max(hi,v);
        }
        return hi-lo;
    }
}