package com.baronwu.fantasticworld;

import java.util.Arrays;
import java.util.PriorityQueue;

/**
 * alpha.53 在与 MarineClimate 一致的经纬网格上识别真实相连的陆地。
 * 每个非极地大陆只放一个高原源点。海岸距离和山带在建图时算好，生成时只做插值。
 */
final class ReliefZones {
    static final int W=256,H=W/2,N=W*H;
    // 约占经纬图 0.3% 的陆地才计为大陆，避免岛链长出一串高原。
    static final int MIN_CELLS=100;
    private final int pole;
    private final long seed;
    long seed(){return seed;}
    int pole(){return pole;}
    private final TerrainOptions options;
    private final float[] distance=new float[N], equatorSide=new float[N], coast=new float[N];
    private final EarthLayout earth;
    // alpha.93 沙漠选址用真实水汽影响；sculptedCoasts 关闭时为 null，回退外海网格步数。
    private final MarineClimate marine;
    private final boolean shaped, openValleys, plateauPeaks, alpineChains, alpineFlanks;
    private final PlateauEdge edge;
    private final float[] basin=new float[N];
    private final HighlandDrainage drainage;
    private final boolean asymmetric, linked, curved, snowy, snowcapDetail, alpineBands, naturalFoothills, mountainValleys;
    private final java.util.List<HangingValleys.Site> mountainSites;
    java.util.List<HangingValleys.Site> mountainSites() {return mountainSites;}
    boolean linked() {return linked;}
    boolean curved() {return curved;}
    boolean snowy() {return snowy;}
    boolean snowcapDetail() {return snowcapDetail;}
    boolean alpineBands() {return alpineBands;}
    boolean mountainValleys() {return mountainValleys;}
    boolean naturalFoothills() {return naturalFoothills;}
    TerrainOptions options() {return options;}
    double apronTransition() {return naturalFoothills ? options.transition() : 0;}
    private final java.util.List<Ravine.Route> routes;
    java.util.List<Ravine.Route> routes() {return routes;}
    // alpha.104 将林地版本随每片沙漠传给剖面，预览与实地均不读取其他世界的开关。
    // alpha.91 风蚀沙漠选址结果；alpha.93 改为多斑块，按气候网格在每个炎热干旱内陆斑块中心各一片。
    private final java.util.List<AeolianDesert> aeolian;
    java.util.List<AeolianDesert> aeolian() {return aeolian;}
    // 取该列权重最大的沙漠；重叠区只由主导沙漠抬升与装饰，避免双重叠加。
    AeolianDesert dominant(int x,int z) {
        AeolianDesert best=null;
        double bw=0;
        for(var d:aeolian) {
            double w=d.weight(x,z);
            if(w>bw){bw=w;best=d;}
        }
        return best;
    }
    boolean asymmetric() {return asymmetric;}
    double aspect(int x,int z) {return grid(equatorSide,x,z);}
    // alpha.105 保留洪泛编号。海峡两岸即使很近，也不能把另一大陆的谷口计为本地出口。
    private final short[] continent=new short[N];
    int continent(int x,int z) {
        int row=Math.clamp((int)Math.floor((double)z*H/(2*pole)+H*.5),0,H-1);
        return continent[row*W+Math.floorMod((int)Math.floor((double)x*W/(4*pole)+W*.5),W)];
    }
    private final java.util.List<Center> centers=new java.util.ArrayList<>();
    record Center(int x,int z,int cells,int target) {}
    java.util.List<Center> centers() {return java.util.List.copyOf(centers);}
    private record Step(int cell,double cost) implements Comparable<Step> {
        public int compareTo(Step other) {return Double.compare(cost,other.cost);}
    }

    ReliefZones(EarthLayout earth,long seed,TerrainOptions options,Geography geo,double scale,MarineClimate marine) {
        this.marine=marine;
        pole=geo.pole();
        alpineFlanks=geo.flanksEnabled();
        alpineChains=geo.chainsEnabled();
        plateauPeaks=geo.peaks();
        boolean fronts=alpineFlanks && geo.canyonValleys() && geo.openValleys();
        curved=fronts && geo.curvedFoothills();
        snowy=curved && geo.snowyRanges();
        snowcapDetail=snowy && geo.snowcapDetail();
        alpineBands=snowcapDetail && geo.alpineBands();
        naturalFoothills=alpineBands && geo.naturalFoothills();
        mountainValleys=naturalFoothills && geo.mountainValleys();
        linked=curved || (fronts && geo.archedCliffs());
        asymmetric=linked || (fronts && geo.deepRavines());
        edge=geo.broad()?new PlateauEdge(earth,pole,options,alpineChains,asymmetric):null;
        shaped=geo.shapedHighlands();
        openValleys=shaped && geo.openValleys() && options.plateau().weight()>0;
        this.earth=earth;this.seed=seed;this.options=options;
        // 无高原的网格用大于影响半径的距离填充。距离图只在陆地内部传播。
        Arrays.fill(distance,2);
        var land=new boolean[N];
        var depth=new int[N];
        var queue=new int[N];
        int tail=0;
        for(int i=0;i<N;i++) {
            land[i]=earth.margin(x(i),z(i))>=0;
            if(!land[i])queue[tail++]=i;
        }
        // 水陆距离用于让高原避开海岸。东西环绕，南北不环绕。
        for(int head=0;head<tail;head++) {
            int i=queue[head];
            for(int k=0;k<4;k++) {
                int j=neighbor(i,k);
                if(j>=0 && land[j] && depth[j]==0) {
                    depth[j]=depth[i]+1;
                    queue[tail++]=j;
                }
            }
        }
        // 峡湾只靠外海，内陆湖泊不算。选取最大连通水域作为全球海洋。
        boolean[] seen=new boolean[N];
        int largest=0,sea=-1;
        for(int i=0;i<N;i++) if(!land[i] && !seen[i]) {
            int count=flood(i,land,seen,queue);
            if(count>largest){sea=i;largest=count;}
        }
        Arrays.fill(seen,false);
        if(sea>=0) {
            tail=flood(sea,land,seen,queue);
            Arrays.fill(coast,10);
            for(int i=0;i<tail;i++) coast[queue[i]]=0;
            for(int head=0;head<tail;head++) {
                int i=queue[head];
                if(coast[i]>=9)continue;
                for(int k=0;k<4;k++) {
                    int j=neighbor(i,k);
                    if(j>=0 && coast[j]==10) {
                        coast[j]=coast[i]+1;queue[tail++]=j;
                    }
                }
            }
        } else Arrays.fill(coast,10);
        if(options.plateau().weight()==0){drainage=null;mountainSites=java.util.List.of();routes=java.util.List.of();aeolian=aeolianPlan();return;}
        var costs=new double[N];
        Arrays.fill(costs,Double.POSITIVE_INFINITY);
        for(int i=0;i<N;i++) if(land[i] && !seen[i]) {
            int count=flood(i,land,seen,queue);
            if(count>=MIN_CELLS) place(queue,count,depth,costs);
        }
        if(edge!=null) edge.finish(distance,land);
        mountainSites=linked && geo.hangingValleys() && options.mountain().weight()>0 && options.plateau().weight()>0
                ? StoneArch.plan(this,earth,pole,seed,rift(IcecrownRift.place(seed,1),scale),curved) : java.util.List.of();
        routes=asymmetric && !linked ? Ravine.plan(this,earth,pole,seed) : java.util.List.of();
        if(!asymmetric && shaped && !centers.isEmpty()) {
            double[] surface=new double[N];
            for(int i=0;i<N;i++)if(land[i]) {
                int x=x(i),z=z(i);
                Zone zone=zone(x,z);
                // 使用未下切的高原、山肩和盆底规划出水口，无需加载区块。
                surface[i]=zone.plateau*(edge!=null ? 268 : 292-57*basin[i])+250*zone.range*Math.min(1,options.mountain().weight())
                        +10+9*noise(x,z,42,122);
            }
            drainage=new HighlandDrainage(pole,earth,land,surface,this.openValleys?centers:null,geo.canyonValleys(),edge!=null,alpineChains);
        } else drainage=null;
        aeolian=aeolianPlan();
    }

    // alpha.102 两种选址共用当前地图的风蚀版本，预览不再借用另一张地图的活动设置。
    private java.util.List<AeolianDesert> aeolianPlan() {
        // alpha.93 新世界用多斑块气候分布；旧存档缺 aeolianClimate 键时沿用 alpha.91 单斑块算法。
        return options.aeolianClimate() ? aeolianPlanClimate() : aeolianPlanSingle();
    }

    /** alpha.91 单斑块选址（旧存档兼容）：全球评分最高的一处炎热干旱内陆，面积为最大高原的 1/5。 */
    private java.util.List<AeolianDesert> aeolianPlanSingle() {
        var band=options.aeolian();
        if(band.weight()==0)return java.util.List.of();
        int target=0;
        for(var c:centers) target=Math.max(target,c.target());
        double radius=target>0 ? Math.sqrt(target/(5*Math.PI))*(pole/64.) : pole/16.;
        radius=Math.min(radius*Math.pow(band.size(),.425),pole*.22);
        double relief=Math.min(460,190*Math.sqrt(radius/285.))*band.height();
        int probe=(int)Math.ceil(radius*.95);
        int anchor=-1;
        double best=0;
        for(int i=0;i<N;i++) {
            if(coast[i]<AeolianDesert.DRY_COAST)continue;
            int x=x(i),z=z(i);
            if(Math.abs(z)>=AeolianDesert.HOT_LAT*pole)continue;
            if(Math.abs(x)+probe>=2*pole)continue;
            if(grid(distance,x,z)<1.6 || earth.margin(x,z)<.06)continue;
            var q=zone(x,z);
            if(q.plateau()>=.05 || q.range()>.04 || q.fjord()>.01 || section(x,z).weight()>.05)continue;
            boolean fits=true;
            for(int k=0;k<9 && fits;k++) {
                int px=x+(k==8?0:(int)(probe*DX[k%8]*(k<4?1:.707)));
                int pz=z+(k==8?0:(int)(probe*DZ[k%8]*(k<4?1:.707)));
                if(earth.margin(px,pz)<.02 || grid(distance,px,pz)<1.45
                        || HangingValleys.at(mountainSites,px,pz)!=null
                        || Ravine.at(routes,px,pz)!=null)fits=false;
            }
            if(!fits)continue;
            double score=coast[i]+1.5*(1-Math.abs(z)/(AeolianDesert.HOT_LAT*pole))
                    +.8*Planet.point(i%W,i/W,seed^0xAE0L);
            if(score>best){best=score;anchor=i;}
        }
        if(anchor<0)return java.util.List.of();
        double angle=Math.TAU*Planet.point(anchor%W,anchor/W,seed^0xAE1L);
        long salt=seed^((long)x(anchor)<<32)^Integer.toUnsignedLong(z(anchor));
        return java.util.List.of(new AeolianDesert(x(anchor),z(anchor),Math.cos(angle),Math.sin(angle),
                radius,relief,band.weight(),salt,options.useMesas(),options.useGardens(),options.useGalleries()));
    }

    /**
     * alpha.93 风蚀沙漠多斑块选址：仿原版沙漠的气候分布，在炎热（低纬）、干旱（远海）、内陆低地的
     * 每个气候斑块中心各生成一片。评分 = 距海步数 + 赤道偏好 + 低频噪声斑块（约 1800 格波长，
     * 近似原版植被/湿度噪声的斑块尺度）；取评分局部极大值为候选，按分数降序贪心放置，
     * 足迹间距 ≥ 半径和的 85% 防止重度重叠。裂谷实际落点在纬度 .45 以上冷海岸，与热带带不重叠。
     */
    private java.util.List<AeolianDesert> aeolianPlanClimate() {
        var band=options.aeolian();
        if(band.weight()==0)return java.util.List.of();
        double[] score=new double[N];
        for(int i=0;i<N;i++) {
            int x=x(i),z=z(i);
            // alpha.93 干旱判定用真实水汽影响（含内陆湖）；无海洋气候时回退外海网格步数。
            double dry=marine!=null ? 1-marine.influence(x,z) : coast[i]/10.;
            if(marine!=null ? marine.influence(x,z)>=AeolianDesert.DRY_INFLUENCE : coast[i]<AeolianDesert.DRY_COAST)
                {score[i]=-1;continue;}
            if(Math.abs(z)>=AeolianDesert.HOT_LAT*pole){score[i]=-1;continue;}
            if(grid(distance,x,z)<1.6 || earth.margin(x,z)<.06){score[i]=-1;continue;}
            var q=zone(x,z);
            // alpha.93 直接按真实分区值门控：broadPlateaus 的 PlateauEdge 会重塑台面裙边，距离场阈值不等价。
            if(q.plateau()>=.05 || q.range()>.04 || q.fjord()>.01 || section(x,z).weight()>.05){score[i]=-1;continue;}
            double patch=Planet.noise(x/900.,z/900.,seed^0xAE2L)*.5+.5;
            score[i]=10*dry+1.5*(1-Math.abs(z)/(AeolianDesert.HOT_LAT*pole))+2.5*patch;
        }
        // 局部极大值（严格大于邻域）作为斑块中心候选。
        var cands=new java.util.ArrayList<int[]>();
        for(int j=0;j<H;j++)for(int i=0;i<W;i++) {
            int idx=j*W+i;
            if(score[idx]<=0)continue;
            boolean max=true;
            for(int dj=-1;dj<=1 && max;dj++)for(int di=-1;di<=1;di++) {
                if(di==0 && dj==0)continue;
                int ni=i+di,nj=j+dj;
                if(ni<0 || ni>=W || nj<0 || nj>=H)continue;
                if(score[nj*W+ni]>score[idx]){max=false;break;}
            }
            if(max)cands.add(new int[]{idx,(int)(score[idx]*1000)});
        }
        cands.sort((a,b)->Integer.compare(b[1],a[1]));
        var placed=new java.util.ArrayList<AeolianDesert>();
        for(var c:cands) {
            int i=c[0],x=x(i),z=z(i);
            // 半径基准极距/32（默认世界约 1000 格），随斑块评分 0.6–1.3 倍、aeolianSize 开方缩放。
            double norm=Math.clamp(c[1]/1000./14,0,1);
            double radius=Math.min((pole/32.)*(.6+.7*norm)*Math.pow(band.size(),.5),pole*.1);
            double relief=Math.min(460,190*Math.sqrt(radius/285.))*band.height();
            int probe=(int)Math.ceil(radius*.95);
            if(Math.abs(x)+probe>=2*pole)continue;
            boolean sep=true;
            for(var p:placed)
                if(Math.hypot(x-p.x(),z-p.z())<(radius+p.radius())*.85){sep=false;break;}
            if(!sep)continue;
            boolean fits=true;
            for(int k=0;k<9 && fits;k++) {
                int px=x+(k==8?0:(int)(probe*DX[k%8]*(k<4?1:.707)));
                int pz=z+(k==8?0:(int)(probe*DZ[k%8]*(k<4?1:.707)));
                if(earth.margin(px,pz)<.02 || grid(distance,px,pz)<1.45
                        || HangingValleys.at(mountainSites,px,pz)!=null
                        || Ravine.at(routes,px,pz)!=null)fits=false;
            }
            if(!fits)continue;
            double angle=Math.TAU*Planet.point(i%W,i/W,seed^0xAE1L);
            long salt=seed^((long)x<<32)^Integer.toUnsignedLong(z);
            placed.add(new AeolianDesert(x,z,Math.cos(angle),Math.sin(angle),radius,relief,band.weight(),salt,options.useMesas(),options.useGardens(),options.useGalleries()));
        }
        return java.util.List.copyOf(placed);
    }
    private int x(int i) {return (int)Math.round(((i%W+.5)/W-.5)*4*pole);}
    private int z(int i) {return (int)Math.round(((i/W+.5)/H-.5)*2*pole);}
    private static final int[] DX={1,-1,0,0,1,1,-1,-1}, DZ={0,0,1,-1,1,-1,1,-1};
    static int neighbor(int i,int k) {
        int row=i/W+DZ[k];
        return row<0 || row>=H?-1:row*W+Math.floorMod(i%W+DX[k],W);
    }
    private static int flood(int start,boolean[] land,boolean[] seen,int[] queue) {
        int tail=1;queue[0]=start;seen[start]=true;
        for(int head=0;head<tail;head++) for(int k=0;k<4;k++) {
            int j=neighbor(queue[head],k);
            if(j>=0 && !seen[j] && land[j]==land[start]) {
                seen[j]=true;queue[tail++]=j;
            }
        }
        return tail;
    }

    // 裂谷单独塑形，也要避开普通平原。优先选有足够空间容纳谷肩的冷海岸。
    IcecrownRift rift(IcecrownRift original,double scale) {
        // 谷肩最长半径约 1450 格，随世界收缩到两三个海岸网格以内。
        double span=Math.pow(options.rift().size(),.4);
        double size=options.scaled()?Math.min(scale,pole/32000.)*span:Math.min(scale*span,pole/32000.);
        int anchor=-1;
        double best=0;
        int radius=(int)Math.ceil(1450*size);
        for(int i=0;i<N;i++) {
            if(coast[i]<1 || coast[i]>5)continue;
            int x=x(i),z=z(i);
            if(Math.abs(x)+radius>=2*pole)continue;
            double score=fjord(x,z)*(.85+.15*Planet.point(i%W,i/W,seed^857));
            if(score<=best || earth.margin(x,z)<.06)continue;
            boolean fits=true;
            for(int k=0;k<8;k++) {
                int dx=(int)(radius*DX[k]*(k<4?1:.707));
                int dz=(int)(radius*DZ[k]*(k<4?1:.707));
                if(earth.margin(x+dx,z+dz)<.01 || fjord(x+dx,z+dz)<.08) {
                    fits=false;break;
                }
            }
            if(fits){best=score;anchor=i;}
        }
        return new IcecrownRift(anchor<0?0:x(anchor),anchor<0?0:z(anchor),original.cos(),original.sin(),
                size,anchor<0?0:options.rift().weight());
    }

    private void place(int[] cells,int count,int[] depth,double[] costs) {
        double sx=0,sy=0,row=0;
        for(int k=0;k<count;k++) {
            int i=cells[k];
            double angle=(i%W)*Math.TAU/W;
            sx+=Math.cos(angle);sy+=Math.sin(angle);row+=i/W;
        }
        row/=count;
        // 极地冰盖保留为冰盖。普通大陆的目标偏西、偏赤道一侧，南半球翻转。
        if(Math.abs(row+.5-H*.5)>.76*H/2)return;
        double col=Math.atan2(sy,sx)*W/Math.TAU;
        double radius=Math.sqrt(count/Math.PI);
        double direction=row+.5<H*.5?1:-1;
        double targetX=col-.36*radius;
        double targetZ=row+direction*Math.min(.31*radius,Math.abs(row+.5-H*.5)*.7);
        // alpha.81 高原偏向大陆一翼。让赤道侧的弧形分水岭靠近大陆中部。
        // 维护提示：高原在大陆上的偏移由这里决定。修改山谷的展开角度应去 ValleyFan，避免连高原湖区一起移动。
        if(mountainValleys && options.valley().divides()) {
            double skew=Planet.point(cells[0]%W,cells[0]/W,seed^8150);
            targetX=col+.39*skew*radius;
            targetZ=row-direction*(.42+.13*Planet.point(cells[0]%W,cells[0]/W,seed^8151))*radius;
        }
        double best=Double.NEGATIVE_INFINITY;
        int center=-1;
        for(int k=0;k<count;k++) {
            int i=cells[k];
            double dx=Math.IEEEremainder(i%W-targetX,W);
            double dz=i/W-targetZ;
            double score=Math.min(depth[i],radius*.5)-.75*Math.hypot(dx,dz)
                    +.08*radius*Planet.point(i%W,i/W,seed);
            if(score>best){center=i;best=score;}
        }
        // 一次洪泛内按带方向的最短路径扩张。沿东西方向更宽，海岸和细陆桥通行代价高。
        var frontier=new PriorityQueue<Step>();
        frontier.add(new Step(center,0));costs[center]=0;
        var band=options.plateau();
        // 新版默认目标覆盖约八分之一。权重只调面积，避免同一块大陆随机出现多个中心。
        double variation=Planet.point(center%W,center/W,seed^0x664dL);
        double fraction=edge==null ? .155 : alpineChains ? .237+.014*variation : .303+.037*variation;
        double share=Math.clamp(fraction*Math.pow(options.plateauScale(),.85)*Math.sqrt(band.weight()),.025,.52);
        int target=(int)Math.round(count*share);
        // 以每块大陆的台面半径为尺度。沿偏转的褶皱方向更易连成片，避开高阻力的岩带。
        double span=Math.sqrt(target/Math.PI);
        double tilt=.62*Planet.point(center%W,center/W,seed^392);
        double aspect=1.22+.3*Planet.point(center%W,center/W,seed^394);
        int frequency=(int)Math.round(W/Math.max(2,.57*span));
        int placed=0;
        double limit=0;
        while(!frontier.isEmpty()) {
            Step step=frontier.remove();
            int i=step.cell();
            if(step.cost()!=costs[i])continue;
            if(++placed==target)limit=step.cost();
            if(limit>0 && step.cost()>2*limit) break;
            for(int k=0;k<8;k++) {
                int j=neighbor(i,k);
                if(j<0 || depth[j]==0)continue;
                if(k>=4 && (depth[neighbor(i,DX[k]>0?0:1)]==0 || depth[neighbor(i,DZ[k]>0?2:3)]==0))continue;
                double shore=1+2.5/(depth[j]*depth[j]);
                double travel=k<2?.78:k<4?1.2:1.43;
                double next=step.cost()+travel*shore*(1+.24*Planet.point(j%W,j/W,seed^391));
                if(shaped) {
                    double across=DZ[k]-tilt*DX[k];
                    double along=DX[k]+tilt*DZ[k];
                    double rock=noise(x(j),z(j),frequency,164)+.45*noise(x(j),z(j),frequency*2,165);
                    double stepCost=Math.hypot(along/aspect,across*aspect);
                    next=step.cost()+stepCost*shore*Math.exp(.83*rock);
                }
                if(next<costs[j]){costs[j]=next;frontier.add(new Step(j,next));}
            }
        }
        if(limit<=0)return;
        // 盆地偏离高原中心，沿褶皱延伸。大小随台面缩放，保留大片未下沉的草地。
        double offsetX=.32*Planet.point(center%W,center/W,seed^396);
        double offsetZ=.28*Planet.point(center%W,center/W,seed^397);
        centers.add(new Center(x(center),z(center),count,target));
        for(int n=0;n<count;n++)continent[cells[n]]=(short)centers.size();
        if (edge!=null) edge.continent(cells,count,center,seed);
        for(int k=0;k<count;k++) {
            int i=cells[k];
            if(shaped && edge==null && costs[i]<limit*1.5) {
                double dx=Math.IEEEremainder(i%W-center%W,W)/span-offsetX;
                double dz=(i/W-center/W)/span-offsetZ;
                double along=dx+tilt*dz,across=dz-tilt*dx;
                double rim=Math.hypot(along/.55,across/.33)+.19*noise(x(i),z(i),frequency,166);
                basin[i]=(float)smooth(1.2-rim);
            }
            distance[i]=(float)Math.min(2,costs[i]/limit);
            equatorSide[i]=(float)Math.clamp(direction*(i/W-center/W)/(limit*.62),-1,1);
        }
    }

    private double grid(float[] field,int x,int z) {
        return grid(field,x,z,pole);
    }
    static double grid(float[] field,int x,int z,int pole) {
        double u=(double)x*W/(4*pole)+W*.5-.5;
        double v=Math.clamp((double)z*H/(2*pole)+H*.5-.5,0,H-1);
        int a=(int)Math.floor(u),b=(int)v;
        double tx=u-a,tz=v-b;
        int l=Math.floorMod(a,W),r=(l+1)%W,n=b*W,s=Math.min(H-1,b+1)*W;
        return ((1-tx)*field[n+l]+tx*field[n+r])*(1-tz)+((1-tx)*field[s+l]+tx*field[s+r])*tz;
    }
    private static double smooth(double t) {
        t=Math.clamp(t,0,1);
        return t*t*(3-2*t);
    }
    // 复用全球海陆的周期噪声，保证同一座高原跨换日线时连续。
    private double noise(int x,int z,int frequency,long salt) {
        return earth.noise((double)x/pole,(double)z/pole,frequency,salt);
    }
    double fjord(int x,int z) {
        // 40.5° 开始过渡到寒冷海岸，在 79.2° 前淡出，保留极地冰盖。
        double lat=Math.abs((double)z)/pole;
        if(lat<.45 || lat>=.88)return 0;
        double near=grid(coast,x,z);
        if(near>=6)return 0;
        double belt=smooth((lat-.45)/.13)*smooth((.88-lat)/.09);
        double reach=smooth((5.4-near+.72*noise(x,z,59,111)) / 3.8);
        double region=smooth((noise(x,z,13,112)+.28*noise(x,z,34,113)+.14)/.44);
        return belt*reach*region;
    }
    record Zone(double plateau,double range,double fjord) {}
    Zone zone(int x,int z) {
        return zone(x,z,linked?HangingValleys.at(mountainSites,x,z):null);
    }
    private Zone zone(int x,int z,HangingValleys.Site site) {
        double fjord=fjord(x,z);
        if(edge!=null) {
            var q=edge.zone(x,z,grid(equatorSide,x,z),fjord,linked,
                    mountainValleys && options.valley().divides() && options.mountain().weight()>0);
            if(!linked)return q;
            return site==null ? q : StoneArch.zone(site,x,z,q,options.mountain().size(),snowy);
        }
        double d=grid(distance,x,z);
        if(d>=1.75)return new Zone(0,0,fjord);
        double side=grid(equatorSide,x,z);
        double offset=.16*noise(x,z,21,101)+.073*noise(x,z,63,102)+.026*noise(x,z,174,103);
        if(shaped)offset=.085*noise(x,z,49,101)+.05*noise(x,z,105,102)+.026*noise(x,z,251,103);
        d+=offset*smooth(d/.62);
        double plateau=smooth((1.26-d)/.49);
        // 近赤道的外缘形成连续主脊，背侧低，台面中间留给草甸和盆地。
        double width=.29*Math.pow(options.mountain().size(),.24);
        if(shaped) {
            // alpha.54 让主脊沿地质走向分段。次脊从内侧并入主脊，中间的山口较低。
            double fold=noise(x,z,27,142);
            double split=noise(x,z,52,143);
            double axis=.88+.12*fold+.05*noise(x,z,119,144);
            double main=smooth(1-Math.abs(d-axis)/width);
            double inner=smooth(1-Math.abs(d-axis+.18+.14*split)/(width*.68));
            double spur=inner*smooth((split+.55)/.92);
            double pass=.48+.52*smooth((noise(x,z,41,145)+.56)/.72);
            double exposed=smooth((side+.30*noise(x,z,24,105)-.04)/.72);
            return new Zone(plateau,Math.max(main*pass,.68*spur)*exposed,fjord);
        }
        double axis=.86+.06*noise(x,z,37,104);
        double belt=smooth(1-Math.abs(d-axis)/width);
        double range=belt*smooth((side+.26*noise(x,z,24,105)-.05)/.74);
        return new Zone(plateau,range,fjord);
    }

    // alpha.54 海拔从 170 到 305 逐渐生效，低地、地下和旧存档保持原气候。
    double highland(int x,int y,int z) {
        if(edge!=null) return y<=200 ? 0 : smooth((y-200)/140.)*zone(x,z).plateau();
        if(!shaped || y<=170 || grid(distance,x,z)>=1.6)return 0;
        return smooth((y-170)/135.)*zone(x,z).plateau();
    }
    int climateHeight(int x,int y,int z) {
        double warm=highland(x,y,z)*smooth((y-170)/400.)*(1-smooth((y-710)/375.));
        return y-(int)Math.round(208*warm);
    }
    double temperature(int x,int y,int z,double base) {
        // alpha.85 保留原有草甸的热量补偿。超过本地雪线后，同步压低暖端的气候采样。
        double local=base<=-.48?base:base-.42*highland(x,y,z)*smooth((base+.48)/.68);
        if(y<210 || !snowy || !options.valley().snowBelts() || mountainSites==null)return local;
        var s=HangingValleys.at(mountainSites,x,z);
        return AlpineClimate.temperature(local,y-AlpineClimate.line(s,pole,x,z));
    }
    double humidity(int x,int y,int z,double base,double edge) {
        double high=highland(x,y,z)*edge;
        if(high==0 && (!curved || y>625 || y<55))return base;
        // 干燥台面与湿润河谷保留部分本地噪声，继续由原群系选择器配对。
        double target=high==0?base:-.29+.43*valley(x,z)+.12*noise(x,z,56,188);
        double local=base+.68*high*(target-base);
        if(!curved || y>625 || y<55 || edge<=0)return local;
        var site=HangingValleys.at(mountainSites,x,z);
        if(site==null)return local;
        // alpha.71 山脚低于旧高原气候的起点。湿度随距崖脚的距离和高度分别减弱。
        double wet=MountainApron.damp(site,site.along(x,z),site.across(x,z))
                *PeakHeight.fade(y,55,95)*(1-PeakHeight.fade(y,160,625))*edge;
        // 保留原气候差异，湿谷只向更湿润的方向混合。
        // alpha.75 保留温湿差异，避免强制把平原改成大面积热带群系。
        if(naturalFoothills)return local+wet*.46*Math.max(0,.77-local);
        return local+wet*.84*Math.max(0,.92-local);
    }

    boolean alpineFlanks() { return alpineFlanks; }
    double trail(int x,int z) { return AlpineFlanks.trail(earth,pole,x,z); }
    boolean alpineChains() { return alpineChains; }
    boolean plateauPeaks() { return plateauPeaks; }
    PlateauEdge edge() { return edge; }

    double basin(int x,int z) {return grid(basin,x,z);}
    double valley(int x,int z) {
        if(asymmetric)return section(x,z).weight();
        return drainage==null?0:drainage.valley(x,z);
    }

    ValleyNetwork.Section section(int x,int z) {
        if(asymmetric) {
            var r=Ravine.at(routes,x,z);
            return r==null ? ValleyNetwork.NONE : new ValleyNetwork.Section(r.bed()-69,r.core(),r.cut(),r);
        }
        return !openValleys || drainage==null ? ValleyNetwork.NONE : drainage.section(x,z);
    }

    // alpha.57 高原边缘按大片岩层改变坡度。缓坡与局部宽台相接，两端不超出原高度范围。
    private double apron(double p,int x,int z) {
        if(p<=0 || p>=1)return p;
        double rock=noise(x,z,38,191);
        double step=.44+.18*rock+.09*noise(x,z,106,192);
        double ledge=step*smooth(p/.4)+(1-step)*smooth((p-.54)/.46);
        double terrace=smooth(.45+.75*noise(x,z,54,193));
        // 变动仅作用于台缘，保持台面中心和平原不变。
        double ramp=p+p*(1-p)*(.68*rock+.31*noise(x,z,138,194));
        return ramp+.62*terrace*(ledge-ramp);
    }

    // alpha.78 谷头和台面取同一个褶皱场。选址期只求无山脊的台面高程，不递归查询地形或区块。
    private double tableLift(int x,int z) {
        return 270+28*noise(x,z,31,122)+5*noise(x,z,118,123);
    }
    double tableSurface(int x,int z) {
        // MountainSurface 内陆台面的参考地基为 Y88，最终几格短波细节仍由地表层处理。
        double y=PeakHeight.balanced(88+tableLift(x,z),1);
        return TerrainScale.surface(options,y,1,TerrainScale.lowland(options,earth,seed,pole,x,z));
    }

    double lift(int x,int z,double peak) {
        double h=baseLift(x,z,peak);
        // alpha.91 风蚀沙漠只在低地基底上叠加残丘与沟壑；足迹边缘权重归零，与原地形无缝衔接。
        // alpha.93 多斑块重叠时只取主导沙漠的贡献。
        var desert=dominant(x,z);
        if(desert!=null) {
            // 沟底抬升不低于 min(基底, 40)：lift 40 对应实际地表约 68+，高于海平面，防含水层灌沟。
            // 低基底区自动减小下切深度；边缘贡献归零时钳制不生效，不会出现悬崖环。
            h=Math.max(h+desert.lift(x,z),Math.min(h,40));
        }
        return Math.clamp(h,0,900);
    }

    private double baseLift(int x,int z,double peak) {
        var site=linked?HangingValleys.at(mountainSites,x,z):null;
        Zone zone=zone(x,z,site);
        double lat=Math.abs((double)z)/pole;
        double ice=smooth((lat-.74)/.24);
        // 平原仅保留低缓起伏。冰盖与高原另算基底，避免高峰在低地透出。
        int plainBands=options.scaled()?(int)Math.round(95/options.grassland().size()):95;
        double low=11+10*noise(x,z,plainBands,121)+ice*110;
        // alpha.101 让内陆平原落在约百格的缓坡上，海面、岛岸、极区和峡湾仍走旧高度。
        if(options.valley().crests() && lat<.74 && zone.fjord<.14 && zone.plateau<1)
            low+=(28+8*noise(x,z,39,10105))*PeakHeight.fade(earth.cachedMargin(x,z),.018,.072)
                    *(1-PeakHeight.fade(lat,.66,.74))*(1-PeakHeight.fade(zone.fjord,.02,.14));
        // 低地原始地面常在 Y=65–120，台面中心目标约为 Y=350–430。
        double table;
        if(edge!=null) {
            table=tableLift(x,z);
        } else {
            table=292+38*noise(x,z,42,122)+16*noise(x,z,173,123);
            if(shaped && zone.plateau>0)table-=57*basin(x,z);
        }
        double share=edge==null && openValleys ? apron(zone.plateau,x,z) : zone.plateau;
        double ground=low+(table-low)*share;
        double intensity=Math.min(1,options.mountain().weight());
        double p=Math.clamp(peak/900,0,1);
        // 主脊可接近旧版 900 格上限，海岸山带更低，重合处只取较高的一项。
        double ridge=intensity*zone.range*(250+425*p);
        if(edge!=null && zone.range>0) {
            // 让主脊跨过局部低峰，台面本身不再叠加原版山峰噪声。
            double relief=269+370*p+52*noise(x,z,81,212);
            ridge=intensity*zone.range*relief;
            if(plateauPeaks && zone.fjord<.15 && lat<.74) {
                double fadeIn=(1-PeakHeight.fade(zone.fjord,0,.15))*(1-PeakHeight.fade(lat,.69,.74));
                if (alpineChains) {
                    double chain=snowy ? AlpineRidges.snowRange(seed,pole,x,z,zone.range,p)
                            : AlpineRidges.relief(earth,pole,x,z,zone.range,p);
                    if (alpineFlanks && zone.range<.72) {
                        double shoulder=AlpineFlanks.relief(earth,pole,x,z,zone.range,chain);
                        // 雪山下方留出连续的林地，保留部分旧支脊作为草甸间的分隔。
                        chain=snowy ? chain+.42*(shoulder-chain) : shoulder;
                    }
                    // alpha.100 只补连接处被斜切噪声掏低的脊背。按山带权重淡入；
                    // 同样的强度用于台面和低地会让草坡上再长出一圈山。
                    if(snowy && options.valley().front() && zone.range>.49) {
                        double support=(341+44*noise(x,z,59,9901))*PeakHeight.fade(zone.range,.49,.78);
                        // 山组之外的长台缘也要有连续峰列。长波抬起相邻主峰，保留低鞍和原有山脚边界。
                        chain=Math.max(chain,support);
                        if(options.valley().crests()) {
                            double crest=1-Math.abs(noise(x,z,123,10106)+.35*noise(x,z,247,10107));
                            chain+=PeakHeight.fade(zone.range,.50,.86)*(31+108*PeakHeight.fade(crest,.32,.97));
                            // alpha.109 组间长脊沿斜向褶皱分出高低缺口，风蚀只在原强山带上部起作用。
                            // 保住已有支撑线、海岸、台面和山带边界，不提高整条山系的上限。
                            if(options.valley().traverse() && zone.range>.53) {
                                double groove=AlpineRidges.chute(seed,x,z);
                                double face=PeakHeight.fade(zone.range,.53,.85)*PeakHeight.fade(chain,398,620);
                                chain=Math.max(support,chain-face*(67*groove+24*(1-crest)));
                            }
                        }
                    }
                    ridge+=fadeIn*(intensity*chain-ridge);
                } else {
                    // 提高弱主脊的基底，保留鞍部、山脚位置及原本已很高的峰。
                    double r=zone.range;
                    double backbone=r+.68*(1-r)*PeakHeight.fade(r,.41,.92);
                    double crest=536+99*p+32*noise(x,z,81,212)+18*noise(x,z,219,213);
                    double target=intensity*backbone*crest;
                    ridge+=PeakHeight.fade(r,.18,.72)*Math.max(0,target-ridge)*fadeIn;
                }
            }
        }
        if(site!=null && !site.divided() && site.relief()!=null && zone.range>0) {
            ridge=ValleyRelief.shoulder(site,x,z,ridge,intensity*zone.range);
        }
        double extra=p*26;
        if(edge!=null) extra*=1-smooth(zone.plateau/.16)*(1-zone.fjord);
        double cliffs=intensity*zone.fjord*(155+405*p);
        if(shaped && zone.fjord>0) {
            // 冷海岸的宽谷底与陡峭谷壁。低频场沿岸分出山块，短尺度折线刻出岩壁。
            double inlet=Math.abs(noise(x,z,75,151)+.24*noise(x,z,186,152)+.065*noise(x,z,571,153));
            double wall=smooth((inlet-.035)/.155);
            double headland=.73+.27*smooth((noise(x,z,53,154)+.5)/.87);
            cliffs=intensity*zone.fjord*headland*(42+wall*(216+364*Math.sqrt(p)));
        }
        if(openValleys && drainage!=null) {
            ValleyNetwork.Section valley=section(x,z);
            // 只切入高原及其主脊。峡湾、冰盖与低地不接受新的山体抬升。
            double cut=valley.weight()*(1-zone.fjord)*(1-ice);
            double lift=ground+Math.max(ridge,cliffs)+extra;
            lift-=cut*Math.max(0,lift-valley.rise());
            return Math.clamp(lift,0,900);
        }
        if(!asymmetric && shaped && (zone.plateau>0 || ridge>0)) {
            double cut=valley(x,z);
            ground-=Math.min(143,.63*(table-low))*zone.plateau*cut;
            ridge*=1-.78*cut;
        }
        return Math.clamp(ground+Math.max(ridge,cliffs)+extra,0,900);
    }
}
