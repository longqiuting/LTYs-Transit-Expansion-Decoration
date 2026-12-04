package dev.js.mtrheadlight;

import dev.js.mtrheadlight.xiamen.XiamenObjects;
import dev.js.mtrheadlight.xiamen.esb.XiamenEsbObjects;
import dev.js.mtrheadlight.xiamen.exit.ExitSignObjects;
import dev.js.mtrheadlight.xiamen.fangsu.FangsuPsdBlocks;
import dev.js.mtrheadlight.xiamen.psl.PslObjects;
import net.fabricmc.api.ModInitializer;

/**
 * 1.18.2 模块的入口，内容与 1.19.4 的四批对齐：
 * 厦门地铁 1/2/3/4/6 号线的屏蔽门一套 + 深圳地铁屏蔽门一套（全高 PSD 门 / 玻璃 / 端头 / 吊板 +
 * 半高 APG 门 / 玻璃 / 端头，含深圳「无线路图」玻璃），装饰物第三批（PSL 控制盘 / 紧急停车按钮 /
 * 安全出口标志 / 方速屏蔽门搬运版），以及第四批的机器与显示类装饰物（PIDS、售票机、饮料机、
 * 充电宝、时钟、港铁马赛克与到站灯、地区 logo、贴墙标 / 站外标志）。
 *
 * <p>纯 Java 的绘制类（{@code xiamen/ChevronArrow}、{@code ShenzhenRouteMap}、
 * {@code ShenzhenDirectionPanel}、{@code ShenzhenDirectionArrow}、
 * {@code XiamenStripPainter} 等）已经在共同源码 {@code ../common/src/main/java} 里，
 * 由本模块的 {@code sourceSets} 一并编译。深圳的线路图 / 站名 / 方向段走
 * {@code xiamen/sz/ShenzhenRouteCache} 的独立纹理缓存（{@code mtrlte:dynamic/sz_*}），
 * 不复用 MTR 的 route map。
 *
 * <h2>与 1.19.4 的差异</h2>
 * <p>只有 API 适配（{@code net.minecraft.util.registry.*}、{@code TranslatableText / LiteralText}、
 * {@code FabricItemGroupBuilder}、{@code createAndScheduleBlockTick} 之类），内容与本模块的
 * 注册顺序和 1.19.4 的 {@code Lted1194} 逐条对应；创造页签的「往页签里加条目」由
 * {@code compat.ItemGroupEvents} 提供与 1.19.4 同名的入口。
 */
public final class Lted1182 implements ModInitializer {
    public static final String MOD_ID = "mtrlte";

    @Override
    public void onInitialize() {
        // 装饰侧配置（线路条带 / 门灯配色 / 方速门声音量）—— 仪表板与配色读取的同一份。
        try {
            dev.js.mtrheadlight.decor.DecorConfig.load();
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] could not load the decor config", t);
        }
        // LTED 仪表板物品（右键开配置界面，界面本身在客户端）。
        module("lted core items", dev.js.mtrheadlight.decor.LtedCoreItems::register);
        XiamenObjects.register();
        // 装饰物第三批：PSL 控制盘 / 紧急停车按钮 / 安全出口标志 / 方速屏蔽门（BRT 低高滑动门 +
        // 玻璃 + 5 款端门）。每个都自己 try/catch，坏一套不影响屏蔽门本体。
        PslObjects.register();
        XiamenEsbObjects.register();
        ExitSignObjects.register();
        FangsuPsdBlocks.register();

        // ---------------- 第四批：机器与显示类装饰物 ----------------
        // 顺序照 1.19.4 的 Lted1194：地区页签必须早于「往页签里加条目」的模块。
        module("regional tabs", dev.js.mtrheadlight.region.RegionalTabs::register);
        module("regional logo blocks", dev.js.mtrheadlight.region.RegionalLogos::register);
        module("fuzhou ticket machine", dev.js.mtrheadlight.region.fuzhou.FuzhouMachines::register);
        module("hk destination light", dev.js.mtrheadlight.region.hk.HkDestinationLights::register);
        module("hk mosaic tile", dev.js.mtrheadlight.region.hk.HkMosaicTiles::register);
        // 贴墙标识（厦门 / 角美 / LTE）：继承 MTR 的 station_name_entrance。
        module("wall sign blocks", dev.js.mtrheadlight.xiamen.sign.WallSignObjects::register);
        // 厦门 PIDS（地铁 / BRT）+ 挂杆；广告表走资源包。
        module("xiamen pids blocks", dev.js.mtrheadlight.xiamen.pids.PidsXiamenObjects::register);
        // 屏蔽门顶板 LCD 挂板（排版 / 文字 / 广告复用厦门 PIDS 那一套）。
        module("psd lcd block", dev.js.mtrheadlight.xiamen.pids.PsdLcdObjects::register);
        // PIDS 界面通道（C2S 改广告 / 分类；S2C 开界面只做接收）。
        module("xiamen pids channel", dev.js.mtrheadlight.xiamen.pids.PidsXiamenNet::registerServer);
        // 全局广告集通道（服务端存档 + 快照 / 保存）。
        module("xiamen pids ad set channel", dev.js.mtrheadlight.xiamen.pids.PidsAdSetNet::register);
        // 站外标志（厦门 / 角美 × 挂墙 / 杆上）。
        module("station sign blocks", dev.js.mtrheadlight.xiamen.sign.StationSignObjects::register);
        // 售票机 / 余额查询机（各两格高）。
        module("xiamen ticket / balance machines",
                dev.js.mtrheadlight.xiamen.machine.XiamenMachines::register);
        // 港铁新售票机。
        module("mtr hk ticket machine", dev.js.mtrheadlight.region.RegionalMachines::register);
        // 共享充电宝租借机 + 充电宝物品 + 投掷实体。
        module("power bank charger", dev.js.mtrheadlight.xiamen.charger.ChargerObjects::register);
        // 饮料售卖机（上下两块联动）。
        module("drinks machine", dev.js.mtrheadlight.xiamen.drinks.DrinksMachineObjects::register);
        // 时钟（代码画钟面 + 整点报时 + 红石控制）。
        module("clock blocks", dev.js.mtrheadlight.clock.ClockObjects::register);
        // 安检机（药水检测 + 结果灯 + 刷子配置界面，界面在客户端 SecurityClient）。
        module("security blocks", dev.js.mtrheadlight.security.SecurityObjects::register);

        // 「通用装饰物件」页重排：必须在所有往这一页加条目的模块之后
        //（仪表板第一件、其余按注册顺序稳定排序）。
        dev.js.mtrheadlight.decor.GenericDecorOrder.pin();

        LteLog.LOGGER.info("[lte] 1.18.2 xiamen psd + machines/display content initialised");
    }

    /**
     * 跑一个模块的注册；失败时 <b>ERROR + 全栈</b>，但绝不让游戏起不来。
     * 与 1.19.4 的 {@code Lted1194#module} 同一形状。
     */
    private static void module(final String name, final Runnable body) {
        try {
            body.run();
        } catch (final Throwable t) {
            LteLog.LOGGER.error("[lte] {} registration aborted (the rest of the mod keeps working)", name, t);
        }
    }
}
