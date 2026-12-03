package dev.js.mtrheadlight.xiamen.psl;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.js.mtrheadlight.compat.ButtonWidgetBuilder;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;

public final class PslScreen extends Screen {
   private final BlockPos pos;
   private boolean isolated;
   private long platformId;
   private Boolean openState;
   private final long[] platformIds;
   private final String[] platformNames;
   private Button platformButton;
   private Button isolateButton;
   private Button openButton;
   private Button closeButton;

   public PslScreen(BlockPos pos, boolean isolated, long platformId, boolean desiredOpen, long[] platformIds, String[] platformNames) {
      super(Component.literal("\u5c4f\u853d\u95e8\u63a7\u5236\u9762\u677f"));
      this.pos = pos;
      this.isolated = isolated;
      this.platformId = platformId;
      this.openState = desiredOpen ? Boolean.TRUE : Boolean.FALSE;
      this.platformIds = platformIds;
      this.platformNames = platformNames;
   }

   protected void init() {
      int left = this.width / 2 - 110;
      int y = this.height / 2 - 60;
      this.platformButton = ButtonWidgetBuilder.create(this.platformLabel(), (b) -> this.minecraft.setScreen(new PslPlatformScreen(this, this.platformIds, this.platformNames, (id) -> {
            this.platformId = id;
            this.sendSetPlatform(id);
         }))).dimensions(left, y, 220, 20).build();
      this.addRenderableWidget(this.platformButton);
      y += 28;
      this.isolateButton = ButtonWidgetBuilder.create(this.isolateLabel(), (b) -> {
         this.isolated = !this.isolated;
         this.send(0);
         this.refresh();
      }).dimensions(left, y, 220, 20).build();
      this.addRenderableWidget(this.isolateButton);
      y += 28;
      this.openButton = ButtonWidgetBuilder.create(Component.literal("\u5f00\u95e8"), (b) -> {
         this.send(1);
         this.openState = Boolean.TRUE;
         this.refresh();
      }).dimensions(left, y, 108, 20).build();
      this.addRenderableWidget(this.openButton);
      this.closeButton = ButtonWidgetBuilder.create(Component.literal("\u5173\u95e8"), (b) -> {
         this.send(2);
         this.openState = Boolean.FALSE;
         this.refresh();
      }).dimensions(left + 112, y, 108, 20).build();
      this.addRenderableWidget(this.closeButton);
      y += 32;
      this.addRenderableWidget(ButtonWidgetBuilder.create(Component.literal("\u5173\u95ed"), (b) -> this.onClose()).dimensions(left, y, 220, 20).build());
      this.refresh();
   }

   private Component platformLabel() {
      if (this.platformId == 0L) {
         return Component.literal("\u9009\u62e9\u7ad9\u53f0\uff1a\u672a\u7ed1\u5b9a");
      } else {
         for(int i = 0; i < this.platformIds.length; ++i) {
            if (this.platformIds[i] == this.platformId) {
               String name = this.platformNames[i];
               return Component.literal("\u9009\u62e9\u7ad9\u53f0\uff1a" + (name != null && !name.isEmpty() ? name : "#" + this.platformId));
            }
         }

         return Component.literal("\u9009\u62e9\u7ad9\u53f0\uff1a#" + this.platformId);
      }
   }

   private Component isolateLabel() {
      return Component.literal("\u603b\u5f00\u5173\uff1a" + (this.isolated ? "\u9694\u79bb\uff08\u95e8\u8ddf\u9762\u677f\u6309\u94ae\u8d70\uff09" : "\u590d\u4f4d\uff08\u95e8\u8ddf\u5217\u8f66\u8d70\uff09"));
   }

   private void refresh() {
      if (this.platformButton != null) {
         this.platformButton.setMessage(this.platformLabel());
      }

      if (this.isolateButton != null) {
         this.isolateButton.setMessage(this.isolateLabel());
      }

      boolean active = this.isolated;
      if (this.openButton != null) {
         this.openButton.active = active && !Boolean.TRUE.equals(this.openState);
      }

      if (this.closeButton != null) {
         this.closeButton.active = active && !Boolean.FALSE.equals(this.openState);
      }

   }

   private void send(int action) {
      FriendlyByteBuf buf = PacketByteBufs.create();
      buf.writeBlockPos(this.pos);
      buf.writeVarInt(action);
      ClientPlayNetworking.send(PslNet.CHANNEL_ACTION, buf);
   }

   private void sendSetPlatform(long id) {
      FriendlyByteBuf buf = PacketByteBufs.create();
      buf.writeBlockPos(this.pos);
      buf.writeLong(id);
      ClientPlayNetworking.send(PslNet.CHANNEL_SET_PLATFORM, buf);
   }

   public void render(PoseStack matrices, int mouseX, int mouseY, float delta) {
      this.renderBackground(matrices);
      this.centered(matrices, this.title, this.height / 2 - 84, 16777215);
      if (this.platformId == 0L) {
         this.centered(matrices, Component.literal("\u8fd9\u5757 PSL \u6ca1\u7ed1\u5b9a\u7ad9\u53f0\uff1a\u70b9\u4e0a\u9762\u90a3\u884c\u9009\u4e00\u4e2a"), this.height / 2 - 72, 16746632);
      }

      super.render(matrices, mouseX, mouseY, delta);
   }

   private void centered(PoseStack matrices, Component text, int y, int color) {
      this.font.drawShadow(matrices, text, (float)(this.width - this.font.width(text)) / 2.0F, (float)y, color);
   }

   public boolean isPauseScreen() {
      return false;
   }
}
