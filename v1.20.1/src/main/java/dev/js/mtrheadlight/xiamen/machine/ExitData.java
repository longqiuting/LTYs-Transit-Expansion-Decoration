package dev.js.mtrheadlight.xiamen.machine;

import java.util.Arrays;
import java.util.List;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;

/** Same field limits in the editor, on the wire and on disk. */
record ExitData(List<String> fields) {
    static final String[] KEYS={"exit","title","english","line","color","stop","buses",
            "place1","place2","place3","place4","place5","place6","place7","place8"};
    static final ExitData EMPTY=new ExitData(java.util.Collections.nCopies(KEYS.length,""));
    // Older saves wrote this exact preset even when the sign had never been edited.
    private static final ExitData LEGACY=new ExitData(List.of("2","嘉庚艺术中心","Tan Kah Kee Art Center","6","713EA4",
            "B 集美市民广场站","898 890 900 902 906 907 910 911 913 915 919 927 947 957 M23",
            "中粮·云玺壹号|ONE MAJESTY","嘉庚艺术中心|Tan Kah Kee Art Center","","","","","",""));
    static int limit(int i) {return switch(i){case 0 -> 16; case 3 -> 8; case 4 -> 7; case 6 -> 196; default -> 96;};}
    ExitData {
        fields=List.copyOf(fields);
        if(fields.size()!=KEYS.length)throw new IllegalArgumentException();
        for(int i=0;i<fields.size();i++) {
            String s=fields.get(i);
            if(s.length()>limit(i) || s.chars().anyMatch(Character::isISOControl))throw new IllegalArgumentException();
        }
        if(!fields.get(4).isEmpty() && !fields.get(4).matches("#?[0-9a-fA-F]{6}"))throw new IllegalArgumentException();
        String[] routes=buses(fields.get(6));
        if(routes.length>36 || Arrays.stream(routes).anyMatch(s->s.length()>10))throw new IllegalArgumentException();
    }
    static String[] buses(String s){return s.isBlank()?new String[0]:s.strip().split("[ ,，、　]+",0);}
    String at(int i){return fields.get(i);}
    boolean empty(){for(int i=0;i<KEYS.length;i++)if(i!=4 && !at(i).isBlank())return false;return true;}
    int rgb(){return at(4).isEmpty()?0x525969:Integer.parseInt(at(4).replace("#",""),16);}
    void write(NbtCompound tag){for(int i=0;i<KEYS.length;i++)tag.putString(KEYS[i],at(i));}
    static ExitData read(NbtCompound tag){
        try{var data=new ExitData(Arrays.stream(KEYS).map(tag::getString).toList());return LEGACY.equals(data)?EMPTY:data;}
        catch(IllegalArgumentException invalid){return EMPTY;}
    }
    void send(PacketByteBuf buf){for(int i=0;i<KEYS.length;i++)buf.writeString(at(i),limit(i));}
    static ExitData receive(PacketByteBuf buf){
        String[] values=new String[KEYS.length];
        for(int i=0;i<values.length;i++)values[i]=buf.readString(limit(i));
        return new ExitData(List.of(values));
    }
}
