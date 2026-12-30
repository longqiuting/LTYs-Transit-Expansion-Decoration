import com.google.gson.*;
import javax.imageio.ImageIO;
import java.util.*;
import java.util.zip.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/** Run with java -cp gson.jar tools/CheckLtedAssets.java LTED.jar MTR.jar */
class CheckLtedAssets {
    static final String ROOT="assets/mtrlte/", HD="resourcepacks/lted_hd/";
    final Map<String,JsonObject> json=new TreeMap<>();
    final Set<String> used=new TreeSet<>(), errors=new TreeSet<>();
    final ZipFile jar,mtr;
    int checks,images,originals,materials;
    CheckLtedAssets(ZipFile jar, ZipFile mtr){this.jar=jar;this.mtr=mtr;}
    String text(ZipEntry e)throws Exception {
        try(var in=jar.getInputStream(e)){return new String(in.readAllBytes(), StandardCharsets.UTF_8);}
    }
    void check(String src,String path){
        checks++;
        if(jar.getEntry(path)==null && mtr.getEntry(path)==null) errors.add(src+" -> "+path);
    }
    String asset(String value,String dir,String suffix){
        String[] pair=value.split(":",2);
        if(pair.length<2 || pair[0].equals("minecraft"))return null;
        return "assets/"+pair[0]+"/"+dir+pair[1]+suffix;
    }
    void reference(String name,String value,String dir,String suffix){
        String path=asset(value,dir,suffix);
        if(path==null)return;
        check(name,path);
        if(dir.equals("models/"))used.add(path);
    }
    void model(String name){
        var tex=new HashMap<String,String>();
        JsonArray geometry=null;
        String path=name;
        var seen=new HashSet<String>();
        while(path!=null && json.containsKey(path)){
            if(!seen.add(path)){errors.add("Model cycle "+path);break;}
            var model=json.get(path);
            if(model.has("textures"))for(var e:model.getAsJsonObject("textures").entrySet())tex.putIfAbsent(e.getKey(),e.getValue().getAsString());
            if(geometry==null)geometry=model.getAsJsonArray("elements");
            path=model.has("parent")?asset(model.get("parent").getAsString(),"models/",".json"):null;
        }
        if(geometry==null)return;
        for(var el:geometry)if(el.getAsJsonObject().has("faces"))for(var e:el.getAsJsonObject().getAsJsonObject("faces").entrySet()){
            var face=e.getValue().getAsJsonObject();
            if(!face.has("texture")){errors.add("No texture in "+name);continue;}
            String id=face.get("texture").getAsString();
            for(int i=0;i<=tex.size() && id.startsWith("#");i++)id=tex.getOrDefault(id.substring(1),id);
            if(id.startsWith("#"))errors.add(name+" unresolved "+id);
            else reference(name,id,"textures/",".png");
        }
    }
    void run()throws Exception{
        for(var e:Collections.list(jar.entries())){
            String n=e.getName();
            if(!n.startsWith(ROOT)&&!n.startsWith(HD+ROOT))continue;
            if(n.endsWith(".png")||n.endsWith(".gif")){
                try(var in=jar.getInputStream(e)){
                    var pic=ImageIO.read(in);
                    if(pic==null){errors.add("Unreadable "+n);continue;}
                    if(n.startsWith(HD)) {originals++;check(n,n.substring(HD.length()));}
                    else {images++;if(pic.getWidth()>256||pic.getHeight()>256)errors.add("Oversize "+n);}
                }catch(IOException ex){errors.add(n+" "+ex);}
            } else if(n.endsWith(".json")){
                String data=text(e);
                var root=JsonParser.parseString(data);
                if(!root.isJsonObject())continue;
                var obj=root.getAsJsonObject();json.put(n,obj);
                if(n.startsWith(ROOT+"models/")){
                    if(n.contains("/item/"))used.add(n);
                    if(obj.has("parent")){String parent=asset(obj.get("parent").getAsString(),"models/",".json");if(parent!=null)check(n,parent);}
                    if(obj.has("textures"))for(var t:obj.getAsJsonObject("textures").entrySet())reference(n,t.getValue().getAsString(),"textures/",".png");
                }
                if(n.startsWith(ROOT+"blockstates/")||n.startsWith(ROOT+"models/")){
                    var refs=Pattern.compile("\"model\"\\s*:\\s*\"([^\"]+)\"").matcher(data);
                    while(refs.find())reference(n,refs.group(1),"models/",".json");
                }
                if(n.startsWith(ROOT+"ticketing/")){
                    if(obj.has("products"))for(var t:obj.getAsJsonObject("products").entrySet())reference(n,t.getValue().getAsJsonObject().get("style").getAsString(),"","");
                    for(String key:List.of("background","backBackground"))if(obj.has(key)){
                        String ref=obj.get(key).getAsString();reference(n,ref,"","");check(n,HD+asset(ref,"",""));
                    }
                }
                if(n.startsWith(ROOT+"rawmodels/")&&obj.has("textures"))for(var t:obj.getAsJsonObject("textures").entrySet()){
                    String id=t.getValue().getAsString().replace("mtrlte:","");
                    if(!id.startsWith("#"))check(n,ROOT+(id.startsWith("textures/")?"":"textures/block/")+id+(id.endsWith(".png")?"":".png"));
                }
                if(n.startsWith(ROOT+"eyecandies/"))for(var t:obj.entrySet()){
                    if(!t.getValue().isJsonObject())continue;
                    var piece=t.getValue().getAsJsonObject();
                    for(String key:List.of("model","textureId"))if(piece.has(key))check(n,ROOT+(key.equals("model")?"":"textures/")+piece.get(key).getAsString().split(":",2)[1]);
                }
            }else if(n.endsWith(".obj")&&n.contains("/fangsu_psd/")){
                String dir=n.substring(0,n.lastIndexOf('/')+1),mtl="",mat="";var maps=new HashMap<String,String>();
                for(String line:text(e).split("\\R")){
                    if(line.startsWith("mtllib ")){
                        mtl=dir+line.substring(7).trim();check(n,mtl);
                        if(jar.getEntry(mtl)==null)continue;
                        for(String ln:text(jar.getEntry(mtl)).split("\\R")){
                            if(ln.startsWith("newmtl "))mat=ln.substring(7).trim();
                            if(ln.startsWith("map_Kd ")){String tex=ROOT+"textures/"+dir.substring(ROOT.length())+ln.substring(7).trim();maps.put(mat,tex);check(mtl,tex);materials++;}
                        }
                    } else if(line.startsWith("usemtl ")&&!maps.containsKey(line.substring(7).trim()))errors.add(n+" "+line);
                }
            }
        }
        for(String item:used)model(item);
        System.out.printf("%s | %d images, %d HD, %d JSON objects, %d models, %d OBJ materials, %d references checked, %d issues%n",jar.getName(),images,originals,json.size(),used.size(),materials,checks,errors.size());
        errors.stream().limit(40).forEach(System.out::println);
        if(!errors.isEmpty())throw new AssertionError("Asset check failed");
    }
    public static void main(String[] args)throws Exception{
        ImageIO.setUseCache(false);
        try(var jar=new ZipFile(args[0]);var mtr=new ZipFile(args[1])){new CheckLtedAssets(jar,mtr).run();}
    }
}

