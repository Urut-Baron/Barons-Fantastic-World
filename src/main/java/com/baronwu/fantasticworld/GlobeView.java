package com.baronwu.fantasticworld;

/**
 * alpha.52 正射投影。绘图、标记和点击共用相同的坐标换算，避免跨经线时选到球背面。
 * 屏幕坐标按视窗半径归一化，正 Y 向上。缩放锚点保持在指针下方。
 */
record GlobeView(int pole,int west,int span,double lon,double lat,double zoom) {
    static final double MAX_ZOOM=4096;
    record Geo(double lon,double lat) {}
    record Pixel(double x,double y) {}
    record Block(int x,int z) {}

    static GlobeView center(int pole,int west,int span,int x,int z) {
        return new GlobeView(pole,west,span,((x-(double)west)/span-.5)*Math.TAU,
                -Math.PI*.5*Math.clamp((double)z/pole,-1,1),1);
    }
    GlobeView move(double lon,double lat,double zoom) {
        return new GlobeView(pole,west,span,Math.IEEEremainder(lon,Math.TAU),
                Math.clamp(lat,-Math.PI/2,Math.PI/2),Math.clamp(zoom,1,MAX_ZOOM));
    }
    Geo point(double x,double y) {
        double u=x/zoom,v=y/zoom,d=1-u*u-v*v;
        if(d<0 || Math.abs(x)>1 || Math.abs(y)>1) return null;
        double front=Math.sqrt(d);
        return new Geo(lon+Math.atan2(u,front*Math.cos(lat)-v*Math.sin(lat)),
                Math.asin(Math.clamp(v*Math.cos(lat)+front*Math.sin(lat),-1,1)));
    }
    Block block(Geo p) {
        int x=west+(int)Math.floorMod(Math.round((p.lon/Math.TAU+.5)*span),span);
        return new Block(x,(int)Math.round(-p.lat*pole*2/Math.PI));
    }
    Pixel project(int x,int z) {
        if(Math.abs(z)>pole)return null;
        return project(new Geo(((x-(double)west)/span-.5)*Math.TAU,-Math.PI*.5*z/pole));
    }
    Pixel project(Geo p) {
        double a=p.lon()-lon,b=p.lat();
        double t=Math.cos(b)*Math.cos(a);
        if(t*Math.cos(lat)+Math.sin(b)*Math.sin(lat)<0) return null;
        double u=zoom*Math.cos(b)*Math.sin(a),v=zoom*(Math.sin(b)*Math.cos(lat)-t*Math.sin(lat));
        return Math.abs(u)>1 || Math.abs(v)>1 ? null : new Pixel(u,v);
    }
    GlobeView focus(double x,double y,double factor) {
        Geo target=point(x,y);
        double next=Math.clamp(zoom*factor,1,MAX_ZOOM);
        if(target==null || next==zoom) return this;
        double u=x/next,v=y/next,d=1-u*u-v*v;
        if(d<=0) return move(lon,lat,next);
        double front=Math.sqrt(d);
        double b=Math.asin(Math.clamp(Math.sin(target.lat)/Math.sqrt(1-u*u),-1,1))-Math.atan2(v,front);
        b=Math.clamp(b,-Math.PI/2,Math.PI/2);
        return move(target.lon-Math.atan2(u,front*Math.cos(b)-v*Math.sin(b)),b,next);
    }
}
