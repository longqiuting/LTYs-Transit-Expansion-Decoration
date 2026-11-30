// 售票机面板里「线路色」的一项：颜色 + 线路名（来自 MTR 的 stationIdToRoutes）。
package dev.js.mtrheadlight.machine;

/** 一条线路的选择项。 */
public record RouteChoice(int color, String name) {
}
