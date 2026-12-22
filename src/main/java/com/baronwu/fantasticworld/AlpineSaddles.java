package com.baronwu.fantasticworld;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/** alpha.87 两峰之间的积雪。测距在扇形投影之后进行，不能把图中的整条冰川当作鞍口。 */
final class AlpineSaddles {
    // p、q 是以山组为原点的水平距离。两条轴各自向正反两边探坡，允许迎风侧提前露岩。
    record Pass(double p,double q,double cos,double sin,double front,double back,double left,double right,
                double span,double rise,double strength) {
        double cover(double x,double z) {
            double u=x-p,v=z-q;
            if(Math.abs(u)>span*.27 || Math.abs(v)>span*.27)return 0;
            double along=cos*u+sin*v,across=cos*v-sin*u;
            double t=along/(along>0?front:back),d=across/(across>0?left:right);
            return 1-fade(t*t+d*d,.12,1);
        }
    }

    private static final int W=85,H=237;
    final List<Pass> passes;
    private AlpineSaddles(List<Pass> passes){this.passes=List.copyOf(passes);}

    static boolean inRange(double a,double b) {
        return a> -2020 && a< -510 && Math.abs(b)<2150;
    }

    double cover(Site s,double a,double b) {
        return weight(s,a,b,false);
    }

    double lift(Site s,double a,double b) {
        // 浅鞍也可以积雪，新增高差最多为低侧反坡的四分之一。其余压实冰向雪面下方生长。
        double k=s.divide().scale();
        return weight(s,a,b,true)*fade(Math.abs(a-s.divide().spine(s,b))*k,12,36)
                *(1.7+.8*s.noise(a/48,b/56,8714));
    }

    private double weight(Site s,double a,double b,boolean lift) {
        if(!inRange(a,b) || passes.isEmpty())return 0;
        var r=s.divide();
        double u=a*r.scale(),v=b*r.scale();
        var fan=r.fan();
        double q=fan.acrossDistance(u,v),p=fan.alongDistance(u,q);
        double cover=0;
        for(var pass:passes) {
            double weight=pass.cover(p,q);
            if(lift)weight*=Math.min(1,.1*pass.rise);
            cover=Math.max(cover,weight);
        }
        // 边缘衰减，不能在计算域边界切断积雪。
        return cover*fade(a,-2020,-1760)*(1-fade(a,-690,-510))*(1-fade(Math.abs(b),1890,2150));
    }

    private static double sample(Site s,double p,double q) {
        var r=s.divide();
        var f=r.fan();
        var c=r.profile(s,f.along(p,q),f.across(p,q),false);
        return c==null || c.waterBasin() ? 0 : c.floor();
    }

    // 跨 18 格测坡，忽略单格台阶。沿脊 17°、顺坡 22° 为连续雪枕的上限，陡缺口只铺普通薄雪。
    private static double reach(Site s,double p,double q,double dx,double dz,double max,double grade) {
        double last=sample(s,p-9*dx,q-9*dz),mid=sample(s,p,q);
        double end=0;
        for(int i=9;i<=max+9;i+=9) {
            double y=sample(s,p+i*dx,q+i*dz);
            if(Math.abs(y-last)>18*grade)break;
            end=i;
            last=mid;
            mid=y;
        }
        return Math.min(end,max);
    }

    // 沿脊找到第一处显著峰肩，避免远方主峰把眼前很小的鞍口误算为大雪原。
    private static double shoulder(double[] grid,int k,int d,int row,int col,double step) {
        double y=grid[k];int peak=0;
        for(int i=1;i<=18;i++) {
            int x=k%W+col*i,z=k/W+row*i;
            if(x<0 || x>=W || z<0 || z>=H)break;
            double next=grid[k+i*d];
            if(next>y){peak=i;y=next;}
            else if(next<y-10)break;
        }
        return y-grid[k]>=12?step*peak:0;
    }

    static AlpineSaddles plan(Site s) {
        var r=s.divide();
        double k=r.scale(),step=16*k;
        double[] grid=new double[W*H];
        for(int j=0;j<H;j++)for(int i=0;i<W;i++) {
            double p=i*step-1940*k,q=(j-H/2)*step;
            grid[j*W+i]=sample(s,p,q);
        }
        var candidates=new ArrayList<Pass>();
        for(int j=4;j<H-4;j++)for(int i=4;i<W-4;i++) {
            int index=j*W+i;
            double y=grid[index],p=i*step-1940*k,q=(j-H/2)*step;
            if(y<r.head()+247*r.rise() || y>r.head()+594*r.rise())continue;
            for(int dir=0;dir<4;dir++) {
                int dx=dir==2?0:dir==3?-1:1,dz=dir==0?0:1;
                int u=dx+W*dz,v=dx*W-dz;
                int a=(dx*dz==0?4:3)*u,b=(dx*dz==0?4:3)*v;
                double rise=Math.min(grid[index+a],grid[index-a])-y;
                double fall=y-Math.max(grid[index+b],grid[index-b]);
                if(rise<1 || fall<1 || grid[index+b]==0 || grid[index-b]==0)continue;
                double length=Math.hypot(dx,dz),x=dx/length,z=dz/length;
                double plus=shoulder(grid,index,u,dz,dx,step*length);
                double minus=shoulder(grid,index,-u,-dz,-dx,step*length);
                if(plus==0 || minus==0)continue;
                double span=plus+minus;
                double left=reach(s,p,q,-z,x,.15*span,.404);
                double right=reach(s,p,q,z,-x,.15*span,.404);
                // 两峰很远但横向很窄时，不能沿脊拉出一条笔直雪带。
                double radius=Math.min(.20*span,1.35*(left+right));
                double front=reach(s,p,q,x,z,Math.min(radius,.55*plus),.306);
                double back=reach(s,p,q,-x,-z,Math.min(radius,.55*minus),.306);
                if(Math.min(Math.min(front,back),Math.min(left,right))<8 || front+back<24)continue;
                double score=(front+back)*(left+right)*Math.min(1,(rise+fall)/16);
                candidates.add(new Pass(p,q,x,z,front,back,left,right,span,rise,score));
            }
        }
        candidates.sort(Comparator.comparingDouble(Pass::strength).reversed());
        var passes=new ArrayList<Pass>();
        for(var c:candidates) {
            boolean overlap=false;
            for(var other:passes)if(Math.hypot(c.p-other.p,c.q-other.q)<.20*(c.span+other.span)) {
                overlap=true;break;
            }
            if(!overlap)passes.add(c);
        }
        return new AlpineSaddles(passes);
    }
}
