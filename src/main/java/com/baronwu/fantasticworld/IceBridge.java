package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.112 在主冰舌上游的两处冰肩间安放短雪桥，局部 a、b 未缩放，Y 为世界格。
 * AlpineLandmarks 和预览共用选址与剖面。只加露天冰，不挖桥洞。
 */
record IceBridge(double a,double b,double span,int deck,double radius) {
    record Slice(int bottom,int snow,int top) {}

    // 冰舌在中央向下游弯，窄腰两侧逐渐展开。桥心冰芯厚，拱脚加厚并埋入冰肩。
    double bend(double t) {return a+radius*.52*(1-t*t);}
    Slice column(Site s,double u,double v) {
        double t=(v-b)/span;
        // 等于整跨端点时反投影可能多出一个浮点尾数，必须仍生成拱脚。
        if(Math.abs(t)>1+1e-9 || Math.abs(u-a)>radius*2)return null;
        double edge=Math.abs(u-bend(t))/(radius*(.81+.41*t*t+.15*s.noise(u/26,v/34,11220)));
        if(edge>=1)return null;
        double crown=1-t*t,round=Math.sqrt(1-edge*edge);
        double scour=s.noise(u/14,v/32,11221);
        int top=deck+(int)Math.round(8*crown+4*round+1.7*scour);
        int cap=1+(int)Math.round(2*round*fade(scour,-.65,.38));
        int thickness=4+(int)Math.round(round*(9+24*t*t*t*t));
        if(s.valleyScale().drifts()) {
            // 冰檐在下游一侧堆起，冰腹向桥脚逐渐变厚。拱心净空仍由实测谷底筛选。
            double bank=fade((u-bend(t))/radius+.37*scour,-.63,.66);
            int lip=(int)Math.round(round*(1+3*bank)*crown);
            top+=lip;
            cap+=(int)Math.round(lip*.68);
            thickness+=lip+(int)Math.round(round*(1+7*t*t+2*bank));
        }
        return new Slice(top-thickness,top-cap+1,top);
    }

    private static double ground(Site s,double a,double b) {
        double k=s.divide().scale();
        var c=CliffProfile.at(s,s.x(a*k,b*k),s.z(a*k,b*k));
        return c==null || c.blend()<.99?-1:Math.max(c.floor(),c.waterline());
    }

    static IceBridge plan(Site s,AlpineLandmarks.Arch rock) {
        var r=s.divide();
        var t=s.relief().massif().traverse;
        double k=r.scale();
        // 收缩山组仍给桥心至少约十格宽度。和岩桥错开一整个桥面及檐口。
        double radius=Math.max(13,8/k);
        IceBridge best=null;
        double score=-1;
        for(int i=0;i<12;i++) {
            double a=-704+18*i+6*Planet.point(i,0,s.seed()^11222);
            // alpha.113 岩拱在另一条沟时，按横谷距离避让，不能把两条桥挤到主槽的不同高度。
            if(rock!=null && Math.abs(a-rock.a())<radius*2+56 &&
                    (!s.valleyScale().buttresses() || Math.abs(rock.b()-r.center(s,a,0))<rock.span()+185))continue;
            double b=r.center(s,a,0);
            var water=CascadeValley.water(r,s,a,b);
            if(water==null || water.frost()<.82 || water.bank()>.65)continue;
            double base=ground(s,a+.52*radius,b);
            if(base<0)continue;
            double route=Math.min(Math.abs(t.ridge(s,r,a)-b),Math.abs(AlpineShoulder.ridge(s,r,a)-b));
            for(int span=65;span<=155 && (route-span)*k>21;span+=10) {
                // 两端各查三处，整条拱轴两端埋入天然坡，不能在陡峭的单根尖石上搭桥。
                double bank=Double.POSITIVE_INFINITY;
                for(int side:new int[]{-1,1})for(int j=-1;j<=1;j++)
                    bank=Math.min(bank,ground(s,a+j*radius*.75,b+side*span));
                double deck=Math.min(base+37,bank-10);
                if(deck<base+20)continue;
                var bridge=new IceBridge(a,b,span,(int)deck,radius);
                // 中央约四分之一跨度要在冰脊及浮雪上方留出可穿行的净空。
                double gap=Double.POSITIVE_INFINITY;
                for(int n=-3;n<=3;n++) {
                    double v=b+span*n*.04,u=bridge.bend(n*.04);
                    gap=Math.min(gap,bridge.column(s,u,v).bottom-ground(s,u,v));
                }
                if(gap<13)continue;
                double merit=gap-.08*span+6*Planet.point(i,span,s.seed()^11223);
                if(merit>score) {
                    best=bridge;
                    score=merit;
                }
                break;
            }
        }
        return best;
    }
}
