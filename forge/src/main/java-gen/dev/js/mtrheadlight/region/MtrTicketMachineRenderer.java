package dev.js.mtrheadlight.region;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.js.mtrheadlight.client.RenderDistance;
import dev.js.mtrheadlight.dashboard.DashboardCache;
import dev.js.mtrheadlight.machine.MachineConfig;
import dev.js.mtrheadlight.machine.ScreenSentences;
import dev.js.mtrheadlight.machine.TicketScreenText;
import dev.js.mtrheadlight.rawmodel.RawMesh;
import dev.js.mtrheadlight.rawmodel.RawModelJson;
import dev.js.mtrheadlight.rawmodel.RawModelRenderer;
import dev.js.mtrheadlight.xiamen.machine.XiamenMachineBlock;
import dev.js.mtrheadlight.xiamen.machine.XiamenTicketMachineBlock;
import dev.js.mtrheadlight.xiamen.machine.XiamenTicketMachineBlockEntity;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider.Context;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

public class MtrTicketMachineRenderer implements BlockEntityRenderer<MtrTicketMachineBlockEntity> {
   private static final String MODEL_BOTTOM = "mtr_ticket_bottom";
   private static final String MODEL_TOP = "mtr_ticket_top";
   private static final String OFF_TEXTURE = "textures/block/ticket_machine_mtr_off";
   private static final float SCREEN_X1 = 0.09375F;
   private static final float SCREEN_X2 = 0.90625F;
   private static final float SCREEN_Y0 = 0.75F;
   private static final float SCREEN_Y1 = 0.90625F;
   private static final float SCREEN_Z = 0.95325F;
   private static final float SCREEN_PX_W = 208.0F;
   private static final long ERASE_MS = 450L;
   private static final long FADE_MS = 450L;
   private final Font textRenderer;

   public MtrTicketMachineRenderer(Context context) {
      this.textRenderer = context.getFont();
   }

   public boolean rendersOutsideBoundingBox(MtrTicketMachineBlockEntity entity) {
      return true;
   }

   public int getViewDistance() {
      return RenderDistance.blocks();
   }

   public boolean isInRenderDistance(MtrTicketMachineBlockEntity entity, Vec3 cameraPos) {
      return RenderDistance.inRange(entity, cameraPos);
   }

   public void render(MtrTicketMachineBlockEntity entity, float tickDelta, PoseStack matrices, MultiBufferSource vertexConsumers, int light, int overlay) {
      Level world = entity.getLevel();
      BlockState state = world != null ? world.getBlockState(entity.getBlockPos()) : entity.getBlockState();
      Block upper = state.getBlock();
      if (upper instanceof MtrTicketMachineBlock) {
         MtrTicketMachineBlock block = (MtrTicketMachineBlock)upper;
         if (block.hasLedScreen()) {
            boolean upperLted = state.hasProperty(XiamenMachineBlock.HALF) && state.getValue(XiamenMachineBlock.HALF) == DoubleBlockHalf.UPPER;
            MachineConfig forced = DashboardCache.get().forcedTicketConfig(2, entity.machineConfigured());
            boolean off = state.hasProperty(XiamenTicketMachineBlock.UI) && ((XiamenTicketMachineBlock.TicketUi)state.getValue(XiamenTicketMachineBlock.UI)).poweredOff();
            XiamenTicketMachineBlockEntity config = configOf(entity, upperLted);
            RawMesh mesh = RawModelJson.get(RawModelJson.id(upperLted ? "mtr_ticket_top" : "mtr_ticket_bottom"));
            if (mesh == null) {
               return;
            }

            matrices.pushPose();

            try {
               matrices.translate(0.5D, 0.0D, 0.5D);
               matrices.mulPose(Axis.YP.rotationDegrees(rotationOf((Direction)state.getValue(XiamenTicketMachineBlock.FACING))));
               matrices.translate(-0.5D, 0.0D, -0.5D);
               VertexConsumer consumer = vertexConsumers.getBuffer(off ? RenderType.entityCutout(new ResourceLocation("mtrlte", "textures/block/ticket_machine_mtr_off.png")) : RawModelRenderer.cutoutLayer(mesh));
               RawModelRenderer.render(matrices, consumer, mesh, light, OverlayTexture.NO_OVERLAY);
               if (upperLted && !off) {
                  this.drawScreenText(matrices, vertexConsumers, config, forced);
               }
            } catch (Throwable var16) {
            }

            matrices.popPose();
            return;
         }
      }

   }

   private static XiamenTicketMachineBlockEntity configOf(MtrTicketMachineBlockEntity entity, boolean upper) {
      if (!upper && entity.getLevel() != null) {
         BlockEntity up = entity.getLevel().getBlockEntity(entity.getBlockPos().above());
         MtrTicketMachineBlockEntity var10000;
         if (up instanceof MtrTicketMachineBlockEntity) {
            MtrTicketMachineBlockEntity found = (MtrTicketMachineBlockEntity)up;
            var10000 = found;
         } else {
            var10000 = entity;
         }

         return var10000;
      } else {
         return entity;
      }
   }

   private static float rotationOf(Direction facing) {
      float var10000;
      switch(facing) {
      case NORTH:
         var10000 = 180.0F;
         break;
      case EAST:
         var10000 = 90.0F;
         break;
      case WEST:
         var10000 = 270.0F;
         break;
      default:
         var10000 = 0.0F;
      }

      return var10000;
   }

   private void drawScreenText(PoseStack matrices, MultiBufferSource vertexConsumers, XiamenTicketMachineBlockEntity config, MachineConfig forced) {
      String rawText = forced != null && forced.text() != null && !forced.text().isBlank() ? forced.text() : config.screenText();
      List<String> sentences = ScreenSentences.parse(rawText);
      if (!sentences.isEmpty()) {
         TicketScreenText.Style style = new TicketScreenText.Style(new ResourceLocation("mtrlte", "songti"), forced != null ? forced.textColor() : config.screenTextColor());
         TicketScreenText.Spec spec = TicketScreenText.spec(0.09375F, 0.90625F, 0.75F, 0.90625F, 0.95325F, 208.0F);
         long now = System.currentTimeMillis();
         int displayMode = forced != null ? forced.displayMode() : config.screenDisplayMode();
         int align = forced != null ? forced.align() : config.screenAlign();
         if (displayMode != 1) {
            int count = sentences.size();
            int index = ScreenSentences.fixedIndex(count, now);
            long elapsed = ScreenSentences.fixedElapsed(now);
            String sentence = (String)sentences.get(index);
            int fit = forced != null ? forced.fitMode() : config.screenFitMode();
            boolean fancy = displayMode == 2 && count > 1;
            if (!fancy) {
               TicketScreenText.drawFixed(matrices, vertexConsumers, this.textRenderer, spec, sentence, align, style, fit, 1.0F, (TicketScreenText.Wipe)null);
            } else {
               if (elapsed < 900L) {
                  TicketScreenText.drawFixed(matrices, vertexConsumers, this.textRenderer, spec, sentence, align, style, fit, ScreenSentences.fancyAlpha(elapsed), (TicketScreenText.Wipe)null);
               } else if (elapsed > 4100L) {
                  float visible = ScreenSentences.fancyVisibleTop(elapsed);
                  TicketScreenText.Wipe wipe = TicketScreenText.wipe(1.0F - visible, 208.0F);
                  TicketScreenText.drawFixed(matrices, vertexConsumers, this.textRenderer, spec, sentence, align, style, fit, 1.0F, wipe);
               } else {
                  TicketScreenText.drawFixed(matrices, vertexConsumers, this.textRenderer, spec, sentence, align, style, fit, 1.0F, (TicketScreenText.Wipe)null);
               }

            }
         } else {
            long[] durations = new long[sentences.size()];
            long total = 0L;

            for(int i = 0; i < durations.length; ++i) {
               durations[i] = TicketScreenText.scrollDurationMs(this.textRenderer, spec, (String)sentences.get(i), style);
               total += durations[i];
            }

            if (total > 0L) {
               long t = now % total;

               int index;
               for(index = 0; index < durations.length - 1 && t >= durations[index]; ++index) {
                  t -= durations[index];
               }

               TicketScreenText.drawScroll(matrices, vertexConsumers, this.textRenderer, spec, (String)sentences.get(index), t, style, 1.0F);
            }
         }
      }
   }
}
