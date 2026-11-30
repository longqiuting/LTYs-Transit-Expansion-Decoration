package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.clock.ClockClient;
import dev.js.mtrheadlight.xiamen.eyecandy.EyecandyClient;
import dev.js.mtrheadlight.xiamen.sign.StationSignObjects;
import dev.js.mtrheadlight.xiamen.sign.WallSignObjects;
import dev.js.mtrheadlight.xiamen.sz.ShenzhenRouteCache;
import dev.js.mtrheadlight.xiamen.ticket.XiamenTicketGateClient;
import dev.js.mtrheadlight.forge.platform.ClientInit;
import dev.js.mtrheadlight.forge.platform.Layers;
import dev.js.mtrheadlight.forge.platform.Renderers;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.level.block.Block;

public final class XiamenClient implements ClientInit {
   public void onInitializeClient() {
      try {
         BlockEntityRendererProvider<XiamenPsdBlocks.TileEntityXiamenPSDDoor> doorRendererFactory = (BlockEntityRendererProvider) RenderPsdDoor::new;
         Renderers.ber(XiamenObjects.psdDoorEntityType(), doorRendererFactory);
         LteLog.LOGGER.info("[lte] xiamen door renderer registered: {}", RenderPsdDoor.class.getName());
      } catch (Throwable var9) {
         LteLog.LOGGER.error("[lte] could not register the xiamen door renderer", var9);
      }

      try {
         Renderers.ber(XiamenObjects.psdTopEntityType(), (context) -> (BlockEntityRenderer)(new XiamenPsdTopRenderer(context.getBlockEntityRenderDispatcher())));
      } catch (Throwable var8) {
         LteLog.LOGGER.error("[lte] could not register the xiamen psd top renderer", var8);
      }

      try {
         BlockEntityRendererProvider<XiamenPsdBlocks.TileEntityXiamenAPGDoor> apgDoorRendererFactory = (BlockEntityRendererProvider) RenderPsdApgDoor::new;
         Renderers.ber(XiamenObjects.apgDoorEntityType(), apgDoorRendererFactory);
         LteLog.LOGGER.info("[lte] xiamen apg door renderer registered: {}", RenderPsdApgDoor.class.getName());
      } catch (Throwable var7) {
         LteLog.LOGGER.error("[lte] could not register the xiamen apg door renderer", var7);
      }

      try {
         Renderers.ber(XiamenObjects.apgGlassEntityType(), (context) -> (BlockEntityRenderer)(new XiamenApgGlassRenderer(context.getBlockEntityRenderDispatcher())));
         LteLog.LOGGER.info("[lte] xiamen apg glass route map renderer registered: {}", XiamenApgGlassRenderer.class.getName());
      } catch (Throwable var6) {
         LteLog.LOGGER.error("[lte] could not register the xiamen apg glass renderer", var6);
      }

      for(XiamenLine line : XiamenLine.values()) {
         XiamenObjects.LineSet set = XiamenObjects.set(line);
         put(set.door, String.valueOf(line) + " psd door");
         put(set.glass, String.valueOf(line) + " psd glass");
         put(set.end, String.valueOf(line) + " psd end");
         put(set.top, String.valueOf(line) + " psd top");
         put(set.apgDoor, String.valueOf(line) + " apg door");
         put(set.apgGlass, String.valueOf(line) + " apg glass");
         put(set.apgEnd, String.valueOf(line) + " apg end");
      }

      put(XiamenObjects.logo(), "logo");

      // 深圳半高玻璃「无线路图」版：和普通玻璃一样是 cutout（贴图中间 alpha=0）。
      // 漏了这一步 → 落 solid 层，alpha 被丢弃，玻璃变成不透明黑白格 ——
      // 就是 Forge 实测里那块「黑白格子玻璃」。
      if (XiamenObjects.plainApgGlass() != null) {
         put(XiamenObjects.plainApgGlass(), "shenzhen apg glass plain");
      }

      for(StationSignObjects.Entry entry : StationSignObjects.entries()) {
         put(entry.block(), "station sign " + entry.id());
      }

      for(WallSignObjects.Entry entry : WallSignObjects.entries()) {
         put(entry.block(), "wall sign " + entry.id());
      }

      XiamenTicketGateClient.register();
      EyecandyClient.register();
      ClockClient.register();

      // 第 10 步（Fabric 侧 XiamenClient 的同一位置）：深圳线路图 / 面板贴图缓存的生命周期接线。
      // Forge 版的事件由 ShenzhenRouteCache.ForgeEvents / ModEvents 上的 @Mod.EventBusSubscriber
      // 自动注册，这个入口是幂等占位 —— 与 Fabric 保持同构，调一次不会重复挂监听。
      try {
         ShenzhenRouteCache.registerClientEvents();
      } catch (Throwable var5) {
         LteLog.LOGGER.error("[lte] could not register the shenzhen route cache events", var5);
      }
   }

   private static void put(Block block, String what) {
      try {
         Layers.put(block, RenderType.cutout());
      } catch (Throwable var3) {
         LteLog.LOGGER.warn("[lte] could not set the cutout layer for the xiamen {} block", what, var3);
      }

   }
}
