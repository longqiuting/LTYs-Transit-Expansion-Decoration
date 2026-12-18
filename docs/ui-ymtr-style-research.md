# 下一版：UI 改为 YMTR 同风格（调研记录）

> 状态：调研完成，未开工。目标版本：下一次 release（版本号等 release 时统一跳，不在 3.0.1 上改）。

## 目标

LTED 现有的全部 GUI 界面，视觉语言与 MTR/YMTR 保持一致；**包括所有颜色选择界面**（物品/装饰的染色、路线色等）。

改造范围（v1.20.1 现有 15 个 Screen）：

| 包 | 界面 |
|---|---|
| 根 | `ColorPickerScreen` |
| clock | `ClockConfigScreen` |
| decor | `LtedDashboardScreen` |
| machine | `MachineConfigScreen`、`RouteSelectScreen` |
| region/hk | `MosaicScreen` |
| security | `LiquidScannerConfigScreen` |
| xiamen/pids | `PidsXiamenConfigScreen`、`PidsXiamenSettingsScreen`、`PidsXiamenAdsScreen`、`PidsXiamenAdSetScreen`、`PidsXiamenAdSetPickScreen`、`PidsXiamenAdImageScreen` |
| xiamen/psl | `PslScreen`、`PslPlatformScreen` |

## YMTR 的做法（反编译 MTR-fabric-1.20.1-3.6.7.jar 取证）

### 调色板（`mtr.data.IGui`）
```java
int ARGB_WHITE                  = -1;          // 0xFFFFFFFF
int ARGB_BLACK                  = -16777216;   // 0xFF000000
int ARGB_WHITE_TRANSLUCENT      = Integer.MAX_VALUE; // 0x7FFFFFFF
int ARGB_BLACK_TRANSLUCENT      = 0x7F000000;
int ARGB_BLACK_MORE_TRANSLUCENT = 0x40000000;
int ARGB_LIGHT_GRAY             = -5592406;    // 0xFFAAAAAA
int ARGB_GRAY                   = -10066330;   // 0xFF666666
int ARGB_BACKGROUND             = -15592942;   // 0xFF121212  ← 面板底色
int RGB_WHITE                   = 0xFFFFFF;
```

### 版式常量（`IGui`）
```java
SQUARE_SIZE = 20;  PANEL_WIDTH = 144;  TEXT_HEIGHT = 8;
TEXT_PADDING = 6;  TEXT_FIELD_PADDING = 4;  LINE_HEIGHT = 10;
```
- 面板宽 144，行高 10，文字 8px；控件宽高以 20 为基本单位（`SQUARE_SIZE`）。
- 屏幕用 `ScreenMapper`（MTR 自己的抽象），中心面板 + 右侧「主区」`getMainWidth()`。

### 控件类（可直接照着重写，不必继承）
| MTR 类 | 用途 | 特征 |
|---|---|---|
| `WidgetColorSelector` | 颜色按钮 | 按钮整体填充当前颜色（`0xFF000000 \| color`），点击打开子屏 |
| `WidgetColorSelector$ColorSelectorScreen` | 取色屏 | 左：饱和度/明度方块 + 右侧 60px 色相条；右：HEX/R/G/B 四个输入框 + Reset |
| `WidgetBetterCheckbox` | 复选框 | 自绘方框 + 文字，选中画白勾 |
| `WidgetBetterTextField` | 输入框 | `TextFieldFilter` 预设：HEX / POSITIVE_INTEGER |
| `WidgetShorterSlider` | 短滑块 | 高 20，无背景条，只画滑点 |
| `IDrawing.drawRectangle(buffer, x1,y1,x2,y2,color)` | 矩形 | 直接提交顶点（无深度），批量 `Tesselator` |

### 取色屏结构（`ColorSelectorScreen`）
- 尺寸：主区宽 60 的色相条 + 左侧 20→`getMainWidth()` 的 SV 方块，高度 `getMainHeight()`
- 拖动状态机：`DraggingState.NONE / SATURATION_BRIGHTNESS / HUE`
- 右侧固定列：`gui.mtr.color` 标题、HEX 输入框(56 宽)、RGB 三框(56 宽)、Reset 按钮(60 宽)
- 选中标记：SV 用 1px 黑框 + 白心；色相条用 3px 黑底 + 1px 白线
- HSB 与 RGB 双向同步：`Color.RGBtoHSB` / `Color.HSBtoRGB`

### 整体观感要点
1. 背景不是原版泥土对话框，而是**纯色 `#121212` 面板 + 半透明黑遮罩**；
2. 文字白、次要信息 `#AAAAAA`、分隔线 `#666666`；
3. 控件之间不画边框，靠留白和 1px 高亮线区分；
4. 所有矩形都是运行时 `drawRectangle` 直接画，不依赖 GUI 贴图（好处：主题随时改，不用出图）。

## 落地建议（下一版开工时按这个顺序）

1. **抽公共基类** `LtedScreenBase extends Screen`：`drawBackground` 填 `0xFF121212`、统一 `PANEL_WIDTH=144`、`LINE_HEIGHT=10`、文字颜色常量、`drawPanel(x,y,w,h)`、`drawDivider`、`drawLabel`。
2. **重写控件**（不继承 MTR 的类，避免 compileOnly 依赖在运行时缺失）：
   - `LtedColorButton`（对应 `WidgetColorSelector`）
   - `LtedColorPickerScreen`（对应 `ColorSelectorScreen`，替代现有 `ColorPickerScreen`）
   - `LtedCheckbox`、`LtedTextField`(HEX/INT filter)、`LtedSlider`
3. **逐个界面替换**：先 `ColorPickerScreen`（影响面最大），再 `MachineConfigScreen` / `ClockConfigScreen` / `PidsXiamen*` / `PslScreen` / `MosaicScreen` / `LtedDashboardScreen`。
4. **回归点**：所有界面在 1280×720 / 1920×1080 / GUI Scale 2 和 3 下不重叠；中英文都测（中文标题更长）。
5. 不改任何数据格式、不改方块/物品 id。

## 风险

- MTR 的 `mtr.screen.*`、`mtr.client.IDrawing` 属于**客户端内部类**，LTED 只在编译期依赖 MTR；运行时若 MTR 换版本可能被混淆/改名 → **只照抄实现，不 import**。
- 现有 `ColorPickerScreen` 有自定义取色逻辑（色相环/预设色），替换前先确认装饰方块存档里存的是 int RGB，避免迁移问题。
- 各界面尺寸写死像素的地方多，统一到基类时要逐个核对，否则 GUI Scale 3 会溢出。
