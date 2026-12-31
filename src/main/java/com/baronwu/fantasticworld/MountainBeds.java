package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.FaceNoise.field;

/** 一列只解算一次褶皱。用层位而非距表面的深度决定岩性，断崖两侧能对上同一层。 */
record MountainBeds(long seed,double offset,double thickness,double seam) {
    // alpha.75 在主层间保留向两侧尖灭的薄夹层。厚度在一列内共用，不逐方块重算噪声。
    static MountainBeds column(long seed,int x,int z,boolean detailed) {
        var base=column(seed,x,z);
        if(!detailed)return base;
        double fracture=field(seed^0x7511L,x,0,z,43,1)+.35*field(seed^0x7512L,x,0,z,11,1);
        return new MountainBeds(seed,base.offset,base.thickness,fracture);
    }

    // 软层向内退让，硬层保留突出的棱。只在山腰以上侵蚀，不改变山顶轮廓。
    // 维护提示：侵蚀用于打破整齐的层面。检查岩层连续性应比较相邻列，避免逐方块随机造成碎斑。
    double erosion(double y) {
        double layer=(y-800+offset+4*seam)/thickness;
        double band=layer-Math.floor(layer);
        double trough=Math.min(Math.abs(band-.27),Math.abs(band-.76));
        return (1-PeakHeight.fade(trough,.018,.16))*(4+2.4*seam);
    }

    static MountainBeds column(long seed,int x,int z) {
        double tilt=104*field(seed^0x130aL,x,0,z,1070,1)
                   +30*field(seed^0x130bL,x,0,z,369,1)
                   +5*field(seed^0x130cL,x,0,z,97,1);
        double stretch=1+.085*field(seed^0x130dL,x,0,z,862,1);
        return new MountainBeds(seed,tilt+Planet.point(0,0,seed^0x130eL)*48,74*stretch,Double.NaN);
    }

    // alpha.87 雪山的层面随局部褶皱倾斜。高度剖面和最终方块共用层位，避免陡壁透出通长的横纹。
    static MountainBeds folded(HangingValleys.Site s,double a,double b) {
        double u=a+.38*b,v=b-.38*a;
        double warp=s.noise(u/106,v/178,8703);
        double shear=s.noise((u+29*warp)/49,v/92,8704);
        double seam=s.noise(u/26,(v+15*shear)/45,8705)+.34*s.noise(u/10,v/13,8706);
        double offset=94*s.noise(u/272,v/340,8707)+51*warp+23*shear+6*seam;
        return new MountainBeds(s.seed(),offset,49+10*s.noise(u/195,v/179,8708),seam);
    }

    // alpha.101 山脉与谷壁按同一地层面的世界高度取材。浅色厚层夹深色薄层，
    // 只让纹理在层面附近尖灭；不能再让逐块的 exposed 将整条岩带覆盖掉。
    private double phase(double y,boolean valley) {
        return (y-800+.57*offset+2*seam)/(valley?74:52);
    }

    // 软层向内退成可见的窄岩台。跨越层界时连续归零，不能把整层切成悬空的薄板。
    double recess(double y,boolean valley) {
        double t=phase(y,valley);
        double band=t-Math.floor(t);
        return (valley?5.4:3.5)*(1-PeakHeight.fade(Math.abs(band-.16),.027,.26))
                *PeakHeight.fade(band,0,.16);
    }

    // alpha.110 同一岩体由下至上只穿过一次这些层界。褶皱使界面倾斜，岩性随
    // 海拔成片更替，避免用固定周期的窄深色夹层在远处画出横线。下部软岩退台同相。
    double weathering(double y) {
        double t=y+.68*offset+3*seam;
        return 4.6*(1-PeakHeight.fade(Math.abs(t-486),18,97));
    }

    RockBody formation(int y) {
        double t=y+.68*offset+3*seam;
        double lobe=4*(thickness-52);
        if(t<497)return RockBody.TUFF;
        if(t<695+lobe)return RockBody.STONE;
        if(t<884-.54*lobe)return RockBody.ANDESITE;
        if(t<1078+.63*lobe)return RockBody.TUFF;
        if(t<1215-.4*lobe)return RockBody.DEEPSLATE;
        return RockBody.ANDESITE;
    }

    // alpha.111 山区保留岩性随海拔的分布，但让较深的岩床在两侧尖灭，
    // 褶皱高处会露出安山岩和石头。同一列复用 folded，不能逐格重新抽岩层。
    RockBody alpine(int y) {
        double tilt=1.27*offset+9*seam;
        double t=y+tilt;
        double lens=(thickness-49)*5+21*seam;
        if(t<505)return RockBody.TUFF;
        if(t<697+lens)return RockBody.STONE;
        if(t<875-.5*lens)return RockBody.ANDESITE;
        if(t<1006+lens)return RockBody.TUFF;
        // 深板岩形成向两端渐薄的厚岩体，较低的岩段不反复出现黑色细线。
        double reach=49+1.9*lens-.35*tilt;
        if(reach>23 && Math.abs(t-1138-.35*offset)<reach)return RockBody.DEEPSLATE;
        return t>1260-.6*lens?RockBody.STONE:RockBody.ANDESITE;
    }

    RockBody strata(int y,boolean valley) {
        double phase=phase(y,valley);
        int i=(int)Math.floor(phase);
        double h=phase-i;
        double patch=seam+.22*Math.sin(phase*3.1);
        if(h<.12+.054*patch)return valley?RockBody.TUFF:RockBody.DEEPSLATE;
        if(h>.90-.03*patch)return RockBody.ANDESITE;
        if(valley) {
            if((i&1)==0)return patch>.45?RockBody.CALCITE:RockBody.DIORITE;
            return patch<-.24?RockBody.ANDESITE:RockBody.STONE;
        }
        return switch(Math.floorMod(i,3)) {
            case 0 -> patch>.36?RockBody.DIORITE:RockBody.STONE;
            case 1 -> patch<-.44?RockBody.DEEPSLATE:RockBody.ANDESITE;
            default -> patch<-.36?RockBody.STONE:RockBody.TUFF;
        };
    }

    // 用成片侵入岩打断主层。高反差岩石只在局部露头，层间以石头和安山岩过渡。
    RockBody outcrop(int y) {
        double layer=(y-800+offset)/thickness;
        double lens=seam+.32*Math.sin(layer*2.6)+.23*Math.sin(layer*6.1+seam);
        if(lens<-.54)return lens<-.91?RockBody.BLACKSTONE:RockBody.DEEPSLATE;
        if(lens>.77)return lens>1.05?RockBody.DIORITE:RockBody.GRANITE;
        return switch(at(y)) {
            case BLACKSTONE,ANDESITE,DEEPSLATE -> lens<-.24 ? RockBody.STONE : RockBody.ANDESITE;
            default -> lens>.35?RockBody.ANDESITE:RockBody.STONE;
        };
    }

    RockBody at(int y) {
        // 相邻界面独立偏移，层厚约 40～115 格。以 Y800 为基准，挤压围绕山腰展开。
        double layer=(y-800+offset)/thickness;
        int i=(int)Math.floor(layer);
        if (layer<i+.22*Planet.point(i,0,seed^0x1ac7L)) i--;
        else if (layer>=i+1+.22*Planet.point(i+1,0,seed^0x1ac7L)) i++;
        if(!Double.isNaN(seam)) {
            double band=layer-i+.052*seam;
            if(Math.abs(band-.27)<.031+.038*seam)return (i&1)==0?RockBody.ANDESITE:RockBody.STONE;
            if(Math.abs(band-.76)<.021-.032*seam)return (i&1)==0?RockBody.DEEPSLATE:RockBody.DIORITE;
        }
        double pick=Planet.point(i,1,seed^0x1ac8L);
        if ((i&1)==0) return pick<-.64 ? RockBody.GRANITE : pick<.83 ? RockBody.STONE : RockBody.DIORITE;
        return pick<-.88 ? RockBody.BLACKSTONE : pick<-.24 ? RockBody.DEEPSLATE : RockBody.ANDESITE;
    }
}
