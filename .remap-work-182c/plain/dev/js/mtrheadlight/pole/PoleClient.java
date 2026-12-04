package dev.js.mtrheadlight.pole;

import dev.js.mtrheadlight.ColorPickerScreen;
import dev.js.mtrheadlight.LteLog;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.HitResult.Type;

public final class PoleClient implements ClientModInitializer {
   private static final String LABEL_KEY = "gui.mtrlte.amtr_pole.color";
   private static boolean registered;

   public void onInitializeClient() {
      register();
   }

   public static void register() {
      if (!registered) {
         registered = true;
         PoleTint.register();
         registerRenderer();
         PoleProbe.register();
         registerReceiver();
      }
   }

   private static void registerRenderer() {
      try {
         BlockEntityType<AmtrPoleBottomBlockEntity> type = PoleBlocks.bottomEntityType();
         if (type == null) {
            return;
         }

         BlockEntityRendererRegistry.register(type, PoleRawRenderer::new);
      } catch (Throwable var1) {
         LteLog.LOGGER.warn("[lte] pole renderer unavailable", var1);
      }

   }

   private static void registerReceiver() {
      try {
         ClientPlayNetworking.registerGlobalReceiver(PoleNet.ID, (client, handler, buf, sender) -> {
            byte kind;
            BlockPos pos;
            int mode;
            int rgb;
            try {
               kind = buf.readByte();
               pos = buf.readBlockPos();
               if (kind != 0 && kind != 3) {
                  return;
               }

               mode = buf.readInt();
               rgb = buf.readInt();
            } catch (Throwable var9) {
               return;
            }

            client.execute(() -> {
               if (kind == 0) {
                  openPicker(client, pos, rgb);
               } else {
                  applySynced(client, pos, mode, rgb);
               }

            });
         });
      } catch (Throwable var1) {
         LteLog.LOGGER.warn("[lte] pole colour channel (client side) unavailable", var1);
      }

   }

   private static void openPicker(Minecraft client, BlockPos pos, int initial) {
      if (client != null && pos != null) {
         Screen parent = client.screen;
         client.setScreen(new ColorPickerScreen(parent, (new TranslatableComponent("gui.mtrlte.amtr_pole.color")).getString(), initial & 16777215, (rgb) -> sendSet(pos, rgb)));
      }
   }

   private static void applySynced(Minecraft client, BlockPos pos, int mode, int rgb) {
      Level world = client == null ? null : client.level;
      if (world != null && pos != null) {
         BlockEntity var6 = world.getBlockEntity(pos);
         if (var6 instanceof AmtrPoleBottomBlockEntity) {
            AmtrPoleBottomBlockEntity pole = (AmtrPoleBottomBlockEntity)var6;
            pole.applySynced(mode, rgb);
         } else {
            LteLog.LOGGER.debug("[lte] pole sync for {} arrived but there is no block entity yet", pos);
         }

      }
   }

   public static void sendSet(BlockPos pos, int rgb) {
      try {
         if (!ClientPlayNetworking.canSend(PoleNet.ID)) {
            return;
         }

         ClientPlayNetworking.send(PoleNet.ID, PoleNet.setPacket(pos, rgb));
      } catch (Throwable var3) {
      }

   }

   public static void sendReset(BlockPos pos) {
      try {
         if (!ClientPlayNetworking.canSend(PoleNet.ID)) {
            return;
         }

         ClientPlayNetworking.send(PoleNet.ID, PoleNet.resetPacket(pos));
      } catch (Throwable var2) {
      }

   }

   public static void sendCopy(BlockPos pos) {
      try {
         if (!ClientPlayNetworking.canSend(PoleNet.ID)) {
            return;
         }

         ClientPlayNetworking.send(PoleNet.ID, PoleNet.copyPacket(pos));
      } catch (Throwable var2) {
      }

   }

   public static boolean tryCopyProperties(Minecraft client) {
      if (client != null && client.player != null && client.level != null) {
         if (!Screen.hasControlDown()) {
            return false;
         } else {
            HitResult target = client.hitResult;
            if (target instanceof BlockHitResult) {
               BlockHitResult hit = (BlockHitResult)target;
               if (target.getType() == Type.BLOCK) {
                  BlockPos pos = hit.getBlockPos();
                  if (!(client.level.getBlockEntity(pos) instanceof AmtrPoleBottomBlockEntity)) {
                     return false;
                  }

                  ItemStack held = client.player.getMainHandItem();
                  if (!held.isEmpty() && held.getItem() instanceof AmtrPoleBottomItem) {
                     sendCopy(pos);
                     return true;
                  }

                  return false;
               }
            }

            return false;
         }
      } else {
         return false;
      }
   }
}
