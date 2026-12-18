package dev.js.mtrheadlight.machine;

public final class TicketMachineDefaults {
   public static final int XIAMEN = 0;
   public static final int FUZHOU = 1;
   public static final int MTR = 2;
   public static final int KIND_COUNT = 3;
   public static final String MTR_DEFAULT_TEXT = "[\u552e\u7968/\u516b\u9054\u901a\u589e\u503c|Tickets/Octopus Add Value][\u53ef\u4f7f\u7528\u516b\u9054\u901a\u3001\u4e8c\u7dad\u78bc\u6216\u611f\u61c9\u5f0f\u5361\u4e58\u8eca|You can travel using Octopus,QR code or Contractless Bank Card]";

   private TicketMachineDefaults() {
   }

   public static MachineConfig of(int kind) {
      MachineConfig var10000;
      switch(kind) {
      case 1:
         var10000 = new MachineConfig(1, 0, 16777215, 16777215, 3121996, "\u6b63\u5e38\u670d\u52a1", 1, 1, 0, 7);
         break;
      case 2:
         var10000 = new MachineConfig(0, 0, 16777215, 16777215, 16777215, "[\u552e\u7968/\u516b\u9054\u901a\u589e\u503c|Tickets/Octopus Add Value][\u53ef\u4f7f\u7528\u516b\u9054\u901a\u3001\u4e8c\u7dad\u78bc\u6216\u611f\u61c9\u5f0f\u5361\u4e58\u8eca|You can travel using Octopus,QR code or Contractless Bank Card]", 2, 1, 0, 5);
         break;
      default:
         var10000 = new MachineConfig(0, 0, 16777215, 16777215, 16767037, "\u65e0\u7968\u636e\u6253\u5370|Service Center - No Print", 0, 1, 0, 5);
      }

      return var10000;
   }

   public static String keyOf(int kind) {
      String var10000;
      switch(kind) {
      case 1:
         var10000 = "screen.mtrlte.dash.ticket.fuzhou";
         break;
      case 2:
         var10000 = "screen.mtrlte.dash.ticket.mtr";
         break;
      default:
         var10000 = "screen.mtrlte.dash.ticket.xiamen";
      }

      return var10000;
   }
}
