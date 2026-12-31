package dev.js.mtrheadlight.railing;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipFile;
import net.minecraft.util.Identifier;

/** Fallback for Fangsu packs containing display names that are not legal Minecraft identifiers.
 * Only indexed entries of enabled packs may be opened. No path is accepted from a packet. */
final class PackPictures {
    static final String PREFIX="assets/fangsu/textures/block/";
    private static final int LIMIT=64*1024*1024;
    record Picture(Path source,String entry,String name){
        byte[] bytes()throws IOException{
            if(entry==null){
                if(!Files.isRegularFile(source,LinkOption.NOFOLLOW_LINKS) || Files.size(source)>LIMIT)return null;
                try(var stream=Files.newInputStream(source,LinkOption.NOFOLLOW_LINKS)){return read(stream);}
            }
            try(var zip=new ZipFile(source.toFile())){
                var file=zip.getEntry(entry);if(file==null || file.getSize()>LIMIT)return null;
                try(var stream=zip.getInputStream(file)){return read(stream);}
            }
        }
        private static byte[] read(InputStream stream)throws IOException{
            var bytes=stream.readNBytes(LIMIT+1);return bytes.length>LIMIT?null:bytes;
        }
    }
    static Map<Identifier,Picture> scan(Path packs,Collection<String> names){
        var found=new HashMap<Identifier,Picture>();
        for(String key:names){
            if(!key.startsWith("file/"))continue;
            try{
                Path pack=packs.resolve(key.substring(5)).normalize();
                if(!packs.equals(pack.getParent()) || Files.isSymbolicLink(pack))continue;
                if(Files.isDirectory(pack)){
                    var dir=pack.resolve(PREFIX);if(!Files.isDirectory(dir) || !dir.toRealPath().startsWith(pack.toRealPath()))continue;
                    try(var files=Files.walk(dir,12)){
                        files.filter(path->Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)).forEach(path->
                            add(found,path,null,dir.relativize(path).toString().replace('\\','/')));
                    }
                }else if(key.toLowerCase(Locale.ROOT).endsWith(".zip")){
                    try(var zip=new ZipFile(pack.toFile())){
                        zip.stream().filter(e->!e.isDirectory() && e.getName().startsWith(PREFIX)).forEach(e->
                            add(found,pack,e.getName(),e.getName().substring(PREFIX.length())));
                    }
                }
            }catch(IOException|RuntimeException ignored){ /* another active pack may still provide this image */ }
        }
        return Map.copyOf(found);
    }
    private static void add(Map<Identifier,Picture> found,Path file,String entry,String name){
        if(name.startsWith("/") || name.contains("..") || name.contains("//") || !RopeIconCache.isSupported(name))return;
        String path="textures/block/"+name;
        Identifier id=Identifier.tryParse("fangsu:"+path);
        if(id==null || path.length()>240){
            var key=UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            id=new Identifier("fangsu","textures/block/lted_"+key+name.substring(name.lastIndexOf('.')).toLowerCase(Locale.ROOT));
        }
        found.put(id,new Picture(file,entry,name));
    }
}
