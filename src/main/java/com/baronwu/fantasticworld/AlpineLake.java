package com.baronwu.fantasticworld;

import net.minecraft.network.FriendlyByteBuf;
import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.110 迎谷面的两级湖。选址在登山脊对岸的两条水系之间，与高原冰湖分开。
 * 水床、封岸和客户端混色共享弯曲的长轴。只同步岸形参数，不发送种子或区块。
 */
record AlpineLake(boolean high,double b,double bend,double phase,int level) {
    // 远离正面冰槽与上瀑水头。相邻两湖在退坡区之间也有干地相隔。
    private static double origin(boolean high){return high?-198:688;}
    private static double reach(boolean high){return high?143:314;}
    double a(){return origin(high);}
    double length(){return reach(high);}
    double width(){return high?93:174;}

    static AlpineLake plan(Site s,AlpineDivide r,int side,boolean high) {
        double a=origin(high);
        double mid=r.center(s,a,0),outer=r.center(s,a,side);
        double centre=mid+(outer-mid)*(high?.42:.51);
        double reach=reach(high);
        double bend=.48*(r.center(s,a+reach,0)-r.center(s,a-reach,0));
        // 上湖在雪线下的坡肩，下湖略高于两岸来水，均用固定整数水位。
        double surface=high?r.head()+136*r.rise():CascadeValley.base(r,s,a)+48*r.rise();
        return new AlpineLake(high,centre,bend,Math.PI*Planet.point(high?1:0,0,s.seed()^11020),
                (int)Math.round(surface));
    }

    double axis(double u) {
        double t=(u-a())/length();
        return b+bend*t+.18*width()*(Math.sin(3.7*t+phase)-Math.sin(phase));
    }

    double distance(double u,double v) {
        double t=(u-a())/length(),x=(v-axis(u))/width();
        // 逐段收腰形成岸岬。河道与步道的净距由下游的护岸条件约束。
        double bay=.13*Math.sin(t*6.3+phase)+.08*Math.sin(10.1*t-2.3*x+phase);
        return Math.hypot(t,x*(1+bay));
    }

    Meltwater basin(Site s,double u,double v,double d) {
        if(Math.abs(u-a())>1.94*length() || d<=176)return null;
        double radius=distance(u,v);
        if(radius>=1.93)return null;
        double detail=.09*s.noise(u/91,v/94,11021)+.027*s.noise(u/33,v/32,11022);
        // 旧河岸最远约 172 格。遇到水道急弯先缩短湖湾，保持连续干岸。
        double bank=Math.max(radius+detail*(1-fade(radius,1.15,1.76)),2.06-(d-176)/86);
        if(bank>=1.93)return null;
        double deep=(high?16:28)*(1+.12*s.noise(u/104,v/85,11023));
        return new Meltwater(bank,level,deep,0,0,0,this);
    }

    // 旧支峰的外缘恰好经过湖盆时，不能把它挖成一圈直立岩壁。
    // 谷侧先收低为草岸，迎雪的一端保留高壁，岸岬之间留出看得见水面的缺口。
    double bankSlope(Site s,double u,double v,double d,double ground) {
        if(d<=112 || Math.abs(u-a())>3.25*length() || ground<=level+10)return ground;
        double t=distance(u,v);
        if(t>=3.25)return ground;
        double open=fade(d,112,208)*(1-fade(t,1.37,3.25));
        double valley=fade(u,a()-length(),a()+length());
        double grade=(high?.53:.42)+.10*s.noise(u/130,v/205,11025)-.23*valley;
        double limit=level+10+Math.max(0,t-.97)*width()*grade;
        return ground-open*Math.max(0,ground-limit);
    }

    // 岸外有完整高于水面的实心唇，再贴回原地形。迎山侧开出滩地，下坡侧留天然坝肩。
    double bed(double bank,double depth,double ground) {
        double bottom=level-depth+(depth+3.5)*fade(bank,.19,1.12);
        double beach=bottom+6*fade(bank,1.12,1.51);
        double blend=fade(bank,1.14,1.93);
        // 下游岸外有时比湖面低上百格。用完整岸脊隔水，再顺原地形下降。
        double shoulder=beach+(ground-beach)*blend;
        double rim=level+3+Math.min(0,ground-level-3)*fade(bank,1.28,1.93);
        return bank<1.12?shoulder:Math.max(shoulder,rim);
    }

    // 冰只贴在上湖背阴的零散岸湾，开阔水面与下湖不封冻。
    boolean fringe(Site s,double u,double v,double bank) {
        return high && bank>.71 && bank<.98 && u<a()+23 && bank+.19*s.noise(u/56,v/63,11024)>.92;
    }

    int color(double radius) {
        int deep=high?0x488c91:0x397f7b,shallow=high?0x94cfc4:0x78b4a4;
        double f=fade(radius,.05,1.03);
        int red=(int)Math.round((deep>>16)*(1-f)+(shallow>>16)*f);
        int green=(int)Math.round((deep>>8&255)*(1-f)+(shallow>>8&255)*f);
        int blue=(int)Math.round((deep&255)*(1-f)+(shallow&255)*f);
        return red<<16|green<<8|blue;
    }

    void write(FriendlyByteBuf buf) {
        buf.writeBoolean(high).writeDouble(b).writeDouble(bend).writeDouble(phase).writeInt(level);
    }
    static AlpineLake read(FriendlyByteBuf buf) {
        return new AlpineLake(buf.readBoolean(),buf.readDouble(),buf.readDouble(),buf.readDouble(),buf.readInt());
    }
}
