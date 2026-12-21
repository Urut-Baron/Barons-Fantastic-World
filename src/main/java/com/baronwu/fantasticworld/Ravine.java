package com.baronwu.fantasticworld;

import java.util.ArrayList;
import java.util.List;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/** 台面至平原的独立裂谷。沿轴的进度决定尺度，垂直截面只计算局部断层与支洞。 */
record Ravine(double bed,double cut,double core,Gallery gallery) {
    record Route(int x,int z,double dx,double dz,double length,long seed) {
        double axis(double u) {
            return (Math.min(156,.047*length)*Planet.noise(u/490,0,seed)
                    +28*Planet.noise(u/132,3,seed)+6*Planet.noise(u/32,1,seed))*fade(u,-120,390);
        }
        int x(double u,double v){return x+(int)Math.round(u*dx-(axis(u)+v)*dz);}
        int z(double u,double v){return z+(int)Math.round(u*dz+(axis(u)+v)*dx);}
        double radius(double u) {
            double t=Math.clamp(u/length,0,1);
            return (14+Math.min(228,length*.089)*t*(.48+.52*t))*(1+.084*Planet.noise(u/160,2,seed));
        }

        Ravine sample(int bx,int bz) {
            double u=(bx-x)*dx+(bz-z)*dz;
            if(u< -120||u>length+230)return null;
            double v=(bz-z)*dx-(bx-x)*dz;
            if(Math.abs(v)>680)return null;
            double d=v-axis(u),r=radius(u);
            if(Math.abs(d)>r+165)return null;
            double t=Math.clamp(u/length,0,1);
            double joint=Planet.noise(u/22,d/19,seed^51);
            double chip=Planet.noise(u/7,d/8,seed^52);
            double distance=Math.abs(d)+fade(Math.abs(d),2,26)*(5*joint+1.8*chip);
            double edge=distance-r;
            double end=fade(u,-120,80)*(1-fade(u,length*.93,length+230));
            double cut=end*(1-fade(edge,-.21*r,15+.22*r));
            double floor=end*(1-fade(distance/r,.19,.86));
            double bottom=77+92*(1-fade(t,.02,.93))+15*Planet.noise(u/81,7,seed)+9*joint+3.5*chip;
            // 底部偏向单侧的深沟，崩积坡向上逐渐变陡，避免平坦的路基。
            double toe=Math.min(1.4,Math.abs(d/r+.22*Planet.noise(u/109,5,seed)));
            double bed=Math.max(69,bottom+(.24+.76*(1-t))*(31*toe+68*toe*toe));
            Gallery gallery=Gallery.at(seed,u,d,r,Math.min(1,t),end);
            return new Ravine(bed,cut,floor,gallery);
        }
    }

    /** 由正交的距离场掏出插入两岸的巷道和内侧洞厅。洞口与纵向岔道共用层位。 */
    record Gallery(long seed,double edge,double portal,double level,double chamber,double strength) {
        static Gallery at(long seed,double u,double side,double radius,double t,double end) {
            double edge=Math.abs(side)-radius;
            if(edge< -48||edge>151||end<.24||t>.87)return null;
            long salt=side<0?seed^0x9475:seed^0x581;
            double a=u+39*Planet.noise(u/171,3,salt)+17*Planet.noise(edge/68,u/141,salt^8)
                    +62*Planet.point(2,5,salt);
            double portal=Math.abs(Math.IEEEremainder(a,183));
            double level=118+178*(1-t)+21*Planet.noise(u/113,5,salt)
                    +11*Planet.noise(u/77,edge/49,salt^7)-.17*edge;
            double chamber=edge-76-21*Planet.noise(u/112,4,salt);
            return new Gallery(salt,edge,portal,level,chamber,end*(1-fade(t,.67,.87)));
        }
        double density(int x,int y,int z,double top,double solid) {
            if(y>top+2||y<72)return solid;
            double dy=y-level;
            if(Math.abs(dy)<33 && edge> -40 && (portal<36 || Math.abs(chamber)<28)) {
                double rough=FaceNoise.field(seed,x,y,z,11,9);
                double tunnel= Math.min(12-Math.hypot(portal,dy*1.18),137-edge);
                double branch=9-Math.hypot(chamber,dy+4*rough);
                double room=21-Math.sqrt(.74*chamber*chamber+portal*portal+.93*dy*dy);
                double hollow=Math.max(room,Math.max(tunnel,branch))+3.4*rough-24*(1-strength);
                solid=Math.min(solid,-MountainSurface.LIMIT*Math.clamp(hollow/3,-1,1));
            }
            if(Math.abs(edge)<39 && y<top-5 && y>level-86) {
                double seam=FaceNoise.field(seed^46,x+.22*y,y,z,16,28)
                        +.48*FaceNoise.field(seed^63,x,y,z,6,9);
                double hollow=15*seam-edge-5;
                double cut=Math.min(hollow, Math.min(y-level+86,top-y-5));
                double amount=strength*fade(edge,-39,-9)*(1-fade(edge,21,39));
                solid-=amount*Math.max(0,solid+MountainSurface.LIMIT*Math.clamp(cut/4,-1,1));
            }
            return solid;
        }
    }

    static Ravine at(List<Route> routes,int x,int z) {
        for(int i=0;i<routes.size();i++) {
            var r=routes.get(i);
            var sample=r.sample(x,z);
            if(sample!=null)return sample;
        }
        return null;
    }

    // 沿背山一侧试探多条出谷方向，要求台面、过渡带和陆上低地依次出现。
    // 维护提示：旧高原裂谷与新版融水河道分开规划。修复瀑布或悬河时不要重新启用深裂谷。
    static List<Route> plan(ReliefZones zones,EarthLayout earth,int pole,long seed) {
        var routes=new ArrayList<Route>();
        for(var center:zones.centers()) {
            int x=center.x(),z=center.z();
            int step=Math.clamp(pole/160,48,192);
            long key=seed^((long)x<<32)^Integer.toUnsignedLong(z);
            Route best=null;
            double score=-1e9;
            for(int k=0;k<48;k++) {
                double angle=(k+.32*Planet.point(k,1,key))*Math.TAU/48;
                double dx=Math.cos(angle),dz=Math.sin(angle);
                int rim=0;
                double penalty=0;
                for(int u=step;u<Math.min(2*pole,38000);u+=step) {
                    int bx=x+(int)Math.round(dx*u),bz=z+(int)Math.round(dz*u);
                    var q=zones.zone(bx,bz);
                    if(Math.abs(bx)>2*pole-500||Math.abs(bz)>.71*pole||q.fjord()>.04||earth.margin(bx,bz)<.043)break;
                    if(q.plateau()>.94)rim=u;
                    penalty+=q.range()*step;
                    if(q.plateau()>.055)continue;
                    if(u-rim<470||u<930)break;
                    int start=Math.max(0,rim-Math.min(2700,u/3));
                    var route=new Route(x+(int)Math.round(start*dx),z+(int)Math.round(start*dz),dx,dz,u-start,key);
                    double rank=Math.min(7000,u-rim)-5*penalty+.18*rim-620*zones.aspect(bx,bz);
                    if(rank>score && inland(route,earth,zones)) {best=route;score=rank;}
                    break;
                }
            }
            if(best!=null)routes.add(best);
        }
        return List.copyOf(routes);
    }

    private static boolean inland(Route r,EarthLayout earth,ReliefZones zones) {
        for(int u=0;u<=r.length+220;u+=128)for(int k=-1;k<=1;k++){
            double v=k*(r.radius(u)+95);
            int x=r.x(u,v),z=r.z(u,v);
            if(earth.margin(x,z)<.022 || zones.fjord(x,z)>.06)return false;
        }
        return true;
    }
}
