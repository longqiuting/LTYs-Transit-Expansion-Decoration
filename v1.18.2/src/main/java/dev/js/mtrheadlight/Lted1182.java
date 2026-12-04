package dev.js.mtrheadlight;

import dev.js.mtrheadlight.xiamen.XiamenObjects;
import dev.js.mtrheadlight.xiamen.esb.XiamenEsbObjects;
import dev.js.mtrheadlight.xiamen.exit.ExitSignObjects;
import dev.js.mtrheadlight.xiamen.fangsu.FangsuPsdBlocks;
import dev.js.mtrheadlight.xiamen.psl.PslObjects;
import net.fabricmc.api.ModInitializer;

/**
 * 1.18.2 模块的入口。内容：厦门地铁 1/2/3/4/6 号线的屏蔽门一套 + 深圳地铁屏蔽门一套
 * （全高 PSD 门 / 玻璃 / 端头 / 吊板 + 半高 APG 门 / 玻璃 / 端头，含深圳「无线路图」玻璃）。
 *
 * <p>纯 Java 的绘制类（{@code xiamen/ChevronArrow}、{@code ShenzhenRouteMap}、
 * {@code ShenzhenDirectionPanel}、{@code ShenzhenDirectionArrow}、
 * {@code XiamenStripPainter} 等）已经在共同源码 {@code ../common/src/main/java} 里，
 * 由本模块的 {@code sourceSets} 一并编译。深圳的线路图 / 站名 / 方向段走
 * {@code xiamen/sz/ShenzhenRouteCache} 的独立纹理缓存（{@code mtrlte:dynamic/sz_*}），
 * 不复用 MTR 的 route map。
 *
 * <h2>第四批：机器与显示类装饰物</h2>
 * <p>PIDS 挂杆 / 显示屏 / PSD-LCD 挂板、售票机（厦门 / 港铁 / 福州）、余额查询机、饮料贩卖机、
 * 充电宝租借机、时钟、港铁马赛克瓷砖与到站指示灯、地区 logo（九广 / 地铁公司 / 深圳新版等）、
 * 贴墙标 / 站外标志。这一批<b>带配置界面</b>（{@code DecorConfig} + 仪表板 / 时钟 / 售票机 /
 * 马赛克 / PIDS 的各 {@code ConfigScreen} 均已移植，刷子右键打开），<b>复制属性（ctrl+中键）</b>
 * 与它的服务端 NBT 写入也在。
 *
 * <h2>安检机（{@code security} 包）</h2>
 * 液体安检机 {@code mtrlte:liquid_scanner} 与屏蔽门 / 装饰物都无关，单开一个包：
 * 拿药水右键检测（有害就没收、无害原样返还），拿刷子右键开
 * {@code LiquidScannerConfigScreen} 选「哪些液体直接没收」（名单存在方块实体里，每台机器一份）。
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
        // 顺序照 1.20.1 的 LteServerDecor：地区页签必须早于「往页签里加条目」的模块。
        module("regional tabs", dev.js.mtrheadlight.region.RegionalTabs::register);
        module("regional logo blocks", dev.js.mtrheadlight.region.RegionalLogos::register);
        module("fuzhou ticket machine", dev.js.mtrheadlight.region.fuzhou.FuzhouMachines::register);
        module("hk destination light", dev.js.mtrheadlight.region.hk.HkDestinationLights::register);
        module("hk mosaic tile", dev.js.mtrheadlight.region.hk.HkMosaicTiles::register);
        // 贴墙标识（厦门 / 角美 / LTE）：继承 MTR 的 station_name_entrance。
        module("wall sign blocks", dev.js.mtrheadlight.xiamen.sign.WallSignObjects::register);

        // 三个标志块（xiamen_logo / jiaomei_logo / lte_logo）：厦门 / 角美进 core，LTE 进通用装饰。
        // 必须排在上面两个页签之后 —— 往还没建的页签里加条目会抛异常。
        module("logo blocks", dev.js.mtrheadlight.logo.LogoObjects::register);

        // 墙上扶手 11 件（进「厦门风格物件」页签，所以排在其后）。
        module("railing wall", dev.js.mtrheadlight.railing.RailingWallBlocks::register);

        // 玻璃栏杆 11 件（同一套模型空间约定，同样进「厦门风格物件」页签）。
        module("railing glass", dev.js.mtrheadlight.railing.RailingGlassBlocks::register);

        // 装饰方块（大理石地板 / 大理石站台）：站台继承 MTR 的 BlockPlatform。
        module("decor blocks", dev.js.mtrheadlight.decor.DecorBlocks::register);

        // 厦门地铁柱子（柱底可染色 / 柱中）：进「厦门风格物件」页签。
        module("amtr pole blocks", dev.js.mtrheadlight.pole.PoleBlocks::register);

        // RCC 三种站台（平齐 / 内凹 / 石英）：独立页签 mtrlte:rcc_platform。
        module("rcc platforms", dev.js.mtrheadlight.decor.RccPlatforms::register);
        // 厦门 PIDS（地铁 / BRT）+ 挂杆；广告表走资源包。
        module("xiamen pids blocks", dev.js.mtrheadlight.xiamen.pids.PidsXiamenObjects::register);
        // 屏蔽门顶板 LCD 挂板（排版 / 文字 / 广告复用厦门 PIDS 那一套）。
        module("psd lcd block", dev.js.mtrheadlight.xiamen.pids.PsdLcdObjects::register);
        // PIDS 界面通道（C2S 改广告 / 分类；S2C 开界面在 1.18.2 只做接收）。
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

        // 安检类方块（液体安检机）：方块 + 物品 + 创造页签条目，排在厦门那一组之后注册。
        module("security blocks", dev.js.mtrheadlight.security.SecurityObjects::register);

        // ---------------- 第五批：发车倒数器 / 闸机 / eyecandy ----------------
        // 挂墙发车倒数器：贴墙一块，显示下一班车倒计时（纯客户端读数据）。
        module("dep on wall block", dev.js.mtrheadlight.xiamen.dep.DepOnWallObjects::register);
        // 挂顶发车倒数器：吊在站台上方，读数和挂墙版同一套（排在它后面）。
        module("dep on roof block", dev.js.mtrheadlight.xiamen.dep.DepOnRoofObjects::register);
        // 挂顶 DEP 挂杆：任意位置可放的细杆（几何走运行时 rawmodel）。
        module("dep pole block", dev.js.mtrheadlight.xiamen.dep.DepPoleObjects::register);

        // 闸机（厦门地铁 / BRT × 进站 / 出站 + 两款侧壳，共 6 个方块）：继承 MTR 的 BlockTicketBarrier，
        // 音效换成南滨的 crt_ticket / crt_ticket_error（注册时一并加进 registry）。
        module("xiamen ticket gates", dev.js.mtrheadlight.xiamen.ticket.XiamenTicketGates::register);

        // eyecandy（.obj 几何，运行时由 BER 画）：厦门包 26 件按城市分流 —— 本地 11 件进
        // 「厦门风格物件」，公共装饰 15 件进「通用装饰物件」；南普陀 34 件并进「厦门风格物件」，
        // 排在厦门本体之后。碰撞箱在注册期从 obj 顶点重推（两端都要，所以在服务端这一段里）。
        module("xiamen eyecandy decorations",
                dev.js.mtrheadlight.xiamen.eyecandy.EyecandyBlocks::register);

        // 「通用装饰物件」页重排：必须在所有往这一页加条目的模块之后
        //（仪表板第一件、其余按注册顺序稳定排序）。
        dev.js.mtrheadlight.decor.GenericDecorOrder.pin();

        LteLog.LOGGER.info("[lte] 1.18.2 xiamen psd + machines/display content initialised");
    }

    /**
     * 跑一个模块的注册；失败时 <b>ERROR + 全栈</b>，但绝不让游戏起不来。
     * 与 1.20.1 的 {@code LteServerDecor#module} 同一形状。
     */
    private static void module(final String name, final Runnable body) {
        try {
            body.run();
        } catch (final Throwable t) {
            LteLog.LOGGER.error("[lte] {} registration aborted (the rest of the mod keeps working)", name, t);
        }
    }
}
