// 能被「售票机配置面板」编辑的方块实体都实现它。
package dev.js.mtrheadlight.machine;

/** 售票机配置的读写接口：面板打开时读一次，保存时写回。 */
public interface MachineConfigurable {

    /** 当前配置（含这台款式支持的项）。 */
    MachineConfig machineConfig();

    /** 面板点了「完成」：把配置写进来（服务端调用）。 */
    void applyMachineConfig(MachineConfig config);

    /** 这台机器有没有被玩家单独保存过配置（全局「开」只覆盖没配过的机器）。 */
    default boolean machineConfigured() {
        return false;
    }

    /** 锁定时只允许改方块模式（不改屏幕/外观，也不把机器标成「已单独配置」）。 */
    default void applyMachineMode(final int mode) {
    }
}
