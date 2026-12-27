package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.78 在同一条高原山脊内下切宽底山谷。选址时只保留当地两个台面高程和出山坡起点。
 * u 沿谷下行，v 横穿山脊。地表、地球仪与岸边植被复用同一横断面。
 */
record ValleyRelief(double back,double lip,double start,Flank spurs,AlpineDivide divide,AlpineMassif massif,int wrap) {
    interface Flank {
        double top(Site site,double u,double v);
    }

    // 山口之前保留一段与高原等高的谷底，出山后与原冲积扇和干岸对接。
    static final int HEAD=-980, BREAK=-330, PLAIN=285;

    static ValleyRelief plan(Site s,ReliefZones zones) {
        // 维护提示：这里按存档选择地形算法。旧版支脉和排山是独立方案，不能和新山系重复累加。
        if(s.divided()) {
            var divide=AlpineDivide.plan(s,zones);
            // alpha.84 每座山只按谷道排一次大小峰。逐列采样不再搜索邻峰或反复计算谷头。
            // alpha.105 只给跨经线的山组记录另一侧偏移量，避免非环绕世界沿整幅地图重复山群。
            int shift=s.valleyScale().passes() && Math.abs(s.x())+5400*divide.scale()>=2*zones.pole()
                    ? -Integer.signum(s.x())*4*zones.pole():0;
            return new ValleyRelief(divide.table(),divide.head(),0,null,divide,
                    s.massifs()?AlpineMassif.plan(s,divide):null,shift);
        }
        double back=level(s,zones,HEAD),lip=level(s,zones,BREAK);
        // 中央匀坡占折算坡长的 85%。手动抬高台面时向上游借长度，不侵入低地水道。
        double start=Math.min(BREAK,PLAIN-(lip-TerrainScale.FOOT)/.78);
        if(start<BREAK)lip=level(s,zones,start);
        Flank spurs=null;
        if(s.valleyScale().ranges())spurs=ValleyRanges.plan(s,zones.options().mountain());
        else if(s.valleyScale().spurs())spurs=ValleySpurs.plan(s,zones.options().mountain(),lip);
        return new ValleyRelief(back,lip,start,spurs,null,null,0);
    }

    private static double level(Site s,ReliefZones zones,double u) {
        double v=axis(s,u);
        return zones.tableSurface(s.x(u,v),s.z(u,v));
    }

    static double axis(Site s,double u) {
        // 把大弯留在山口以下。上游轻微摆动，避免沿谷方向和横切方向同时快速下降。
        return 246*(1-fade(u,-517,546))+25*s.noise(u/341,2,7601)+9*s.noise(u/176,1,7602);
    }

    // 两翼共用一条连续的山脊。面向平原的山脚展开，背面保留观景台面。
    static ReliefZones.Zone massif(Site s,double u,double v,ReliefZones.Zone old,double size) {
        // 山脚与原地形沿弧线交接。沿两个坐标轴分别淡出会在平原上留下方角。
        double radius=Math.hypot(v,.71*Math.max(0,u-140));
        double edge=fade(radius,718,1290);
        edge+=.68*edge*(1-edge)*s.noise(u/287,v/217,7808);
        double area=fade(u,-1540,-1090)*(1-fade(u,1360,1740))*(1-edge);
        double rim=56*s.noise(u/463,v/374,904);
        double table=1-fade(u+rim,-335,907);
        double crest=-290+80*s.noise(0,v/468,905)+26*s.noise(0,v/211,906);
        double width=Math.clamp(822*Math.pow(size,.26),594,1036);
        double distance=u-crest;
        double ridge=1-fade(Math.abs(distance),26,width*(distance>0?1.24:1));
        // 向远岸连续降低，给出山视线留出空间。坡脚与台缘一起收束。
        double flank=(1-.42*fade(v,-210,699))*(1-fade(Math.abs(v),620,1230));
        double spine=ridge*flank*(.985+.065*s.noise(u/349,v/282,907));
        return new ReliefZones.Zone(old.plateau()+area*(table-old.plateau()),
                old.range()+area*(spine-old.range()),old.fjord());
    }

    // 降低坡腰短波起伏，避免山脊强度衰减和台缘降坡叠出第二道陡坎。峰顶仍用原有雪脊。
    static double shoulder(Site s,int x,int z,double ridge,double strength) {
        double u=s.along(x,z),v=s.across(x,z);
        double apron=fade(u,-405,-43)*(1-fade(u,687,1030))*(1-fade(Math.abs(v),698,1170));
        if(apron==0)return ridge;
        double base=strength*(543+58*s.noise(u/366,v/251,7809));
        return ridge+.79*apron*(base-ridge);
    }

    double floor(Site s,double u) {
        double elevation=back+(lip-back)*fade(u,HEAD,start);
        double drop=MountainValley.descent((u-start)/(PLAIN-start));
        // 收坡段只保留低幅纵向起伏，行走时不会在整齐的斜面上反复遇见逆坡。
        double ripple=2.1*s.noise(u/133,1,7616)+.54*s.noise(u/47,3,7617);
        return elevation+(TerrainScale.FOOT-elevation)*drop+ripple;
    }

    // 沟槽大致顺着谷壁的降坡方向延伸，分叉由第二级细沟控制。坡脚沿用同一条线沉积碎石。
    static double gully(Site s,double u,double d) {
        double run=u-.31*Math.abs(d)+31*s.noise(u/228,d/285,7811);
        double tributary=s.noise(run/56,d/179,7812);
        double trunk=s.noise(run/151,d/341,7813)+.23*tributary;
        return Math.max(1-fade(Math.abs(trunk),.035,.28),
                .53*(1-fade(Math.abs(tributary),.02,.16))*(1-fade(Math.abs(trunk),.18,.65)));
    }

    static double flat(Site s,double u,double v) {
        return flatWidth(s,u,s.noise(u/219,v/179,7613),fade(u,-91,442));
    }

    private static double flatWidth(Site s,double u,double broad,double fan) {
        double width=20+(21+17*fade(u,-675,126)+8*broad)*s.valleyScale().width();
        return width+(185-width)*fan;
    }

    CliffProfile profile(Site s,double u,double v) {
        if(u<=-1330 || u>=1540 || Math.abs(v)>=1190)return null;
        double d=v-axis(s,u),side=Math.abs(d);
        double fan=fade(u,-91,442);
        double broad=s.noise(u/219,v/179,7613),fine=s.noise(u/52,v/42,7614);
        double grain=s.noise(u/12,v/10,7615);
        // 水平倍率主要改变谷底净宽。林隙与干岸在所有档位都留在谷底内。
        double width=s.valleyScale().width();
        double flat=flatWidth(s,u,broad,fan);
        double wallSpan=(d>0?416:472)*(.68+.32*width)+29*broad;
        // 谷口展宽以收短内侧谷壁为主，避免把整座外坡横向推走。
        double r=fade(side,flat,flat+wallSpan-97*fan);
        // 高度倍率只改变中间一段谷肩。两端始终以相同切线贴合谷底与未切削的主峰。
        double cut=4*r*(1-r);
        double channel=cut>0?gully(s,u,d):0;
        r+=cut*(.36*(s.valleyScale().height()-1)+.022*broad+.008*fine-.033*channel);
        // 保持河汊和林隙完整，冲积扇两翼先融入低地起伏，中央干岸最后收尾。
        double apron=Math.hypot(side,.81*Math.max(0,u-651));
        r*=1-fade(u+32*broad,194,798)*(1-fade(apron+82*broad,327,931));
        double blend=(1-r)*fade(u,-1330,HEAD)*(1-fade(u,995+75*broad,1540))
                *(1-fade(Math.abs(v),805,1190));
        if(blend<=0)return null;

        double surface=floor(s,u);
        double terrace=fade(side,19,82);
        surface+=terrace*(5.5*broad+2.3*fine+.63*grain);
        return MountainValley.banks(s,u,v,d,blend,surface,broad,fine,grain);
    }
}
