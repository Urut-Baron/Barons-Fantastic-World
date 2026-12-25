package com.baronwu.fantasticworld;

import java.util.Properties;

/**
 * alpha.91 风蚀沙漠专项检查：配置门控、选址气候、面积比例、形态统计与关闭等价。
 * 纯数学历遍 Planet/ReliefZones/AeolianDesert，不启动服务器；运行方式见 build.gradle 的 runAeolianDesertCheck。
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
        p.remove("aeolianWeight");
        var old=TerrainOptions.read(p,true);
        check(old.aeolian().weight()==0,"旧存档缺键必须保持关闭");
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
        // 旧式六参构造（LEGACY 与旧检查基准）不得引入沙漠。
        check(TerrainOptions.LEGACY.aeolian().weight()==0,"LEGACY 必须关闭沙漠");
        p.setProperty("aeolianBiome","aeolian");
        return TerrainOptions.read(p,true);
    }

    public static void main(String[] args) {
        previous();
        int worlds=0, found=0;
        long flatTops=0, crestCols=0, corridorCols=0, corridorFlat=0, allCols=0, allFlat=0;
        double maxLift=0, minFloor=Double.MAX_VALUE;
        double radiusRatioSum=0;
        for(int pole:new int[]{16000,32000}) {
            var geo=new Geography(true,pole,1,1,1,1,1,1);
            for(long seed=0;seed<4;seed++) {
                worlds++;
                var planet=Planet.create(seed,geo,TerrainOptions.DEFAULT);
                var zones=planet.zones();
                var d=zones.aeolian();
                if(d==null)continue;
                found++;
                // 选址必须落在炎热、干旱、内陆低地。
                check(Math.abs(d.z())<AeolianDesert.HOT_LAT*pole,"沙漠中心须在热带纬度");
                check(planet.earth().margin(d.x(),d.z())>=.06,"沙漠中心须在陆地内陆");
                check(planet.marine().influence(d.x(),d.z())<.55,"沙漠中心须远离海洋水汽");
                var q=zones.zone(d.x(),d.z());
                check(q.plateau()<.05 && q.range()<.05,"沙漠不得压在高原或山脊上");
                // 面积比例：默认半径 = 最大高原目标面积的 1/5 换算（上限未触发时）。
                int target=0;
                for(var c:zones.centers())target=Math.max(target,c.target());
                if(target>0) {
                    double expect=Math.min(Math.sqrt(target/(5*Math.PI))*(pole/64.),pole*.22);
                    double ratio=d.radius()/expect;
                    radiusRatioSum+=ratio;
                    check(ratio>.98 && ratio<1.02,"半径应等于高原面积的 1/5："+ratio);
                }
                // 关闭等价：权重 0 的世界无沙漠，且足迹外抬升逐点一致；足迹内差值恰为沙漠贡献。
                var pOff=new Properties();
                TerrainOptions.DEFAULT.write(pOff);
                pOff.setProperty("aeolianWeight","0");
                var off=Planet.create(seed,geo,TerrainOptions.read(pOff,false)).zones();
                check(off.aeolian()==null,"权重 0 不得选址");
                int step=Math.max(8,(int)(d.radius()/40));
                int reach=(int)Math.ceil(d.radius()*1.15);
                double localMax=0;
                long n=0;
                double[] reliefs=new double[4096];
                int ri=0;
                for(int z=d.z()-reach;z<=d.z()+reach;z+=step)for(int x=d.x()-reach;x<=d.x()+reach;x+=step) {
                    double w=d.weight(x,z);
                    double on=zones.lift(x,z,60), base=off.lift(x,z,60);
                    if(w<=0) {
                        check(on==base,"足迹外抬升必须与关闭时逐点一致");
                        continue;
                    }
                    check(Math.abs(on-Math.clamp(Math.max(base+d.lift(x,z),Math.min(base,40)),0,900))<1e-9,
                            "足迹内抬升应等于基底加沙漠贡献（含沟底钳制）");
                    double lift=d.lift(x,z);
                    maxLift=Math.max(maxLift,lift);
                    minFloor=Math.min(minFloor,on);
                    localMax=Math.max(localMax,lift);
                    double crest=d.crest(x,z), cor=d.corridor(x,z);
                    // 与参考图同口径：全部足迹列中 3×3 邻域高差 ≤1 的比例（参考图 39.3%）。
                    allCols++;
                    double lo=lift,hi=lift;
                    for(int a=-1;a<=1;a++)for(int b=-1;b<=1;b++) {
                        double v=d.lift(x+a,z+b);
                        lo=Math.min(lo,v);hi=Math.max(hi,v);
                    }
                    if(hi-lo<=1)allFlat++;
                    if(crest>d.relief()*.6) {
                        crestCols++;
                        if(hi-lo<=2)flatTops++;
                    }
                    if(cor<.08) {
                        corridorCols++;
                        // 走廊中心允许 4% 残丘形成的小丘；其余应为平缓沙地。
                        if(Math.abs(lift)<=15)corridorFlat++;
                    }
                    if(ri<reliefs.length)reliefs[ri++]=localRelief(d,x,z,step);
                    n++;
                }
                check(n>500,"采样点过少");
                // 边缘连续性：跨越足迹边界两侧抬升差 ≤3，杜绝悬崖环。
                for(int k=0;k<16;k++) {
                    double ang=Math.TAU*k/16, ca=Math.cos(ang), sa=Math.sin(ang);
                    int ix=d.x()+(int)Math.round(1.12*d.radius()*.99*ca*d.cos()-0.92*d.radius()*.99*sa*d.sin());
                    int iz=d.z()+(int)Math.round(1.12*d.radius()*.99*ca*d.sin()+0.92*d.radius()*.99*sa*d.cos());
                    int ox=d.x()+(int)Math.round(1.12*d.radius()*1.01*ca*d.cos()-0.92*d.radius()*1.01*sa*d.sin());
                    int oz=d.z()+(int)Math.round(1.12*d.radius()*1.01*ca*d.sin()+0.92*d.radius()*1.01*sa*d.cos());
                    check(Math.abs(zones.lift(ix,iz,60)-off.lift(ox,oz,60))<=3,"足迹边缘不得出现悬崖环");
                }
                java.util.Arrays.sort(reliefs,0,ri);
                double median=reliefs[ri/2], p95=reliefs[(int)(ri*.95)];
                System.out.printf("seed %d pole %d: 中心(%d,%d) 半径%.0f 起伏%.0f 采样%d 局部起伏中位%.1f p95%.1f 最大贡献%.1f%n",
                        seed,pole,d.x(),d.z(),d.radius(),d.relief(),n,median,p95,localMax);
                check(median>=6,"局部起伏中位数过低，沟壑不发育："+median);
                check(p95>=25,"局部起伏 p95 过低，残丘不显著："+p95);
                // 确定性：同种子重建逐点一致。
                var again=Planet.create(seed,geo,TerrainOptions.DEFAULT).zones().aeolian();
                check(again.x()==d.x() && again.z()==d.z() && again.radius()==d.radius(),"选址必须可复现");
                check(d.lift(d.x()+37,d.z()-53)==again.lift(d.x()+37,d.z()-53),"形态必须可复现");
                // 公共 API：足迹中心应返回 AEOLIAN_DESERT。
                check(BfwLandform.surfaceAt(planet,d.x(),d.z())==BfwLandform.AEOLIAN_DESERT,"surfaceAt 应识别沙漠");
            }
        }
        System.out.printf(" worlds=%d found=%d 半径比均值%.3f 全列平顶率%.1f%% 丘顶列%d 走廊平坦率%.1f%% 最大贡献%.1f 最低抬升%.1f%n",
                worlds,found,radiusRatioSum/Math.max(1,found),100.*allFlat/Math.max(1,allCols),crestCols,
                100.*corridorFlat/Math.max(1,corridorCols),maxLift,minFloor);
        check(found>=worlds/2,"至少一半世界应找到合适沙漠选址");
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