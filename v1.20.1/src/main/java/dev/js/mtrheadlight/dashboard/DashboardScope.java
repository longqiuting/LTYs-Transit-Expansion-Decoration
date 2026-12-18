// LTED 仪表板权限的三个范围。
package dev.js.mtrheadlight.dashboard;

/** 仪表板「操作权限」页的三个玩家名单范围。 */
public enum DashboardScope {
    /** PSC / PSL 面板操作（apply）。 */
    PSL("psl"),
    /** 紧急停车按钮（XiamenEsbDispatch.toggle）。 */
    ESB("esb"),
    /** 显示屏 / 时钟 / 通用设备可编辑（打开 LTED 仪表板 / 改全局配置）。 */
    EDIT("edit");

    private final String id;

    DashboardScope(final String id) {
        this.id = id;
    }

    public String id() {
        return this.id;
    }
}
