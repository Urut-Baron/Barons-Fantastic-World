package com.baronwu.fantasticworld;

import java.util.HashSet;

/** 独立验证狭窄山脊、斜坡、岩性接触关系与矿脉连续性。 */
public final class SlopeCoverCheck {
    private static void require(boolean ok,String reason) {
        if (!ok) throw new AssertionError(reason);
    }

    public static void main(String[] args) {
        int[] heights=new int[13*13];
        int center=84;
        require(SlopeCover.slope(heights,center,13)==0,"flat");
        for (int z=-6;z<=6;z++) for (int x=-6;x<=6;x++)
            heights[center+z*13+x]=230+3*x-4*z;
        require(Math.abs(SlopeCover.slope(heights,center,13)-5)<1e-8,"diagonal");
        for (int z=-6;z<=6;z++) for (int x=-6;x<=6;x++)
            heights[center+z*13+x]=230-3*Math.abs(x);
        require(Math.abs(SlopeCover.slope(heights,center,13)-3)<1e-8,"ridge");

        var valley=SnowDrift.sample(830,.60,.28,.64,.94,0,0,0,0);
        var shoulder=SnowDrift.sample(830,.60,0,0,0,0,0,0,0);
        var crest=SnowDrift.sample(1170,.30,0,0,0,0,0,0,0);
        var bluff=SnowDrift.sample(1170,3.2,-.6,-.8,0,0,0,0,.64);
        var pack=SnowDrift.sample(1140,.5,.38,.75,.98,0,0,0,0);
        require(valley.depth()>=3 && shoulder.depth()==0,"snow tongue");
        require(crest.depth()>=8 && bluff.depth()==0,"dark rock faces");
        require(pack.depth()>crest.depth() && pack.iceStart()>0 && pack.iceStart()<pack.depth(),"packed core");
        for (long seed:new long[]{0,667,1162177667426015554L}) {
            int ore=0,paired=0,changed=0,matching=0,contacts=0;
            var pairs=new HashSet<Integer>();
            for (int z=-48;z<48;z++) for (int x=-48;x<48;x++) for (int y=480;y<528;y++) {
                var mineral=Outcrop.vein(seed,x,y,z);
                if (mineral!=null) {
                    ore++;
                    if (mineral==Outcrop.vein(seed,x,y-1,z)) paired++;
                    if (mineral!=Outcrop.vein(seed+1,x,y,z)) changed++;
                }
                if (z%4!=0) continue;
                int a=RockBody.at(seed,x,y,z).ordinal(),b=RockBody.at(seed,x,y-1,z).ordinal();
                contacts++;
                if (a==b) matching++;
                else pairs.add(10*Math.min(a,b)+Math.max(a,b));
            }
            require(ore>500 && ore<4400 && paired>ore/3 && changed>ore*.9,"mineral veins "+seed);
            require(matching>contacts*.84 && matching<contacts*.995,"rock scale "+seed);
            require(pairs.size()>=10,"nested contours "+seed);
            System.out.printf("seed=%d ore=%d paired=%d rockPairs=%d continuous=%.3f%n",
                    seed,ore,paired,pairs.size(),(double)matching/contacts);
        }
    }
}
