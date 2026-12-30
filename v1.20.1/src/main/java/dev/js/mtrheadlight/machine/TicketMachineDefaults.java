// 售票机在「全局强制覆盖」里的默认配置（没改过时开强制覆盖就用这一份）。
package dev.js.mtrheadlight.machine;

/** 全局强制覆盖用：售票机的默认配置与可用项。 */
public final class TicketMachineDefaults {

    public static final int XIAMEN = 0;
    public static final int FUZHOU = 1;
    public static final int MTR = 2;
    public static final int SHENZHEN = 3;
    public static final int KIND_COUNT = 4;
    public static final String SHENZHEN_TEXT = "[正常服务|接收硬币纸币]";
    public static final int SHENZHEN_COLOR = 0x65F79A;

    public static final String MTR_DEFAULT_TEXT =
            "[售票/八達通增值|Tickets/Octopus Add Value]"
            + "[可使用八達通、二維碼或感應式卡乘車|You can travel using Octopus,QR code or Contractless Bank Card]";

    private TicketMachineDefaults() {
    }

    public static MachineConfig of(final int kind) {
        return switch (kind) {
            case FUZHOU -> new MachineConfig(
                    1, 0, 0xFFFFFF, 0xFFFFFF, 0x2FA34C, "正常服务",
                    MachineConfig.DISPLAY_SCROLL, MachineConfig.ALIGN_CENTER,
                    MachineConfig.FIT_TRUNCATE,
                    MachineConfig.CAP_MODE | MachineConfig.CAP_COLOR | MachineConfig.CAP_LED);
            case SHENZHEN -> new MachineConfig(
                    0, 0, 0xFFFFFF, 0xFFFFFF, SHENZHEN_COLOR, SHENZHEN_TEXT,
                    MachineConfig.DISPLAY_FIXED, MachineConfig.ALIGN_CENTER,
                    MachineConfig.FIT_TRUNCATE, MachineConfig.CAP_MODE | MachineConfig.CAP_LED);
            case MTR -> new MachineConfig(
                    0, 0, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF, MTR_DEFAULT_TEXT,
                    MachineConfig.DISPLAY_FANCY, MachineConfig.ALIGN_CENTER,
                    MachineConfig.FIT_TRUNCATE,
                    MachineConfig.CAP_MODE | MachineConfig.CAP_LED);
            default -> new MachineConfig(
                    0, 0, 0xFFFFFF, 0xFFFFFF, MachineConfig.DEFAULT_TEXT_COLOR,
                    MachineConfig.DEFAULT_SIGN, MachineConfig.DISPLAY_FIXED,
                    MachineConfig.ALIGN_CENTER, MachineConfig.FIT_TRUNCATE,
                    MachineConfig.CAP_MODE | MachineConfig.CAP_LED);
        };
    }

    public static String keyOf(final int kind) {
        return switch (kind) {
            case FUZHOU -> "screen.mtrlte.dash.ticket.fuzhou";
            case SHENZHEN -> "screen.mtrlte.dash.ticket.shenzhen";
            case MTR -> "screen.mtrlte.dash.ticket.mtr";
            default -> "screen.mtrlte.dash.ticket.xiamen";
        };
    }
}
