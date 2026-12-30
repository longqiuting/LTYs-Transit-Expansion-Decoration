# BRT models and checks

Run from the Fabric project root with Java 21. Artwork uses the supplied IMG_20260804 photos and the two existing metro mascot cutouts. The normal build uses the checked-in assets and does not require photographs.

1. Run `node tools/brt/models.cjs` and `node tools/brt/resources.cjs`.
2. Run `java tools/brt/Artwork.java <photo-directory>`.
3. Compile `tools/brt/Preview.java` with `src/main/java/dev/js/mtrheadlight/xiamen/BrtSigns.java` and Gson in a temporary directory. Run `dev.js.mtrheadlight.xiamen.Preview <output.png> [detail.png]` with that directory, Gson and `src/main/resources` on the classpath. This generates the inventory icons and a sample review sheet.
4. Build Fabric and Forge. Use `tools/brt/VerifyBrt.java` in Java source mode with the Fabric classes, source resources and named development dependencies on the classpath. Pass `src/main/resources/assets/mtrlte` and `build/generated/ltedTextures` as arguments.

The offline state test on Windows uses the same named development classpath, including Fabric Loader and ASM. Compile both files under `tools/brt/tests` into a temporary directory with `javac -proc:none -d <temp>`. Add that directory to the classpath and run `TestLaunch`. This runs in an isolated JVM with the loader's package mapping fix and a minimal vanilla registry before freeze. It checks the actual blocks' directional pairing, neighbour removal, legacy state handling, the 2.5 + 1.5 block split, fixed and moving returns, fascia support and stair profiles. It does not start a client or load a save.
