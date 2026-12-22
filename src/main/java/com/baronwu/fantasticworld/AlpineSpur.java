package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.85 每组山绑定两条较低的迎谷支脊。沿用扇形坐标与谷底标高，不移动河流。
 * CascadeValley 在原来的峰群上接入岩肩，AlpineMantle 复用同向的侵蚀沟。
 */
record AlpineSpur(double a,double b,double summit,double lean,int side) {
    static AlpineSpur plan(Site s,AlpineDivide r,int side) {
        // 在主河与侧河间约四成处落峰。沿谷错开，保留从谷心望向后方主峰的缺口。
        double a=152+108*Planet.point(side,0,s.seed()^8502);
        double mid=r.center(s,a,0);
        double b=mid+(.433+.047*Planet.point(side,1,s.seed()^8502))*(r.center(s,a,side)-mid);
        return new AlpineSpur(a,b,412+39*Planet.point(side,2,s.seed()^8502),
                .12+.19*Planet.point(side,3,s.seed()^8502),side);
    }

    // 细沟顺主脊向山麓延伸，宽约几十格。第二道沟偏向相反方向，打破平行条带。
    static double flute(Site s,double a,double b) {
        double u=b+.32*a+21*s.noise(a/98,b/109,8503);
        double fork=s.noise(u/52,a/172,8504)+.37*s.noise((b-.47*a)/31,a/105,8505);
        return 1-2*fade(Math.abs(fork),.04,.66);
    }

    // 斜层在山壁上留下短小的岩坎，和顺坡沟壑交错。振幅限制为主脊起伏的一小部分。
    static double ledge(Site s,double x,double z) {
        double diagonal=x+.54*z+8*s.noise(x/47,z/48,8516);
        return s.noise(diagonal/24,z/51,8517)+.41*s.noise((x-.46*z)/11,z/17,8518);
    }

    // 沿顶点向外采样，支沟下宽上窄。分母留一个小峰帽，避免顶点处的角度奇点和放射状尖刺。
    double gullies(Site s,double x,double z) {
        double u=x-a,v=(z-b)*side-u*lean;
        double d=Math.sqrt(u*u+v*v+34*34);
        double t=5.3/d;
        double bend=.42*s.noise(x/71,z/83,8512);
        double joint=s.noise(u*t+bend,v*t-.17*bend,8513);
        double cracks=s.noise((u+.33*v)/26,(v-.23*u)/37,8514);
        return fade(d,34,93)*(1-2*fade(Math.abs(joint+.18*cracks),.05,.61));
    }

    double height(Site s,double x,double z,double old) {
        double run=x-a,bank=(z-b)*side-run*lean;
        if(Math.abs(bank)>444 || Math.abs(run)>682)return old;
        double warp=26*s.noise(x/145,z/150,8506)+9*s.noise(x/69,z/57,8507);
        double lateral=bank+warp*fade(Math.abs(run)+Math.abs(bank),0,131);
        // 山肩向坡脚分叉。先由陡峭的棱面降到斜台，再从宽阔的支脊落向河岸。
        double spine=Math.abs(run)*(run<0?.74:1);
        double cross=Math.abs(lateral);
        double reach=Math.max(.91*spine+.41*cross,1.12*cross+.26*spine);
        double curve=reach+warp*.7;
        double steps=65*fade(curve,22,94)+57*fade(curve,149,213);
        double wall=summit-1.06*reach-steps;
        // 在上坡侧接一座偏心肩峰。锐顶与岩肩间留缺口，两者根部相连。
        double offset=86+25*Planet.point(side,4,s.seed()^8502);
        double shoulder=summit-86-1.57*Math.abs(run+offset)-1.19*Math.abs(lateral-43+.31*(run+offset));

        // 前伸低脊与上坡侧的肩峰高度不同，在正面留出一段可辨认的山腰。
        double buttress=summit-119-.67*Math.abs(lateral+45)-1.13*Math.abs(run+.39*lateral-113);
        double ridge=Math.max(shoulder,Math.max(wall,buttress));
        double weight=(1-fade(cross,230,403))*(1-fade(Math.abs(run),352,629));
        double grooves=flute(s,x,z);
        double rough=fade(reach,8,72)*(23*grooves+14*s.noise(x/59,z/65,8508)+25*gullies(s,x,z))
                +fade(reach,0,34)*9*ledge(s,x,z);
        // 仅在新支脊相接处削低旧圆丘，向四周自然还原，避免围绕峰底形成环槽。
        if(s.faces())rough+=.65*AlpineFaces.crags(s,x,z)*fade(reach,14,87);
        double body=Math.max(old*.76,ridge)+rough*fade(ridge,160,318);
        return old+weight*(body-old);
    }
}
