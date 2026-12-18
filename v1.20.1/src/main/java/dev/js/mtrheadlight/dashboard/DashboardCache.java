// 客户端镜像 + 两端共用的「当前生效」静态副本（PowerBankItem 等静态方法读它）。
package dev.js.mtrheadlight.dashboard;

/**
 * 仪表板全局配置的客户端镜像（做法照 {@code PidsAdSetCache} / {@code ClockGlobalCache}）。
 *
 * <p>服务端 {@link DashboardState} 读写时也会把当前值写进这里（{@link #setServerMirror}），
 * 所以 {@link #live()} 在任何一侧都是「当前生效值」—— 没有世界的静态方法（充电宝计费）读它。
 *
 * <p>本类不 import 任何客户端类，dedicated server 也能安全加载。
 */
public final class DashboardCache {

    private static volatile DashboardSettings current = new DashboardSettings();

    private DashboardCache() {
    }

    private static DashboardSettings copy(final DashboardSettings s) {
        return s == null ? new DashboardSettings() : s.copy();
    }

    /** 当前镜像的副本（界面改它，不改缓存里的那一份）。 */
    public static DashboardSettings get() {
        return copy(current);
    }

    /** 只读的当前生效值（别就地改）。 */
    public static DashboardSettings live() {
        return current;
    }

    /** 收到服务端快照 / 本地乐观写入。 */
    public static void set(final DashboardSettings s) {
        current = copy(s);
    }

    /** 服务端状态变化（同进程 / 专用服）。 */
    public static void setServerMirror(final DashboardSettings s) {
        current = copy(s);
    }

    /** 断线：回到默认。 */
    public static void clear() {
        current = new DashboardSettings();
    }
}
