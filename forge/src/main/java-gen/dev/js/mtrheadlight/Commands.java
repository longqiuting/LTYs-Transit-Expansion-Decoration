package dev.js.mtrheadlight;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.js.mtrheadlight.dashboard.DashboardRules;
import dev.js.mtrheadlight.decor.LtedDashboardScreen;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import dev.js.mtrheadlight.forge.platform.Cmds;

public final class Commands {
   private static final String NAME = "mtr_lte";
   private static final String LEGACY_NAME = "externallights";

   private Commands() {
   }

   public static void register() {
      Cmds.register((dispatcher) -> {
         dispatcher.register(root(Cmds.literal("mtr_lte")));
         dispatcher.register(root(Cmds.literal("externallights")));
         LteLog.LOGGER.info("[lte] commands registered: /{}", "mtr_lte");
      });
   }

   private static LiteralArgumentBuilder<CommandSourceStack> root(LiteralArgumentBuilder<CommandSourceStack> root) {
      return (LiteralArgumentBuilder)root.executes((context) -> openDashboard((CommandSourceStack)context.getSource()));
   }

   private static int openDashboard(CommandSourceStack source) {
      try {
         Minecraft client = Minecraft.getInstance();
         if (source.getPlayer() != null && !DashboardRules.canOpenClient(source.getPlayer(), client.isLocalServer())) {
            Cmds.feedback(source, Component.translatable("message.mtrlte.dashboard.denied"));
            return 0;
         }
      } catch (Throwable var2) {
      }

      LtedDashboardScreen.openAsync((failure) -> {
         if (failure == null) {
            Cmds.feedback(source, Component.literal("LTED\uff1a\u5df2\u6253\u5f00\u4eea\u8868\u677f"));
         } else {
            Cmds.feedback(source, Component.literal("LTED\uff1a\u6253\u5f00\u5931\u8d25 \u2014\u2014 " + failure + "\uff08\u8be6\u7ec6\u5806\u6808\u89c1 logs/latest.log \u7684 [lte] \u884c\uff09"));
         }

      });
      return 1;
   }
}
