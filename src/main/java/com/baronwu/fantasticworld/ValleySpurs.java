package com.baronwu.fantasticworld;

import java.util.ArrayList;
import java.util.List;

import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/** alpha.79 山前另起两列错落的支脉。每个山组只规划一次，不读取相邻区块。 */
record ValleySpurs(List<Peak> peaks,double lip) implements ValleyRelief.Flank {
    // 每岸四座向平原递降的山、一条外侧支脉、一座守在上游的矮峰。
    private static final int BANK_SIZE=6;

    // 局部坐标 u 指向平原，v 横穿谷地。每座山独立决定脊线的走向和长短轴。
    record Peak(double u,double v,double along,double across,double skew,double height) {
        double rise(double x,double z) {
            double du=x-u,dv=z-v;
            double a=(du+skew*dv)/along;
            double b=(dv-skew*du)/across;
            double q=a*a+b*b+.46*Math.abs(a*b);
            if(q>=1)return 0;
            // 大尺度的山脚彼此重叠，越靠近山顶脊线越窄，鞍部保留缺口。
            double r=Math.sqrt(q);
            return height*(1-r)*(1-r)*(1+1.07*r);
        }
    }

    // 维护提示：这里只规划旧版支脉。排查某个世界的山谷前先看 ValleyRelief.plan 选用了哪条路径。
    static ValleySpurs plan(Site s,TerrainOptions.Band mountain,double lip) {
        var peaks=new ArrayList<Peak>();
        double size=Math.clamp(Math.pow(mountain.size(),.23),.78,1.22);
        double scale=mountain.height()*Math.min(1,mountain.weight());
        double lead=Planet.point(0,0,s.seed()^7901L)>0?1:-1;
        for(int bank:new int[]{-1,1}) {
            long salt=s.seed()^(bank<0?7902L:7903L);
            double shift=bank*lead*64;
            for(int i=0;i<4;i++) {
                // 近山处的支峰较高，随后向两侧散开。两岸的前后错位不随坡宽缩放而消失。
                double u=146+319*i+shift+46*Planet.point(i,1,salt);
                double reach=421+31*i+119*Planet.point(i,2,salt)+70*(s.valleyScale().width()-1);
                double v=ValleyRelief.axis(s,u)+bank*reach;
                double length=383-27*i+58*Planet.point(i,3,salt);
                double width=381-11*i+63*Planet.point(i,4,salt);
                double skew=.63*Planet.point(i,5,salt);
                double height=(320-53*i+38*Planet.point(i,6,salt))*scale;
                peaks.add(new Peak(u,v,length*size,width*size,skew,height));
            }
            // 外侧山峰夹出通向主谷的支谷，避免两列岩墙沿河道平行延伸。
            double u=601+2.15*shift+85*Planet.point(4,1,salt);
            double v=bank*(825+56*Planet.point(4,2,salt));
            peaks.add(new Peak(u,v,377*size,240*size,bank*.56,(238+48*Planet.point(4,3,salt))*scale));
            double head=-804+shift+32*Planet.point(5,1,salt);
            double bankV=ValleyRelief.axis(s,head)+bank*(275+47*Planet.point(5,2,salt));
            peaks.add(new Peak(head,bankV,299*size,221*size,bank*.39,(246+34*Planet.point(5,3,salt))*scale));
        }
        return new ValleySpurs(List.copyOf(peaks),lip);
    }

    // 从较低的鞍部引出山肋。两列各自连向主山，外侧短支脉只接一端，留下支谷。
    private static double saddle(Peak a,Peak b,double u,double v) {
        double dx=b.u-a.u,dz=b.v-a.v;
        double t=Math.clamp(((u-a.u)*dx+(v-a.v)*dz)/(dx*dx+dz*dz),0,1);
        double x=u-a.u-t*dx,z=v-a.v-t*dz;
        double radius=(a.across+(b.across-a.across)*t)*1.04;
        double d=(x*x+z*z)/(radius*radius);
        if(d>=1)return 0;
        return (a.height+(b.height-a.height)*t)*.49*(1-d)*(1-d);
    }

    @Override public double top(Site s,double u,double v) {
        if(u<=-1220 || u>=1480 || Math.abs(v)>=1160)return 0;
        double d=v-ValleyRelief.axis(s,u),side=Math.abs(d);
        // 林隙、河汊与侧塘之间保持通畅，台地两侧则允许低山肋探入草地。
        double flat=ValleyRelief.flat(s,u,v);
        double clear=Math.min(flat,d<0 ? 154 : 110);
        if(side<=clear)return 0;
        double foot=side-clear-(.47+.45*s.noise(u/158,v/297,7917))*Math.min(136,flat);
        if(foot<=0)return 0;
        double x=u+34*s.noise(u/197,v/230,7910)+9*s.noise(u/85,v/69,7911);
        double z=v+46*s.noise(u/242,v/178,7912)+10*s.noise(u/71,v/89,7913);
        int first=d<0?0:BANK_SIZE;
        var head=peaks.get(first+BANK_SIZE-1);
        double crest=head.rise(x,z),root=0;
        for(int i=0;i<BANK_SIZE-1;i++) {
            var peak=peaks.get(first+i);
            crest=Math.max(crest,peak.rise(x,z));
            // 上游矮峰接到第一条山肋，外侧峰只接第二条，其余依次向下游延伸。
            var parent=i==0 ? head : peaks.get(first+(i==4?1:i-1));
            root=Math.max(root,saddle(parent,peak,x,z));
        }
        if(crest==0 && root==0)return 0;
        // 共用山脚，山顶各自隆起。沟槽顺坡进入低地，起伏随山脚逐渐消失。
        double relief=.72*crest+.28*Math.max(crest,root)+.38*root;
        double grain=s.noise(x/118,z/96,7915);
        double rock=s.noise(x/45,z/51,7916);
        double base=TerrainScale.FOOT+(lip-TerrainScale.FOOT)*(1-fade(u,-226,655));
        double bed=s.relief().floor(s,u);
        double h=bed-49+relief+(base-bed+49)*fade(relief,0,286);
        double rib=Math.abs(s.noise((x+.42*z)/74,z/178,7918)+.26*rock);
        h+=(.19*grain+.078*rock+.195*(.36-rib)-.15*ValleyRelief.gully(s,u,d))*Math.min(221,relief);
        // 只限制新支脊朝河岸的一面。已有山坡由密度并集保留。
        double limit=bed-27+foot*fade(foot,-55,132)*(1.66+.30*grain+.09*rock);
        double overlap=Math.max(0,112-Math.abs(h-limit));
        h=Math.min(limit,h)-overlap*overlap/448;
        double edge=fade(u,-1220,-927)*(1-fade(u,1260,1480))*(1-fade(Math.abs(v),930,1160));
        return h*edge*fade(foot,0,33)*fade(relief,0,38);
    }
}
