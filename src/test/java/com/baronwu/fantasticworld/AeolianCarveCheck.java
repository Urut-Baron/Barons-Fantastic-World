package com.baronwu.fantasticworld;

import java.util.ArrayList;
import java.util.Properties;

/**
 * alpha.102 保留旧世界断言，新数值剖面见 AeolianMesaCheck。
 * alpha.96 风蚀沙漠真 3D 差异侵蚀专项检查：掏蚀场存在悬空/凹槽、足迹外与关闭时逐点等价、
 * 顶部/沟底/走廊保护、确定性。纯数学采样 AeolianCarveField，不启动服务器；实际方块另由隔离服验证。
 */
public final class AeolianCarveCheck {
    private AeolianCarveCheck() {}
    private static void check(boolean ok,String why) {if(!ok)throw new AssertionError(why);}

    /** 离线连通性分析：密度场空气体素洪泛填充，统计「对向两侧都通向开放空气」的贯通分量。 */
    private static void connectivity() {
        AtlasSettings saved=AtlasSettings.active;
        try {
            var geo=new Geography(true,32000,1,1,1,1,1,1);
            var on=settings(geo,AeolianMesaCheck.previous(),0);
            AtlasSettings.active=on;
            var zones=on.planet().zones();
            var d=zones.aeolian().getFirst();
            int step=4,win=256,ystep=4;
            int throughTotal=0,compTotal=0;
            // 取 4 个偏离中心的窗口（中心是走廊），覆盖 gate≈1 的台地区。
            for(int[] off:new int[][]{{300,300},{-300,300},{300,-300},{-300,-300}}) {
                int x0=d.x()+off[0],z0=d.z()+off[1];
                int nx=win/step,nz=win/step;
                double[] h0=new double[nx*nz];
                int ymax=0;
                for(int j=0;j<nz;j++)for(int i=0;i<nx;i++) {
                    h0[j*nx+i]=70+zones.lift(x0+i*step,z0+j*step,0);
                    ymax=Math.max(ymax,(int)h0[j*nx+i]);
                }
                int ny=(ymax-66)/ystep+1;
                boolean[] air=new boolean[nx*nz*ny];
                for(int j=0;j<nz;j++)for(int i=0;i<nx;i++)for(int k=0;k<ny;k++) {
                    int y=66+k*ystep;
                    // 用实心密度上限 0.46 判定空气，与服务端实际密度一致（0.4 会把临界掏蚀误判为空气）。
                    air[(k*nx+j)*nx+i]=AeolianCarveField.sculpt(x0+i*step,y,z0+j*step,.46)<0;
                }
                // 开放空气判据：该列地表估计低于 y（洞外天空）
                var seen=new boolean[air.length];
                var queue=new int[air.length];
                int through=0,comps=0;
                var throughPts=new ArrayList<int[]>();
                for(int start=0;start<air.length;start++) {
                    if(!air[start]||seen[start])continue;
                    int tail=0;queue[tail++]=start;seen[start]=true;
                    boolean xp=false,xm=false,zp=false,zm=false;
                    int sx=x0+(start%(nx*nx)%nx)*step, sz=z0+(start%(nx*nx)/nx)*step, sy=66+(start/(nx*nx))*ystep;
                    while(tail>0) {
                        int cur=queue[--tail];
                        int k=cur/(nx*nx),rem=cur%(nx*nx),j=rem/nx,i=rem%nx;
                        int x=x0+i*step,z=z0+j*step,y=66+k*ystep;
                        // 水平四邻：若是开放空气则记录出口方向；若是场内空气则入队
                        for(int dir=0;dir<4;dir++) {
                            int ni=i+(dir==0?1:dir==1?-1:0),nj=j+(dir==2?1:dir==3?-1:0);
                            if(ni<0||ni>=nx||nj<0||nj>=nz)continue;
                            int nid=(k*nx+nj)*nx+ni;
                            if(air[nid]) {if(!seen[nid]){seen[nid]=true;queue[tail++]=nid;}}
                            else if(h0[nj*nx+ni]<y) {
                                if(dir==0)xp=true;else if(dir==1)xm=true;else if(dir==2)zp=true;else zm=true;
                            }
                        }
                    }
                    comps++;
                    if((xp&&xm)||(zp&&zm)) {through++; if(throughPts.size()<8)throughPts.add(new int[]{sx,sy,sz});}
                }
                System.out.printf("window(%d,%d): 分量%d 贯通%d%n",x0,z0,comps,through);
                for(int[] pt:throughPts)System.out.println("through point: "+java.util.Arrays.toString(pt));
                throughTotal+=through;compTotal+=comps;
            }
            System.out.printf("总计: 空气分量%d 贯通拱门分量%d%n",compTotal,throughTotal);
            check(throughTotal>0,"密度场应存在贯通拱门分量");
            System.out.println("connectivity 通过");
        } finally {AtlasSettings.active=saved;}
    }

    /** 位置相关密度探针值：任何非透传改动都会被逐点等价检查发现。 */
    private static double probe(int x,int y,int z) {return .001*x+.002*y+.003*z;}

    private static AtlasSettings settings(Geography geo,TerrainOptions opts,long seed) {
        return new AtlasSettings(1,geo,true,true,1,4,true,true,null,true,opts,null,false,false).layout(seed,opts);
    }

    public static void main(String[] args) {
        if(args.length>0 && args[0].equals("connectivity")) {connectivity(); return;}
        AtlasSettings saved=AtlasSettings.active;
        long allCarved=0,allOver=0,allSlot=0,allSamples=0;
        try {
            // 无行星布局（预览/旧世界默认）必须透传。
            AtlasSettings.active=AtlasSettings.DEFAULT;
            for(int y:new int[]{70,120,200})
                check(AeolianCarveField.sculpt(123,y,456,probe(123,y,456))==probe(123,y,456),"无行星布局必须原样透传");
            for(int pole:new int[]{16000,32000}) {
                var geo=new Geography(true,pole,1,1,1,1,1,1);
                for(long seed=0;seed<4;seed++) {
                    var on=settings(geo,AeolianMesaCheck.previous(),seed);
                    AtlasSettings.active=on;
                    var zones=on.planet().zones();
                    var list=zones.aeolian();
                    check(!list.isEmpty(),"测试世界应有沙漠");
                    var d=list.getFirst();
                    int step=12,reach=(int)(d.radius()*1.05);
                    long carved=0,over=0,slot=0,samples=0;
                    var carvedPoints=new ArrayList<int[]>();
                    for(int z=d.z()-reach;z<=d.z()+reach;z+=step)for(int x=d.x()-reach;x<=d.x()+reach;x+=step) {
                        if(zones.dominant(x,z)==null)continue;
                        double h0=70+zones.lift(x,z,0);
                        int yLo=(int)Math.max(66,h0-64),yHi=(int)(h0-2);
                        for(int y=yLo;y<=yHi;y+=6) {
                            double out=AeolianCarveField.sculpt(x,y,z,.4);
                            samples++;
                            if(out>=0)continue;
                            carved++;
                            if(carvedPoints.size()<64)carvedPoints.add(new int[]{x,y,z});
                            // 结构性悬空：掏蚀点上方仍是岩体，且距地表估计至少 8 格（排除表层坑洼误计）。
                            if(h0-y>=8) {
                                double above=AeolianCarveField.sculpt(x,y+4,z,.4);
                                double below=AeolianCarveField.sculpt(x,y-4,z,.4);
                                if(above>0)over++;
                                if(above>0 && below>0)slot++;
                            }
                        }
                        // 顶部保留与绝对下限：地表估计处与 Y65 不得掏蚀。
                        // alpha.97 结构场地列（蘑菇石颈/帽、拱门）允许密度改变，跳过顶部断言。
                        var dom=zones.dominant(x,z);
                        boolean struct=dom!=null && AeolianStructures.activeAt(x,z,dom,zones);
                        if(!struct)check(AeolianCarveField.sculpt(x,(int)h0,z,.4)==.4,"台地顶部必须保留");
                        check(AeolianCarveField.sculpt(x,65,z,.4)==.4,"Y66 以下必须保留");
                    }
                    check(samples>1000,"采样点过少");
                    check(carved>0,"首片沙漠应出现 3D 掏蚀");
                    check(over>0,"应存在真悬空（掏蚀点上方为岩体）");
                    check(slot>0,"应存在水平凹槽/拱门截面（上下均为岩体）");
                    check(carved*100<samples*50,"掏蚀不得吞掉过半岩体");
                    // 走廊中央不掏蚀（alpha.97 结构选址避开走廊中央，同样不得改变密度）。
                    for(int u=-200;u<=200;u+=100) {
                        double v=d.corridorPath(u);
                        int cx=d.x()+(int)Math.round(u*d.cos()-v*d.sin());
                        int cz=d.z()+(int)Math.round(u*d.sin()+v*d.cos());
                        if(d.corridor(cx,cz)>=.1)continue;
                        double h0=70+zones.lift(cx,cz,0);
                        for(int y=(int)Math.max(66,h0-40);y<=h0-2;y+=6)
                            check(AeolianCarveField.sculpt(cx,y,cz,.4)==.4,"走廊中央不得掏蚀");
                    }
                    // 足迹外逐点等价（1.35 半径保证落在扰动边界外）。
                    for(int k=0;k<16;k++) {
                        double ang=Math.TAU*k/16,ca=Math.cos(ang),sa=Math.sin(ang);
                        int ox=d.x()+(int)Math.round(1.12*d.radius()*1.35*ca*d.cos()-0.92*d.radius()*1.35*sa*d.sin());
                        int oz=d.z()+(int)Math.round(1.12*d.radius()*1.35*ca*d.sin()+0.92*d.radius()*1.35*sa*d.cos());
                        check(d.weight(ox,oz)==0,"等价采样点须在足迹外");
                        for(int y:new int[]{70,110,160})
                            check(AeolianCarveField.sculpt(ox,y,oz,probe(ox,y,oz))==probe(ox,y,oz),"足迹外密度必须逐点等价");
                    }
                    // 确定性：掏蚀点重算一致。
                    for(int[] pt:carvedPoints)
                        check(AeolianCarveField.sculpt(pt[0],pt[1],pt[2],.4)<0,"同种子掏蚀必须可复现");
                    // 输出前 6 个掏蚀点坐标，供隔离服逐块核对（密度场 → 实际方块）。
                    if(!carvedPoints.isEmpty()) {
                        var sb=new StringBuilder();
                        for(int i=0;i<Math.min(6,carvedPoints.size());i++)
                            sb.append(java.util.Arrays.toString(carvedPoints.get(i))).append(' ');
                        System.out.println("carved points: "+sb);
                    }
                    // 关闭门控：同一世界布局，仅 aeolianErosion3d=false，掏蚀点全部透传。
                    var pOff=new Properties();
                    AeolianMesaCheck.previous().write(pOff);
                    pOff.setProperty("aeolianErosion3d","false");
                    var off=settings(geo,TerrainOptions.read(pOff,false),seed);
                    check(off.planet().zones().aeolian().size()==list.size(),"开关不得改变选址");
                    check(off.planet().zones().aeolian().getFirst().x()==d.x(),"开关不得移动沙漠");
                    AtlasSettings.active=off;
                    for(int[] pt:carvedPoints)
                        check(AeolianCarveField.sculpt(pt[0],pt[1],pt[2],probe(pt[0],pt[1],pt[2]))==probe(pt[0],pt[1],pt[2]),
                                "关闭 3D 侵蚀必须逐点等价");
                    AtlasSettings.active=on;
                    System.out.printf("seed %d pole %d: 采样%d 掏蚀%d(%.1f%%) 悬空%d 凹槽/拱门截面%d%n",
                            seed,pole,samples,carved,100.*carved/samples,over,slot);
                    allCarved+=carved;allOver+=over;allSlot+=slot;allSamples+=samples;
                }
            }
            System.out.printf("总计: 采样%d 掏蚀%d(%.2f%%) 悬空%d 凹槽/拱门截面%d%n",
                    allSamples,allCarved,100.*allCarved/allSamples,allOver,allSlot);
            check(allOver>=8 && allSlot>=8,"8 个世界整体悬空/拱门样本过少");
            System.out.println("AeolianCarveCheck 通过");
        } finally {
            AtlasSettings.active=saved;
        }
    }
}
