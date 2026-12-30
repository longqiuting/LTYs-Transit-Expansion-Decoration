import dev.js.mtrheadlight.rawmodel.*;
import dev.js.mtrheadlight.xiamen.eyecandy.EyecandyEntry;
import dev.js.mtrheadlight.xiamen.fangsu.*;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
class VerifyBrt {
 static void require(boolean condition,String msg){if(!condition)throw new AssertionError(msg);}
 public static void main(String[] args) throws Exception {
  Path base=Path.of(args[0]),raw=base.resolve("rawmodels"); int count=0,faces=0;
  var models=new HashMap<String,RawMesh>();
  try(var paths=Files.newDirectoryStream(raw,"brt_*.json")) {
   for(var file:paths){
    String name=file.getFileName().toString().replace(".json","");
    RawMesh model=RawModelJson.parse(RawModelJson.id(name),Files.readString(file));models.put(name.substring(4),model);
    require(model.quadCount()>0,name);
    require(Files.isRegularFile(base.resolve(model.texture().getPath())),name+" texture");
    for(var q:model.quads()) {
     for(float[] uv:q.uv())for(float f:uv)require(f>=0&&f<=1,name+" uv");
     for(float f:q.normal())require(Float.isFinite(f),name+" normal");faces++;
    }count++;
   }
  }
  var doors=FangsuPsdDef.load().stream().filter(d->d.kind()==FangsuPsdDef.Kind.SCREENDOOR||d.id().contains("brtduanmen")).toList();
  require(doors.size()==8,"doors: "+doors.size());
  for(var d:doors){String key=d.id().substring(11);if(key.startsWith("brtduanmen_"))key=key.replace("brtduanmen_","end_");require(models.containsKey(key)&&models.containsKey(key+"_pane"),key);var m=d.motions().get(0);
   if(d.kind()==FangsuPsdDef.Kind.SCREENDOOR)require(m.step()*(key.endsWith("left")?-1:1)>.9,key+" motion");
   else require(m.angle()!=0&&m.pivot()!=null,key+" hinge");
  }
  for(var entry:models.entrySet()){
   String key=entry.getKey();double top=0,bottom=50;
   for(var q:entry.getValue().quads())for(var v:q.pos()){top=Math.max(top,v[1]);bottom=Math.min(bottom,v[1]);}
   if(key.matches("(screendoor_high|end|end_frame|glass_(left|right))_(left|right|glass|door|doorend|longend)"))require(top==40&&bottom==0,key+" 2.5 blocks");
   if(key.matches("end_wall|(corner_front|return_post|return_wall|return_gate)_(left|right)"))require(top==40&&bottom==0,key+" end height");
   if(key.matches("fascia_(tall|return_left|return_right)"))require(bottom==0&&top==24&&40+top==64,key+" cover");
   if(key.equals("fascia"))require(bottom==0&&top==16,"standalone fascia");
   if(key.startsWith("processor_")){
    double rear=0;
    for(var q:entry.getValue().quads()){
     boolean flat=true;double min=16,max=0;
     for(var v:q.pos()){
      require(v[2]>=1.299,key+" rear protrusion");flat&=Math.abs(v[2]-1.3)<.001;
      min=Math.min(min,v[1]);max=Math.max(max,v[1]);
     }
     if(flat)rear+=max-min;
    }
    require(Math.abs(rear-(top-bottom))<.001,key+" continuous vertical back");
   }
   if(key.matches("screendoor_low_(left|right)_pane")){
    require(Math.abs(bottom-8.7)<.001&&Math.abs(top-19.7)<.001,key+" gasket height");
    for(var q:entry.getValue().quads())for(var v:q.pos())require(Math.abs(Math.abs(v[0]-8)-5.985)<.001,key+" gasket width");
   }
   if(key.matches("screendoor_low_(left|right)"))require(Math.abs(bottom-1.7)<.001&&Math.abs(top-21.7)<.001,key+" floor clearance");
  }
  for(var d:FangsuPsdGlassDef.load())for(String side:List.of("left","right"))for(var form:side.equals("left")?d.left():d.right())require(models.containsKey("glass_"+side+"_"+form.key()),form.key());
  var keys=EyecandyEntry.loadAll(EyecandyEntry.Pack.XIAMEN).stream().map(EyecandyEntry::key).filter(s->s.startsWith("xiamen_brt_hqu_")||s.startsWith("xiamen_brt_psd_")).toList();require(keys.size()==4,"cabinet registration");
  for(String key:keys){String n=key.substring(11);require(models.containsKey(n+"_on")&&models.containsKey(n+"_off"),key);
   for(var flag:List.of("_on","_off")){
    double a=16,b=0;
    for(var face:models.get(n+flag).quads())for(var point:face.pos()){a=Math.min(a,point[0]);b=Math.max(b,point[0]);}
    require(b-a<2 && (n.endsWith("left")?b<3:a>13),key+" small lens beside door");
   }
   boolean standard=n.startsWith("psd");double edge=standard?1.32:1.15;
   boolean plate=false;
   for(var q:models.get(n).quads()){
    double x0=16,x1=0,y0=30,y1=0;
    for(var v:q.pos()){
     x0=Math.min(x0,v[0]);x1=Math.max(x1,v[0]);y0=Math.min(y0,v[1]);y1=Math.max(y1,v[1]);
    }
    if(y0==0 && Math.abs(y1-(standard?7.22:1.1))<.001 && x1-x0>15)plate=true;
    require(x1<=edge+.001 || x0>=16-edge-.001 || y1<=(standard?7.64:1.35)+.001 || y0>=(standard?20.21:19.45)-.001,key+" opening");
   }
   require(plate,key+" kick plate height");
  }
  for(String prefix:List.of("","resourcepacks/lted_hd/")){
   var sheet=ImageIO.read(Path.of(args[1],prefix+"assets/mtrlte/textures/block/brt_station.png").toFile());int size=sheet.getWidth();
   require(size==(prefix.isEmpty()?256:1024),"image dimensions");int holes=0;
   for(int x=0;x<size;x++)for(int y=0;y<size;y++){
    int alpha=sheet.getRGB(x,y)>>>24;
    if(x<size/4&&y<size/4)require(alpha==255,"pierced stainless");
    if(x>=3*size/4&&y>=3*size/8&&y<7*size/8&&alpha<25)holes++;
   }
   System.out.println(size+"px plate, transparent pixels: "+holes);require(holes>300,"pierced grille");
  }
  System.out.println(count+" raw models, "+faces+" quads, "+doors.size()+" door definitions, "+keys.size()+" open cabinets OK");
 }
}
