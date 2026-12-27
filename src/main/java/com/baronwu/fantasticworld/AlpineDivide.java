package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.81 一条弧形分水岭和向外展开的三条谷地。选址时按陆地余量等比缩放平面。
 * 地图、地表、融水和小径用同一局部坐标。对外坐标以格为单位，内部用完整山组的距离。
 */
record AlpineDivide(double scale,double table,double head,double rise,double width,double phase,ValleyFan fan,AlpineRim rim,ValleyRunoff runoff) {
    // 谷头与台面同高。坡长约为默认落差的六倍，坡尾另留一段低丘接原版地形。
    static final int PLAIN=3280, FALL=1360, LAKE=-2560;

    static AlpineDivide plan(Site s,ReliefZones zones) {
        double k=s.length()/4300;
        var m=zones.options().mountain();
        double table=zones.tableSurface(s.x(k*LAKE,0),s.z(k*LAKE,0));
        double head=zones.tableSurface(s.x(0,0),s.z(0,0));
        // 较窄大陆稍降低相对峰高，避免只缩短水平距离而把山坡立起来。
        var fan=ValleyFan.plan(s,k);
        return new AlpineDivide(k,table,head,Math.min(1,m.weight())*m.height()*(.62+.38*k),
                Math.pow(m.size(),.17),Math.PI*Planet.point(1,2,s.seed()^8100),fan,
                s.rim()?AlpineRim.plan(s,fan,zones.edge()):null,
                // alpha.103 谷线仍供山脊和步道定位，沿谷有无流水单独规划。
                s.crests() && s.valleyScale().runoff()?ValleyRunoff.plan(s,zones,fan):null);
    }

    // 维护提示：内部快速返回满权重的区域必须完全落在各边缘渐变区以内，否则山脚会出现直切面。
    private double envelope(Site s,double a,double b) {
        // 高原端沿弧形山脊收边。低地向外摊开，四角先接回本地地形，避免矩形的高台。
        double side=Math.abs(b);
        // 只有四周的渐变都必然为 1 时才提前返回。特别要避开台面两角和冲积扇外侧。
        if(fan!=null) {
            // alpha.83 扇缘的支脊交错伸入平原，先在两翼还给当地丘陵。河床和雪鞍始终在完整区内。
            if(a>=-2330 && a<=3160 && side<1400)return 1;
            double rim=fade(side,570,2680);
            double drift=s.noise(a/683,b/462,8320);
            double toes=s.noise(a/406,b/219,8321);
            double back=fade(a,-3400+rim*256,-2985+rim*(493+139*drift));
            double front=1-fade(a,3400-rim*(486+164*toes),4180+103*drift-rim*(237+180*toes));
            double sideIn=1970+158*drift-370*fade(a,1220,3000);
            double edge=1-fade(side,sideIn,2940+155*drift+42*toes);
            if(s.watersheds()) {
                // 收回谷地的外围，不截断三条水道、汇流潭或谷口步道。山脊一侧保持原有边缘。
                double margin=fade(a,70,1660)*fade(side,735,1540);
                edge*=1-margin*fade(side,1520+123*toes,2380+114*drift);
            }
            return back*front*edge;
        }
        if(a>=-2350 && a<=3240 && side<1810)return 1;
        double rim=fade(side,620,2750);
        double drift=s.noise(a/696,b/532,8122);
        double end=fade(a,-3400,-2985+rim*(491+133*drift));
        double foot=1-fade(a,3440-193*rim,4240+56*drift);
        double outer=1-fade(side,1970+149*drift,3030+112*drift);
        return end*foot*outer;
    }

    // 弧脊绕向高原两侧，长波改变脊线走向。谷头在脊线前方，支谷不把主脊切断。
    static double arc(double b) {return -1050-.000093*b*b;}
    double spine(Site s,double b) {
        return arc(b)+106*s.noise(b/653,0,8101)+39*s.noise(b/243,0,8102);
    }

    ReliefZones.Zone zone(Site s,double u,double v,ReliefZones.Zone old) {
        double a=u/scale,b=v/scale,w=envelope(s,a,b);
        double table=1-MountainValley.descent(a/PLAIN);
        double crest=(1-fade(Math.abs(a-spine(s,b)),0,1050*width))*(1-fade(Math.abs(b),1880,2940));
        if(rim!=null) {
            // 两翼逐步交还台缘，局部山组不能把已有的主脊压成两段独立小峰。
            crest=Math.max(crest,.81*rim.shoulder(s,this,a,b));
            crest=Math.max(crest,old.range()*fade(Math.abs(b),1550,2250));
        }
        return new ReliefZones.Zone(old.plateau()+w*(table-old.plateau()),
                old.range()+w*(crest-old.range()),old.fjord());
    }

    // 三条谷线在迎山的一端较近。每条有自己的大弯和支沟，出山后向两侧散开。
    double center(Site s,double a,int arm) {
        if(s.cascading() && arm!=0) {
            double mid=center(s,a,0);
            double join=fade(a,arm<0?790:1160,arm<0?1850:2200);
            if(join==1)return mid;
            // 在逐渐收拢的两岸各留一道不等长的河曲，汇口前消除横向偏移。
            double bend=83*Math.sin(a/152+phase+arm*2.7)+47*s.noise(a/231,arm,8217);
            double outer=separate(s,a,arm)+bend*fade(a,-315,240);
            if(s.watersheds() && a>0) {
                outer+=RiverPlain.bend(s,a,phase+arm*2.3);
                // 离扇缘至少留一个完整河湾的宽度，否则急弯会被原地形截断。
                double excess=Math.abs(outer)-1240;
                if(excess>0)outer-=arm*fade(a,0,220)*(excess-142*Math.tanh(excess/142));
            }
            return mid+(outer-mid)*(1-join);
        }
        // 水帘在局部坐标内垂直下落，瀑唇附近暂时收住横向漂移，避免边汊错开。
        if(s.cascading()) {
            double offset=a-CascadeValley.FINAL;
            // alpha.105 内凹瀑唇向上游延伸，整段岩槛的河心不横移，出潭后再恢复弯曲。
            a=CascadeValley.FINAL+offset*(s.valleyScale().passes()?fade(Math.abs(offset),66,181):fade(Math.abs(offset),25,127));
        }
        double axis=separate(s,a,arm);
        if(s.watersheds() && a>0)axis+=RiverPlain.bend(s,a,phase);
        return axis;
    }

    private double separate(Site s,double a,int arm) {
        double angle=a/(348+36*arm)+phase+arm*1.7;
        return arm*(1110+362*fade(a,0,3100))+139*Math.sin(angle)
                +59*s.noise(a/405,arm,8103)+22*s.noise(a/164,arm,8104);
    }

    int arm(Site s,double a,double b) {
        double mid=center(s,a,0);
        int sign=b<mid?-1:1;
        return Math.abs(b-mid)<Math.abs(b-center(s,a,sign))?0:sign;
    }

    double axis(Site s,double u,int arm) {return scale*center(s,u/scale,arm);}

    // 小径始终在河岸以上。弯道处留出林隙，小径本身只露出几格宽的土石。
    double trail(Site s,double u,int arm) {
        double a=u/scale;
        if(s.cascading())return scale*CascadeValley.trail(this,s,a,arm);
        // 绕开主谷湖口的侵蚀边坡，缩小版山组也能保住干岸。
        double shore=arm==0?109+39*fade(a,855,1140)*(1-fade(a,1350,1640)):35;
        return axis(s,u,arm)+scale*(shore+15*s.noise(a/137,arm,8105)
                +5*s.noise(a/56,arm,8106));
    }

    double trailDistance(Site s,double u,double v) {
        if(s.cascading())return Math.min(Math.abs(v-trail(s,u,0)),
                Math.min(Math.abs(v-trail(s,u,-1)),Math.abs(v-trail(s,u,1))));
        return Math.abs(v-trail(s,u,arm(s,u/scale,v/scale)));
    }

    boolean clearing(Site s,double u,double v) {
        return u>=-90*scale && u<=3440*scale && trailDistance(s,u,v)<7+2*s.noise(u/65,v/50,8107);
    }

    double meadow(Site s,double u,double v) {
        double a=u/scale,b=v/scale;
        if(a< -450 || a>3860)return 0;
        double d=Math.abs(b-center(s,a,arm(s,a,b)));
        return fade(a,-450,-52)*(1-fade(a,3370,3860))*(1-fade(d,184,610));
    }

    double grade(double a,int arm) {
        // 各侧谷的下行节奏略有差异。相同的台面起点和低地终点避免在边缘留下台阶。
        double t=a/PLAIN;
        t+=arm*.037*Math.sin(Math.TAU*Math.clamp(t,0,1));
        return head+(91-head)*MountainValley.descent(t);
    }

    private double crown(Site s,double a,double b) {
        double axis=spine(s,b),delta=a-axis;
        // alpha.84 此处决定山谷内的最终高度。核心区不再经过 MountainSurface 的旧版峰肩切削。
        if(s.massifs())return s.relief().massif().lift(s,this,a,b,axis);
        double rib=b+delta*.26+46*s.noise(a/290,b/370,8108);
        double knuckle=1-Math.abs(s.noise(rib/305,a/586,8109));
        double broken=Math.abs(s.noise(rib/119,a/278,8110));
        // 脊顶的高鞍保留约七成山高。越靠近台面，冲沟与支棱一起减弱。
        double cap=410+164*knuckle+62*s.noise(b/635,0,8111)-57*broken;
        // 主脊上留一条宽缓的雪鞍。脊顶各峰共用缓变的脊高，不叠加短波陡坎。
        // 维护提示：这部分支撑相邻峰之间的高鞍部。增强峰谷反差时保留连续脊背，避免两峰之间直接跌回高原。
        double crest=520+71*Math.cos(b/228+phase)+47*s.noise(b/465,0,8121);
        if(s.cascading()) {
            // alpha.82 在原弧形高鞍的两侧叠加斜向峰棱。半波约 420 格，峰间仍可沿鞍背穿行。
            double draft=b+.19*delta+71*s.noise(b/315,delta/372,8212);
            double tooth=Math.abs(Math.sin(draft/137+phase));
            double summit=(1-tooth)*(1-tooth);
            double line=delta-133-50*Math.sin(b/242+phase);
            double relief=201+69*s.noise(b/520,0,8218);
            double apex=(1-fade(Math.abs(line),0,475))*(relief*summit-34*tooth);
            // 最高点略偏向谷侧，高鞍背后仍有一条能横穿山脊的缓线。
            crest+=.19*apex+18*Math.cos(draft/72+phase);
            // alpha.83 扇内侧的弧长随山组缩短。只压缩鞍背的短波起伏，保留前方峰尖。
            if(fan!=null)crest=520+(crest-520)*scale;
            cap+=apex+47*(.45-broken)-56*fade(broken,.45,.89);
        }
        double flank=delta<0 ? axis-LAKE : -axis;
        double span=flank*(.62+.38*width);
        double shoulder=1-fade(Math.abs(delta),0,span);
        double ravine=Math.abs(s.noise(rib/63,delta/306,8112)+.27*s.noise(b/33,a/91,8113));
        double tooth=33*(.43-ravine)+10*s.noise(a/49,b/48,8114);
        double detail=fade(Math.abs(delta),11/scale,218);
        return rise*shoulder*(crest+detail*(cap+tooth-crest))*(1-fade(Math.abs(b),1880,2860));
    }

    // 使用和山体相同的山肋方向。山脊迎风面露出原有层岩，背风沟保留厚雪。
    double exposure(Site s,int x,int z) {
        double a=s.along(x,z)/scale,b=s.across(x,z)/scale;
        double delta=a-spine(s,b);
        // alpha.84 裸岩沿抬起的山肋走，雪槽保留连片白坡。退到山脚前把控制权交还给当地气候。
        if(s.massifs())return envelope(s,a,b)*fade(Math.abs(delta),24,155)
                *(1-fade(a,-452,0))*AlpineMassif.rib(s,a,b);
        double rib=b+delta*.26+46*s.noise(a/290,b/370,8108);
        return envelope(s,a,b)*fade(Math.abs(delta),25,124)
                *fade(Math.abs(s.noise(rib/63,delta/306,8112)),.16,.78);
    }

    private double foothills(Site s,double a,double b,double d,int arm) {
        double drift=s.noise(a/534,b/465,8115);
        double run=a+104*drift+.21*b+55*s.noise(a/341,b/273,8116);
        // 起伏周期比单个沟口宽，留足横向坡长。坡脚渐次过渡到起伏十余格的草丘。
        double wave=(run-80)/(573*width);
        double rib=1-fade(2*Math.abs(wave-Math.rint(wave)),-.14,1);
        double decay=1-fade(a+55*drift,-400,3670);
        // 从平原回望时，中段山肩的仰角需要小于背后的雪脊，仍留出几排独立的起伏。
        double openness=1-.42*fade(a,-730,545)*(1-fade(a,2120,3220));
        double relief=decay*openness*(232+123*rib+46*drift-22*ValleyRelief.gully(s,a,d));
        double foot=(arm==0?99:87)*(.57+.43*s.valleyScale().width());
        double widthFactor=.74+.26*s.valleyScale().width();
        double slope=fade(Math.abs(d),foot-19*drift,(arm==0?548:510)*widthFactor+65*drift);
        double height=rise*(.63+.37*s.valleyScale().height());
        double fan=fade(a,-855,-76)*(1-fade(Math.abs(b),1960,2940));
        return height*fan*slope*relief;
    }

    CliffProfile profile(Site s,double u,double v) {
        return profile(s,u,v,true);
    }

    // 鞍口选址只读积雪前的地形，不能递归调用正在建立的雪鞍表。
    CliffProfile profile(Site s,double u,double v,boolean drape) {
        double a=u/scale,b=v/scale;
        double mix=envelope(s,a,b);
        if(mix<=0)return null;
        double base=table+(head-table)*fade(a,-2250,0);
        double height=base+crown(s,a,b);
        // 维护提示：新版出山方向的起伏和瀑布在 CascadeValley 中调整。下面保留旧存档的纵坡。
        if(s.cascading())return CascadeValley.profile(this,s,a,b,height,mix,drape);
        int arm=arm(s,a,b);
        double d=b-center(s,a,arm);
        if(a> -855) {
            // 邻谷之间用软分水线，防止两条不同高度曲线在边界上拼出竖缝。
            double mid=center(s,a,0);
            int side=b<mid?-1:1;
            double lateral=center(s,a,side);
            double share=fade(Math.abs(b-mid)/Math.abs(lateral-mid),.36,.64);
            double inner=grade(a,0)+foothills(s,a,b,b-mid,0);
            double outer=grade(a,side)+foothills(s,a,b,b-lateral,side);
            height+=inner+(outer-inner)*share-head;
        }
        double tiny=s.noise(a/78,b/84,8117);
        double plain=fade(a,2030,3720);
        double rough=(1-fade(a,-800,-240))+.92*fade(Math.abs(d),100,325)*fade(a,-240,310);
        if(a<0)rough*=fade(Math.abs(a-spine(s,b)),11/scale,158);
        height+=(13*s.noise(a/283,b/256,8118)+5*tiny+1.7*s.noise(a/34,b/37,8119))*(rough+plain*.58);
        // 谷道保持自然缓坡，末端收进低丘。高原背侧也保留草甸与湖岸起伏。
        if(a>=-100 && a<3500) {
            double path=Math.abs(v-trail(s,u,arm));
            double protect=(1-fade(path,8,65*scale))*fade(a,-100,0)*(1-fade(a,3200,3500));
            height+=protect*(grade(a,arm)+1.6*tiny-height);
        }
        height=Meltwater.trough(this,s,a,b,height);
        var stream=Meltwater.at(this,s,a,b);
        double bank=2,water=0;
        if(stream!=null) {
            height=stream.bed(height);
            bank=stream.bank();
            water=stream.level();
        }
        height=TerrainScale.cap(height);
        return new CliffProfile(s,u,v,0,Math.abs(d),0,height,bank,water,tiny,0,null,null,
                new MountainApron(height,mix));
    }
}
