package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.103 每个山组只算一次支谷来水与下游岩槛。使用实地扇面、坡向和种子，旧版山组不创建本对象。
 * CascadeValley 用同一份参数求岸坡和水面。三条徒步通道不随水量移动。
 */
record ValleyRunoff(double left,double right,double shelf,double share) {
    static ValleyRunoff plan(Site s,ReliefZones zones,ValleyFan fan) {
        // 约 12–21 格的短岩台让第一道水帘流进浅槽，再由外唇落到深潭。
        // 第二落差占总量的 55–73%，两段之和保持原本的下游高度。
        return new ValleyRunoff(supply(s,zones,fan,-1),supply(s,zones,fan,1),
                16.5+4.5*Planet.point(5,1,s.seed()^10301),.64+.09*Planet.point(6,1,s.seed()^10301));
    }

    private static double supply(Site s,ReliefZones zones,ValleyFan fan,int side) {
        // 估计两侧冰斗的积雪补给。取谷头三个位置的背阴度和盆地权重（此时出水路线还未初始化），
        // 叠加与山组同种子的局部降水差异。这里只近似常流条件，不做逐方块水文模拟。
        double catchment=0;
        for(int j=-1;j<=1;j++) {
            double u=-695*fan.scale(),v=(side*1110+168*j)*fan.scale();
            int x=s.x()+fan.project(u,v,s.dx(),-s.dz());
            int z=s.z()+fan.project(u,v,s.dz(),s.dx());
            catchment+=(.52-zones.aspect(x,z))*.21+.12*zones.basin(x,z);
        }
        double rain=s.noise(-.76,side*1.18,10302);
        return .76*rain+catchment/3+.24*(fan.scale()-.77);
    }

    boolean wet(int arm) {return arm==0 || (arm<0?left:right)>0;}
    int count() {return 1+(wet(-1)?1:0)+(wet(1)?1:0);}

    double width(Site s,double a,int arm,double old) {
        // 支谷按实际来水量收窄。汇合前切回同一断面，避免近邻河心互换时突然收口。
        double volume=arm==0?1:.62+.28*Math.clamp(arm<0?left:right,0,1);
        double merge=fade(a,1080,1380);
        double downstream=1-(3-count())*.105*fade(a,1250,2160);
        double scale=(volume+merge*(1-volume))*downstream;
        // 约 50–160 格一次的浅滩和深槽，汇流期三支共用一份扰动。
        double cross=arm*(1-merge);
        double grain=.17*s.noise(a/97,cross,10303)+.09*s.noise(a/37,cross,10304);
        return Math.max(8,old*scale*(1+grain));
    }

    // 两道唇线的间距沿横向变化。只依赖固定横坐标，岸坡剖面和水帘反算不会错开。
    double bench(Site s,double b) {
        double span=shelf+3.5*s.noise(b/23,0,10305)+1.7*s.noise(b/9,0,10306);
        if(!s.valleyScale().passes())return span;
        // alpha.105 外唇两翼向潭面伸出，主帘退入深处。小山组留四格实宽，
        // 斜向取整后也要能分辨两帘之间的浅槽。不能用随顺流距离摆动的河心。
        var r=s.divide();
        double side=b-r.center(s,CascadeValley.FINAL,0);
        double wing=fade(Math.abs(side),21,65)*(1-fade(Math.abs(side),84,135));
        double reach=(side<0)==(left>right)?15:7;
        return Math.max(4/r.scale(),span+wing*reach);
    }

    // alpha.105 主帘在高岩槛下长落，侧帘先落入更低的岩池。只在分流岩带
    // 过渡，保持同一股水横向平整。两级合计不变，河床、湿岩和水柱共用此比例。
    double lowerShare(Site s,double b) {
        if(!s.valleyScale().passes())return share;
        var r=s.divide();
        double side=b-r.center(s,CascadeValley.FINAL,0);
        double main=.80+.4*(share-.64);
        double wing=(side<0)==(left>right)?.49:.62;
        return main+(wing-main)*fade(Math.abs(side),28,48);
    }

    // alpha.105 两段分汊共用横断面水位。副槽先从主河内分离，再平顺地回到主河。
    // 岛心始终偏离主线，窄支流和瀑布上下的消能潭不额外开槽。
    double braid(Site s,double a,double d,double width,double bank) {
        double side=left>right?-1:1;
        boolean upper=a<2500;
        double t=(a-(upper?2275:2875))/(upper?95:136);
        if(Math.abs(t)>=1 || width<=22)return bank;
        double split=(1-t*t)*(1-t*t)*fade(width,22,29);
        double lateral=d*(upper?side:-side);
        double noise=s.noise(a/42,side,10503);
        double offset=width*(.48+1.17*split)+4*noise;
        double branch=Math.abs(lateral-offset)/(width*(.42+.08*noise));
        double channel=Math.min(bank,branch);
        double bar=1-fade(Math.abs(lateral-.54*offset),.065*width,.39*width);
        double island=1.64*bar*fade(split,.28,.83);
        return Math.max(bank+(channel-bank)*fade(split,0,.32),island);
    }

    double channel(Site s,double d,double broad,double rock) {
        // 岩嘴在水量充足的一侧留下副槽。主槽即使在最窄的谷组也要留数格连续水面。
        double scale=.72+.1*count();
        double main=Math.abs(d)/(scale*(28+5*broad+4*rock));
        double supply=d<0?left:right;
        // alpha.105 两条支谷都干涸时，从上潭较湿一岸的低缺口溢出一帘窄水。
        // 从同一上潭取水，随崖面裂隙稍偏，退入消能潭后自然消失，不接通干谷。
        if(s.valleyScale().passes() && count()==1 && (d<0)==(left>right)) {
            double crack=48+4*rock+2*s.noise(d/15,0,10507);
            return Math.min(main,Math.abs(Math.abs(d)-crack)/(6.5+1.1*broad));
        }
        if(supply<=0)return main;
        double distance=59+12*supply+3*s.noise(d/41,0,10307);
        double secondary=Math.abs(Math.abs(d)-distance)/(11+6*supply+2*broad+2*rock);
        return Math.min(main,secondary);
    }

    // alpha.103 槽内一条偏向岸边的硬岩肋，在两级瀑口宽窄不同，切出不等宽的水帘。
    // 河心四格不动。岩肋在小潭内退入水下，避免把水帘下方又封成一道坝。
    double ledge(Site s,double first,double second,double d,double bank) {
        if(bank>=1.9 || Math.abs(d)<4 || Math.abs(d)>101)return bank;
        double side=left>right?-1:1;
        double along=fade(first,-40,-6)*(1-fade(second,6,38));
        double crag=s.noise(first/13,d/7,10318);
        double offset=12.4+2.6*Math.sin(first/9)+1.7*crag;
        double width=5.8+1.3*crag+2*fade(first,0,shelf);
        double divide=1-fade(Math.abs(side*d-offset),1.4,width);
        double tooth=1-fade(Math.abs(side*d+19+4*crag),1,8);
        double bar=1.83*divide+1.35*tooth*fade(first,-9,9);
        double shelter=fade(Math.abs(d),4,8);
        bank=Math.max(bank,along*bar*shelter);
        // 外缘水舌绕过岩趾，潭边散落的石滩避开下落水柱。
        double rim=fade(second,7,19)*(1-fade(second,34,65));
        double toes=fade(crag+.33*s.noise(second/6,d/5,10319),.13,.75);
        return Math.max(bank,1.84*rim*toes*fade(Math.abs(d),9,23));
    }

    // 横向伸进深潭的岩趾。保住正冲水帘的深水区，只把已存在的岸坡推入水边。
    double shoal(Site s,double run,double d,double bank) {
        double flood=fade(run,18,41)*(1-fade(run,93,139));
        if(flood==0 || bank<.39 || bank>1.5)return bank;
        double bar=s.noise(run/16,d/10,10308)+.46*s.noise(run/7,d/5,10309);
        return bank+flood*fade(bank,.39,.72)*(1-fade(bank,1.09,1.5))*.46*fade(bar,.12,.86);
    }
}
