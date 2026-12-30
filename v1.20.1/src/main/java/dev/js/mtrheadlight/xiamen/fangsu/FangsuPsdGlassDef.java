package dev.js.mtrheadlight.xiamen.fangsu;

import java.util.List;

/** The registry id is retained for existing worlds. Geometry and joints belong to the fixed panel. */
public record FangsuPsdGlassDef(String id) {
    public static List<FangsuPsdGlassDef> load() {
        return List.of(new FangsuPsdGlassDef("fangsu_psd_screendoor_high_glass"));
    }
}
