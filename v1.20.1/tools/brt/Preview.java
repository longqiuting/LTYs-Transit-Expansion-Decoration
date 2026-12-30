package dev.js.mtrheadlight.xiamen;
import com.google.gson.*;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;

/** Renders the in-game raw meshes and the sign painter for the item icons and review sheet. */
public class Preview {
    static final String root="src/main/resources/",assets=root+"assets/mtrlte/";
    static final Map<String,BufferedImage> images=new HashMap<>();
    static final Map<String,List<String>> items=new LinkedHashMap<>();
    static final List<BrtSigns.Route> sample=List.of(new BrtSigns.Route("K1",0x478442,List.of("第一码头|First Pier","开禾路口|Kaihe Road","思北|Sibei","斗西路口|Douxi Road","二市|Ershi","文灶|Wenzao","火车站|Railway Station","莲坂|Lianban","龙山桥|Longshan Bridge","东芳山庄|Dongfang Shanzhuang","洪文|Hongwen","前埔枢纽站|Qianpu Junction"),10,List.of()));
    record Face(BufferedImage image,double shade,double[][] points,boolean glass){}
    List<Face> faces=new ArrayList<>();
    double x0=1e6,y0=1e6,x1=-1e6,y1=-1e6,sin,cos,up,down;
    Preview(double yaw,double pitch){sin=Math.sin(yaw);cos=Math.cos(yaw);up=Math.sin(pitch);down=Math.cos(pitch);}
    void face(BufferedImage image,double shade,double[][] p,boolean glass){
        for(double[] v:p){double x=v[0],y=v[1],z=v[2],d=cos*z+sin*x;
            v[0]=cos*x-sin*z;v[1]=-down*y+up*d;v[2]=down*d+up*y;
            x0=Math.min(x0,v[0]);x1=Math.max(x1,v[0]);y0=Math.min(y0,v[1]);y1=Math.max(y1,v[1]);
        }
        faces.add(new Face(image,shade,p,glass));
    }
    static JsonObject read(String file)throws Exception{return JsonParser.parseString(Files.readString(Path.of(file))).getAsJsonObject();}
    void part(String name,int dx,int dy)throws Exception {
        if(name.endsWith("_stair")){
            var data=read(assets+"models/block/"+name+".json");
            for(var obj:data.getAsJsonArray("elements")){
                var el=obj.getAsJsonObject();var from=el.getAsJsonArray("from");var to=el.getAsJsonArray("to");
                double x=dx,u=x+16,y=from.get(1).getAsDouble(),v=to.get(1).getAsDouble(),z=from.get(2).getAsDouble(),w=to.get(2).getAsDouble();
                for(String key:List.of("south","up","west")){
                    var side=el.getAsJsonObject("faces").getAsJsonObject(key);var uv=side.getAsJsonArray("uv");
                    String path=data.getAsJsonObject("textures").get(side.get("texture").getAsString().substring(1)).getAsString().substring(13);
                    double l=uv.get(0).getAsDouble(),r=uv.get(2).getAsDouble(),a=uv.get(1).getAsDouble(),b=uv.get(3).getAsDouble();
                    var texture=images.get(path);
                    switch(key){
                        case "south" -> face(texture,.79,new double[][]{{x,v,w,l,a},{x,y,w,l,b},{u,y,w,r,b},{u,v,w,r,a}},false);
                        case "west" -> face(texture,.65,new double[][]{{x,v,z,l,a},{x,y,z,l,b},{x,y,w,r,b},{x,v,w,r,a}},false);
                        case "up" -> face(texture,.99,new double[][]{{x,v,z,l,a},{x,v,w,l,b},{u,v,w,r,b},{u,v,z,r,a}},false);
                    }
                }
            }
            return;
        }
        if(dy==40 && name.equals("fascia"))name="fascia_tall";
        if(name.equals("@tripod"))name="barrier_rotor";
        if(name.startsWith("@")){
            String kind=name.substring(1).split("_")[0];boolean sign=name.contains("_");
            var img=images.get(kind);double x=name.endsWith("right")?8:0,u=sign?x+8:16,y=dy+(sign?3.45:.88),v=dy+(sign?12.55:13.82),z=sign?4.924:5.624;
            face(img,1,new double[][]{{dx,v,z,x,0},{dx,y,z,x,16},{dx+16,y,z,u,16},{dx+16,v,z,u,0}},false);return;
        }
        var data=read(assets+"rawmodels/brt_"+name+".json");
        var texture=images.get(data.getAsJsonObject("textures").get("tex").getAsString());
        boolean pane=name.contains("pane")||name.contains("inner_")||name.contains("outer_");
        for(var elem:data.getAsJsonArray("elements"))for(var quad:elem.getAsJsonObject().getAsJsonArray("lted_quads")) {
            var q=quad.getAsJsonArray();double[][] p=new double[4][5];
            for(int k=0;k<4;k++) {
                double[] pt=p[k];for(int j=0;j<5;j++)pt[j]=q.get(k+1).getAsJsonArray().get(j).getAsDouble();
                if(name.startsWith("fan_barrier_")&&(name.endsWith("inner")||name.endsWith("outer"))){
                    double angle=Math.toRadians(name.endsWith("inner")?34.55:17.5),x=pt[0],y=pt[1]-3.1;
                    pt[0]=x*Math.cos(angle)+y*Math.sin(angle);pt[1]=3.1+y*Math.cos(angle)-x*Math.sin(angle);
                }
                if(name.contains("barrier")){pt[1]*=1.125;pt[2]=8+(pt[2]-8)*1.14;}
                if(name.equals("status_on")){pt[0]+=13.6;pt[1]+=31.38;pt[2]+=12.5;}
                pt[0]+=dx;pt[1]+=dy+(name.contains("_top")?16:0);
            }
            double shade=q.get(0).getAsDouble();
            if(name.startsWith("fan_barrier_")&&(name.endsWith("inner")||name.endsWith("outer"))){
                double[][] other=new double[4][];for(int k=0;k<4;k++){other[k]=p[k].clone();other[k][0]=12+2*dx-p[k][0];other[k][2]=16-p[k][2];}face(texture,shade,other,false);
            }
            face(texture,shade,p,pane);
        }
    }
    void item(String key,int x,int y)throws Exception{for(String name:items.get(key))part(name,x,y);}
    BufferedImage render(int w,int h){
        BufferedImage dst=new BufferedImage(w,h,2);double[] depth=new double[w*h];Arrays.fill(depth,-10000);
        double scale=.94*Math.min(w/(x1-x0),h/(y1-y0));
        faces.sort(Comparator.comparing(Face::glass));
        for(Face f:faces){
            for(double[] v:f.points){v[0]=(v[0]-(x0+x1)*.5)*scale+w/2;v[1]=(v[1]-(y0+y1)*.5)*scale+h/2;}
            for(int tri=0;tri<2;tri++){
                double[] a=f.points[0],b=f.points[1+tri],c=f.points[2+tri];
                double bx=b[0]-a[0],by=b[1]-a[1],cx=c[0]-a[0],cy=c[1]-a[1],det=bx*cy-by*cx;
                if(det>=-1e-7)continue;
                int x0=(int)Math.min(a[0],Math.min(b[0],c[0])),y0=(int)Math.min(a[1],Math.min(b[1],c[1]));
                int x1=(int)Math.max(a[0],Math.max(b[0],c[0])),y1=(int)Math.max(a[1],Math.max(b[1],c[1]));
                for(int y=y0;y<=y1;y++)for(int x=x0;x<=x1;x++){
                    double dx=x+.5-a[0],dy=y+.5-a[1],k=(dx*cy-dy*cx)/det,l=(dy*bx-dx*by)/det,i=1-k-l;
                    if(i<0||k<0||l<0)continue;
                    double z=i*a[2]+k*b[2]+l*c[2];int index=y*w+x;if(z<=depth[index])continue;
                    int u=(int)((i*a[3]+k*b[3]+l*c[3])*f.image.getWidth()/16),v=(int)((i*a[4]+k*b[4]+l*c[4])*f.image.getHeight()/16);
                    int rgb=f.image.getRGB(u,v);if((rgb>>>24)<64)continue;
                    if(f.glass && depth[index]>-10000)continue;
                    int pixel=f.glass?0x4c000000:0xff000000;
                    for(int s=0;s<24;s+=8)pixel|=(int)((rgb>>s&255)*Math.min(1,f.shade*1.09))<<s;
                    dst.setRGB(x,y,pixel);depth[index]=z;
                }
            }
        }
        return dst;
    }
    static void save(BufferedImage img,String p)throws Exception{File file=new File(p);file.getParentFile().mkdirs();ImageIO.write(img,"png",file);}
    static void row(Graphics2D g,String label,int x,int y,int w,int h,double yaw,double pitch,String...parts)throws Exception{
        Preview p=new Preview(yaw,pitch);int offset=0;
        for(String key:parts){if(key.equals("-")){offset+=7;continue;}if(key.startsWith("+"))p.part(key.substring(1),offset-(key.startsWith("+lamp")?8:16),40);else{p.item(key,offset,0);if(!key.endsWith("_side"))offset+=16;}}
        g.setColor(new Color(0xe0e8ef));g.fillRoundRect(x,y,w,h,28,28);
        g.drawImage(p.render(w*2,(h-50)*2).getScaledInstance(w,h-50,Image.SCALE_AREA_AVERAGING),x,y+40,null);
        g.setFont(new Font("Microsoft YaHei",Font.BOLD,22));g.setColor(new Color(0x1a334b));g.drawString(label,x+18,y+31);
    }
    public static void main(String[]args)throws Exception{
        for(String name:List.of("brt_station","brt_gates","brt_machines","brt_stone","floor_hangzhou_floor","brt_stair_edge"))images.put(name,ImageIO.read(new File(assets+"textures/block/"+name+".png")));
        for(String key:List.of("station","map","direction","destination","next","paper")){
            boolean sign=List.of("station","map","direction").contains(key);
            images.put(key,BrtSigns.paint(key,sample,false,sign?1280:640,sign?360:540));
        }
        for(var e:read("tools/brt/items.json").entrySet()){
            String key=e.getKey();List<String> names=new ArrayList<>();for(var n:e.getValue().getAsJsonArray())names.add(n.getAsString());items.put(key,names);
            if(key.equals("ticket_machine_brt"))names.add("status_on");
            Preview p=new Preview(key.endsWith("_corner")?-.78:key.startsWith("brt_corner_")?(key.endsWith("left")?.84:-.84):key.contains("gate")?-.64:-.37,key.startsWith("ticket_gate")?.46:.18);p.item(key,0,0);
            if(key.startsWith("fangsu_psd/screendoor_")&&key.endsWith("_left")) {
                String other=names.get(0).replace("_left","_right");p.part(other,16,0);p.part(other+"_pane",16,0);
                if(key.contains("high")){
                    p.part("fascia",0,40);p.part("fascia",16,40);p.part("@destination",0,40);p.part("@next",16,40);p.part("lamp_off",8,40);
                }
            }
            if(key.endsWith("high_glass") || key.startsWith("brt_end_") || key.startsWith("brt_corner_"))p.part("fascia",0,40);
            if(key.startsWith("brt_corner_"))p.part("fascia_return_"+(key.endsWith("left")?"left":"right"),0,40);
            var img=p.render(768,768);
            int dim=512;var icon=new BufferedImage(dim,dim,2);var graphics=icon.createGraphics();
            graphics.drawImage(img.getScaledInstance(dim,dim,Image.SCALE_AREA_AVERAGING),0,0,null);graphics.dispose();
            save(icon,assets+"textures/item/"+key+".png");
        }
        items.put("glass_mirror",List.of("glass_left_glass","glass_right_door","glass_inner_left","glass_inner_right"));
        String door="fangsu_psd/screendoor_",fix="eyecandy_xiamen_brt_";
        var board=new BufferedImage(1860,1980,1);var g=board.createGraphics();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0xf7f9fb));g.fillRect(0,0,1860,1980);g.setColor(new Color(0x12334c));g.setFont(new Font("Microsoft YaHei",Font.BOLD,33));g.drawString("LTED    /    厦门 BRT    ·    站台与票务设备",32,52);
        g.setFont(new Font("Microsoft YaHei",Font.PLAIN,21));g.drawString("模型预览     ·     站名与线路仅作排版示意",1416,51);
        row(g,"全高屏蔽门  /  玻璃 2.5 格  ·  吊板 1.5 格",24,84,885,525,-.11,.05,"glass_mirror","+fascia","+@paper",door+"high_left","+fascia","+@destination","+lamp_on",door+"high_right","+fascia","+@next",door+"high_glass","+fascia","+@paper");
        for(int k=0;k<2;k++){
            String c=fix+(k==0?"psd_":"hqu_"),d=door+(k==0?"low_":"hqu_");
            row(g,k==0?"普通低门  /  金属格栅":"华侨大学款  /  透明广告位",930,84+k*270,902,255,-.2,.09,"brt_grille_warning",c+"right",d+"left",d+"right",c+"left","brt_grille");
        }
        row(g,"三杆闸",24,630,435,435,-.68,.59,"ticket_gate_brt_side","ticket_gate_brt_in");
        row(g,"翼闸",478,630,435,435,-.64,.52,"ticket_gate_brt_fan_side","ticket_gate_brt_fan_in");
        row(g,"嵌墙售票机  /  自助票务处理机",930,630,483,435,-.31,.16,"ticket_machine_brt","-","ticket_processor_brt");
        row(g,"洞洞板扶手",1432,630,400,435,-.37,.19,"brt_perforated_start","brt_perforated_middle","brt_perforated_end");
        row(g,"玻璃栏杆  /  吉祥物",24,1086,881,419,-.12,.09,fix+"railing_left",fix+"railing_right");
        int i=0;for(String key:List.of("station","direction","map"))g.drawImage(images.get(key).getScaledInstance(494,138,Image.SCALE_AREA_AVERAGING),950,1085+142*i++,null);
        g.drawImage(images.get("brt_gates").getSubimage(270,0,350,720).getScaledInstance(174,359,Image.SCALE_AREA_AVERAGING),1468,1117,null);
        g.drawImage(images.get("brt_gates").getSubimage(642,0,370,860).getScaledInstance(158,365,Image.SCALE_AREA_AVERAGING),1666,1114,null);
        for(String stair:List.of("brt_stair","xiamen_marble_stair"))items.put(stair,List.of(stair));
        row(g,"全高端门  /  轨行区推杆",24,1528,425,425,Math.PI-.37,.14,"brt_end_left","+fascia","brt_end_right","+fascia");
        row(g,"厦门 BRT  /  地铁大理石台阶",467,1528,605,425,-.54,.54,"brt_stair","-","xiamen_marble_stair");
        row(g,"处理机侧面",1090,1528,289,425,-Math.PI/2,0,"ticket_processor_brt");
        row(g,"闸机背面",1396,1528,435,425,Math.PI-.6,.65,"ticket_gate_brt_in","ticket_gate_brt_fan_in");
        g.dispose();save(board,args[0]);
        if(args.length>1){
            var detail=new BufferedImage(1600,1580,1);g=detail.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(0xf7f9fb));g.fillRect(0,0,1600,1580);
            row(g,"全高屏蔽门  /  玻璃 2.5 格  ·  吊板 1.5 格",20,20,690,635,0,0,"glass_mirror","+fascia","+@paper",door+"high_left","+fascia","+@destination","+lamp_on",door+"high_right","+fascia","+@next",door+"high_glass","+fascia","+@paper");
            row(g,"端门  /  轨行区侧",725,20,370,635,Math.PI-.18,.04,"brt_end_left","+fascia","brt_end_right","+fascia");
            row(g,"普通低门  /  不锈钢包边与黑色内框",20,670,1075,430,-.06,.034,fix+"psd_right",door+"low_left",door+"low_right",fix+"psd_left");
            row(g,"票务处理机  /  正侧面",1110,20,470,635,-Math.PI/2,0,"ticket_processor_brt");
            row(g,"票务处理机  /  前面板",1110,670,470,430,-.64,.09,"ticket_processor_brt");
            row(g,"普通转角",20,1120,340,440,.93,.17,"brt_corner_left","+fascia","+fascia_return_left");
            row(g,"带门转角  /  轨行区侧",375,1120,395,440,-1.14,.12,"brt_corner_gate_left","+fascia","+fascia_return_left");
            row(g,"延长玻璃  /  独立左、右门",785,1120,795,440,-.35,.12,"brt_end_wall","+fascia","brt_end_left","+fascia","brt_end_right","+fascia","brt_end_wall","+fascia");
            g.dispose();save(detail,args[1]);
        }
    }
}
