import java.awt.*;
import java.awt.image.*;
import javax.imageio.*;
import java.nio.file.*;
import java.util.*;
import java.io.*;
class Plate {
 static BufferedImage p;static Graphics2D g;
 static int ink=0x112734, white=0xeaf5f7,mint=0x73e1c6,muted=0xa7c0cf;
 static void box(int x,int y,int w,int h,int c){g.setColor(new Color(c));g.fillRect(x,y,w,h);}
 static void label(int x,int y,String t,int size,int c){g.setColor(new Color(c));g.setFont(new Font("SansSerif",Font.BOLD,size));g.drawString(t,x,y);}
 static void start(int w,int h,String title,String note){
  p=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);g=p.createGraphics();
  g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
  g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
  box(0,0,w,h,ink);box(25,24,5,63,mint);
  label(46,54,title,32,white);label(46,86,note,20,muted);label(w-231,49,"BFW   /   0.2.0",23,mint);label(w-231,82,"ALPHA   113",20,muted);
 }
 static void view(String file,int x,int y,int w,int h)throws Exception{
  var b=ImageIO.read(new File(file));
  if(Math.abs(1.*w/h-1.*b.getWidth()/b.getHeight())>.014)throw new Exception("ratio "+file);
  g.drawImage(b,x,y,w,h,null);
 }
 static void save(String id)throws Exception{
  g.dispose();var writer=ImageIO.getImageWritersByFormatName("jpg").next();var q=writer.getDefaultWriteParam();
  q.setCompressionMode(2);q.setCompressionQuality(.88f);var f=new File("samples/BFW-alpha113-"+id+".jpg");
  try(var os=ImageIO.createImageOutputStream(f)){
   writer.setOutput(os);writer.write(null,new IIOImage(p,null,null),q);
  }writer.dispose();System.out.println("SCREEN "+id+" "+f.length());
 }
 static void page(String id,String title,String[] files,String[] captions)throws Exception{
   start(1984,1228,title,"487361   /   Terrain projection   /   Colors and vegetation are schematic");
   for(int i=0;i<4;i++){
    int x=24+i%2*976,y=146+i/2*550;
    label(x,y-12,captions[i],22,i%2==0?mint:white);
    view("build/alpine-preview/"+files[i]+".jpg",x,y,960,488);
   }save(id);
 }
 static void compare()throws Exception{
  start(2180,2240,"Alpine skyline   /   Matched cameras","487361   /   Terrain projection   /   Identical perspective and vertical scale in each row");
  for(int i=0;i<3;i++)label(24+i*716,139,"ALPHA   "+(111+i),25,i==2?mint:muted);
  for(int j=0;j<5;j++){
   int y=146+416*j;
   String file=new String[]{"valley","grass","flank","far","canyon"}[j];
   String title=new String[]{"01    Valley floor     2412, 541, 2700","02    Grass ridge     1931, 614, 2412","03    Mountainside     1771, 993, 3663","04    Distant view     2453, 993, 1481","05    Ice valley     60760, 785, 6343"}[j];
   label(24,y+26,title,20,white);
   for(int i=0;i<3;i++)view("build/alpine-preview/"+file+"-"+(111+i)+".jpg",24+716*i,y+38,700,355);
  }save("comparison");
 }
 static void games()throws Exception {
   start(1984,1340,"Snow forest and ice bridge   /   In-game views","487361   /   Minecraft 1.21.1   /   NeoForge 21.1.267   /   Default textures, 8 chunks, no shaders or Voxy");
   for(int j=0;j<4;j++){
    int y=151+608*(j/2),x=24+j%2*976;
    label(x,y-16,new String[]{"01    Snow shoulder    61796, 703, 5771","02    Glade    61762, 688, 5753","03    Ice core    60925, 775, 6449","04    Clearance    60934, 756, 6462"}[j],22,mint);
    view("live/view"+new int[]{2,3,1,4}[j]+".png",x,y,960,540);
   }
   label(24,1319,"Local detail only. Distant chunks are incomplete.",18,muted);save("client");
 }
 static void arch()throws Exception{
   start(1984,725,"Side ravine   /   In-game views","487361   /   Minecraft 1.21.1   /   Default textures, 10 chunks, no shaders or Voxy");
   label(24,139,"01    Beneath the rock arch",22,mint);label(1000,139,"02    Looking across the span",22,mint);
   view("arch/view1.png",24,154,960,540);view("arch/view2.png",1000,154,960,540);save("arch");
 }
 public static void main(String[] args)throws Exception{
  Files.createDirectories(Path.of("samples"));
  if(args[0].equals("live")){games();return;}
  if(args[0].equals("arch")){arch();return;}
  compare();
  page("forest","Snow shoulders   /   Treeline",new String[]{"forest-ridge","forest-side","forest-high","forest-east"},
        new String[]{"01    Rolling shoulders","02    Branches and clearings","03    Convex slopes from above","04    Meadow transition"});
  page("ice","Glacier   /   Separate valleys",new String[]{"ice-high","junction","canyon-113","side-arch"},
        new String[]{"01    Ice field and moraine","02    Tributaries and tongue","03    Ice bridge above the main channel","04    Rock arch in a side ravine"});
 }
}