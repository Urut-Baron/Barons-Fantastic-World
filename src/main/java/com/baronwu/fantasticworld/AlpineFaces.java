package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.AlpineMassif.Peak;
import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.86 在每座峰周围预排相连的刃脊和肩峰。a 顺谷，b 横谷，使用缩放前的山组坐标。
 * 每列取岩脊的上包络，脊间留下向下展宽的雪沟。各观看方向使用同一份几何。
 */
final class AlpineFaces {
    private final Crown[] crowns;

    AlpineFaces(Site s,Peak[] peaks) {
        crowns=new Crown[peaks.length];
        for(int i=0;i<peaks.length;i++)crowns[i]=new Crown(peaks[i],ribs(s,i));
    }

    private static Rib[] ribs(Site s,int peak) {
        long seed=s.seed()^8600;
        int count=peak==0?9:6+(peak%3);
        Rib[] ribs=new Rib[count];
        double phase=Planet.point(peak,0,seed);
        for(int n=0;n<count;n++) {
            int j=n+peak*16;
            double angle=(n+phase+.22*Planet.point(j,1,seed))*Math.TAU/count;
            double tooth=124+56*Planet.point(j,2,seed);
            double toe=tooth+133+46*Planet.point(j,3,seed);
            ribs[n]=new Rib(Math.cos(angle),Math.sin(angle),1+.18*Planet.point(j,4,seed),
                    tooth,toe,41+20*Planet.point(j,5,seed),.37*Planet.point(j,6,seed));
        }
        return ribs;
    }

    // 一条刃脊依次经过峰尖、缺口、偏心小峰，再向坡脚分叉。坡脚比上端更宽。
    private record Rib(double dx,double dz,double grade,double tooth,double toe,double prominence,double fork) {
        double height(double u,double v,double top) {
            double t=dx*u+dz*v;
            if(t<=0)return 0;
            double across=dz*u-dx*v;
            double off=Math.abs(across);
            double spine=top-grade*t-1.82*off;
            double tower=top-grade*tooth+prominence-1.71*Math.abs(t-tooth)-1.70*off;
            double branch=Math.abs(across-fork*(t-tooth));
            double foot=top-grade*toe+61-1.27*Math.abs(t-toe)-1.5*branch;
            return Math.max(spine,Math.max(tower,foot));
        }
    }

    private record Crown(Peak peak,Rib[] ribs) {
        // alpha.101 先铺完整的多面峰体，再让有宽度的岩肋沿母坡起伏。
        // 肋的中心线在中段弯曲分支，头尾收入母岩，远看没有矩形竖片或一圈小齿。
        double crest(double a,double b,double dx,double dz,double width,double floor,boolean sharp) {
            double along=a-peak.a(),across=(b-peak.b()-along*peak.lean())/width;
            double distance=Math.hypot(along,across);
            // alpha.105 尖顶只加在峰心及宽岩肋，外缘回到同一条鞍道。削去峰腰的圆弧感。
            double apex=peak.height()+(sharp?43*Math.max(0,1-distance/104):0);
            if(apex-.55*distance<=floor)return floor;
            double warp=fade(distance,12,186);
            double u=(along+.55*dx*warp)*(along<0?1.12:.88);
            double v=across+.56*dz*warp;
            double run=Math.hypot(u,v);
            double facet=Math.max(Math.abs(u)+.35*Math.abs(v),Math.abs(v)+.41*Math.abs(u));
            // 顶端前四十格收尖，以下用近似恒定坡度展开。峰腰不再向外二次扩张。
            double slope=.64*run+.20*facet+23*(1-Math.exp(-run/36));
            double body=apex-slope;
            if(body+72<=floor)return floor;
            double relief=0;
            for(var rib:ribs) {
                double t=rib.dx*u+rib.dz*v;
                if(t<=0 || t>=689)continue;
                double cross=rib.dz*u-rib.dx*v;
                double fork=rib.fork*(t-rib.tooth);
                double axis=cross-fork*fade(t,65,344);
                // 根部比中脊宽，分叉也保留厚度。用最大值防止交点叠成石柱。
                double half=sharp?42+.15*t:32+.135*t;
                double spine=1-fade(Math.abs(axis),0,half);
                double branch=(1-fade(Math.abs(cross+.78*fork),0,.8*half))*fade(t,155,344);
                double wave=.80+.20*Math.sin((t-rib.tooth)/79);
                double attached=Math.max(spine,.78*branch)*wave*fade(t,0,122)*(1-fade(t,346,689));
                relief=Math.max(relief,(rib.prominence+(sharp?29:11))*attached);
            }
            return Math.max(floor,Math.min(body+relief,apex-.55*distance));
        }

        // alpha.109 峰顶接往邻峰的窄刃脊与扇开的下坡共享峰心。斜长脊、迎风切面和背风面
        // 三个方向分别放坡，保留原峰高和宽肋的根部，避免八个近似圆锥并排。
        double arete(double a,double b,double dx,double dz,double width,double floor) {
            double u=a-peak.a(),v=(b-peak.b()-u*peak.lean())/width;
            double d=Math.hypot(u,v);
            if(peak.height()+43-.50*d<=floor)return floor;
            double warp=fade(d,15,215);
            double x=u+dx*warp,z=v+dz*warp;
            // 取一块主岩面决定棱角朝向，同一山组的邻峰不会共用同一迎风面。
            var leader=ribs[1];
            double run=x*leader.dx+z*leader.dz,cross=x*leader.dz-z*leader.dx;
            double rake=.23+peak.lean();
            double slope=Math.max(Math.abs(run)*.79+Math.abs(cross)*.47,
                    Math.abs(cross-rake*run)*1.02+Math.abs(run)*.22);
            double face=slope+.09*cross+.15*Math.max(-x,0)-.08*Math.max(x,0);
            double hood=43*Math.max(0,1-d/104);
            double cap=peak.height()+hood;
            // 中段保留厚的分支，在向外伸的刃脊旁收进斜雪沟。多个脊交汇不叠高。
            double h=cap-face;
            double lip=1-fade(d,318,660);
            if(lip>0) {
                double best=0;
                for(var r:ribs) {
                    double t=r.dx*x+r.dz*z;
                    if(t<=0)continue;
                    double q=r.dz*x-r.dx*z;
                    double branch=r.fork*(t-r.tooth)*fade(t,55,279);
                    double radius=26+.19*t;
                    double high=1-fade(Math.abs(q-branch),0,radius);
                    double fork=fade(t,107,286)*(1-fade(Math.abs(q+.80*branch),0,radius*.70));
                    double shoulder=1-fade(Math.abs(t-r.toe),0,128);
                    best=Math.max(best,Math.max(high,.82*fork)*(r.prominence+32+28*shoulder));
                }
                h+=lip*fade(d,0,121)*(best-28);
            }
            // 高度上界与峰距连续，母峰之外不能再长出等高尖针。
            return Math.max(floor,Math.min(h,cap-.50*d));
        }

        double relief(double a,double b,double dx,double dz,double width,double floor) {
            double u=a-peak.a(),v=(b-peak.b()-u*peak.lean())/width;
            double top=peak.height();
            if(top-.68*Math.max(Math.abs(u),Math.abs(v))<=floor)return floor;
            double d=Math.sqrt(u*u+v*v);
            if(top-.68*d<=floor)return floor;
            double warp=fade(d,0,105);
            u+=dx*warp;
            u*=u<0?1.21:.86;
            v+=dz*warp;
            double radius=Math.sqrt(u*u+v*v);
            double h=Math.max(floor,top-1.38*radius);
            for(var rib:ribs)h=Math.max(h,rib.height(u,v,top));
            // 限制肩峰的高度，主峰坐标仍可作为导航和远景视线的目标。
            return Math.max(floor,Math.min(h,top-.68*d));
        }
    }

    // alpha.109 同一岸按既有编号 0→2→4→6 或 1→3→5→7 接脊。中间留给两内峰之间的雪鞍。
    // 峰间距越大缺口越深，鞍点前后错开。高差在一侧坡上逐渐消化，不叠加整条山的底座。
    private double spine(Site s,double a,double b,double dx,double dz,double floor) {
        for(int i=0;i<6;i++) {
            var p=crowns[i].peak;
            var q=crowns[i+2].peak;
            double t=(b-p.b())/(q.b()-p.b());
            if(t<=0 || t>=1)continue;
            double skirt=4*t*(1-t);
            double dip=.50+.19*p.lean();
            double notch=Math.min(t/dip,(1-t)/(1-dip));
            double offset=skirt*(63*s.noise(b/180,0,10911)+18*s.noise(b/52,0,10912));
            double u=a-(p.a()+t*(q.a()-p.a())+offset);
            double run=Math.abs(u);
            if(run>529)continue;
            // 两端从同一峰顶出发。峰间留局部断齿和小肩，迎谷坡分叉的岩鼻延伸得更远。
            double trough=(.23+.105*p.spread())*Math.abs(q.b()-p.b());
            double crest=p.height()+t*(q.height()-p.height())-trough*notch;
            double tooth=skirt*(36*s.noise(b/57,0,10913)+13*s.noise(b/21,0,10914));
            double rib=fade(run,0,155)*(27*AlpineSpur.flute(s,a,b)+dx-.55*dz);
            double top=crest+tooth+rib-run*(u<0?1.16:.92);
            return floor+fade(skirt,0,.18)*(1-fade(run,361,529))*Math.max(0,top-floor);
        }
        return floor;
    }

    double height(Site s,AlpineDivide r,double a,double b,double delta,double base,double mix) {
        double fold=AlpineMassif.rib(s,a,b);
        double h=base+(fold-.51)*73+26*AlpineSpur.flute(s,a,b);
        if(delta>0 || s.crests()) {
            double dx=21*s.noise(a/143,b/102,8603)+7*s.noise(a/46,b/61,8604);
            double dz=27*s.noise(a/107,b/167,8605)+8*s.noise(a/42,b/51,8606);
            // alpha.89 峰顶留尖，中腰向左右和迎谷面展开。保留原来的九条刃脊、肩峰和背侧鞍道。
            for(var crown:crowns) {
                if(s.valleyScale().traverse())h=crown.arete(a,b,dx,dz,r.width(),h);
                else if(s.crests())h=crown.crest(a,b,dx,dz,r.width(),h,s.valleyScale().passes());
                else if(!s.watersheds())h=crown.relief(a,b,dx,dz,r.width(),h);
                else {
                    var peak=crown.peak();
                    double u=a-peak.a(),v=b-peak.b();
                    double spread=fade(Math.sqrt(u*u+v*v),20,151);
                    double run=1+spread*(u<0?.17:.39);
                    double width=r.width()*(1+.42*spread);
                    if(s.rim()) {
                        // alpha.96 只在离峰心一段距离后展开腰部，保住近看峰尖和背侧鞍口。
                        // 放大时同时降低短波位移，避免把薄且弯折的岩肋继续拉长。
                        double skirt=fade(Math.hypot(u,v),69,264);
                        run+=skirt*(u<0?.42:.75);
                        width+=r.width()*.75*skirt;
                        h=crown.relief(peak.a()+u/run,b,dx*.74,dz*.74,width,h);
                    } else h=crown.relief(peak.a()+u/run,b,dx,dz,width,h);
                }
            }
            if(s.valleyScale().traverse())h=spine(s,a,b,dx,dz,h);
        }
        if(s.crests())h=Math.max(base*.96,h);
        return Math.max(0,base+mix*(h-base));
    }

    // 冰槽的切坡向侧脊之间伸入，避免在整个谷口留下一面整齐的陡壁。
    static double bank(Site s,double a,double b) {
        return 44*s.noise(a/102,b/164,8612)+19*s.noise(a/41,b/89,8613);
    }

    // alpha.87 旧版把数百格落差集中在冰槽边缘的一次插值中。坡脚从平台外起坡，
    // 按实际水平距离展成碎石裙，往上接回分叉岩肋。谷底、峰顶和两谷分水线不动。
    static double apron(Site s,AlpineDivide r,double a,double b,double d,int arm,
                        double rock,double bed,double previous) {
        if(r.rise()==0)return previous;
        double head=arm==0?-752:-616;
        if(a<=head-180 || d>=505 || rock<=bed)return previous;
        // 以两条河道的中点为界，较窄的侧谷不能把削坡延伸到另一条支流。
        double mid=r.center(s,a,0);
        double limit=Math.min(505,.49*Math.abs(mid-r.center(s,a,b<mid?-1:1)));
        double w=fade(a,head-180,head-18)*(1-fade(a,-430,-180))
                *fade(d,49,89)*(1-fade(d,172,limit));
        if(w<=0)return previous;
        var main=s.relief().massif().main();
        w*=fade(Math.hypot(a-main.a(),b-main.b()),31,157);
        double run=(d-49)*r.scale();
        double flute=AlpineSpur.flute(s,a,b);
        double grade=.77+.25*fade(run,14,152)+.085*s.noise(a/219,b/183,8701);
        double relief=run*grade+fade(run,4,74)*(10*flute+7*s.noise(a/69,b/51,8702));
        // 保留原岩面的局部起伏。接近外缘时在约半个山肩内渐变回原高度。
        double target=bed+.88*relief+.12*(rock-bed)*fade(run,0,74);
        double gap=rock-target;
        double shoulder=rock-.5*(gap+Math.sqrt(gap*gap+24*24));
        if(s.rim()) {
            // 新坡脚先以碎石裙接近谷底，随后转向岩肋。旧式只削不填会在两坡交界留下折线。
            double toe=fade(d,49,123)*(1-fade(d,162,limit));
            double mix=toe*fade(a,head-180,head-18)*(1-fade(a,-430,-180))
                    *fade(Math.hypot(a-main.a(),b-main.b()),31,157);
            return previous+mix*(Math.max(bed,shoulder)-previous);
        }
        return previous+w*Math.min(0,shoulder-previous);
    }

    // 岩层沿斜向节理破碎。大型支脊由上面的几何决定，小尺度只影响山体表面。
    static double erosion(Site s,AlpineDivide r,double a,double b,double d,double y) {
        double edge=fade(a,-1930,-1400)*(1-fade(a,-535,-95))*(1-fade(Math.abs(b),1890,2680));
        if(edge==0 || r.rise()==0)return 0;
        double high=(y-r.head())/r.rise();
        double weight=edge*fade(high,82,244)*(1-fade(high,681,751))
                *fade(Math.abs(a-r.spine(s,b)),18/r.scale(),80)
                *Math.max(fade(d,56,143),1-fade(a,-995,-833));
        if(weight<=0)return 0;
        double rough=crags(s,a,b);
        if(s.saddles()) {
            var beds=MountainBeds.folded(s,a,b);
            // 同一层软岩既决定裸岩材质也实际内退。短支沟与碎石裙相接，峰尖不受影响。
            double channel=AlpineSpur.flute(s,a,b);
            double soft=(s.crests()?beds.recess(y,false):beds.erosion(y))*(.62+.46*fade(channel,-.7,.5));
            // alpha.96 软岩层在陡壁上跨一两列就能穿越一次。限制逐层回切，保留长沟，
            // 缩小短波碎岩的幅度，防止一块宽的岩片和高频灰白条纹。
            rough=s.rim()?.39*rough+5*channel-(s.crests()?soft:.29*soft):.74*rough+4*channel-soft;
        }
        return r.rise()*weight*rough;
    }

    static double crags(Site s,double a,double b) {
        double x=a+.35*b,z=b-.35*a;
        double field=s.noise(x/58,z/102,8614)+.33*s.noise(a/25,b/37,8615);
        double cross=s.noise((x-.56*z)/24,(z+.56*x)/63,8616);
        double fine=s.noise(x/11,z/17,8617);
        // 斜切的短棱和裂隙打散完整的三角面，只在大坡上保留几格碎岩起伏。
        double seam=s.noise((x+.72*z)/7,(z-.72*x)/13,8618);
        double grit=s.noise((.8*x+.6*z)/4,(.8*z-.6*x)/6,8620);
        return 35*(.34-Math.abs(field))+21*(.33-Math.abs(cross))
                +10*(.33-Math.abs(fine+.22*field))+4*seam+2.8*grit;
    }
}
