package com.baronwu.fantasticworld;

import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.ScatteredFeaturePiece;

/**
 * alpha.105 结构登记之前按每个实际构件判断水位冲突。只读取本世界的已规划河床，
 * 不加载区块，也不对已经生成的建筑执行删改。
 */
public final class WaterClearance {
    private WaterClearance() {}

    public static boolean overlaps(StructureStart start,long seed) {
        var p=AtlasSettings.active.planet();
        if(p==null || p.seed()!=seed || !p.options().valley().passes())return false;
        for(var piece:start.getPieces())
            if(intersects(p,piece.getBoundingBox(),piece instanceof ScatteredFeaturePiece))return true;
        return false;
    }

    static boolean intersects(Planet p,BoundingBox box) {
        return intersects(p,box,false);
    }

    // alpha.105 神殿等贴地构件在登记时使用占位高度，装饰时才按最低地面/平均地面移动。
    // 只对这种构件查整片地基的投影。固定高度的地下矿井、高架桥继续按三维包围盒避让。
    static boolean intersects(Planet p,BoundingBox box,boolean followsGround) {
        if(!p.options().valley().passes() || !followsGround && box.maxY()<64)return false;
        for(var site:p.valleys()) {
            if(!site.divided() || !site.valleyScale().passes())continue;
            var r=site.divide();
            // 只检查山前融水范围。地下矿井和留足净空的桥梁仍可生成。
            int reach=(int)Math.ceil(4100*r.scale());
            int middle=box.getCenter().getX();
            int origin=middle-site.relativeX(middle);
            if(!box.intersects(origin-reach,site.z()-reach,origin+reach,site.z()+reach)
                    || !followsGround && box.minY()>r.head()+18)continue;
            // 每三格复核一列并包含两端。两格水平缓冲吸收取整误差与薄墙边的侧向进水。
            int x1=Math.min(box.maxX()+2,origin+reach),z1=Math.min(box.maxZ()+2,site.z()+reach);
            for(int x=Math.max(box.minX()-2,origin-reach);;x=Math.min(x1,x+3)) {
                for(int z=Math.max(box.minZ()-2,site.z()-reach);;z=Math.min(z1,z+3)) {
                    double a=site.along(x,z)/r.scale();
                    if(a>=0 && a<3310) {
                        var w=CascadeValley.water(r,site,a,site.across(x,z)/r.scale());
                        if(w!=null && w.bank()<1.07 && (followsGround ||
                                box.minY()<=Math.max(w.level(),w.fall())+2
                                && box.maxY()>=w.level()-w.depth()-2))return true;
                    }
                    if(z==z1)break;
                }
                if(x==x1)break;
            }
        }
        return false;
    }
}
